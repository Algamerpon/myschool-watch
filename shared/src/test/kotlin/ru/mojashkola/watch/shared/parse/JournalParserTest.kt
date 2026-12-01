package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData

/**
 * Тесты основного правила: урок = цифра + слово «урок», разбор сверху вниз,
 * на следующей метке начинается новая строка.
 */
class JournalParserTest {

    private val markerDump = """
        Расписание на сегодня
        1 урок
        08:30–09:15
        Алгебра
        каб. 12
        Домашнее задание: № 345, стр. 78
        2 урок
        09:25–10:10
        Русский язык
        каб. 8
        ДЗ: упр. 210
        3 урок
        10:25–11:10
        Физика
        каб. 21
    """.trimIndent()

    @Test
    fun `метки N урок задают три урока`() {
        val day = JournalParser.parseScreen(markerDump, "2026-11-30")

        assertEquals(3, day.lessons.size)
        assertEquals(listOf(1, 2, 3), day.lessons.map { it.index })
        assertEquals(listOf("Алгебра", "Русский язык", "Физика"), day.lessons.map { it.subject })
    }

    @Test
    fun `время и кабинет попадают в свой урок`() {
        val day = JournalParser.parseScreen(markerDump, "2026-11-30")
        val algebra = day.lessons[0]

        assertEquals("08:30", algebra.start)
        assertEquals("09:15", algebra.end)
        assertEquals("12", algebra.room)
    }

    @Test
    fun `домашка одного урока не уезжает в другой`() {
        val day = JournalParser.parseScreen(markerDump, "2026-11-30")

        assertTrue(day.lessons[0].homework.contains("345"))
        assertTrue(day.lessons[1].homework.contains("210"))
        assertTrue(day.lessons[2].homework.isBlank())
    }

    @Test
    fun `посторонние цифры не создают уроков`() {
        val dump = """
            Оценки: 5 4 5
            Средний балл 12
            1 урок
            Алгебра
            каб. 12
            Телефон 8 800 123 45 67
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")
        assertEquals(1, day.lessons.size)
        assertEquals(1, day.lessons[0].index)
        assertEquals("Алгебра", day.lessons[0].subject)
    }

    @Test
    fun `название предмета в строке с меткой`() {
        val day = JournalParser.parseScreen("1 урок — Алгебра\n2 урок Геометрия", "2026-11-30")

        assertEquals(2, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertEquals("Геометрия", day.lessons[1].subject)
    }

    @Test
    fun `обратный порядок Урок 4 тоже понимается`() {
        val dump = """
            Урок 4
            История
            Урок 5
            Биология
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")
        assertEquals(listOf(4, 5), day.lessons.map { it.index })
    }

    @Test
    fun `перемена не становится предметом`() {
        val dump = """
            1 урок
            Алгебра
            08:30–09:15
            Перемена
            2 урок
            Физика
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")

        assertEquals(2, day.lessons.size)
        assertTrue(day.lessons.none { it.subject.contains("еремен", ignoreCase = true) })
    }

    @Test
    fun `верхний регистр распознаётся`() {
        val dump = """
            1 УРОК
            АЛГЕБРА
            ДОМАШНЕЕ ЗАДАНИЕ: № 5
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")
        val lesson = day.lessons.single()

        assertEquals(1, lesson.index)
        assertTrue("ДЗ не распозналось: '${lesson.homework}'", lesson.homework.contains("№ 5"))
    }

    @Test
    fun `без меток работает режим номер точка предмет`() {
        val dump = """
            Среда, 2 декабря
            1. Алгебра
            2. Физика
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")
        assertEquals(listOf(1, 2), day.lessons.map { it.index })
        assertEquals(listOf("Алгебра", "Физика"), day.lessons.map { it.subject })
    }

    @Test
    fun `сканирование снизу вверх не плодит лишние уроки`() {
        // Сценарий жалобы: экран читался несколько раз, тексты накопились.
        val slice1 = "1 урок\nАлгебра\n08:30–09:15"
        val slice2 = "2 урок\nФизика\n09:25–10:10"
        val raw = listOf(slice1, slice2, slice1, slice2).joinToString("\n")

        val day = JournalParser.parseScreen(raw, "2026-11-30")
        assertTrue("уроков не должно быть больше двух, получено ${day.lessons.size}",
            day.lessons.size <= 2)
    }

    @Test
    fun `слияние не воскрешает старые уроки`() {
        val first = JournalParser.parseScreen(markerDump, "2026-11-30")
        val base = SchoolMerger.merge(SchoolData(), first, "screen")

        val twoLessons = """
            1 урок
            Алгебра
            08:30–09:15
            2 урок
            Русский язык
            09:25–10:10
        """.trimIndent()
        val merged = SchoolMerger.merge(base, JournalParser.parseScreen(twoLessons, "2026-11-30"), "screen")

        val day = merged.days["2026-11-30"]!!
        assertEquals(3, day.lessons.size)
        assertEquals(day.lessons.size, day.lessons.map { it.index }.distinct().size)
    }

    @Test
    fun `dedupe склеивает уроки с одинаковым временем`() {
        val lessons = listOf(
            Lesson(1, "08:30", "09:15", "Алгебра"),
            Lesson(1, "08:30", "09:15", "Алгебра", room = "12"),
            Lesson(2, "09:25", "10:10", "Физика")
        )

        val deduped = JournalParser.dedupe(lessons)

        assertEquals(2, deduped.size)
        assertEquals("12", deduped.first { it.subject == "Алгебра" }.room)
    }
}

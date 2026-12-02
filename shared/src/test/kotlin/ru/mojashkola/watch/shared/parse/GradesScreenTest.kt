package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Реальные дампы экрана «Оценки» и расписания от 2 декабря 2026.
 *
 * Здесь важен не только разбор, но и ДАТА: экран был открыт на 30 ноября,
 * а «сегодня» — 2 декабря. Раньше дата всегда бралась системная, поэтому
 * оценки за прошлый день уезжали на сегодняшние уроки.
 */
class GradesScreenTest {

    /** Вкладка «Оценки», выбран день «30 НОЯБРЯ». */
    private val gradesDump = """
        Расписание
        Оценки
        Задания
        Школа
        Профиль
        Расписание
        Оценки
        Задания
        Школа
        Профиль
        аватар, Ученик Примеров, Ученик
        аватар
        АГ
        инициалы
        Ученик Примеров
        Ученик
        По дате
        По предмету
        По дате
        По предмету
        Сегодня
        Сегодня
        23 ноя – 29 ноя
        14 дек – 20 дек
        16 ноя – 22 ноя
        30 ноя – 6 дек
        7 дек – 13 дек
        30 НОЯБРЯ
        понедельник
        оценки, вес оценки, Труд (технология), Практическая работа
        оценки, вес оценки, Химия, Учебное задание
        оценки, вес оценки, Биология, Контрольная работа
        оценки, вес оценки, Музыка, Вокально-хоровая работа
        Труд (технология)
        Практическая работа
        Химия
        Учебное задание
        Биология
        Контрольная работа
        Музыка
        Вокально-хоровая работа
        5
        оценки
        1
        вес оценки
        5
        оценки
        1
        вес оценки
        5
        оценки
        2
        вес оценки
        4
        оценки
        1
        вес оценки
    """.trimIndent()

    @Test
    fun `оценки привязаны к своим предметам`() {
        val day = JournalParser.parseScreen(gradesDump, "2026-12-02")

        assertEquals(
            "предметы: ${day.lessons.map { it.subject }}",
            listOf("Труд (технология)", "Химия", "Биология", "Музыка"),
            day.lessons.map { it.subject }
        )
        assertEquals(
            "оценки: ${day.lessons.map { it.grade }}",
            listOf("5 (1)", "5 (1)", "5 (2)", "4 (1)"),
            day.lessons.map { it.grade }
        )
    }

    @Test
    fun `дата берётся с экрана, а не системная`() {
        val day = JournalParser.parseScreen(gradesDump, "2026-12-02")
        assertEquals("2026-11-30", day.date)
    }

    @Test
    fun `выбранный день в полосе недели задаёт дату`() {
        val schedule = """
            Расписание
            Оценки
            Задания
            Школа
            Профиль
            Пн, 30, 30
            Вт, 1
            Ср, 2
            Чт, 3
            Пт, 4
            Сб, 5
            Вс, 6
            1 урок, 08:00 – 08:40, каб. 308, Разговоры о важном 8Г
            2 урок, 08:50 – 09:30, каб. 207, Труд (технология), 5, вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(schedule, "2026-12-02")

        assertEquals("2026-11-30", day.date)
        assertEquals(listOf("Разговоры о важном 8Г", "Труд (технология)"), day.lessons.map { it.subject })
    }

    @Test
    fun `обычное расписание без даты оставляет переданную дату`() {
        val schedule = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра
            2 урок, 08:50 – 09:30, каб. 207, История
        """.trimIndent()

        val day = JournalParser.parseScreen(schedule, "2026-12-02")

        assertEquals("2026-12-02", day.date)
        assertTrue(day.lessons.none { it.subject.isBlank() })
    }

    @Test
    fun `невыбранные дни полосы недели не задают дату`() {
        // Реальная полоса 2 декабря: выбран «Ср, 2, 2», а понедельник идёт
        // без повтора числа. Раньше парсер выбирал понедельник 30 ноября.
        val schedule = """
            Пн, 30
            Вт, 1
            Ср, 2, 2
            Чт, 3
            Пт, 4
            Сб, 5
            Вс, 6
            1 урок, 08:00 – 08:40, каб. 411, География
            2 урок, 08:50 – 09:30, каб. 322, История
        """.trimIndent()

        val day = JournalParser.parseScreen(schedule, "2026-12-02")

        assertEquals("2026-12-02", day.date)
        assertEquals(listOf("География", "История"), day.lessons.map { it.subject })
    }

    @Test
    fun `оценки с экрана оценок не дублируют уроки расписания`() {
        val schedule = SchoolDay(
            date = "2026-11-30",
            lessons = listOf(
                Lesson(index = 1, subject = "Труд (технология)", start = "08:50", end = "09:30"),
                Lesson(index = 2, subject = "Химия", start = "11:30", end = "12:10"),
                Lesson(index = 3, subject = "Биология", start = "10:30", end = "11:10"),
                Lesson(index = 4, subject = "Музыка", start = "13:25", end = "14:05")
            )
        )
        val grades = SchoolDay(
            date = "2026-11-30",
            lessons = listOf(
                Lesson(index = 0, subject = "Труд (технология)", grade = "5 (1)"),
                Lesson(index = 0, subject = "Химия", grade = "5 (1)"),
                Lesson(index = 0, subject = "Биология", grade = "5 (2)"),
                Lesson(index = 0, subject = "Музыка", grade = "4 (1)")
            )
        )

        val merged = SchoolMerger.merge(SchoolMerger.merge(SchoolData(), schedule, "screen"), grades, "screen")
        val day = merged.days.getValue("2026-11-30")

        assertEquals("уроки задвоились: ${day.lessons.map { it.subject }}", 4, day.lessons.size)
        assertEquals(4, day.lessons.map { it.subject }.distinct().size)
        assertEquals(
            "5 (1)",
            day.lessons.first { it.subject == "Труд (технология)" }.grade
        )
        assertEquals(
            "5 (2)",
            day.lessons.first { it.subject == "Биология" }.grade
        )
    }
}

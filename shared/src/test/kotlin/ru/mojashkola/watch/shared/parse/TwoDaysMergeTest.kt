package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.SchoolData

/**
 * Два дня, прочитанные под одной датой.
 *
 * Если шапка с датой не попала в текст экрана, парсер оставляет дату
 * вызывающего кода — «сегодня». Раньше второй день прибавлялся к первому,
 * и вместо 7–8 уроков получалось 15. Экран — это снимок открытого дня:
 * другой набор уроков на тех же номерах заменяет сохранённый день.
 */
class TwoDaysMergeTest {

    private val firstDay = """
        1 урок, 08:00 – 08:40, каб. 308, Разговоры о важном 8А
        2 урок, 08:50 – 09:30, каб. 207, Труд (технология)
        3 урок, 09:40 – 10:20, каб. 207, Информатика
        4 урок, 10:30 – 11:10, каб. 125, Биология
        5 урок, 11:30 – 12:10, каб. 125, Химия
        6 урок, 12:30 – 13:10, каб. 212, Литература
        7 урок, 13:25 – 14:05, каб. 313, Музыка
        8 урок, 15:00 – 15:45, каб. 308, Классный час 8А
    """.trimIndent()

    private val secondDay = """
        1 урок, 08:00 – 08:40, каб. 411, География
        2 урок, 08:50 – 09:30, каб. 322, История
        3 урок, 09:40 – 10:20, каб. 322, История
        4 урок, 10:30 – 11:10, каб. 325, Алгебра
        5 урок, 11:30 – 12:10, каб. 1, Физическая культура
        6 урок, 12:30 – 13:10, каб. 212, Родная (русская) литература
        7 урок, 13:25 – 14:05, каб. 325, Геометрия
    """.trimIndent()

    @Test
    fun `второй день заменяет первый, а не склеивается с ним`() {
        val first = SchoolMerger.merge(
            SchoolData(),
            JournalParser.parseScreen(firstDay, "2026-12-02"),
            "screen"
        )
        val second = SchoolMerger.merge(
            first,
            JournalParser.parseScreen(secondDay, "2026-12-02"),
            "screen"
        )

        val lessons = second.days["2026-12-02"]!!.lessons
        assertEquals("склеились два дня: ${lessons.map { it.subject }}", 7, lessons.size)
        assertEquals("География", lessons.first().subject)
        assertTrue(
            "в дне остались уроки другого дня: ${lessons.map { it.subject }}",
            lessons.none { it.subject == "Музыка" || it.subject == "Классный час 8А" }
        )
    }

    @Test
    fun `прокрутка того же дня не теряет верхние уроки`() {        val merged = SchoolMerger.merge(
            SchoolData(),
            JournalParser.parseScreen(secondDay, "2026-12-02"),
            "screen"
        )
        val scrolled = SchoolMerger.merge(
            merged,
            JournalParser.parseScreen(
                """
                    5 урок, 11:30 – 12:10, каб. 1, Физическая культура
                    6 урок, 12:30 – 13:10, каб. 212, Родная (русская) литература
                    7 урок, 13:25 – 14:05, каб. 325, Геометрия
                """.trimIndent(),
                "2026-12-02"
            ),
            "screen"
        )

        val lessons = scrolled.days["2026-12-02"]!!.lessons
        assertEquals("потерялись уроки вне экрана: ${lessons.map { it.subject }}", 7, lessons.size)
        assertEquals("География", lessons.first().subject)
    }

    @Test
    fun `дата из заголовка урока не даёт писать чужой день в сегодня`() {
        val dump = """
            Пятница 4 дек
            10:30–11:10
            Геометрия
            каб. 325
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-03")

        assertEquals("уроки уехали не на тот день", "2026-12-04", day.date)
    }
}

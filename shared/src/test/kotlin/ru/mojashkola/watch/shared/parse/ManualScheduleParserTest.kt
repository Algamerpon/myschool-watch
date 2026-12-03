package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualScheduleParserTest {

    @Test
    fun `компактная строка из дневника`() {
        val day = ManualScheduleParser.parse(
            "1 урок, 08:00 – 08:40, каб. 308, Разговоры о важном 8А",
            "2026-12-03"
        )

        assertEquals("2026-12-03", day.date)
        assertEquals(1, day.lessons.size)
        val lesson = day.lessons.first()
        assertEquals(1, lesson.index)
        assertEquals("08:00", lesson.start)
        assertEquals("08:40", lesson.end)
        assertEquals("308", lesson.room)
        assertEquals("Разговоры о важном 8А", lesson.subject)
        assertEquals("manual", lesson.source)
    }

    @Test
    fun `несколько строк с номерами уроков`() {
        val day = ManualScheduleParser.parse(
            """
                Понедельник, 03.12.2026
                1. 08:30-09:15 Алгебра каб. 12
                2) 09:25-10:10 Русский язык 204
                3-й урок 10:25-11:10 История
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals(3, day.lessons.size)
        assertEquals(listOf("Алгебра", "Русский язык", "История"), day.lessons.map { it.subject })
        assertEquals(listOf("12", "204", ""), day.lessons.map { it.room })
        assertEquals(listOf("08:30", "09:25", "10:25"), day.lessons.map { it.start })
    }

    @Test
    fun `блок из нескольких строк`() {
        val day = ManualScheduleParser.parse(
            """
                Расписание уроков
                1 урок
                08:00 – 08:40
                каб. 308
                Разговоры о важном 8А
                2 урок
                08:50 – 09:30
                каб. 207
                Труд (технология)
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals(2, day.lessons.size)
        assertEquals("Разговоры о важном 8А", day.lessons[0].subject)
        assertEquals("308", day.lessons[0].room)
        assertEquals("Труд (технология)", day.lessons[1].subject)
        assertEquals("207", day.lessons[1].room)
    }

    @Test
    fun `таблица с разделителями`() {
        val day = ManualScheduleParser.parse(
            """
                1 | 08:30-09:15 | Алгебра | 12 | Иванов И.И.
                2 | 09:25-10:10 | Геометрия | 12 | 5
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals(2, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertEquals("12", day.lessons[0].room)
        assertEquals("Иванов И.И.", day.lessons[0].teacher)
        assertEquals("Геометрия", day.lessons[1].subject)
        assertEquals("5", day.lessons[1].grade)
    }

    @Test
    fun `строки без номеров, но со временем`() {
        val day = ManualScheduleParser.parse(
            """
                08:30-09:15 Алгебра
                09:25-10:10 Геометрия
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals(2, day.lessons.size)
        assertEquals(1, day.lessons[0].index)
        assertEquals(2, day.lessons[1].index)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertEquals("Геометрия", day.lessons[1].subject)
    }

    @Test
    fun `время нормализуется и понимает точки`() {
        val day = ManualScheduleParser.parse(
            """
                1. 8.30-9.15 Алгебра
                2. 9:25-10:05 Геометрия
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals("08:30", day.lessons[0].start)
        assertEquals("09:15", day.lessons[0].end)
        assertEquals("09:25", day.lessons[1].start)
        assertEquals("10:05", day.lessons[1].end)
    }

    @Test
    fun `домашка и оценка из текста`() {
        val day = ManualScheduleParser.parse(
            "1 урок, 08:30-09:15, каб. 12, Алгебра, ДЗ: № 5, оценка 5",
            "2026-12-03"
        )

        val lesson = day.lessons.single()
        assertEquals("Алгебра", lesson.subject)
        assertEquals("№ 5", lesson.homework)
        assertEquals("5", lesson.grade)
    }

    @Test
    fun `таблица, где каждая ячейка на своей строке`() {
        val day = ManualScheduleParser.parse(
            """
                1
                08:30-09:15
                Алгебра
                12
                2
                09:25-10:10
                Геометрия
                12
            """.trimIndent(),
            "2026-12-03"
        )

        assertEquals(2, day.lessons.size)
        assertEquals(listOf("Алгебра", "Геометрия"), day.lessons.map { it.subject })
        assertEquals(listOf("08:30", "09:25"), day.lessons.map { it.start })
        assertEquals(listOf("12", "12"), day.lessons.map { it.room })
    }

    @Test
    fun `заголовки и пустой текст пропускаются`() {
        assertTrue(ManualScheduleParser.parse("", "2026-12-03").lessons.isEmpty())
        assertTrue(
            ManualScheduleParser.parse(
                "Понедельник\nРасписание уроков\n03.12.2026",
                "2026-12-03"
            ).lessons.isEmpty()
        )
    }
}

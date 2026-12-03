package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Test

/** Домашка и контрольная не должны дублироваться, если экран отдал их дважды. */
class HomeworkRepeatTest {

    @Test
    fun `повтор домашки в компактной строке склеивается`() {
        val day = JournalParser.parseScreen(
            "8 урок, 14:15 – 14:55, каб. 411, География, Домашнее задание, " +
                "Стр. 135 вопрос 8 письменно, Стр. 135 вопрос 8 письменно",
            "2026-12-03"
        )

        assertEquals("Стр. 135 вопрос 8 письменно", day.lessons.single().homework)
    }

    @Test
    fun `разные задания через запятую остаются`() {
        val day = JournalParser.parseScreen(
            "4 урок, 10:30 – 11:10, каб. 325, Геометрия, Домашнее задание, " +
                "Записать формулу, Выполнить № 569, 571",
            "2026-12-03"
        )

        assertEquals(
            "Записать формулу, Выполнить № 569, 571",
            day.lessons.single().homework
        )
    }

    @Test
    fun `домашка не дублируется, когда пришла и строкой, и узлом`() {
        val dump = """
            8 урок, 14:15 – 14:55, каб. 411, География, Домашнее задание, Стр. 135 вопрос 8 письменно
            8 урок
            14:15 – 14:55
            каб. 411
            География
            Домашнее задание
            Стр. 135 вопрос 8 письменно
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-03")
        assertEquals(1, day.lessons.size)
        assertEquals("Стр. 135 вопрос 8 письменно", day.lessons.single().homework)
    }
}

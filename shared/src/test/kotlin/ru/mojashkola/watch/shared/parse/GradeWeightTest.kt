package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Веса оценок приходят отдельным блоком в конце экрана.
 * Одинаковые оценки («5» и «5») не должны терять второй индекс.
 */
class GradeWeightTest {

    private fun dump(lessons: String, weights: String) = (lessons.trimIndent() + "\n" + weights.trimIndent())

    @Test
    fun `две одинаковые оценки получают индексы 1 и 2`() {
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки, Домашнее задание, № 5
            2 урок, 08:50 – 09:30, каб. 207, Физика, 5, вес оценки
            """,
            """
            5
            1
            вес оценки
            5
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (1)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5 (2)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `второй вес не превращается в первый`() {
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            2 урок, 08:50 – 09:30, каб. 207, Физика, 4, вес оценки
            """,
            """
            5
            1
            вес оценки
            4
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (1)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("4 (2)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `одна оценка и один вес`() {
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            """,
            """
            5
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")
        assertEquals("5 (2)", day.lessons.single().grade)
    }

    @Test
    fun `оценка отдельной строкой тоже получает свой вес`() {
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра
            5
            2 урок, 08:50 – 09:30, каб. 207, Физика, 5, вес оценки
            """,
            """
            5
            1
            вес оценки
            5
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (1)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5 (2)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `сгруппированные индексы не меняются местами`() {
        val text = """
            5. Алгебра
            11:30–12:10
            5
            4
            1
            2
        """.trimIndent()

        val lesson = JournalParser.parseScreen(text, "2026-12-01").lessons.single()

        assertEquals("5 (1), 4 (2)", lesson.grade)
    }

    @Test
    fun `вес внутри карточки урока не вырезается вместе с общим блоком`() {
        val text = """
            1. Алгебра
            08:00–08:40
            5
            2
            вес оценки
            2. История
            09:00–09:40
        """.trimIndent()

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (2)", day.lessons.first { it.index == 1 }.grade)
        assertTrue("у истории не должно быть оценки", day.lessons.first { it.index == 2 }.grade.isBlank())
    }

    @Test
    fun `индекс из карточки важнее общего блока весов`() {
        // В карточке урока уже стоит правильный индекс 2, а общий блок весов
        // начинается с 5/1. Раньше карточка игнорировалась и получалось 5 (1).
        val text = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            1 урок
            08:00 – 08:40
            каб. 308
            Алгебра
            5
            2
            вес оценки
            5
            1
            вес оценки
        """.trimIndent()

        val lesson = JournalParser.parseScreen(text, "2026-12-01").lessons.single()

        assertEquals("5 (2)", lesson.grade)
    }

    @Test
    fun `индексы из карточек не меняются местами`() {
        val text = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            2 урок, 08:50 – 09:30, каб. 207, Физика, 5, вес оценки
            1 урок
            08:00 – 08:40
            каб. 308
            Алгебра
            5
            2
            вес оценки
            2 урок
            08:50 – 09:30
            каб. 207
            Физика
            5
            1
            вес оценки
            5
            1
            вес оценки
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (2)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5 (1)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `уже проставленный индекс забирает свой вес, а не первый`() {
        val text = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5 (2), вес оценки
            2 урок, 08:50 – 09:30, каб. 207, Физика, 5, вес оценки
            5
            1
            вес оценки
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (2)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5 (1)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `весов больше, чем оценок — лишние не ломают разбор`() {
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            """,
            """
            5
            1
            вес оценки
            5
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")
        assertEquals(1, day.lessons.size)
        assertEquals("5 (1)", day.lessons.single().grade)
        assertTrue(day.lessons.single().homework.isBlank())
    }
}

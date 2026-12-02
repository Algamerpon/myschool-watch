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
    fun `две одинаковые оценки не получают чужие индексы`() {
        // Две «5» и два веса 5/1, 5/2: какая пара к какому уроку — неизвестно.
        // Раньше веса раздавались по порядку, и оценки менялись индексами.
        // Теперь неоднозначная привязка не применяется вообще.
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

        assertEquals("5", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `веса без привязки не меняют оценки`() {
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
    fun `порядок весов в хвостовом блоке не переставляет оценки`() {
        // Веса в конце экрана идут в обратном порядке. Значение оценки должно
        // остаться на своём уроке, а индекс привязаться к оценке по значению.
        val text = dump(
            """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра, 5, вес оценки
            2 урок, 08:50 – 09:30, каб. 207, Физика, 4, вес оценки
            """,
            """
            4
            1
            вес оценки
            5
            2
            вес оценки
            """
        )

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals("5 (2)", day.lessons.first { it.index == 1 }.grade)
        assertEquals("4 (1)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `одна оценка и хвостовой вес`() {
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
    fun `оценка отдельной строкой не получает чужой вес`() {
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

        assertEquals("5", day.lessons.first { it.index == 1 }.grade)
        assertEquals("5", day.lessons.first { it.index == 2 }.grade)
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
    fun `хвостовой блок весов не приклеивается к последнему уроку`() {
        // Карточка последнего урока и общий блок весов идут подряд. Общий блок
        // не должен ни стать отдельной оценкой, ни подменить оценку карточки.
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

        assertEquals("5", lesson.grade)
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
        assertEquals("5", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `явный индекс урока не переезжает на соседний урок`() {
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
    fun `весов больше, чем оценок — оценки не меняются`() {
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
        assertEquals("5", day.lessons.single().grade)
        assertTrue(day.lessons.single().homework.isBlank())
    }
}

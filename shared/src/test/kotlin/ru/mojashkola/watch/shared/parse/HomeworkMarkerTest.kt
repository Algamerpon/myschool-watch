package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.model.SchoolJson

/**
 * «1 для выполнения», «2 для изучения» — счётчик заданий в карточке дневника,
 * а не часть домашки. Раньше он приклеивался к заданию отдельной строкой.
 */
class HomeworkMarkerTest {

    @Test
    fun `счётчик заданий не остаётся в домашке`() {
        val dump = """
            5.
            Физическая культура
            11:30–12:10 · каб. 1
            ДЗ: Выполнить упор присев-упор лёжа 2 х 10., 1 для выполнения
            6.
            Алгебра
            12:30–13:10 · каб. 325
            ДЗ: Читать § 11, 2 для изучения
        """.trimIndent()

        val byIndex = JournalParser.parseScreen(dump, "2026-12-02").lessons.associateBy { it.index }

        assertEquals("Выполнить упор присев-упор лёжа 2 х 10.", byIndex[5]!!.homework)
        assertEquals("Читать § 11", byIndex[6]!!.homework)
    }

    @Test
    fun `счётчик в конце задания вырезается`() {
        val dump = """
            1 урок, 08:00 – 08:40, каб. 207, Физика, Домашнее задание, §§ 24-26, 2 для выполнения
            2 урок, 08:50 – 09:30, каб. 325, Алгебра
        """.trimIndent()

        val lessons = JournalParser.parseScreen(dump, "2026-12-02").lessons

        assertEquals("§§ 24-26", lessons[0].homework)
        assertTrue("счётчик попал в домашку: '${lessons[0].homework}'", !lessons[0].homework.contains("для выполнения"))
    }

    @Test
    fun `чистка не трогает обычный текст задания`() {
        assertEquals("Выполнить № 11.16-11.19 (в.г)", HomeworkText.clean("Выполнить № 11.16-11.19 (в.г)"))
        assertEquals("Прочитать параграф 4.1, выучить правило", HomeworkText.clean("Прочитать параграф 4.1, выучить правило"))
    }

    @Test
    fun `сохранённая домашка чистится при загрузке`() {
        val saved = SchoolData(
            days = mapOf(
                "2026-12-03" to SchoolDay(
                    date = "2026-12-03",
                    lessons = listOf(Lesson(index = 1, subject = "Алгебра", homework = "Читать § 11, 1 для выполнения"))
                )
            )
        )

        val restored = SchoolJson.decode(SchoolJson.encode(saved))

        assertEquals("Читать § 11", restored!!.days["2026-12-03"]!!.lessons.single().homework)
    }
}

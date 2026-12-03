package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleMatcherTest {

    @Test
    fun `одинаковые названия совпадают полностью`() {
        assertEquals(1.0, ScheduleMatcher.similarity("Алгебра", "алгебра"), 0.001)
    }

    @Test
    fun `группа и фамилия считаются одним уроком`() {
        assertTrue(ScheduleMatcher.similar("группа Ивановой ЛК", "Ивановой ЛК"))
    }

    @Test
    fun `разные предметы не совпадают`() {
        assertFalse(ScheduleMatcher.similar("Алгебра", "Геометрия"))
        assertFalse(ScheduleMatcher.similar("ОБЗР", "История"))
    }

    @Test
    fun `домашка переезжает на совпавший по символам урок`() {
        val manual = day(
            Lesson(index = 1, subject = "группа Ивановой ЛК", room = "305"),
            Lesson(index = 2, subject = "История", room = "322")
        )
        val diary = day(
            Lesson(index = 1, subject = "Ивановой ЛК", room = "305", homework = "стр. 12"),
            Lesson(index = 2, subject = "История России", room = "322", homework = "§4")
        )

        val checked = ScheduleMatcher.attach(manual, diary, now = 7L)

        assertEquals("стр. 12", checked.lessons[0].homework)
        assertEquals("§4", checked.lessons[1].homework)
        assertEquals(7L, checked.updatedAt)
    }

    @Test
    fun `своя домашка не затирается чужой`() {
        val manual = day(Lesson(index = 1, subject = "Алгебра", homework = "своё"))
        val diary = day(Lesson(index = 1, subject = "Алгебра", homework = "из дневника"))

        assertEquals("своё", ScheduleMatcher.attach(manual, diary).lessons[0].homework)
    }

    @Test
    fun `чужой урок не занимает два урока расписания`() {
        val manual = day(
            Lesson(index = 1, subject = "Алгебра"),
            Lesson(index = 2, subject = "Алгебра")
        )
        val diary = day(
            Lesson(index = 1, subject = "Алгебра", homework = "первое"),
            Lesson(index = 2, subject = "Алгебра", homework = "второе")
        )

        val checked = ScheduleMatcher.attach(manual, diary)

        assertEquals("первое", checked.lessons[0].homework)
        assertEquals("второе", checked.lessons[1].homework)
    }

    @Test
    fun `без совпадений день остаётся прежним`() {
        val manual = day(Lesson(index = 1, subject = "Алгебра", room = "325"))
        val diary = day(Lesson(index = 1, subject = "Физика", homework = "§2"))

        assertSame(manual, ScheduleMatcher.attach(manual, diary))
    }

    private fun day(vararg lessons: Lesson) =
        SchoolDay(date = "2026-12-03", lessons = lessons.toList())
}

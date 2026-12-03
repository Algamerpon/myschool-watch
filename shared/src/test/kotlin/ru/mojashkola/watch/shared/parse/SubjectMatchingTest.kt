package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Сверка уроков по символам. Домашка из дневника не должна уезжать на чужой
 * урок только потому, что у названий много общих букв.
 */
class SubjectMatchingTest {

    @Test
    fun `история не совпадает с иностранным языком`() {
        assertFalse(ScheduleMatcher.similar("История", "Иностранный (английский) язык"))
        assertFalse(ScheduleMatcher.similar("Русский язык", "Иностранный (английский) язык"))
    }

    @Test
    fun `похожие по началу предметы остаются разными`() {
        assertFalse(ScheduleMatcher.similar("Алгебра", "Английский язык"))
        assertFalse(ScheduleMatcher.similar("География", "Геометрия"))
        assertFalse(ScheduleMatcher.similar("Биология", "Библиотека"))
    }

    @Test
    fun `сокращение совпадает с полным названием`() {
        assertTrue(
            ScheduleMatcher.similar(
                "ОБЗР",
                "Основы безопасности и защиты Родины"
            )
        )
    }

    @Test
    fun `полное название с уточнением совпадает`() {
        assertTrue(ScheduleMatcher.similar("Биология", "Биология 8А"))
        assertTrue(ScheduleMatcher.similar("физическая культура", "Физическая культура"))
    }

    @Test
    fun `домашка не переезжает на другой предмет только по времени`() {
        val manual = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(Lesson(index = 1, start = "08:00", subject = "История"))
        )
        val diary = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(Lesson(index = 1, start = "08:00", subject = "Физика", homework = "§ 24"))
        )

        assertSame(manual, ScheduleMatcher.attach(manual, diary))
    }

    @Test
    fun `пустой предмет ручного урока берёт дз и название из дневника`() {
        val manual = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(Lesson(index = 1, start = "08:00"))
        )
        val diary = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(
                Lesson(index = 1, start = "08:00", subject = "Физика", homework = "§ 24", room = "207")
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)
        val lesson = checked.lessons.single()
        assertEquals("Физика", lesson.subject)
        assertEquals("§ 24", lesson.homework)
        assertEquals("207", lesson.room)
    }

    @Test
    fun `плитка подгруппы становится предметом из дневника`() {
        val manual = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(
                Lesson(
                    index = 1,
                    start = "08:00",
                    subject = ManualScheduleParser.GROUP_SUBJECT,
                    teacher = "Ивановой ЛК"
                )
            )
        )
        val diary = SchoolDay(
            date = "2026-12-03",
            lessons = listOf(
                Lesson(
                    index = 1,
                    start = "08:00",
                    subject = "Иностранный (английский) язык",
                    homework = "Упр. 1"
                )
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)
        assertEquals("Иностранный (английский) язык", checked.lessons.single().subject)
        assertEquals("Упр. 1", checked.lessons.single().homework)
    }
}

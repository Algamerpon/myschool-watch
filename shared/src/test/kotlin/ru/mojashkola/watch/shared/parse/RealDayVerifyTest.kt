package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Сверка на реальном дне с телефона: в ручном расписании названия записаны
 * как получилось (сокращения, опечатки, подгруппа вместо предмета), а дневник
 * знает правильные. Домашка, оценка, контрольная и кабинет должны переехать
 * строго на свой урок.
 */
class RealDayVerifyTest {

    /** День 4 декабря 2026 с телефона, прочитанный из «Моей школы». */
    private val diary = SchoolDay(
        date = "2026-12-04",
        lessons = listOf(
            Lesson(
                index = 1,
                start = "08:00",
                end = "08:40",
                subject = "Иностранный (английский) язык",
                room = "305",
                homework = "Упр. 1,2 стр. 59-59 (слушать, читать, переводить текст)."
            ),
            Lesson(
                index = 2,
                start = "08:50",
                end = "09:30",
                subject = "Основы безопасности и защиты Родины",
                room = "109",
                homework = "Меры безопасности при проведении стрельб, метании ручных гранат."
            ),
            Lesson(
                index = 3,
                start = "09:40",
                end = "10:20",
                subject = "История",
                room = "322",
                homework = "Повторение пройденного материала"
            ),
            Lesson(
                index = 4,
                start = "10:30",
                end = "11:10",
                subject = "Геометрия",
                room = "325",
                homework = "Записать формулу площади треугольника. Выполнить № 569, 571"
            ),
            Lesson(
                index = 5,
                start = "12:30",
                end = "13:10",
                subject = "Биология",
                room = "125",
                homework = "Повторить пройденные темы."
            ),
            Lesson(
                index = 6,
                start = "13:25",
                end = "14:05",
                subject = "Алгебра",
                room = "325",
                homework = "Читать §11, выполнить № 11.16-11.19",
                grade = "3 (1)",
                control = "Контрольная работа"
            )
        )
    )

    @Test
    fun `опечатки и сокращения исправляются названием из дневника`() {
        val manual = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(index = 1, start = "08:00", subject = "Английский"),
                Lesson(index = 2, start = "08:50", subject = "ОБЖ"),
                Lesson(index = 3, start = "09:40", subject = "История Росссии"),
                Lesson(index = 4, start = "10:30", subject = "Геометрия"),
                Lesson(index = 5, start = "12:30", subject = "Биология"),
                Lesson(index = 6, start = "13:25", subject = "Алгбра")
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)

        val subjects = checked.lessons.map { it.subject }
        assertEquals(
            "каждый урок должен получить своё название из дневника",
            diary.lessons.map { it.subject },
            subjects
        )
    }

    @Test
    fun `каждому уроку достаётся только своя домашка`() {
        val manual = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(index = 1, start = "08:00", subject = "Английский"),
                Lesson(index = 2, start = "08:50", subject = "ОБЖ"),
                Lesson(index = 3, start = "09:40", subject = "История"),
                Lesson(index = 4, start = "10:30", subject = "Геометрия"),
                Lesson(index = 5, start = "12:30", subject = "Биология"),
                Lesson(index = 6, start = "13:25", subject = "Алгебра")
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)

        for (expected in diary.lessons) {
            val actual = checked.lessons.first { it.index == expected.index }
            assertEquals(
                "урок ${expected.index} (${expected.subject}): ${actual.homework}",
                expected.homework,
                actual.homework
            )
            assertEquals(
                "кабинет урока ${expected.index}",
                expected.room,
                actual.room
            )
        }
        assertEquals("Контрольная работа", checked.lessons[5].control)
        assertEquals("3 (1)", checked.lessons[5].grade)
    }

    @Test
    fun `домашка не уезжает на урок соседнего предмета`() {
        // Только первые два урока в ручном дне, причём без времени: сопоставление
        // должно идти по названию, а не по номеру или порядку.
        val manual = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(index = 1, subject = "Биология"),
                Lesson(index = 2, subject = "Алгебра")
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)

        val biology = checked.lessons.first { it.subject == "Биология" }
        assertEquals("Повторить пройденные темы.", biology.homework)
        assertEquals("125", biology.room)

        val algebra = checked.lessons.first { it.subject == "Алгебра" }
        assertEquals("Читать §11, выполнить № 11.16-11.19", algebra.homework)
        assertEquals("Контрольная работа", algebra.control)
    }

    @Test
    fun `заменённый предмет не забирает чужую домашку`() {
        // В ручном дне вместо истории стоит литература — её урока в дневнике нет.
        val manual = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(index = 1, start = "09:40", subject = "Литература")
            )
        )

        val checked = ScheduleMatcher.attach(manual, diary)

        val lesson = checked.lessons.single()
        assertEquals("Литература", lesson.subject)
        assertTrue(
            "чужая домашка не должна появиться: ${lesson.homework}",
            lesson.homework.isBlank()
        )
    }
}

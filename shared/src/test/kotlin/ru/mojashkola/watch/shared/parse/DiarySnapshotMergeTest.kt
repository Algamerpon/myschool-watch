package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Снимок дневника пополняется, а не перезаписывается целиком.
 *
 * Экран «Оценки» приходит без времени, кабинета и домашки. Если записать его
 * поверх расписания, кнопке «Сверить» будет нечего подставлять.
 */
class DiarySnapshotMergeTest {

    private val schedule = SchoolDay(
        date = "2026-12-04",
        lessons = listOf(
            Lesson(
                index = 1, start = "08:00", end = "08:40",
                subject = "Иностранный (английский) язык", room = "305", homework = "Упр. 1"
            ),
            Lesson(
                index = 2, start = "08:50", end = "09:30",
                subject = "История", room = "322", homework = "Параграф 5", grade = "4"
            )
        )
    )

    @Test
    fun `оценки без времени не стирают домашку и кабинет`() {
        val grades = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(index = 0, subject = "История", grade = "5"),
                Lesson(index = 0, subject = "Иностранный (английский) язык", grade = "4")
            )
        )

        val merged = DiarySnapshot.merge(schedule, grades)
        val history = merged.lessons.first { it.subject == "История" }

        assertEquals("322", history.room)
        assertEquals("Параграф 5", history.homework)
        assertEquals("5", history.grade)
        assertEquals("08:50", history.start)
    }

    @Test
    fun `оценка не попадает на чужой предмет`() {
        val grades = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(Lesson(index = 0, subject = "История", grade = "5"))
        )

        val merged = DiarySnapshot.merge(schedule, grades)
        val english = merged.lessons.first { it.subject.startsWith("Иностранный") }

        assertTrue("оценка истории переехала на английский: ${english.grade}", english.grade.isBlank())
    }

    @Test
    fun `урок, которого не было на экране оценок, не пропадает`() {
        val grades = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(Lesson(index = 0, subject = "История", grade = "5"))
        )

        val merged = DiarySnapshot.merge(schedule, grades)
        assertEquals(2, merged.lessons.size)
    }

    @Test
    fun `новая домашка заменяет старую`() {
        val fresh = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(
                Lesson(
                    index = 2, start = "08:50", end = "09:30",
                    subject = "История", homework = "Параграф 6"
                )
            )
        )

        val merged = DiarySnapshot.merge(schedule, fresh)
        assertEquals("Параграф 6", merged.lessons.first { it.subject == "История" }.homework)
    }

    @Test
    fun `пустой снимок не портит сохранённый день`() {
        val merged = DiarySnapshot.merge(schedule, SchoolDay(date = "2026-12-04"))
        assertEquals(schedule, merged)
    }
}

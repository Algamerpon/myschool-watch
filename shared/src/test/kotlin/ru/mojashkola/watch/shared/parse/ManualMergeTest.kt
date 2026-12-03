package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay

class ManualMergeTest {

    private val date = "2026-12-03"

    private fun manualDay(vararg lessons: Lesson): SchoolData =
        SchoolData(days = mapOf(date to SchoolDay(date = date, lessons = lessons.toList())))

    private fun manual(index: Int, start: String, subject: String, room: String = "") = Lesson(
        index = index,
        start = start,
        end = "",
        subject = subject,
        room = room,
        source = ManualScheduleParser.SOURCE
    )

    @Test
    fun `дневник приносит домашку и оценку в ручной урок`() {
        val current = manualDay(manual(1, "08:00", "Алгебра", "12"))
        val incoming = SchoolDay(
            date = date,
            lessons = listOf(
                Lesson(index = 1, start = "08:00", end = "08:40", subject = "Алгебра", homework = "№ 5", grade = "5")
            )
        )

        val merged = SchoolMerger.merge(current, incoming, "screen")
        val lesson = merged.days[date]!!.lessons.single()

        assertEquals("manual", lesson.source)
        assertEquals("08:00", lesson.start)
        assertEquals("12", lesson.room)
        assertEquals("Алгебра", lesson.subject)
        assertEquals("№ 5", lesson.homework)
        assertEquals("5", lesson.grade)
    }

    @Test
    fun `другое время в дневнике не создаёт второй урок`() {
        val current = manualDay(
            manual(1, "08:30", "Алгебра"),
            manual(2, "09:30", "Геометрия")
        )
        val incoming = SchoolDay(
            date = date,
            lessons = listOf(
                Lesson(index = 1, start = "08:40", end = "09:20", subject = "Алгебра", homework = "№ 5"),
                Lesson(index = 2, start = "09:40", end = "10:20", subject = "Геометрия", grade = "4")
            )
        )

        val merged = SchoolMerger.merge(current, incoming, "screen")
        val lessons = merged.days[date]!!.lessons

        assertEquals("уроки задвоились: ${lessons.map { it.subject }}", 2, lessons.size)
        assertEquals(listOf("08:30", "09:30"), lessons.map { it.start })
        assertEquals("№ 5", lessons[0].homework)
        assertEquals("4", lessons[1].grade)
        assertTrue(lessons.all { it.source == "manual" })
    }

    @Test
    fun `уроки вне экрана не пропадают`() {
        val current = manualDay(
            manual(1, "08:30", "Алгебра"),
            manual(2, "09:30", "Геометрия"),
            manual(3, "10:30", "История")
        )
        val incoming = SchoolDay(
            date = date,
            lessons = listOf(Lesson(index = 2, start = "09:30", subject = "Геометрия", homework = "§ 4"))
        )

        val merged = SchoolMerger.merge(current, incoming, "screen")
        val lessons = merged.days[date]!!.lessons

        assertEquals(3, lessons.size)
        assertEquals("§ 4", lessons.first { it.subject == "Геометрия" }.homework)
    }

    @Test
    fun `оценки без времени привязываются к ручному уроку`() {
        val current = manualDay(
            manual(1, "08:30", "Алгебра"),
            manual(2, "09:30", "Геометрия")
        )
        val incoming = SchoolDay(
            date = date,
            lessons = listOf(Lesson(index = 2, subject = "Геометрия", grade = "5"))
        )

        val merged = SchoolMerger.merge(current, incoming, "grades")
        val lessons = merged.days[date]!!.lessons

        assertEquals(2, lessons.size)
        assertEquals("5", lessons.first { it.subject == "Геометрия" }.grade)
        assertTrue(lessons.all { it.source == "manual" })
    }

    @Test
    fun `upsertManual сохраняет домашку и оценки из дневника`() {
        val current = SchoolData(
            days = mapOf(
                date to SchoolDay(
                    date = date,
                    lessons = listOf(
                        Lesson(index = 1, start = "08:00", subject = "Алгебра", homework = "№ 5", grade = "5"),
                        Lesson(index = 2, start = "09:00", subject = "Геометрия", homework = "§ 4")
                    )
                )
            )
        )
        val manual = SchoolDay(
            date = date,
            lessons = listOf(
                manual(1, "08:30", "Алгебра", "12"),
                manual(2, "09:30", "Геометрия", "12")
            )
        )

        val updated = SchoolMerger.upsertManual(current, manual)
        val lessons = updated.days[date]!!.lessons

        assertEquals(2, lessons.size)
        assertEquals(listOf("08:30", "09:30"), lessons.map { it.start })
        assertEquals("№ 5", lessons[0].homework)
        assertEquals("5", lessons[0].grade)
        assertEquals("§ 4", lessons[1].homework)
        assertTrue(lessons.all { it.source == "manual" })
    }

    @Test
    fun `upsertManual заменяет уроки дня, а не добавляет их`() {
        val current = SchoolData(
            days = mapOf(
                date to SchoolDay(
                    date = date,
                    lessons = listOf(
                        Lesson(index = 1, start = "08:00", subject = "Алгебра"),
                        Lesson(index = 2, start = "09:00", subject = "Геометрия")
                    )
                )
            )
        )
        val manual = SchoolDay(date = date, lessons = listOf(manual(1, "08:30", "Алгебра")))

        val updated = SchoolMerger.upsertManual(current, manual)

        assertEquals(1, updated.days[date]!!.lessons.size)
    }

    @Test
    fun `removeDay удаляет выбранный день`() {
        val current = manualDay(manual(1, "08:30", "Алгебра"))
        val updated = SchoolMerger.removeDay(current, date)

        assertNull(updated.days[date])
    }
}

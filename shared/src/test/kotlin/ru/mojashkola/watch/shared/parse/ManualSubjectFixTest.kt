package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Обычное чтение дневника (без кнопки сверки) тоже должно исправлять
 * неправильно распознанные названия в ручном дне.
 */
class ManualSubjectFixTest {

    private val date = "2026-12-03"

    private fun manual(index: Int, start: String, subject: String) = Lesson(
        index = index,
        start = start,
        subject = subject,
        source = ManualScheduleParser.SOURCE
    )

    private fun merge(vararg lesson: Lesson): List<Lesson> {
        val current = SchoolData(
            days = mapOf(date to SchoolDay(date = date, lessons = lesson.toList()))
        )
        val incoming = SchoolDay(
            date = date,
            lessons = listOf(
                Lesson(index = 1, start = "08:00", end = "08:40", subject = "Физика", room = "207"),
                Lesson(index = 2, start = "08:50", end = "09:30", subject = "Алгебра", room = "325"),
                Lesson(index = 3, start = "09:40", end = "10:20", subject = "История", room = "322")
            )
        )
        return SchoolMerger.merge(current, incoming, "screen").days[date]!!.lessons
    }

    @Test
    fun `опечатки в ручном дне исправляются при чтении дневника`() {
        val lessons = merge(
            manual(1, "08:00", "Физка"),
            manual(2, "08:50", "Алгбра"),
            manual(3, "09:40", "История Росссии")
        )

        assertEquals(
            "названия остались с опечатками: ${lessons.map { it.subject }}",
            listOf("Физика", "Алгебра", "История"),
            lessons.map { it.subject }
        )
    }

    @Test
    fun `сокращение в ручном дне раскрывается по дневнику`() {
        val lessons = merge(
            manual(1, "08:00", "Физ-ра"),
            manual(2, "08:50", "Алг."),
            manual(3, "09:40", "Ист.")
        )

        assertEquals(
            listOf("Физика", "Алгебра", "История"),
            lessons.map { it.subject }
        )
    }

    @Test
    fun `своё время и кабинет ручного урока остаются`() {
        val lessons = merge(manual(1, "08:05", "Физка"))

        assertEquals("08:05", lessons.first().start)
        assertEquals("207", lessons.first().room)
    }

    @Test
    fun `урок дневника важнее неверного ручного предмета в том же слоте`() {
        // «Химия» на 08:00, а в школе в это время физика: остаётся одна пара
        // уроков, а не два урока на одном времени.
        val lessons = merge(manual(1, "08:00", "Химия"))

        assertEquals(
            "в одном слоте два урока: ${lessons.map { it.subject }}",
            listOf("Физика", "Алгебра", "История"),
            lessons.map { it.subject }
        )
    }
}

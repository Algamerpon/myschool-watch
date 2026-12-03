package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Плитки расписания с фото: одна плитка — один урок, пустая плитка сдвигает
 * следующие уроки по времени, но не меняет их номера.
 */
class ScheduleGridTest {

    @Test
    fun `плитка из двух строк остаётся одним уроком`() {
        val lessons = ScheduleGrid.assemble(
            listOf("8Г", "Физическая\nкультура", "Биология")
        )

        assertEquals(2, lessons.size)
        assertEquals("Физическая культура", lessons[0].subject)
        assertEquals("Биология", lessons[1].subject)
    }

    @Test
    fun `пустые плитки не сжимают день`() {
        val lessons = ScheduleGrid.assemble(
            listOf("", "", "", "", "Алгебра", "Геометрия")
        )

        assertEquals(listOf(5, 6), lessons.map { it.index })
        assertEquals("11:30", lessons[0].start)
        assertEquals("12:30", lessons[1].start)
    }

    @Test
    fun `первый урок дня остаётся пятым`() {
        val lessons = ScheduleGrid.assemble(
            listOf("", "", "", "", "Биология")
        )

        assertEquals(1, lessons.size)
        assertEquals(5, lessons.single().index)
        assertEquals("11:30–12:10", lessons.single().timeLabel)
    }

    @Test
    fun `время из плитки важнее звонка`() {
        val lessons = ScheduleGrid.assemble(
            listOf("1 урок, 12:45 – 13:25, каб. 407, Биология")
        )

        assertEquals("12:45", lessons.single().start)
        assertEquals("13:25", lessons.single().end)
    }

    @Test
    fun `группа и совмещение не превращаются в отдельные уроки`() {
        val lessons = ScheduleGrid.assemble(
            listOf(
                "английский\nязык\nИванова\nЛК\nсовмещение",
                "Геометрия"
            )
        )

        assertEquals(2, lessons.size)
        assertEquals("Геометрия", lessons[1].subject)
        assertTrue(
            "первый урок: ${lessons[0].subject}",
            lessons[0].subject.contains("английский", ignoreCase = true)
        )
    }

    @Test
    fun `заголовок класса не занимает номер урока`() {
        val lessons = ScheduleGrid.assemble(
            listOf("8Г", "9А", "Химия")
        )

        assertEquals(1, lessons.size)
        assertEquals(1, lessons.single().index)
        assertEquals("Химия", lessons.single().subject)
    }

    @Test
    fun `кабинет из плитки сохраняется`() {
        val lessons = ScheduleGrid.assemble(
            listOf("Физика 207", "Биология 407")
        )

        assertEquals("207", lessons[0].room)
        assertEquals("407", lessons[1].room)
    }

    @Test
    fun `плитка подгруппы становится иностранным языком`() {
        val lessons = ScheduleGrid.assemble(
            listOf("группа =—— Ивановой ЛК 305", "Геометрия 325")
        )

        assertEquals(2, lessons.size)
        assertEquals("Иностранный язык", lessons[0].subject)
        assertEquals("Ивановой ЛК", lessons[0].teacher)
        assertEquals("305", lessons[0].room)
        assertTrue(
            "следы линий не должны остаться: ${lessons[0].teacher}",
            !lessons[0].teacher.contains("=")
        )
    }

    @Test
    fun `две плитки подгруппы остаются разными уроками`() {
        val lessons = ScheduleGrid.assemble(
            listOf(
                "группа Ивановой ЛК",
                "группа Сидоровой АА"
            )
        )

        // Предмет один и тот же (иностранный язык), но это разные уроки:
        // их различают номер, время и учитель.
        assertEquals(2, lessons.size)
        assertEquals(listOf(1, 2), lessons.map { it.index })
        assertEquals(listOf("Ивановой ЛК", "Сидоровой АА"), lessons.map { it.teacher })
        assertTrue(lessons[0].start != lessons[1].start)
    }
}

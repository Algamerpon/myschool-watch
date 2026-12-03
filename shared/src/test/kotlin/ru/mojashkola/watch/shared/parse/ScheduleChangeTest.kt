package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.mojashkola.watch.shared.model.SchoolData

/**
 * Изменения в расписании: замена предмета, перенос времени, добавленный урок.
 *
 * Экран дневника — это снимок дня. Если в нём урок на том же месте стал другим,
 * старый вариант обязан исчезнуть, а не остаться рядом с новым.
 */
class ScheduleChangeTest {

    private fun merge(vararg screens: String): List<ru.mojashkola.watch.shared.model.Lesson> {
        var data = SchoolData()
        for (screen in screens) {
            data = SchoolMerger.merge(data, JournalParser.parseScreen(screen, "2026-12-03"), "screen")
        }
        return data.days["2026-12-03"]!!.lessons
    }

    @Test
    fun `заменённый предмет не оставляет старый урок`() {
        val lessons = merge(
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
                2 урок, 08:50 – 09:30, каб. 109, Биология
                3 урок, 09:40 – 10:20, каб. 322, История
            """.trimIndent(),
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
                2 урок, 08:50 – 09:30, каб. 109, Биология
                3 урок, 09:40 – 10:20, каб. 322, Обществознание
            """.trimIndent()
        )

        assertEquals(
            "старый и новый предмет остались вместе: ${lessons.map { it.subject }}",
            listOf("Алгебра", "Биология", "Обществознание"),
            lessons.map { it.subject }
        )
    }

    @Test
    fun `перенос урока на другое время не удваивает день`() {
        val lessons = merge(
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
                2 урок, 08:50 – 09:30, каб. 109, Биология
            """.trimIndent(),
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
                2 урок, 09:00 – 09:40, каб. 109, Биология
            """.trimIndent()
        )

        assertEquals("урок раздвоился: ${lessons.map { it.start + " " + it.subject }}", 2, lessons.size)
        assertEquals("09:00", lessons[1].start)
    }

    @Test
    fun `новая домашка заменяет старую`() {
        val lessons = merge(
            "1 урок, 08:00 – 08:40, каб. 305, Алгебра, Домашнее задание, № 1",
            "1 урок, 08:00 – 08:40, каб. 305, Алгебра, Домашнее задание, № 2"
        )

        assertEquals(1, lessons.size)
        assertEquals("№ 2", lessons.single().homework)
    }

    @Test
    fun `добавленный урок появляется в дне`() {
        val lessons = merge(
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
            """.trimIndent(),
            """
                1 урок, 08:00 – 08:40, каб. 305, Алгебра
                2 урок, 08:50 – 09:30, каб. 109, Биология
            """.trimIndent()
        )

        assertEquals(listOf(1, 2), lessons.map { it.index })
        assertEquals(listOf("Алгебра", "Биология"), lessons.map { it.subject })
    }

    @Test
    fun `новая контрольная появляется у своего урока`() {
        val lessons = merge(
            "1 урок, 08:00 – 08:40, каб. 305, Алгебра",
            "1 урок, 08:00 – 08:40, каб. 305, Алгебра, Контрольная работа"
        )

        assertEquals("Контрольная работа", lessons.single().control)
    }
}

package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Реальный дамп от 2 декабря, снятый с телефона.
 *
 * В этой вёрстке номер урока и предмет приходят разными узлами: «5.» отдельной
 * строкой, ниже — «Физическая культура». Парсер не считал такую строку меткой,
 * из-за чего весь экран склеивался в один урок «Урок», собравший в себя
 * домашку всех карточек.
 */
class PhantomLessonTest {

    private val dump = """
        Урок

        ДЗ: Читать § 10, разбирать примеры. Выполнить № 10.26-10.29
        5.
        Физическая культура
        11:30–12:10 · каб. 1
        ДЗ: Выполнить упор присев-упор лёжа 2 х 10., 1 для выполнения
        6.
        Родная (русская) литература
        12:30–13:10 · каб. 212
        ДЗ: Прочитать стихотворение И.А. Бунина "Троица", рассказать, каковы тема, идея, художественные особенности стихотворения
        7.
        Геометрия
        13:25–14:05 · каб. 325
        ДЗ: Записать в блокнот формулу нахождения площади треугольника через полупериметр и радиус вписанной окружности. Выполнить № 569, 571
    """.trimIndent()

    @Test
    fun `номер с точкой отдельным узлом начинает урок`() {
        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals("уроки: ${day.lessons.map { it.index to it.subject }}", 3, day.lessons.size)
        assertEquals(listOf(5, 6, 7), day.lessons.map { it.index })
        assertEquals(
            listOf("Физическая культура", "Родная (русская) литература", "Геометрия"),
            day.lessons.map { it.subject }
        )
    }

    @Test
    fun `домашка не переезжает в чужой урок`() {
        val byIndex = JournalParser.parseScreen(dump, "2026-12-02").lessons.associateBy { it.index }

        assertTrue(byIndex[5]!!.homework.contains("упор присев"))
        assertTrue(byIndex[6]!!.homework.contains("Троица"))
        assertTrue(byIndex[7]!!.homework.contains("569"))
        assertTrue(
            "в домашке физкультуры чужие задания: '${byIndex[5]!!.homework}'",
            !byIndex[5]!!.homework.contains("569") && !byIndex[5]!!.homework.contains("Троица")
        )
    }

    @Test
    fun `урок без названия не попадает в расписание`() {
        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertTrue(
            "появился фантомный урок: ${day.lessons.map { it.subject }}",
            day.lessons.none { it.subject.equals("Урок", ignoreCase = true) }
        )
    }

    @Test
    fun `фантом из старого кеша не переживает новое чтение экрана`() {
        val previous = SchoolData(
            days = mapOf(
                "2026-12-02" to SchoolDay(
                    date = "2026-12-02",
                    lessons = listOf(
                        Lesson(
                            index = 5,
                            start = "11:30",
                            end = "12:10",
                            subject = "Урок",
                            room = "1",
                            homework = "Читать § 10; упор присев; Троица; 569"
                        ),
                        Lesson(
                            index = 6,
                            start = "11:30",
                            end = "12:10",
                            subject = "Физическая культура",
                            room = "1"
                        )
                    )
                )
            )
        )

        val merged = SchoolMerger.merge(
            previous,
            JournalParser.parseScreen(dump, "2026-12-02"),
            "screen"
        )
        val lessons = merged.days["2026-12-02"]!!.lessons

        assertTrue(
            "фантом остался: ${lessons.map { it.subject }}",
            lessons.none { it.subject.equals("Урок", ignoreCase = true) }
        )
        assertEquals(3, lessons.size)
    }
}

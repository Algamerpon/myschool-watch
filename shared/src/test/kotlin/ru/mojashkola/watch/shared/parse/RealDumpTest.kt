package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Реальный дамп экрана «Моей школы» от 1 декабря.
 * День приходит в двух видах сразу (компактные строки и карточки),
 * а оценки — ещё и отдельным блоком «5 / 1 / вес оценки» в конце.
 */
class RealDumpTest {

    private val dump = """
        Расписание
        Оценки
        Задания
        Школа
        Профиль
        Сегодня
        Пн, 30, 30
        Вт, 1
        Ноябрь
        Декабрь
        1 урок, 08:00 – 08:40, каб. 308, Разговоры о важном 8А, Внеурочная деятельность
        Перемена 10 минут
        08:40–08:50
        2 урок, 08:50 – 09:30, каб. 207, Труд (технология), 5, вес оценки, Домашнее задание, Завершить все незавершенные задания в ЯУ
        Перемена 10 минут
        09:30–09:40
        3 урок, 09:40 – 10:20, каб. 207, Информатика, Домашнее задание, Завершить все незавершенные задания в ЯУ
        Перемена 10 минут
        10:20–10:30
        4 урок, 10:30 – 11:10, каб. 125, Биология, Домашнее задание, Прочитать стр. 70-73
        Перемена 20 минут
        11:10–11:30
        5 урок, 11:30 – 12:10, каб. 125, Химия, Домашнее задание, Прочитать стр.54-57
        Перемена 20 минут
        12:10–12:30
        6 урок, 12:30 – 13:10, каб. 212, Литература
        Перемена 15 минут
        13:10–13:25
        7 урок, 13:25 – 14:05, каб. 313, Музыка, Домашнее задание, Послушать музыку Прокофьева
        Перерыв 55 минут
        14:05–15:00
        8 урок, 15:00 – 15:45, каб. 308, Классный час 8А, Внеурочная деятельность
        1 урок
        08:00 – 08:40
        каб. 308
        Разговоры о важном 8А
        Внеурочная деятельность
        2 урок
        08:50 – 09:30
        каб. 207
        Труд (технология)
        Домашнее задание
        Завершить все незавершенные задания в ЯУ
        6 урок
        12:30 – 13:10
        каб. 212
        Литература
        8 урок
        15:00 – 15:45
        каб. 308
        Классный час 8А
        Внеурочная деятельность
        5
        1
        вес оценки
        5
        2
        вес оценки
    """.trimIndent()

    @Test
    fun `день разбирается ровно в восемь уроков без дублей`() {
        val day = JournalParser.parseScreen(dump, "2026-12-01")

        assertEquals("уроки: ${day.lessons.map { it.index to it.subject }}", 8, day.lessons.size)
        assertEquals("номера уроков повторяются", 8, day.lessons.map { it.index }.distinct().size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), day.lessons.map { it.index })
    }

    @Test
    fun `оценка стоит на своём уроке`() {
        val day = JournalParser.parseScreen(dump, "2026-12-01")

        assertEquals("5 (1)", day.lessons.first { it.index == 2 }.grade)
        assertTrue(
            "оценка уехала на другой урок: ${day.lessons.filter { it.grade.isNotBlank() }.map { it.index to it.grade }}",
            day.lessons.filter { it.index != 2 }.all { it.grade.isBlank() }
        )
    }

    @Test
    fun `уроки и домашки на своих местах`() {
        val day = JournalParser.parseScreen(dump, "2026-12-01")
        val byIndex = day.lessons.associateBy { it.index }

        assertEquals("Разговоры о важном 8А", byIndex[1]!!.subject)
        assertEquals("308", byIndex[1]!!.room)
        assertTrue("у первого урока не должно быть домашки", byIndex[1]!!.homework.isBlank())

        assertEquals("Труд (технология)", byIndex[2]!!.subject)
        assertTrue(byIndex[2]!!.homework.contains("Завершить"))

        assertEquals("Литература", byIndex[6]!!.subject)
        assertTrue("у литературы нет домашки — она не должна появиться", byIndex[6]!!.homework.isBlank())
    }

    // --- Профиль и шапка не должны становиться уроком -----------------------

    @Test
    fun `профиль в конце экрана не становится последним уроком`() {
        val withProfile = dump + "\n" + """
            Профиль
            аватар, Иван Иванов, Ученик
            аватар
            инициалы
            Иван Иванов
            Ученик
            Поделиться расписанием
            Урок уже начался!
        """.trimIndent()

        val day = JournalParser.parseScreen(withProfile, "2026-12-01")

        assertEquals("уроки: ${day.lessons.map { it.index to it.subject }}", 8, day.lessons.size)
        assertTrue(
            "профиль попал в уроки: ${day.lessons.map { it.subject }}",
            day.lessons.none { it.subject.contains("Иванов", true) || it.subject.equals("Профиль", true) }
        )
    }

    @Test
    fun `инициалы из профиля не становятся последним уроком`() {
        val withInitials = dump + "\n" + """
            Профиль
            аватар
            инициалы
            ИИ
            Иван Иванов
            Ученик
            Поделиться расписанием
            5
            1
            вес оценки
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(withInitials, "2026-12-01")

        assertEquals("уроки: ${day.lessons.map { it.index to it.subject }}", 8, day.lessons.size)
        assertTrue(
            "инициалы попали в уроки: ${day.lessons.map { it.subject }}",
            day.lessons.none { it.subject.equals("ИИ", true) }
        )
        assertEquals("5 (1)", day.lessons.first { it.index == 2 }.grade)
    }

    @Test
    fun `случайные цифры после профиля не приклеиваются к уроку`() {
        val text = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра
            Профиль
            аватар
            инициалы
            ИИ
            Поделиться расписанием
            5
            1
            вес оценки
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals(1, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertTrue("чужая цифра стала оценкой: '${day.lessons[0].grade}'", day.lessons[0].grade.isBlank())
    }

    @Test
    fun `инициалы без слова профиль не создают урок`() {
        val text = """
            1 урок, 08:00 – 08:40, каб. 308, Алгебра
            ИИ
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(text, "2026-12-01")

        assertEquals(1, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertTrue(day.lessons.none { it.subject.equals("ИИ", true) })
    }

    @Test
    fun `шапка перед уроками не создаёт урок`() {
        val withHeader = """
            Расписание
            Оценки
            Задания
            Школа
            Профиль
            аватар, Иван Иванов, Ученик
            Сегодня
            Урок уже начался!
            1 урок, 08:00 – 08:40, каб. 308, Разговоры о важном 8А
            2 урок, 08:50 – 09:30, каб. 207, Труд (технология)
        """.trimIndent()

        val day = JournalParser.parseScreen(withHeader, "2026-12-01")
        assertEquals(listOf("Разговоры о важном 8А", "Труд (технология)"), day.lessons.map { it.subject })
    }
}
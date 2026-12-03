package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Сверка ручного расписания с дневником: ДЗ, оценки и контрольные должны
 * переезжать к совпавшим по названию урокам и не теряться при сохранении.
 */
class VerifyAttachTest {

    private val manual = SchoolDay(
        date = "2026-12-04",
        lessons = listOf(
            Lesson(index = 1, start = "08:00", end = "08:40", subject = "Алгебра", room = "325"),
            Lesson(index = 2, start = "08:50", end = "09:30", subject = "Биология"),
            Lesson(index = 3, start = "09:40", end = "10:20", subject = "Физическая культура")
        )
    )

    private val diary = SchoolDay(
        date = "2026-12-04",
        lessons = listOf(
            Lesson(
                index = 1,
                start = "08:00",
                end = "08:40",
                subject = "Алгебра",
                homework = "№ 11.16-11.19",
                grade = "5 (2)",
                control = "Контрольная работа"
            ),
            Lesson(
                index = 2,
                start = "08:50",
                end = "09:30",
                subject = "Биология",
                homework = "Повторить темы",
                room = "125"
            ),
            Lesson(
                index = 3,
                start = "09:40",
                end = "10:20",
                subject = "Физическая культура",
                control = "Зачёт"
            )
        )
    )

    @Test
    fun `сверка переносит дз оценку и контрольную`() {
        val checked = ScheduleMatcher.attach(manual, diary)

        val algebra = checked.lessons.first { it.subject == "Алгебра" }
        assertEquals("№ 11.16-11.19", algebra.homework)
        assertEquals("5 (2)", algebra.grade)
        assertEquals("Контрольная работа", algebra.control)

        val biology = checked.lessons.first { it.subject == "Биология" }
        assertEquals("Повторить темы", biology.homework)
        assertEquals("125", biology.room)

        val sport = checked.lessons.first { it.subject == "Физическая культура" }
        assertEquals("Зачёт", sport.control)
    }

    @Test
    fun `ручное время и кабинет остаются своими`() {
        val checked = ScheduleMatcher.attach(manual, diary)
        val algebra = checked.lessons.first { it.subject == "Алгебра" }

        assertEquals("08:00", algebra.start)
        assertEquals("325", algebra.room)
    }

    @Test
    fun `предмет в дневнике с припиской группы совпадает`() {
        val manualSport = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(Lesson(index = 1, subject = "Физическая культура"))
        )
        val diarySport = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(Lesson(index = 1, subject = "Физическая культура, группа Ивановой ЛК"))
        )

        val checked = ScheduleMatcher.attach(manualSport, diarySport)
        assertEquals(1, checked.lessons.size)
        assertEquals(
            "предмет не должен дублироваться: ${checked.lessons.map { it.subject }}",
            1,
            checked.lessons.size
        )
    }

    @Test
    fun `контрольная из парсера экрана не теряется при склейке дублей`() {
        val duplicated = listOf(
            Lesson(index = 1, start = "08:00", end = "08:40", subject = "Алгебра"),
            Lesson(
                index = 1,
                start = "08:00",
                end = "08:40",
                subject = "Алгебра",
                control = "Контрольная работа"
            )
        )

        val deduped = JournalParser.dedupe(duplicated)
        assertEquals(1, deduped.size)
        assertEquals("Контрольная работа", deduped.single().control)
    }

    @Test
    fun `чип контрольной в одной строке с предметом`() {
        val dump = """
            1 урок
            08:00–08:40 · каб. 325
            Алгебра
            Контрольная работа
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-04")
        val lesson = day.lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("Контрольная работа", lesson.control)
    }

    @Test
    fun `чип и предмет слиплись в одну строку`() {
        val dump = """
            1 урок
            08:00–08:40 · каб. 325
            Алгебра Контрольная работа
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-04")
        val lesson = day.lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("Контрольная работа", lesson.control)
    }

    @Test
    fun `чип контрольной не повторяется, если экран отдал его несколько раз`() {
        val dump = """
            6 урок
            13:25–14:05 · каб. 325
            Алгебра
            Контрольная работа
            Контрольная работа
            Контрольная работа Контрольная работа
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-04")
        val lesson = day.lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("Контрольная работа", lesson.control)
    }

    @Test
    fun `контрольная из текста ручного ввода`() {
        val day = ManualScheduleParser.parse(
            "1 урок, 08:00 – 08:40, каб. 325, Алгебра, Контрольная работа",
            "2026-12-04"
        )
        val lesson = day.lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("325", lesson.room)
        assertEquals("Контрольная работа", lesson.control)
    }

    @Test
    fun `контрольная после домашки в ручном тексте не остаётся в домаше`() {
        val day = ManualScheduleParser.parse(
            "7. 13:25–14:05 Алгебра, каб. 325, Контрольная работа, ДЗ: Читать §11, выполнить № 11.16-11.19 (в.г)",
            "2026-12-04"
        )
        val lesson = day.lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("Контрольная работа", lesson.control)
        assertEquals("Читать §11, выполнить № 11.16-11.19 (в.г)", lesson.homework)
    }

    @Test
    fun `оценка с весом переживает текст туда и обратно`() {
        val day = ManualScheduleParser.parse(
            "1 урок, 08:00 – 08:40, Алгебра, оценка 5 (2)",
            "2026-12-04"
        )

        assertEquals("5 (2)", day.lessons.single().grade)
    }

    @Test
    fun `сверка без совпадений не портит ручной день`() {
        val other = SchoolDay(
            date = "2026-12-04",
            lessons = listOf(Lesson(index = 1, subject = "Химия", homework = "§4"))
        )

        val checked = ScheduleMatcher.attach(manual, other)
        assertTrue("день не должен измениться", checked === manual || checked == manual)
    }

    /**
     * Настоящий дамп с телефона (4 декабря 2026): урок приходит одной строкой,
     * чип контрольной стоит между предметом и «Домашнее задание».
     */
    @Test
    fun `реальная компактная строка дня с телефона`() {
        val dump = """
            аватар, Ученик Примеров, Ученик
            аватар
            АГ
            инициалы
            Ученик Примеров
            Ученик
            Пн, 30
            Пн
            30
            Вт, 1
            Вт
            1
            Ср, 2
            Ср
            2
            Чт, 3
            Чт
            3
            Пт, 4, 4
            Пт
            4
            4
            Сб, 5
            Сб
            5
            Вс, 6
            Вс
            6
            Ноя-Дек
            Ноя-Дек
            Сегодня
            Сегодня
            Поделиться расписанием
            6 урок, 13:25 – 14:05, каб. 325, Алгебра, Контрольная работа, Домашнее задание, Читать §11, выполнить № 11.16-11.19 (в.г)
            6 урок
            13:25 – 14:05
            каб. 325
            Алгебра
            Контрольная работа
            Домашнее задание
            Читать §11, выполнить № 11.16-11.19 (в.г)
            Расписание
            Расписание
            Оценки
            Оценки
            Задания
            Задания
            Школа
            Школа
            Профиль
            Профиль
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-04")
        val lesson = day.lessons.single()

        assertEquals("2026-12-04", day.date)
        assertEquals(6, lesson.index)
        assertEquals("Алгебра", lesson.subject)
        assertEquals("Контрольная работа", lesson.control)
        assertEquals("Читать §11, выполнить № 11.16-11.19 (в.г)", lesson.homework)
        assertEquals("325", lesson.room)
    }

    @Test
    fun `заголовок Предмет не становится уроком`() {
        val dump = """
            Предмет
            1 урок, 08:00 – 08:40, каб. 305, Иностранный (английский) язык
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-03")
        assertEquals(listOf("Иностранный (английский) язык"), day.lessons.map { it.subject })
    }
}

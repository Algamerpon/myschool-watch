package ru.mojashkola.watch.shared.parse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mojashkola.watch.shared.model.SchoolData

/**
 * Регрессии на реальные дампы дерева доступности «Моей школы»:
 * дубли узлов, повтор экрана целиком, служебные строки, пустая домашка.
 */
class DebugDumpTest {

    @Test
    fun `соседние повторяющиеся узлы не дают дублей`() {
        val dump = """
            1 урок
            Алгебра
            08:30–09:15
            Алгебра
            08:30–09:15
            каб. 12
            Домашнее задание: № 345
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(1, day.lessons.size)
        assertEquals(1, day.lessons[0].index)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertEquals("12", day.lessons[0].room)
        assertTrue(day.lessons[0].homework.contains("345"))
    }

    @Test
    fun `экран, пришедший дважды, даёт один набор`() {
        val block = listOf(
            "1 урок", "Алгебра", "08:30–09:15", "каб. 12",
            "2 урок", "Физика", "09:25–10:10", "каб. 21"
        )
        val dump = (block + block).joinToString("\n")

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(2, day.lessons.size)
        assertEquals(listOf(1, 2), day.lessons.map { it.index })
    }

    @Test
    fun `пустая ссылка на дз не портит домашку`() {
        val dump = """
            1 урок
            Алгебра
            08:30–09:15
            каб. 12
            ДЗ: упр. 210
            ДЗ: упр. 210
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-02").lessons.single()
        assertEquals("упр. 210", lesson.homework)
    }

    @Test
    fun `дата в заголовке не становится предметом`() {
        val dump = """
            Понедельник, 30 ноября
            1 урок
            Алгебра
            08:30–09:15
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-11-30").lessons.single()
        assertEquals("Алгебра", lesson.subject)
    }

    @Test
    fun `список уроков без времени и кабинетов`() {
        val dump = """
            1 урок
            Алгебра
            ДЗ: № 345
            2 урок
            Физика
            3 урок
            История
            ДЗ: параграф 4
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(3, day.lessons.size)
        assertEquals(listOf("Алгебра", "Физика", "История"), day.lessons.map { it.subject })
        assertTrue(day.lessons[0].homework.contains("345"))
        assertTrue(day.lessons[1].homework.isBlank())
        assertTrue(day.lessons[2].homework.contains("параграф"))
    }

    // --- Номер и предмет должны быть в одном пункте -------------------------

    @Test
    fun `каждый урок с номером и предметом в одном пункте`() {
        val dump = """
            Расписание
            1 урок
            Алгебра
            08:30–09:15
            каб. 12
            2 урок
            Русский язык
            ДЗ: упр. 210
            3 урок
            Физика
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(3, day.lessons.size)
        assertEquals(listOf(1, 2, 3), day.lessons.map { it.index })
        assertEquals(listOf("Алгебра", "Русский язык", "Физика"), day.lessons.map { it.subject })
        assertTrue("есть урок без названия: $day", day.lessons.all { it.subject.isNotBlank() })
    }

    @Test
    fun `метка без предмета не превращается в пункт`() {
        val dump = """
            1 урок
            2 урок
            Физика
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")
        assertTrue("пункт без названия не должен оставаться", day.lessons.all { it.subject.isNotBlank() })
    }

    @Test
    fun `метка пришла дважды — это один урок`() {
        val dump = """
            1 урок
            1 урок
            Алгебра
            2 урок
            2 урок
            Физика
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(2, day.lessons.size)
        assertEquals(listOf("Алгебра", "Физика"), day.lessons.map { it.subject })
    }

    @Test
    fun `слияние двух проходов не удваивает урок`() {
        val first = SchoolMerger.merge(
            SchoolData(),
            JournalParser.parseScreen("1 урок\nАлгебра\n08:30–09:15", "2026-12-02"),
            "screen"
        )
        val second = SchoolMerger.merge(
            first,
            JournalParser.parseScreen("Алгебра", "2026-12-02"),
            "screen"
        )

        val day = second.days["2026-12-02"]!!
        assertEquals("урок должен остаться один", 1, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertEquals("08:30", day.lessons[0].start)
    }

    @Test
    fun `замена предмета на том же времени не переносит чужую оценку`() {
        val first = SchoolMerger.merge(
            SchoolData(),
            JournalParser.parseScreen("1 урок, 08:30 – 09:15, каб. 12, Алгебра, 5, вес оценки", "2026-12-02"),
            "screen"
        )
        val second = SchoolMerger.merge(
            first,
            JournalParser.parseScreen("1 урок, 08:30 – 09:15, каб. 12, История", "2026-12-02"),
            "screen"
        )

        val lessons = second.days["2026-12-02"]!!.lessons
        // Заменённый урок не остаётся в дне: на его месте теперь история.
        assertEquals("старый урок остался рядом с заменой: ${lessons.map { it.subject }}", 1, lessons.size)
        val history = lessons.first { it.subject == "История" }
        assertTrue(
            "оценка по алгебре переехала на историю: '${history.grade}'",
            history.grade.isBlank()
        )
    }

    // --- Урок без ДЗ не должен дублироваться --------------------------------

    @Test
    fun `пустая строка дз не создаёт дубль`() {
        val dump = """
            1 урок
            Алгебра
            08:30–09:15
            каб. 12
            ДЗ
            2 урок
            Физика
            09:25–10:10
            ДЗ
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals("уроки без ДЗ не должны дублироваться", 2, day.lessons.size)
        assertEquals(listOf(1, 2), day.lessons.map { it.index })
    }

    @Test
    fun `пустой ярлык дз разными начертаниями не дублирует урок`() {
        val labels = listOf("ДЗ", "ДЗ:", "Домашнее задание", "Домашнее задание:", "Нет домашнего задания", "-", "—", "")
        for (label in labels) {
            val dump = listOf("1 урок", "Алгебра", "08:30–09:15", label, "каб. 12").joinToString("\n")
            val day = JournalParser.parseScreen(dump, "2026-12-02")
            assertEquals("ярлык '$label' дал ${day.lessons.size} уроков", 1, day.lessons.size)
            assertTrue("ярлык '$label' попал в название: ${day.lessons[0].subject}",
                !day.lessons[0].subject.contains("адани", ignoreCase = true))
        }
    }

    @Test
    fun `урок без дз вперемешку с уроками с дз`() {
        val dump = """
            1 урок
            Алгебра
            ДЗ: № 345
            2 урок
            Физика
            ДЗ
            3 урок
            История
            ДЗ: параграф 4
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals(3, day.lessons.size)
        assertTrue(day.lessons[0].homework.contains("345"))
        assertTrue("у физики не должно быть домашки", day.lessons[1].homework.isBlank())
        assertTrue(day.lessons[2].homework.contains("параграф"))
    }

    // --- Реальный экран со скриншота (29.11, «Моя школа») -------------------

    @Test
    fun `строкa N урокЛитература с кабинетом даёт один урок`() {
        // Именно так это пришло с экрана: номер и предмет слиплись.
        val dump = """
            6 урокЛитература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals("ожидался один урок: ${day.lessons}", 1, day.lessons.size)
        val lesson = day.lessons.single()
        assertEquals("Литература", lesson.subject)
        assertEquals("12:30", lesson.start)
        assertEquals("13:10", lesson.end)
        assertEquals("212", lesson.room)
    }

    @Test
    fun `отдельная ячейка урока не создаёт второй пункт`() {
        val dump = """
            6 урок
            Литература
            12:30–13:10
            каб. 212
            7 урок
            География
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals("пунктов: ${day.lessons}", 2, day.lessons.size)
        assertEquals(listOf("Литература", "География"), day.lessons.map { it.subject })
        assertEquals("212", day.lessons[0].room)
    }

    @Test
    fun `счётчик уроков не считается меткой урока`() {
        val dump = """
            19 уроков в месяце
            6 урокЛитература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-02")

        assertEquals("ожидался один урок: ${day.lessons}", 1, day.lessons.size)
        assertEquals(6, day.lessons[0].index)
        assertEquals("Литература", day.lessons[0].subject)
    }

    // --- Скриншот 30.11: пункты после уроков и оценки -----------------------

    @Test
    fun `блоки после уроков не попадают в расписание`() {
        // Реальный хвост экрана: после уроков идут «Выставлена …» и «РЕЗУЛЬТАТЫ КЛАССА».
        val dump = """
            Классный час 8А
            15:00–15:45 · каб. 308
            9.
            Выставлена 11 ноя
            10.
            Выставлена 22 ноя
            11.
            Выставлена 24 ноя
            12.
            РЕЗУЛЬТАТЫ КЛАССА
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")

        // Ни одного «урока» из нижних блоков появиться не должно.
        assertTrue("в расписание попали блоки: ${day.lessons.map { it.subject }}",
            day.lessons.none { l ->
                l.subject.contains("ыставлен", ignoreCase = true) ||
                    l.subject.contains("езультат", ignoreCase = true)
            })
    }

    @Test
    fun `уроки после постороннего блока не читаются`() {
        val dump = """
            Классный час 8А
            15:00–15:45
            РЕЗУЛЬТАТЫ КЛАССА
            12.
            Что-то из другого раздела
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")

        assertEquals(1, day.lessons.size)
        assertEquals("Классный час 8А", day.lessons[0].subject)
    }

    @Test
    fun `метка с точкой собирает длинные названия уроков`() {
        val dump = """
            6. Государственный (башкирский) язык Республики Башкортостан
            12:30–13:10 · каб. 225
            7. Группа Россия – мои горизонты 8А
            13:25–14:05 · каб. 212
            8. Классный час 8А
            15:00–15:45 · каб. 308
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")

        assertEquals(3, day.lessons.size)
        assertEquals(
            "Государственный (башкирский) язык Республики Башкортостан",
            day.lessons[0].subject
        )
        assertEquals("225", day.lessons[0].room)
        assertEquals("Группа Россия – мои горизонты 8А", day.lessons[1].subject)
        assertEquals("Классный час 8А", day.lessons[2].subject)
        assertEquals("308", day.lessons[2].room)
    }

    @Test
    fun `оценка в конце пункта прикрепляется к своему уроку`() {
        val dump = """
            5. Алгебра
            11:30–12:10 · каб. 125
            5
            6. История
            12:30–13:10 · каб. 225
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")

        assertEquals(2, day.lessons.size)
        assertEquals("5", day.lessons[0].grade)
        assertTrue("у истории не должно быть оценки", day.lessons[1].grade.isBlank())
        // Номер оценки не должен превратиться в урок или в название.
        assertTrue(day.lessons.none { it.subject == "5" })
    }

    @Test
    fun `оценка в конце строки с уроком`() {
        val day = JournalParser.parseScreen(
            "8. Классный час 8А\n15:00–15:45 · каб. 308 — 4",
            "2026-11-30"
        )

        val lesson = day.lessons.single()
        assertEquals("Классный час 8А", lesson.subject)
        assertEquals("4", lesson.grade)
    }

    @Test
    fun `две оценки за урок не дублируются`() {
        val dump = """
            5. Алгебра
            11:30–12:10
            5
            4
            5
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-11-30").lessons.single()
        assertEquals("5, 4", lesson.grade)
    }

    @Test
    fun `оценка переживает сохранение и синхронизацию`() {
        val parsed = JournalParser.parseScreen(
            "5. Алгебра\n11:30–12:10\n4",
            "2026-11-30"
        )
        val merged = SchoolMerger.merge(SchoolData(), parsed, "screen")
        val restored = ru.mojashkola.watch.shared.model.SchoolJson.decode(
            ru.mojashkola.watch.shared.model.SchoolJson.encode(merged)
        )!!

        assertEquals("4", restored.days["2026-11-30"]!!.lessons.single().grade)
    }

    // --- Индекс оценки: «5 (2)» показывается рядом с оценкой -----------------

    @Test
    fun `оценка с индексом сохраняется`() {
        val lesson = JournalParser.parseScreen(
            "5. Алгебра\n11:30–12:10\n5 (2)", "2026-11-30"
        ).lessons.single()

        assertEquals("5 (2)", lesson.grade)
    }

    @Test
    fun `индекс без пробела тоже понимается`() {
        val lesson = JournalParser.parseScreen(
            "5. Алгебра\n11:30–12:10\n4(1)", "2026-11-30"
        ).lessons.single()

        assertEquals("4 (1)", lesson.grade)
    }

    @Test
    fun `несколько оценок с индексами не смешиваются`() {
        val dump = """
            5. Алгебра
            11:30–12:10
            5 (1)
            4 (2)
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-11-30").lessons.single()
        assertEquals("5 (1), 4 (2)", lesson.grade)
    }

    @Test
    fun `индекс не попадает в название урока`() {
        val lesson = JournalParser.parseScreen(
            "5. Алгебра\n11:30–12:10 · каб. 125\n5 (3)", "2026-11-30"
        ).lessons.single()

        assertEquals("Алгебра", lesson.subject)
        assertEquals("5 (3)", lesson.grade)
    }

    @Test
    fun `номер кабинета не превращается в оценку`() {
        // «каб. 225» оканчивается на 5 — это не оценка.
        val dump = """
            5. Алгебра
            11:30–12:10 · каб. 125
            6. История
            12:30–13:10 · каб. 225
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")
        assertEquals(2, day.lessons.size)
        assertTrue("у истории появилась оценка: '${day.lessons[1].grade}'",
            day.lessons[1].grade.isBlank())
    }

    // --- Регрессии после переписывания разбора ------------------------------

    @Test
    fun `сегодняшняя дата не становится уроком`() {
        val dump = """
            Сегодня, 1 декабря
            Вторник
            6 урокЛитература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")

        assertEquals("должен быть один урок: ${day.lessons.map { it.subject }}", 1, day.lessons.size)
        assertEquals("Литература", day.lessons[0].subject)
        assertTrue(day.lessons.none { it.subject.contains("декабр", ignoreCase = true) })
        assertTrue(day.lessons.none { it.subject.contains("Вторник", ignoreCase = true) })
    }

    @Test
    fun `ярлык урока не попадает в название`() {
        val dump = """
            6 урокЛитература
            12:30–13:10 · каб. 212
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()

        assertEquals("Литература", lesson.subject)
        assertEquals(6, lesson.index)
    }

    @Test
    fun `чистая ячейка урока важнее ярлыка`() {
        val dump = """
            6 урокЛитература
            12:30–13:10
            Литература
            каб. 212
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertEquals("Литература", lesson.subject)
    }

    @Test
    fun `урок без домашки не получает подпись ярлыка`() {
        val dump = """
            6 урокЛитература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertTrue("в названии остался ярлык: '${lesson.subject}'",
            !lesson.subject.contains("урок", ignoreCase = true))
        assertTrue(lesson.homework.isBlank())
    }

    @Test
    fun `индекс отдельной строкой прикрепляется к оценке`() {
        // В журнале индекс иногда приходит отдельным узлом: «5», затем «2».
        val dump = """
            5. Алгебра
            11:30–12:10 · каб. 125
            5
            2
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-11-30").lessons.single()
        assertEquals("5 (2)", lesson.grade)
    }

    @Test
    fun `отдельный индекс не дублируется и не путает второй урок`() {
        val dump = """
            5. Алгебра
            11:30–12:10
            5
            1
            6. История
            12:30–13:10
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-11-30")
        assertEquals("5 (1)", day.lessons[0].grade)
        assertTrue("у истории появилась оценка: '${day.lessons[1].grade}'",
            day.lessons[1].grade.isBlank())
    }

    // --- Нижняя навигация дневника: «Школа» и цифры 1–9 ----------------------

    @Test
    fun `школа внизу экрана не становится уроком`() {
        val dump = """
            1. Разговоры о важном 8А
            08:00–08:40 · каб. 308
            2. Труд (технология)
            08:50–09:30 · каб. 207
            ДЗ: Завершить задания
            Школа
            1
            2
            3
            4
            5
            6
            7
            8
            9
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")

        assertEquals("уроков должно быть 2, а не 9: ${day.lessons.map { it.subject }}",
            2, day.lessons.size)
        assertTrue("«Школа» попала в уроки", day.lessons.none { it.subject.equals("Школа", true) })
    }

    @Test
    fun `инициалы профиля без компактных строк не создают урок`() {
        val dump = """
            1. Алгебра
            08:00–08:40
            АГ
            5
            2
            вес оценки
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")

        assertEquals(1, day.lessons.size)
        assertEquals("Алгебра", day.lessons[0].subject)
        assertTrue("чужая цифра стала оценкой: '${day.lessons[0].grade}'", day.lessons[0].grade.isBlank())
    }

    @Test
    fun `цифры шкалы не становятся индексом настоящей оценки`() {
        val dump = """
            1. Алгебра
            08:00–08:40
            5
            1
            2
            3
            4
            5
            6
            7
            8
            9
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertEquals("5", lesson.grade)
    }

    @Test
    fun `цифры шкалы 1-9 не становятся оценками`() {
        val dump = """
            1. Алгебра
            08:00–08:40
            6
            7
            8
            9
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertTrue("в оценку попала цифра шкалы: '${lesson.grade}'", lesson.grade.isBlank())
    }

    // --- Индекс у нескольких оценок и привязка к уроку ----------------------

    @Test
    fun `второй индекс тоже приклеивается к своей оценке`() {
        val dump = """
            1. Алгебра
            08:00–08:40
            5
            1
            4
            2
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertEquals("5 (1), 4 (2)", lesson.grade)
    }

    @Test
    fun `индекс склеивается даже если между оценкой и индексом есть строки`() {
        val dump = """
            1. Алгебра
            08:00–08:40
            5
            каб. 210
            2
        """.trimIndent()

        val lesson = JournalParser.parseScreen(dump, "2026-12-01").lessons.single()
        assertEquals("5 (2)", lesson.grade)
    }

    @Test
    fun `оценка из блока без урока достаётся предыдущему уроку`() {
        val dump = """
            1 урок
            Алгебра
            08:00–08:40
            2 урок
            Физика
            08:50–09:30
            4
            2
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")
        assertEquals(2, day.lessons.size)
        assertEquals("у алгебры оценки быть не должно", "", day.lessons[0].grade)
        assertEquals("4 (2)", day.lessons[1].grade)
    }

    // --- Дубли уроков без домашки ------------------------------------------

    @Test
    fun `два урока без домашки подряд не дублируются`() {
        val dump = """
            1 урок
            Алгебра
            08:00–08:40
            каб. 210
            2 урок
            Физика
            08:50–09:30
            каб. 211
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")
        assertEquals("получено: ${day.lessons.map { it.subject }}", 2, day.lessons.size)
    }

    @Test
    fun `урок без домашки не дублируется карточкой с номером точки`() {
        val dump = """
            6 урок
            Литература
            12:30–13:10
            каб. 212
            7. Литература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")
        assertEquals("получено: ${day.lessons.map { it.index to it.subject }}", 1, day.lessons.size)
    }

    @Test
    fun `урок без домашки не дублируется повтором ячейки`() {
        val dump = """
            6 урок
            Литература
            12:30–13:10
            каб. 212
            Литература
            12:30–13:10
            каб. 212
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")
        assertEquals("получено: ${day.lessons.map { it.subject }}", 1, day.lessons.size)
    }

    @Test
    fun `уроки с домашки и без не смешиваются в дубли`() {
        val dump = """
            1 урок
            Алгебра
            08:00–08:40
            ДЗ: № 5
            2 урок
            Физика
            08:50–09:30
            3 урок
            История
            09:40–10:20
            ДЗ: параграф 3
        """.trimIndent()

        val day = JournalParser.parseScreen(dump, "2026-12-01")
        assertEquals("получено: ${day.lessons.map { it.subject }}", 3, day.lessons.size)
    }
}

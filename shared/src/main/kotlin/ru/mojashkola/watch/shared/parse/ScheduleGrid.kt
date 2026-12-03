package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson

/**
 * Сборка дня из плиток школьного расписания.
 *
 * Плитка — это одна ячейка таблицы, и она равна одному уроку: даже если текст
 * внутри переносится на несколько строк («Физическая / культура»), это всё
 * ещё один урок. Цвет плитки ничего не значит — раскраска в дневнике просто
 * выделяет разные предметы.
 *
 * Пустая плитка — это пропущенный урок: следующие уроки от неё не сдвигаются
 * вверх, а получают свои номера и своё время по звонкам. Поэтому если первые
 * четыре плитки пустые, пятая остаётся пятым уроком и начинается позже.
 */
object ScheduleGrid {

    /** Урок звонковой сетки: номер, начало и конец. */
    data class Bell(val number: Int, val start: String, val end: String) {
        val label: String get() = "$start–$end"
    }

    /**
     * Обычная сетка звонков: 8 уроков по 40 минут с переменами.
     * Используется, когда время урока в плитке не написано.
     */
    val DEFAULT_BELLS: List<Bell> = listOf(
        Bell(1, "08:00", "08:40"),
        Bell(2, "08:50", "09:30"),
        Bell(3, "09:40", "10:20"),
        Bell(4, "10:30", "11:10"),
        Bell(5, "11:30", "12:10"),
        Bell(6, "12:30", "13:10"),
        Bell(7, "13:25", "14:05"),
        Bell(8, "14:15", "14:55")
    )

    fun bell(number: Int): Bell? = DEFAULT_BELLS.firstOrNull { it.number == number }

    /**
     * Плитки сверху вниз → уроки.
     *
     * Плитка — это позиция в сетке, поэтому пустая плитка тоже занимает номер:
     * пропущенные уроки не подтягивают следующие вверх.
     *
     * @param tiles текст каждой плитки; пустая строка — плитка без урока
     */
    fun assemble(tiles: List<String>): List<Lesson> {
        val lessons = mutableListOf<Lesson>()
        var number = 0

        for (tile in tiles) {
            val text = tile.replace('\n', ' ').replace(Regex("""\s+"""), " ").trim()

            // Шапка («8Г», «Предмет») — не плитка урока и номер не занимает.
            if (text.isNotEmpty() && isHeaderTile(text)) continue

            number++
            if (text.isEmpty()) continue

            val parsed = ManualScheduleParser.parseLessons(text).firstOrNull() ?: continue

            // Время берём из плитки, а если его там нет — по звонку этого номера:
            // пропущенные уроки сдвигают день, а не сжимают его.
            val bell = bell(number)
            lessons += parsed.copy(
                index = number,
                start = parsed.start.ifBlank { bell?.start.orEmpty() },
                end = parsed.end.ifBlank { bell?.end.orEmpty() }
            )
        }
        return lessons
    }

    /** Шапка таблицы: «8Г», «Предмет», дни недели, номера столбцов. */
    private fun isHeaderTile(text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty()) return true
        if (clean.count { it.isLetter() } < 2) return true
        if (Regex("""(?iu)^\d{1,2}\s*[а-яё]?$""").matches(clean)) return true
        return Regex("""(?iu)^(предмет|класс|день|урок|расписание)$""").matches(clean)
    }
}

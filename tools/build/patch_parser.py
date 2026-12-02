"""Заменяет функцию parseScreen (строки 75-257) на новую реализацию,
построенную по правилу пользователя: урок = цифра + слово «урок»,
разбор сверху вниз, на следующей метке начинается новая строка.
Без посимвольной сборки нового текста файла в модели.
"""
import io
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
PATH = os.path.join(
    ROOT, "shared", "src", "main", "kotlin", "ru", "mojashkola",
    "watch", "shared", "parse", "JournalParser.kt"
)

NEW = '''    /**
     * Разбирает текст экрана СВЕРХУ ВНИЗ.
     *
     * Урок начинается с метки «N урок» (или «Урок N»). Всё, что идёт после метки
     * до следующей метки, относится к этому уроку: время, кабинет, учитель,
     * домашнее задание. Встретилась следующая метка — предыдущий урок закрыт,
     * и в списке начинается новая строка.
     *
     * Прокрутка сверху вниз прочитает уроки по порядку. Если экран прочитан
     * только частично, уроки ниже сохранятся в хранилище (см. SchoolMerger)
     * и будут дополнены при дочитывании.
     */
    fun parseScreen(raw: String, date: String): SchoolDay {
        // Дерево доступности часто содержит один и тот же текст несколько раз:
        // подряд идущие дубликаты и целые повторённые блоки убираем сразу,
        // иначе один урок превращается в несколько.
        val lines = raw
            .split('\\n', '\\r')
            .map { it.replace(Regex("""\\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .dedupeAdjacent()
            .dropWholeBlockDuplicates()

        val hasMarkers = lines.any { findMarker(it) != null }
        val useNumberedSubject = !hasMarkers

        val lessons = mutableListOf<Lesson>()
        var m = LessonBuilder()

        fun flush() {
            val built = m.build()
            if (built != null) lessons.add(built)
            m = LessonBuilder()
        }

        for (line in lines) {
            // 1. Главная метка: цифра + «урок». Новая метка закрывает предыдущий урок.
            val marker = findMarker(line)
            if (marker != null) {
                flush()
                m.number = marker
                m.breakAfter = false
                // Название предмета может стоять в той же строке после метки:
                // «1 урок — Алгебра» или «1 урок Алгебра».
                val tail = line.substring(0, line.lowercase().indexOf("урок").coerceAtLeast(0))
                val after = line.substring(line.lowercase().indexOf("урок") + 4).trim(' ', '-', '–', '—', ':', '.', '№')
                val leftover = after.trim()
                if (looksLikeSubject(leftover)) {
                    m.notes += leftover
                }
                // время/кабинет в той же строке, что и метка
                applyDetails(line, m)
                continue
            }

            // 2. Режим без меток: «1. Алгебра» — номер с точкой, затем название.
            if (useNumberedSubject) {
                val numbered = numberedSubject.matchEntire(line)
                if (numbered != null) {
                    val number = numbered.groupValues[1].toIntOrNull() ?: 0
                    val rest = numbered.groupValues[2].trim()
                    if (number in 1..20 && looksLikeSubject(rest)) {
                        flush()
                        m.number = number
                        m.notes += rest
                        continue
                    }
                }
            }

            // 3. Перемена. Не урок, но и мусором в названии предмета быть не должна.
            if (breakMarker.containsMatchIn(line)) {
                if (m.isActive()) m.breakSeen = true
                m.notes.clear()
                continue
            }

            // 4. Обычная строка внутри текущего урока.
            applyContent(line, m)
        }
        flush()

        return SchoolDay(date = date, lessons = settleDates(lessons), updatedAt = System.currentTimeMillis())
    }

    /** Одна строка внутри урока: время, кабинет, учитель, домашка или название. */
    private fun applyContent(line: String, m: LessonBuilder) {
        if (!m.isActive()) return

        val hw = hwAnywhere.find(line)
        val hwText = hw?.groupValues?.get(1)?.trim().orEmpty()
        if (hw != null && hwText.length >= 2) {
            val before = line.removeRange(hw.range).trim()
            if (before.isNotBlank() && looksLikeSubject(before) && m.number == 0) {
                m.notes += cleanSubject(before)
            }
            m.homework = joinText(m.homework, hwText)
            return
        }
        if (hwLabelOnly.matches(line)) {
            m.hwLabelSeen = true
            return
        }
        if (m.hwLabelSeen || hwTextStart.containsMatchIn(line)) {
            m.homework = joinText(m.homework, line)
            m.hwLabelSeen = false
            return
        }
        if (applyDetails(line, m)) return
        if (looksLikeSubject(line)) m.notes += line
    }

    /** Время, кабинет, учитель. Возвращает true, если строка целиком про это. */
    private fun applyDetails(line: String, m: LessonBuilder): Boolean {
        var consumed = false
        val time = timeRange.find(line)
        if (time != null) {
            val start = clock(time.groupValues[1], time.groupValues[2])
            val end = clock(time.groupValues[3], time.groupValues[4])
            if (m.start.isBlank()) {
                m.start = start
                m.end = end
            }
            consumed = true
        }
        val room = roomRx.find(line)
        if (room != null && m.room.isBlank()) {
            m.room = room.groupValues[1].trim()
        }
        val teacher = teacherRx.find(line)
        if (teacher != null && m.teacher.isBlank()) {
            m.teacher = teacher.groupValues[1].trim()
        }
        if (time != null) {
            // Если кроме времени остался осмысленный текст — это название предмета.
            val rest = line.removeRange(time.range)
                .replace(room?.value.orEmpty(), " ")
                .replace(teacher?.value.orEmpty(), " ")
                .replace(Regex("""\\s+"""), " ")
                .trim(' ', '-', '–', '—', ':', ',', '.')
            if (rest.isNotBlank() && looksLikeSubject(rest) && m.number == 0) m.notes += rest
        }
        return consumed && room == null && teacher == null
    }

    /** Ищет метку «N урок» / «Урок N» и возвращает номер. */
    private fun findMarker(line: String): Int? {
        lessonMarker.find(line)?.let { found ->
            found.groupValues.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        lessonMarkerReversed.find(line)?.let { found ->
            found.groupValues.getOrNull(1)?.toIntOrNull()?.let { return it }
        }
        return null
    }

    /** Накопитель строки одного урока: метка закрывает его в Lesson. */
    private class LessonBuilder {
        var number: Int = 0
        var start: String = ""
        var end: String = ""
        var room: String = ""
        var teacher: String = ""
        var homework: String = ""
        var hwLabelSeen: Boolean = false
        var breakSeen: Boolean = false
        var breakAfter: Boolean = false
        val notes: MutableList<String> = mutableListOf()

        fun isActive(): Boolean = number > 0 || notes.isNotEmpty() || start.isNotBlank()

        fun build(): Lesson? {
            if (number == 0 && notes.isEmpty() && start.isBlank()) return null
            val subject = notes
                .map { it.trim() }
                .filter { it.isNotEmpty() && !looksLikeBreak(it) }
                .firstOrNull()
                .orEmpty()
            return Lesson(
                index = number,
                start = start,
                end = end,
                subject = subject,
                room = room,
                teacher = teacher,
                homework = homework,
                source = "screen"
            )
        }
    }

    private fun looksLikeBreak(text: String): Boolean = breakMarker.containsMatchIn(text)
'''

src = io.open(PATH, encoding="utf-8").read()
lines = src.split("\n")
# строки в списке 0-based: функция начинается на индексе 74 (строка 75)
start_idx = 74
assert lines[start_idx].strip().startswith("fun parseScreen"), lines[start_idx]
assert lines[start_idx - 1].strip().startswith("/**"), lines[start_idx - 1]
# конец функции — строка 257 (индекс 256), строка "    }"
end_idx = None
for i in range(start_idx, len(lines)):
    if lines[i] == "    }":
        end_idx = i
        break
assert end_idx is not None
print("заменяю строки", start_idx + 1, "..", end_idx + 1)

new_lines = lines[:start_idx - 1] + NEW.rstrip("\n").split("\n") + lines[end_idx + 1:]
io.open(PATH, "w", encoding="utf-8", newline="\n").write("\n".join(new_lines))
print("готово, строк в файле:", len(new_lines))

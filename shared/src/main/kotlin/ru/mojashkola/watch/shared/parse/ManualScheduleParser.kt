package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay
import java.util.Locale

/**
 * Разбор расписания, которое пользователь вводит вручную на телефоне.
 *
 * Формат намеренно нестрогий: подходит и компактная строка из дневника
 * («1 урок, 08:00 – 08:40, каб. 308, Алгебра»), и таблица с разделителями
 * (`1 | 08:00-08:40 | Алгебра | 308`), и блок из нескольких строк:
 *
 * ```
 * 1 урок
 * 08:00 – 08:40
 * каб. 308
 * Алгебра
 * ```
 *
 * Дату берём не из текста, а из выбранного пользователем дня: так расписание
 * не путается с другими днями. [parse] только раскладывает строки на уроки.
 */
object ManualScheduleParser {

    /**
     * Название урока для плитки-подгруппы без предмета. В «Моей школе» так
     * помечают подгруппу иностранного языка («группа Ивановой ЛК»).
     * При сверке настоящее название подставится из дневника.
     */
    const val GROUP_SUBJECT = "Иностранный язык"

    private val spaces = Regex("""\s+""")

    private val indexPrefix = Regex(
        """^\s*(?:(?:урок)\s*)?(\d{1,2})(?!\d)(?:\s*[-–]?\s*(?:й|ый|ой))?\s*(?:урок)?\s*(?:[.):,\-–]\s*)?(?=\S)""",
        RegexOption.IGNORE_CASE
    )

    private val timeRange = Regex(
        """(\d{1,2})\s*[:.]\s*(\d{2})\s*(?:[-–—]|до)\s*(\d{1,2})\s*[:.]\s*(\d{2})""",
        RegexOption.IGNORE_CASE
    )

    private val timePair = Regex(
        """(\d{1,2})\s*:\s*(\d{2})\s*(?:,|;)\s*(?:[-–—]\s*)?(\d{1,2})\s*:\s*(\d{2})"""
    )

    private val singleTime = Regex("""(\d{1,2})\s*:\s*(\d{2})""")

    private val roomWithLabel = Regex(
        """(?iu)(?:каб(?:инет)?\.?|ауд(?:итория)?\.?|к\.)\s*([0-9]{1,4}[A-Za-zА-Яа-я]?)"""
    )

    private val roomBeforeLabel = Regex(
        """(?iu)([0-9]{1,4}[A-Za-zА-Яа-я]?)\s*(?:каб(?:инет)?\.?|ауд(?:итория)?\.?)"""
    )

    private val roomOnly = Regex("""^\s*[0-9]{1,4}[A-Za-zА-Яа-я]?\s*$""")

    private val teacherLabel = Regex(
        """(?iu)(?:учитель|преподаватель)\s*:?\s*([А-ЯЁ][а-яё]+(?:\s+[А-ЯЁ][а-яё]+)?(?:\s+[А-ЯЁ]\.\s*[А-ЯЁ]\.)?)"""
    )

    private val teacherInitials = Regex(
        """(?iu)(?:[А-ЯЁ][а-яё]+\s+[А-ЯЁ]\.\s*[А-ЯЁ]\.|[А-ЯЁ]\.\s*[А-ЯЁ]\.\s*[А-ЯЁ][а-яё]+)"""
    )

    private val homeworkLabel = Regex(
        """(?iu)(?:дз|д/з|домашнее\s+задание|домашка)\s*[:\-–]?\s*(.+?)(?=\s*[,;|]\s*(?:оценка|отметка)\b|\s*\[[2-5](?:\s*[/,]\s*[2-5])?]\s*$|$)"""
    )

    private val gradeLabel = Regex(
        """(?iu)(?:оценка|отметка)\s*[:\-–]?\s*([2-5](?:\s*[/,]\s*[2-5])?)\s*(?:[(\[]\s*([1-3])\s*[)\]])?"""
    )

    /**
     * Контрольная работа — отдельный чип урока, а не часть названия предмета.
     * Тот же набор слов, что и в парсере экрана «Моей школы».
     */
    private val controlLabel = Regex(
        """(?iu)(контрольн(?:ая|ый|ого|ому)?\s*(?:работа|диктант|срез)?|""" +
            """самостоятельн(?:ая|ый)\s+работа|проверочн(?:ая|ый)\s+работа|""" +
            """зач[её]т|диктант|итоговое\s+(?:собеседование|сочинение))"""
    )

    private val gradeBracket = Regex("""\[([2-5](?:\s*[/,]\s*[2-5])?)\]""")

    private val gradePlain = Regex("""^[2-5](?:\s*[/,]\s*[2-5])?$""")

    /**
     * Следы линий таблицы на фото: «=——», «~~~», подчёркивания. Это не часть
     * названия предмета, а шум распознавания.
     */
    private val lineNoise = Regex("""[=~_—–]+""")

    /**
     * Плитка подгруппы: «группа Ивановой ЛК». Предмета в ней нет, только
     * фамилия учителя, поэтому такой урок не получает выдуманное название —
     * его подставит сверка с дневником по времени.
     */
    private val groupLabel = Regex("""(?iu)^\s*групп[аы]\b""")


    private val header = Regex(
        """(?iu)^(?:понедельник|вторник|среда|четверг|пятница|суббота|воскресенье|расписание(?:\s+уроков)?|уроки|звонки|перемена|сегодня|завтра|домашнее\s+задание|оценки|дневник)\b"""
    )

    private val dateOnly = Regex(
        """^\s*(?:\d{1,2}[.\s/-]\d{1,2}(?:[.\s/-]\d{2,4})?|\d{4}-\d{2}-\d{2})\s*$"""
    )

    private val monthNames = Regex(
        """(?iu)\b(?:январ[яь]|феврал[яь]|март[а]?|апрел[яь]|ма[яй]|июн[яь]|июл[яь]|август[а]?|сентябр[яь]|октябр[яь]|ноябр[яь]|декабр[яь])\b"""
    )

    /**
     * Разбирает текст и возвращает день с выбранной датой.
     * Пустые строки и заголовки («Понедельник», «Расписание уроков») пропускаются.
     */
    fun parse(raw: String, date: String): SchoolDay {
        val lessons = splitBlocks(raw)
            .mapNotNull { parseBlock(it) }
            .sortedWith(compareBy({ it.start.ifBlank { "99:99" } }, { it.index }))
            .mapIndexed { i, lesson -> lesson.copy(index = i + 1, source = SOURCE) }

        return SchoolDay(date = date, lessons = lessons, updatedAt = System.currentTimeMillis())
    }

    /** Удобно для предпросмотра в интерфейсе. */
    fun parseLessons(raw: String): List<Lesson> = parse(raw, "").lessons

    private fun splitBlocks(raw: String): List<List<String>> {
        val lines = raw
            .split('\n', '\r')
            .map { it.replace('\u00A0', ' ').replace(spaces, " ").trim() }
            .filter { it.isNotEmpty() }

        val blocks = mutableListOf<MutableList<String>>()
        var current: MutableList<String>? = null

        for ((lineIndex, line) in lines.withIndex()) {
            if (isHeader(line)) continue

            val standaloneIndex = line.trim().toIntOrNull()?.takeIf { it in 1..20 }
            val currentHasSubject = current?.any { looksLikeSubject(it) } == true
            // Формат «одна ячейка на строку»: номер урока тоже стоит отдельной
            // строкой. Тогда «2» — это новый урок, а «308» — кабинет.
            val indexAsNew = standaloneIndex != null && currentHasSubject &&
                startsLessonAhead(lines, lineIndex + 1)
            val hasIndex = indexAtStart(line) != null || indexAsNew
            val hasTime = hasTime(line)
            val currentHasTime = current?.any { hasTime(it) } == true

            val startsNew = when {
                hasIndex -> true
                hasTime && currentHasTime -> true
                !hasTime && !hasIndex && currentHasSubject &&
                    !isRoomLine(line) && !isHomeworkLine(line) && !isGradeLine(line) &&
                    !isControlLine(line) -> true
                else -> false
            }

            if (startsNew || current == null) {
                current?.let { blocks.add(it) }
                current = mutableListOf(line)
            } else {
                current.add(line)
            }
        }
        current?.let { blocks.add(it) }
        return blocks
    }

    /**
     * Идёт ли дальше время урока раньше, чем следующий отдельный номер урока.
     * Нужно только для формата, где каждая ячейка — отдельная строка.
     */
    private fun startsLessonAhead(lines: List<String>, from: Int): Boolean {
        var checked = 0
        for (i in from until lines.size) {
            val line = lines[i]
            if (line.trim().toIntOrNull() in 1..20) return false
            if (hasTime(line)) return true
            checked++
            if (checked >= 3) return false
        }
        return false
    }

    private fun parseBlock(lines: List<String>): Lesson? {
        var text = lines.joinToString(" ").replace(spaces, " ").trim()
        if (text.isEmpty()) return null

        var index = 0
        if (firstTimeStart(text) != 0) {
            val m = indexPrefix.find(text)
            val value = m?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (value in 1..20) {
                index = value
                text = text.substring(m!!.range.last + 1).trim()
            }
        }

        var start = ""
        var end = ""
        val range = timeRange.find(text) ?: timePair.find(text)
        if (range != null) {
            val normalised = normaliseRange(range)
            if (normalised != null) {
                start = normalised.first
                end = normalised.second
                text = text.removeRange(range.range).trim()
            }
        } else {
            val single = singleTime.find(text)
            if (single != null) {
                normaliseTime(single.groupValues[1], single.groupValues[2])?.let {
                    start = it
                    text = text.removeRange(single.range).trim()
                }
            }
        }

        var room = ""
        var teacher = ""
        var homework = ""
        var grade = ""
        var control = ""

        val roomMatch = roomWithLabel.find(text) ?: roomBeforeLabel.find(text)
        if (roomMatch != null) {
            room = roomMatch.groupValues[1]
            text = text.removeRange(roomMatch.range)
        }

        val teacherMatch = teacherLabel.find(text) ?: teacherInitials.find(text)
        if (teacherMatch != null) {
            teacher = if (teacherMatch.value.contains(':')) {
                teacherMatch.groupValues.last().trim()
            } else {
                teacherMatch.value.trim()
            }
            text = text.removeRange(teacherMatch.range)
        }

        homeworkLabel.find(text)?.let {
            // Хвост домашки может захватить чип контрольной — вынимаем его,
            // чтобы «Контрольная работа» не осталась в домаше.
            var tail = it.groupValues[1].trim().trimEnd(',', ';', '|')
            controlLabel.find(tail)?.let { chip ->
                if (control.isBlank()) {
                    control = chip.value.trim().replaceFirstChar { ch -> ch.uppercase() }
                }
                tail = tail.removeRange(chip.range).trim().trimEnd(',', ';', '|', ' ')
            }
            homework = tail
            text = text.removeRange(it.range)
        }
        gradeLabel.find(text)?.let {
            grade = it.groupValues[1].trim() + it.groupValues.getOrNull(2)
                .orEmpty().takeIf { idx -> idx.isNotBlank() }?.let { idx -> " ($idx)" }.orEmpty()
            text = text.removeRange(it.range)
        } ?: gradeBracket.find(text)?.let {
            grade = it.groupValues[1].trim()
            text = text.removeRange(it.range)
        }

        val segments = text
            .split(',', ';', '|', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val subjectParts = mutableListOf<String>()
        for (segment in segments) {
            val segmentRoom = extractRoom(segment)
            when {
                segmentRoom != null && room.isBlank() && isRoomSegment(segment) -> room = segmentRoom
                isTeacherSegment(segment) && teacher.isBlank() -> teacher = cleanTeacher(segment)
                isHomeworkSegment(segment) && homework.isBlank() -> homework = cleanHomework(segment)
                isGradeSegment(segment) && subjectParts.isNotEmpty() && grade.isBlank() -> grade = cleanGrade(segment)
                controlLabel.containsMatchIn(segment) -> {
                    val chip = controlLabel.find(segment)!!.value.trim()
                        .replaceFirstChar { ch -> ch.uppercase() }
                    val rest = segment.replace(controlLabel.find(segment)!!.value, " ")
                        .trim(' ', ',', ';', '-', '–', '—', '|', ':')
                    when {
                        // «Алгебра, Контрольная работа» — чип, предмет уже есть.
                        rest.length >= 2 -> {
                            if (control.isBlank()) control = chip
                            subjectParts.add(rest)
                        }
                        // «Контрольная работа» отдельной строкой предмета:
                        // не выбрасываем урок, пока другого названия нет.
                        subjectParts.isEmpty() -> subjectParts.add(segment)
                        control.isBlank() -> control = chip
                    }
                }
                else -> subjectParts.add(segment)
            }
        }

        var subject = subjectParts
            .joinToString(", ")
            // Следы линий таблицы («=——») попадают в текст с фото, но
            // к названию предмета отношения не имеют.
            .replace(lineNoise, " ")
            .replace(spaces, " ")
            .trim()

        // Плитка подгруппы: только «группа», фамилия и инициалы, без названия
        // предмета. В школьном расписании так помечают подгруппу иностранного
        // языка, поэтому урок не выбрасываем и не оставляем мусор в названии.
        if (groupLabel.containsMatchIn(subject)) {
            var rest = subject
                .replace(groupLabel, " ")
                .replace(spaces, " ")
                .trim(' ', ',', ';', '-', '–', '—', '.', '|', ':')

            // Кабинет мог остаться числом в конце плитки.
            if (room.isBlank()) {
                val trailing = Regex("""\s+(\d{1,4}[A-Za-zА-Яа-я]?)\s*$""").find(rest)
                if (trailing != null) {
                    room = trailing.groupValues[1]
                    rest = rest.substring(0, trailing.range.first).trim()
                }
            }
            if (teacher.isBlank() && rest.isNotBlank()) teacher = rest
            subject = GROUP_SUBJECT
        }

        if (room.isBlank()) {
            val trailing = Regex("""\s+(\d{1,4}[A-Za-zА-Яа-я]?)\s*$""").find(subject)
            val before = trailing?.let { subject.substring(0, it.range.first).trim() }.orEmpty()
            if (trailing != null && before.length >= 2) {
                room = trailing.groupValues[1]
                subject = before
            }
        }

        subject = subject.trim(' ', ',', ';', '-', '–', '—', '.', '|', ':')
        if (subject.length < 2) return null
        if (isHeaderSubject(subject)) return null
        if (dateOnly.matches(subject)) return null
        if (monthNames.containsMatchIn(subject) && subject.length < 20) return null

        return Lesson(
            index = index,
            start = start,
            end = end,
            subject = subject,
            room = room,
            teacher = teacher,
            homework = homework,
            grade = grade,
            control = control,
            source = SOURCE
        )
    }

    // --- Вспомогательные проверки ------------------------------------------

    private fun hasTime(line: String): Boolean =
        timeRange.containsMatchIn(line) || timePair.containsMatchIn(line) || singleTime.containsMatchIn(line)

    private fun firstTimeStart(line: String): Int? =
        listOf(timeRange, timePair, singleTime)
            .mapNotNull { it.find(line)?.range?.first }
            .minOrNull()

    private fun indexAtStart(line: String): Int? {
        if (firstTimeStart(line) == 0) return null
        val m = indexPrefix.find(line) ?: return null
        return m.groupValues[1].toIntOrNull()?.takeIf { it in 1..20 }
    }

    private fun isHeader(line: String): Boolean {
        val clean = line.trim()
        if (clean.isEmpty()) return true
        if (dateOnly.matches(clean)) return true
        if (indexAtStart(clean) != null) return false
        if (hasTime(clean)) return false
        if (header.containsMatchIn(clean)) {
            // «Домашнее задание: №5» — это данные, а не заголовок.
            if (clean.startsWith("домашнее", ignoreCase = true) && clean.contains(':')) return false
            return true
        }
        return false
    }

    private fun isHeaderSubject(subject: String): Boolean {
        val value = subject.lowercase(Locale.forLanguageTag("ru")).trim()
        return value in setOf(
            "понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье",
            "расписание", "расписание уроков", "уроки", "звонки", "перемена",
            "сегодня", "завтра", "домашнее задание", "оценки", "дневник"
        )
    }

    private fun looksLikeSubject(line: String): Boolean {
        if (isHeader(line) || isRoomLine(line) || isHomeworkLine(line) || isGradeLine(line)) return false
        if (isControlLine(line)) return false
        if (indexAtStart(line) != null) return false
        if (hasTime(line)) return false
        return line.any { it.isLetter() }
    }

    private fun isRoomLine(line: String): Boolean =
        roomWithLabel.containsMatchIn(line) || roomBeforeLabel.containsMatchIn(line) || roomOnly.matches(line)

    private fun isRoomSegment(segment: String): Boolean =
        roomWithLabel.containsMatchIn(segment) ||
            roomBeforeLabel.containsMatchIn(segment) ||
            roomOnly.matches(segment)

    private fun extractRoom(segment: String): String? {
        roomWithLabel.find(segment)?.let { return it.groupValues[1] }
        roomBeforeLabel.find(segment)?.let { return it.groupValues[1] }
        if (roomOnly.matches(segment)) return segment.trim()
        return null
    }

    private fun isTeacherSegment(segment: String): Boolean =
        teacherLabel.containsMatchIn(segment) || teacherInitials.matches(segment)

    private fun cleanTeacher(segment: String): String {
        val label = teacherLabel.find(segment)
        if (label != null) return label.groupValues.last().trim()
        return segment.trim()
    }

    private fun isHomeworkLine(line: String): Boolean =
        homeworkLabel.containsMatchIn(line) ||
            line.trim().startsWith("дз", ignoreCase = true) ||
            line.trim().startsWith("домашн", ignoreCase = true) ||
            line.trim().startsWith("домашка", ignoreCase = true)

    private fun isHomeworkSegment(segment: String): Boolean =
        homeworkLabel.containsMatchIn(segment) ||
            segment.trim().startsWith("дз", ignoreCase = true) ||
            segment.trim().startsWith("домашн", ignoreCase = true) ||
            segment.trim().startsWith("домашка", ignoreCase = true)

    private fun cleanHomework(segment: String): String {
        val label = homeworkLabel.find(segment)
        val text = if (label != null) label.groupValues[1].trim() else segment
            .replace(Regex("""(?iu)^(?:дз|д/з|домашнее\s+задание|домашка)\s*[:\-–]?\s*"""), "")
            .trim()
        return HomeworkText.clean(text)
    }

    private fun isGradeLine(line: String): Boolean =
        gradeLabel.containsMatchIn(line) || gradePlain.matches(line.trim())

    /** Строка-чип с контрольной работой: продолжение текущего урока, не новый. */
    private fun isControlLine(line: String): Boolean {
        val clean = line.trim()
        if (!controlLabel.containsMatchIn(clean)) return false
        // «Контрольная работа» целиком — только чип.
        return controlLabel.matchEntire(clean) != null ||
            controlLabel.find(clean)?.range?.first == 0
    }

    private fun isGradeSegment(segment: String): Boolean =
        gradeLabel.containsMatchIn(segment) || gradePlain.matches(segment.trim())

    private fun cleanGrade(segment: String): String {
        val label = gradeLabel.find(segment)
        if (label != null) {
            val index = label.groupValues.getOrNull(2).orEmpty()
            return if (index.isBlank()) label.groupValues[1].trim() else "${label.groupValues[1].trim()} ($index)"
        }
        return segment.trim()
    }

    private fun normaliseRange(match: MatchResult): Pair<String, String>? {
        val start = normaliseTime(match.groupValues[1], match.groupValues[2]) ?: return null
        val end = normaliseTime(match.groupValues[3], match.groupValues[4]) ?: return null
        return start to end
    }

    private fun normaliseTime(hour: String, minute: String): String? {
        val h = hour.toIntOrNull() ?: return null
        val m = minute.toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return String.format(Locale.ROOT, "%02d:%02d", h, m)
    }

    const val SOURCE = "manual"
}

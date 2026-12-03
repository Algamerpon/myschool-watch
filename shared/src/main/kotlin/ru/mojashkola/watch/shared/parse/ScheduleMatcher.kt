package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay
import kotlin.math.abs

/**
 * Сверка уроков «по символам».
 *
 * Названия в дневнике и в ручном расписании (или на фото) отличаются мелочами:
 * «группа Ивановой ЛК» и «Ивановой ЛК», «Алгебра» и «алгебра 8А».
 * Поэтому сравниваем не строки целиком, а символы: чем больше общих букв и цифр
 * в правильном порядке, тем ближе уроки.
 *
 * Домашка и оценка из дневника переезжают только на лучший совпавший урок,
 * только если у урока этого ещё нет, и каждый урок дневника достаётся
 * только одному уроку расписания.
 */
object ScheduleMatcher {

    /** Ниже этого сходства уроки считаются разными. */
    const val THRESHOLD = 0.55

    /** Короткое название вида «ОБЗР» или «физра» — это сокращение. */
    private const val ABBREVIATION = 6

    /** Доля общих символов: от 0 (ничего общего) до 1 (одно и то же). */
    fun similarity(a: String, b: String): Double {
        val wordsA = words(a)
        val wordsB = words(b)
        if (wordsA.isEmpty() || wordsB.isEmpty()) return 0.0

        val joinedA = wordsA.joinToString(" ")
        val joinedB = wordsB.joinToString(" ")
        if (joinedA == joinedB) return 1.0
        // «Биология» ⊂ «Биология 8А», «История» ⊂ «История России».
        if (containsName(wordsA, wordsB)) return 0.92

        // «ОБЖ» и «ОБЗР», «физра» и «физкультура», «английский» и
        // «Иностранный (английский) язык» — это один и тот же предмет.
        if (canonical(joinedA) == canonical(joinedB)) return 0.9

        // Сокращение до нескольких первых букв: «Алг.» → «Алгебра»,
        // «Физ-ра» → «Физика», «Ист.» → «История». Проверяем по началу
        // названия, а не по отдельным буквам: «География» и «Геометрия»
        // начинаются по-разному.
        val shortName = if (joinedA.length <= joinedB.length) joinedA else joinedB
        val longName = if (joinedA.length <= joinedB.length) joinedB else joinedA
        if (shortName.length >= 3 && longName.startsWith(shortName)) return 0.8
        val shortFirst = (if (wordsA.size <= wordsB.size) wordsA else wordsB).first()
        val longFirst = (if (wordsA.size <= wordsB.size) wordsB else wordsA).first()
        if (shortFirst.length >= 3 && longFirst.startsWith(shortFirst)) return 0.8

        // Сокращение («ОБЗР», «физра») раскрывается по первым буквам слов,
        // поэтому его проверяем отдельно — по буквам оно не похоже.
        if (isAbbreviationOf(joinedA, joinedB) || isAbbreviationOf(joinedB, joinedA)) return 0.85

        return wordsSimilarity(wordsA, wordsB)
    }

    /**
     * Одно название целиком входит в другое по границам слов.
     *
     * Сравнивать по буквам нельзя: «История» целиком входит в
     * «Иностранный (английский) язык» по буквам, но это разные предметы.
     */
    private fun containsName(left: List<String>, right: List<String>): Boolean {
        val (shorter, longer) = if (left.size <= right.size) left to right else right to left
        if (shorter.joinToString(" ").length < 5) return false
        val short = shorter.joinToString(" ")
        val long = longer.joinToString(" ")
        if (long.startsWith(short) || long.endsWith(short)) return true
        if (" $short " in " $long ") return true
        return false
    }

    /**
     * Приводит общепринятые названия к одному виду.
     *
     * Аббревиатуры не всегда выводятся из полного названия: «ОБЖ» — это
     * «Основы безопасности жизнедеятельности», а в дневнике предмет называется
     * «Основы безопасности и защиты Родины».
     */
    private fun canonical(value: String): String = when {
        value == "обж" || value == "обзр" || value.startsWith("основы безопасности") -> "обзр"
        value == "физра" || value == "физкультура" || value == "физическая культура" -> "физкультура"
        value == "английский" || value == "английский язык" ||
            value.startsWith("иностранный") -> "иностранный язык"
        else -> value
    }

    /**
     * Доля общих слов. Считаем от длинного названия, чтобы «История» не
     * совпадала с «Иностранный (английский) язык» из-за общих букв.
     *
     * Если слова не совпали целиком, пробуем сравнить их начала: «физкультура»
     * и «физическая культура», «литература» и «литературное чтение».
     */
    private fun wordsSimilarity(left: List<String>, right: List<String>): Double {
        var matched = 0
        val usedRight = HashSet<Int>()
        for (word in left) {
            val index = right.indices.firstOrNull { it !in usedRight && wordMatches(word, right[it]) }
            if (index != null) {
                usedRight.add(index)
                matched++
            }
        }
        if (matched == 0) return 0.0
        return matched.toDouble() / maxOf(left.size, right.size)
    }

    private fun wordMatches(a: String, b: String): Boolean {
        if (a == b) return true
        val short = minOf(a.length, b.length)
        // «физкультура» ↔ «физическая»: общего начала мало, но это тот же корень.
        val stem = minOf(short, 4)
        if (stem >= 4 && a.take(stem) == b.take(stem)) return true
        // Опечатка или пропущенная буква: «Алгбра» ↔ «Алгебра».
        if (short >= 4 && edits(a, b) <= if (short >= 8) 2 else 1) return true
        return false
    }

    /** Расстояние редактирования: сколько букв нужно заменить, убрать или вставить. */
    private fun edits(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    /**
     * Является ли [short] сокращением [full]: все буквы сокращения идут по
     * порядку в начале слов полного названия («обзр» → «Основы безопасности
     * и защиты Родины»).
     */
    private fun isAbbreviationOf(shortSource: String, fullSource: String): Boolean {
        val short = shortSource.lowercase().replace('ё', 'е').filter { it.isLetterOrDigit() }
        if (short.length < 2 || short.length > ABBREVIATION) return false
        if (short.length >= fullSource.length) return false
        val full = words(fullSource.lowercase().replace('ё', 'е'))
        if (full.isEmpty()) return false
        val initials = full.mapNotNull { it.firstOrNull() }.joinToString("")
        if (initials.startsWith(short)) return true
        // «физра» — первые буквы без гласных.
        val slim = short.filter { it !in "аеиоуыэюя" }
        return slim.length >= 2 && initials.contains(slim)
    }

    private fun words(value: String): List<String> =
        value.lowercase()
            .replace('ё', 'е')
            .split(Regex("""[^a-zа-я0-9]+"""))
            .filter { it.length >= 2 }

    fun similar(a: String, b: String): Boolean = similarity(a, b) >= THRESHOLD

    /**
     * Насколько уроки подходят друг другу. Ноль — не подходят.
     * Совпадение времени и кабинета только повышает сходство: в дневнике
     * времени может не быть вовсе, и тогда решают символы предмета.
     */
    fun score(target: Lesson, source: Lesson): Double {
        val similarity = similarity(target.subject, source.subject)
        if (similarity < THRESHOLD) return 0.0
        var score = similarity
        if (target.start.isNotBlank() && source.start.isNotBlank()) {
            if (target.start == source.start) {
                score += 0.2
            } else if (abs(minutes(target.start) - minutes(source.start)) <= 5) {
                score += 0.1
            }
        }
        if (target.room.isNotBlank() && source.room.isNotBlank() && target.room == source.room) {
            score += 0.1
        }
        return score
    }

    /**
     * Подставляет домашку, срок и оценку из дневника в совпавшие уроки.
     * Если ничего не совпало, возвращает тот же день без изменений.
     */
    fun attach(
        target: SchoolDay,
        source: SchoolDay,
        now: Long = System.currentTimeMillis()
    ): SchoolDay {
        if (target.lessons.isEmpty() || source.lessons.isEmpty()) return target

        val used = HashSet<Int>()
        var changed = false

        val lessons = target.lessons.map { lesson ->
            val best = source.lessons.indices
                .filter { it !in used }
                .map { it to score(lesson, source.lessons[it]) }
                .filter { it.second > 0.0 }
                .maxByOrNull { it.second }
            // Запасной вариант — только когда название известно с одной стороны:
            // у ручного урока пустой предмет. По одному совпадению времени
            // домашку не переносим: в том же слоте после замены стоит другой
            // предмет, и его ДЗ оказывалось под чужим уроком.
            val fallback = if (best == null && lesson.subject.isBlank()) {
                source.lessons.indices
                    .filter { it !in used }
                    .firstOrNull { idx ->
                        val s = source.lessons[idx]
                        lesson.start.isNotBlank() && s.start.isNotBlank() && lesson.start == s.start
                    }
            } else null
            val match = best?.let { source.lessons[it.first] }
                ?: fallback?.let { source.lessons[it] }
            val usedIndex = best?.first ?: fallback
            if (match == null) {
                lesson
            } else {
                if (usedIndex != null) used += usedIndex
                val merged = lesson.copy(
                    // Название берём из дневника: в ручном расписании и на фото
                    // оно часто записано сокращённо или с опечаткой, а дневник
                    // знает официальное («ОБЖ» → «Основы безопасности и защиты
                    // Родины», «Алгбра» → «Алгебра»).
                    subject = match.subject.ifBlank { lesson.subject },
                    start = if (lesson.start.isBlank()) match.start else lesson.start,
                    end = if (lesson.end.isBlank()) match.end else lesson.end,
                    room = if (lesson.room.isBlank()) match.room else lesson.room,
                    homework = if (lesson.homework.isBlank()) match.homework else lesson.homework,
                    homeworkDue = if (lesson.homeworkDue.isBlank()) {
                        match.homeworkDue
                    } else {
                        lesson.homeworkDue
                    },
                    grade = if (lesson.grade.isBlank()) match.grade else lesson.grade,
                    control = if (lesson.control.isBlank()) match.control else lesson.control,
                    teacher = if (lesson.teacher.isBlank()) match.teacher else lesson.teacher
                )
                if (merged != lesson) changed = true
                merged
            }
        }

        if (!changed) return target
        return target.copy(lessons = lessons, updatedAt = now)
    }

    /** Буквы и цифры в нижнем регистре: «ё» считается «е». */
    private fun symbols(value: String): String = value
        .lowercase()
        .replace('ё', 'е')
        .filter { it.isLetterOrDigit() }

    private fun minutes(time: String): Int {
        val parts = time.split(':')
        val hours = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val minutes = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return hours * 60 + minutes
    }
}

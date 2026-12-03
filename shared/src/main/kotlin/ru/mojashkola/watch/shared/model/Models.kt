package ru.mojashkola.watch.shared.model

/**
 * Один урок в дне.
 *
 * @param index порядковый номер урока (1..N), нужен для склейки данных из разных источников
 * @param grade оценка за урок, если она есть: «5», «4/5», «зачёт». Показывается выделенно.
 * @param source откуда пришли данные: "screen", "notification", "api", "manual"
 */
data class Lesson(
    val index: Int = 0,
    val start: String = "",
    val end: String = "",
    val subject: String = "",
    val room: String = "",
    val teacher: String = "",
    val homework: String = "",
    val homeworkDue: String = "",
    val grade: String = "",
    /** Контрольная работа: «Контрольная работа», «Диктант», «Зачёт». */
    val control: String = "",
    val source: String = ""
) {
    val timeLabel: String
        get() = when {
            start.isBlank() && end.isBlank() -> ""
            end.isBlank() -> start
            else -> "$start–$end"
        }

    val hasHomework: Boolean
        get() = homework.isNotBlank()

    val hasGrade: Boolean
        get() = grade.isNotBlank()

    val hasControl: Boolean
        get() = control.isNotBlank()
}

/** Учебный день. Ключ в [SchoolData.days] — ISO-дата, например 2026-11-30. */
data class SchoolDay(
    val date: String = "",
    val lessons: List<Lesson> = emptyList(),
    val updatedAt: Long = 0L
) {
    val hasHomework: Boolean
        get() = lessons.any { it.hasHomework }

    /** Сколько уроков несут хоть какие-то данные из дневника (ДЗ, оценка, контрольная). */
    val withData: Int
        get() = lessons.count { it.hasHomework || it.hasGrade || it.hasControl }
}

/** Всё, что приложение знает о школьнике. Это же и есть payload для часов. */
data class SchoolData(
    val student: String = "",
    val className: String = "",
    val days: Map<String, SchoolDay> = emptyMap(),
    val updatedAt: Long = 0L,
    val source: String = ""
) {
    fun day(date: String): SchoolDay? = days[date]

    fun isEmpty(): Boolean = days.values.none { it.lessons.isNotEmpty() }
}

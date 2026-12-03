package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay

/**
 * Снимки одного и того же дня из дневника.
 *
 * Экран «Расписание» знает время, кабинет и домашку, экран «Оценки» — только
 * оценки. Второй снимок не должен затирать первый: иначе кнопке «Сверить
 * с «Моей школой»» будет нечего подставлять в ручное расписание.
 */
object DiarySnapshot {

    fun merge(previous: SchoolDay?, fresh: SchoolDay): SchoolDay {
        if (previous == null || previous.lessons.isEmpty()) return fresh

        val used = HashSet<Int>()
        val lessons = fresh.lessons.map { lesson ->
            val index = previous.lessons.indices.firstOrNull { i ->
                i !in used && sameLesson(previous.lessons[i], lesson)
            }
            if (index == null) {
                lesson
            } else {
                used += index
                val old = previous.lessons[index]
                lesson.copy(
                    start = lesson.start.ifBlank { old.start },
                    end = lesson.end.ifBlank { old.end },
                    subject = lesson.subject.ifBlank { old.subject },
                    room = lesson.room.ifBlank { old.room },
                    teacher = lesson.teacher.ifBlank { old.teacher },
                    homework = lesson.homework.ifBlank { old.homework },
                    homeworkDue = lesson.homeworkDue.ifBlank { old.homeworkDue },
                    // Оценка новее: на экране оценок могла появиться новая.
                    grade = lesson.grade.ifBlank { old.grade },
                    control = lesson.control.ifBlank { old.control }
                )
            }
        }.toMutableList()

        // Урок, которого в новом снимке нет, остаётся: экран мог быть прокручен
        // не целиком, а экран оценок вообще показывает не все уроки.
        previous.lessons.forEachIndexed { i, old ->
            if (i in used) return@forEachIndexed
            if (lessons.none { sameLesson(it, old) }) lessons.add(old)
        }

        return fresh.copy(
            lessons = lessons.sortedBy { it.index },
            updatedAt = maxOf(previous.updatedAt, fresh.updatedAt)
        )
    }

    /**
     * Один и тот же урок в двух снимках.
     *
     * Время решает, когда оно есть у обоих. Без времени (экран «Оценки»)
     * сравниваем предмет по тем же правилам, что и сверка: иначе оценка
     * «История» попадала на «Иностранный язык» — у названий много общих букв.
     */
    private fun sameLesson(a: Lesson, b: Lesson): Boolean {
        if (a.start.isNotBlank() && b.start.isNotBlank()) {
            return a.start == b.start && a.end == b.end
        }
        if (a.subject.isBlank() || b.subject.isBlank()) {
            return a.index > 0 && a.index == b.index
        }
        return ScheduleMatcher.similar(a.subject, b.subject)
    }
}

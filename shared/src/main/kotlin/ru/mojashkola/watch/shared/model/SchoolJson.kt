package ru.mojashkola.watch.shared.model

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import ru.mojashkola.watch.shared.parse.HomeworkText

/** Единый формат обмена телефон <-> часы. Никаких зависимостей, кроме Gson. */
object SchoolJson {

    private val gson: Gson = GsonBuilder()
        .serializeNulls()
        .disableHtmlEscaping()
        .create()

    fun encode(data: SchoolData): String = gson.toJson(data)

    fun decode(raw: String?): SchoolData? {
        if (raw.isNullOrBlank()) return null
        return runCatching { gson.fromJson(raw, SchoolData::class.java) }
            .getOrNull()
            ?.let { normalise(it) }
    }

    fun encodeDay(day: SchoolDay): String = gson.toJson(day)

    fun decodeDay(raw: String?): SchoolDay? {
        if (raw.isNullOrBlank()) return null
        return runCatching { gson.fromJson(raw, SchoolDay::class.java) }.getOrNull()
    }

    /**
     * Gson умеет отдавать null в поля со значением по умолчанию, если в JSON был явный null.
     * Здесь приводим результат к безопасному виду, чтобы UI не падал на null-строках.
     */
    private fun normalise(data: SchoolData): SchoolData {
        val days = data.days
            ?.mapValues { (date, day) ->
                val lessons = day.lessons
                    ?.mapIndexed { i, l ->
                        Lesson(
                            index = l.index.takeIf { it > 0 } ?: (i + 1),
                            start = l.start.orEmpty(),
                            end = l.end.orEmpty(),
                            subject = l.subject.orEmpty(),
                            room = l.room.orEmpty(),
                            teacher = l.teacher.orEmpty(),
                            homework = HomeworkText.clean(l.homework.orEmpty()),
                            homeworkDue = l.homeworkDue.orEmpty(),
                            grade = l.grade.orEmpty(),
                            control = l.control.orEmpty(),
                            source = l.source.orEmpty()
                        )
                    }
                    .orEmpty()
                SchoolDay(
                    date = day.date.takeIf { it.isNotBlank() } ?: date,
                    lessons = lessons.sortedBy { it.index },
                    updatedAt = day.updatedAt
                )
            }
            .orEmpty()

        return SchoolData(
            student = data.student.orEmpty(),
            className = data.className.orEmpty(),
            days = days,
            updatedAt = data.updatedAt,
            source = data.source.orEmpty()
        )
    }
}

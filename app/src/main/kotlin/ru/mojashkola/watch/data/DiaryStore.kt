package ru.mojashkola.watch.data

import android.content.Context
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.model.SchoolJson
import ru.mojashkola.watch.shared.parse.DiarySnapshot
import java.time.LocalDate

/**
 * Последнее прочтение дневника «Моей школы» — до того, как оно смешалось
 * с ручным расписанием.
 *
 * Нужно кнопке «Сверить с «Моей школой»»: она заново сравнивает уроки
 * по символам и подставляет домашку, даже если ручной день уже сохранён.
 * Хранится отдельно от [SchoolStore], поэтому на часы не отправляется.
 */
object DiaryStore {

    private const val PREFS = "school_diary_v1"
    private const val KEY_DATA = "data"

    /** Старые прочтения не копим: нужны последние две недели. */
    private const val KEEP_DAYS = 14L

    fun save(context: Context, day: SchoolDay) {
        if (day.lessons.isEmpty()) return
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = SchoolJson.decode(prefs.getString(KEY_DATA, null)) ?: SchoolData()
        val oldest = LocalDate.now().minusDays(KEEP_DAYS).toString()
        // Экран «Оценки» приходит без времени и домашки. Нельзя затирать им
        // полный снимок расписания: иначе «Сверить» потеряет ДЗ и кабинеты.
        val merged = DiarySnapshot.merge(data.days[day.date], day)
        val days = data.days.filterKeys { it >= oldest } + (day.date to merged)
        prefs.edit()
            .putString(
                KEY_DATA,
                SchoolJson.encode(data.copy(days = days, updatedAt = System.currentTimeMillis()))
            )
            .apply()
    }

    fun day(context: Context, date: String): SchoolDay? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = SchoolJson.decode(prefs.getString(KEY_DATA, null)) ?: return null
        return data.days[date]
    }
}

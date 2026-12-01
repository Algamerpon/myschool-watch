package ru.mojashkola.watch.shared.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Dates {

    private val ru = Locale.forLanguageTag("ru")
    private val human = DateTimeFormatter.ofPattern("d MMMM, EEEE", ru)
    private val short = DateTimeFormatter.ofPattern("d MMM", ru)

    fun todayIso(): String = LocalDate.now().toString()

    fun tomorrowIso(): String = LocalDate.now().plusDays(1).toString()

    fun human(iso: String): String = runCatching {
        LocalDate.parse(iso).format(human)
    }.getOrElse { iso }

    fun short(iso: String): String = runCatching {
        LocalDate.parse(iso).format(short)
    }.getOrElse { iso }

    fun isToday(iso: String): Boolean = iso == todayIso()

    fun shift(iso: String, days: Long): String = runCatching {
        LocalDate.parse(iso).plusDays(days).toString()
    }.getOrElse { iso }
}

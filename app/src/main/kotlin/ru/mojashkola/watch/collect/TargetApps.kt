package ru.mojashkola.watch.collect

import android.content.Context

/**
 * Список приложений, экран и уведомления которых мы разбираем.
 *
 * Если в вашей школе «Моя школа» установлена под другим package name — добавьте его
 * через настройки (кнопка «Добавить приложение» на главном экране) или прямо здесь.
 */
object TargetApps {

    const val PRIMARY = "ru.mes.dnevnik.fgis"

    val webUrl: String = "https://myschool.edu.ru"

    private val defaults = listOf(
        PRIMARY,
        "ru.mes.dnevnik.fgis.debug",
        "ru.mes.dnevnik",
        "ru.mes.dnevnik.fgis.app"
    )

    private const val PREFS = "target_apps"
    private const val KEY_EXTRA = "extra_packages"

    fun packages(context: Context): Set<String> {
        val extra = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_EXTRA, emptySet())
            .orEmpty()
        return defaults.toSet() + extra
    }

    fun matches(context: Context, pkg: String?): Boolean =
        pkg != null && packages(context).contains(pkg)

    fun add(context: Context, pkg: String): Boolean {
        val clean = pkg.trim()
        if (clean.isEmpty() || !clean.contains('.')) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_EXTRA, emptySet()).orEmpty()
        prefs.edit().putStringSet(KEY_EXTRA, current + clean).apply()
        return true
    }

    fun extras(context: Context): List<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_EXTRA, emptySet())
            .orEmpty()
            .sorted()

    fun isKnown(pkg: String): Boolean = defaults.contains(pkg)
}

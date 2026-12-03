package ru.mojashkola.watch.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Настройки интерфейса телефона.
 *
 * Повторяют настройки часов: тема, видимость блоков и четыре цвета
 * (интерфейс, оценки, домашка, номера уроков). Хранятся отдельно от часов —
 * каждое устройство помнит свой вид.
 */
object PhoneSettings {

    enum class Theme { DARK, LIGHT }

    enum class ColorTarget { ACCENT, GRADE, HOMEWORK, CONTROL, NUMBER }

    data class Settings(
        val theme: Theme = Theme.DARK,
        val showHomework: Boolean = true,
        val showGrades: Boolean = true,
        val showRoom: Boolean = true,
        /** null — цвет берётся из темы. */
        val accentColor: Int? = null,
        val gradeColor: Int? = null,
        val homeworkColor: Int? = null,
        val controlColor: Int? = null,
        val numberColor: Int? = null
    ) {
        fun colorFor(target: ColorTarget): Int? = when (target) {
            ColorTarget.ACCENT -> accentColor
            ColorTarget.GRADE -> gradeColor
            ColorTarget.HOMEWORK -> homeworkColor
            ColorTarget.CONTROL -> controlColor
            ColorTarget.NUMBER -> numberColor
        }

        fun withColor(target: ColorTarget, argb: Int?): Settings = when (target) {
            ColorTarget.ACCENT -> copy(accentColor = argb)
            ColorTarget.GRADE -> copy(gradeColor = argb)
            ColorTarget.HOMEWORK -> copy(homeworkColor = argb)
            ColorTarget.CONTROL -> copy(controlColor = argb)
            ColorTarget.NUMBER -> copy(numberColor = argb)
        }
    }

    private const val PREFS = "phone_settings_v1"
    private const val KEY_THEME = "theme"
    private const val KEY_HOMEWORK = "show_homework"
    private const val KEY_GRADES = "show_grades"
    private const val KEY_ROOM = "show_room"
    private const val KEY_ACCENT_COLOR = "accent_color"
    private const val KEY_GRADE_COLOR = "grade_color"
    private const val KEY_HOMEWORK_COLOR = "homework_color"
    private const val KEY_CONTROL_COLOR = "control_color"
    private const val KEY_NUMBER_COLOR = "number_color"

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    @Volatile
    private var initialised = false

    fun init(context: Context) {
        if (initialised) return
        synchronized(this) {
            if (initialised) return
            val prefs = prefs(context)
            _settings.value = Settings(
                theme = if (prefs.getString(KEY_THEME, "dark") == "light") {
                    Theme.LIGHT
                } else {
                    Theme.DARK
                },
                showHomework = prefs.getBoolean(KEY_HOMEWORK, true),
                showGrades = prefs.getBoolean(KEY_GRADES, true),
                showRoom = prefs.getBoolean(KEY_ROOM, true),
                accentColor = prefs.getInt(KEY_ACCENT_COLOR, 0).takeIf { it != 0 },
                gradeColor = prefs.getInt(KEY_GRADE_COLOR, 0).takeIf { it != 0 },
                homeworkColor = prefs.getInt(KEY_HOMEWORK_COLOR, 0).takeIf { it != 0 },
                controlColor = prefs.getInt(KEY_CONTROL_COLOR, 0).takeIf { it != 0 },
                numberColor = prefs.getInt(KEY_NUMBER_COLOR, 0).takeIf { it != 0 }
            )
            initialised = true
        }
    }

    fun update(context: Context, settings: Settings) {
        prefs(context).edit()
            .putString(KEY_THEME, if (settings.theme == Theme.LIGHT) "light" else "dark")
            .putBoolean(KEY_HOMEWORK, settings.showHomework)
            .putBoolean(KEY_GRADES, settings.showGrades)
            .putBoolean(KEY_ROOM, settings.showRoom)
            .putInt(KEY_ACCENT_COLOR, settings.accentColor ?: 0)
            .putInt(KEY_GRADE_COLOR, settings.gradeColor ?: 0)
            .putInt(KEY_HOMEWORK_COLOR, settings.homeworkColor ?: 0)
            .putInt(KEY_CONTROL_COLOR, settings.controlColor ?: 0)
            .putInt(KEY_NUMBER_COLOR, settings.numberColor ?: 0)
            .apply()
        _settings.value = settings
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

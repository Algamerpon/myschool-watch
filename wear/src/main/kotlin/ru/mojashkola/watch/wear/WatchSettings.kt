package ru.mojashkola.watch.wear

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Настройки экрана часов. Хранятся в SharedPreferences и переживают перезапуск.
 *
 * Тема и видимость блоков применяются сразу: экран подписан на [settings],
 * поэтому перерисовывается без перезапуска приложения.
 */
object WatchSettings {

    enum class Theme { DARK, LIGHT }

    /** Что именно перекрашиваем. */
    enum class ColorTarget { ACCENT, GRADE, HOMEWORK, CONTROL, NUMBER }

    /**
     * Форма экрана.
     *
     * AUTO — как определила система (`Configuration.isScreenRound`).
     * ROUND/SQUARE — принудительно, если автоопределение на конкретных часах
     * врёт или интерфейс удобнее видеть другим.
     */
    enum class DisplayShape { AUTO, ROUND, SQUARE }

    data class Settings(
        val theme: Theme = Theme.DARK,
        val showHomework: Boolean = true,
        val showGrades: Boolean = true,
        val showRoom: Boolean = true,
        val bezelHaptics: Boolean = true,
        val displayShape: DisplayShape = DisplayShape.AUTO,
        /** Приходили ли события вращения рамки: значит, безель на часах есть. */
        val bezelSeen: Boolean = false,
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

    private const val PREFS = "watch_settings_v1"
    private const val KEY_THEME = "theme"
    private const val KEY_HOMEWORK = "show_homework"
    private const val KEY_GRADES = "show_grades"
    private const val KEY_ROOM = "show_room"
    private const val KEY_HAPTICS = "bezel_haptics"
    private const val KEY_BEZEL_SEEN = "bezel_seen"
    private const val KEY_DISPLAY_SHAPE = "display_shape"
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
                bezelHaptics = prefs.getBoolean(KEY_HAPTICS, true),
                bezelSeen = prefs.getBoolean(KEY_BEZEL_SEEN, deviceHasBezelByModel()),
                displayShape = runCatching {
                    DisplayShape.valueOf(prefs.getString(KEY_DISPLAY_SHAPE, null) ?: "")
                }.getOrDefault(DisplayShape.AUTO),
                // 0 — «свой цвет не выбран», берём оттенок из темы.
                accentColor = prefs.getInt(KEY_ACCENT_COLOR, 0).takeIf { it != 0 },
                gradeColor = prefs.getInt(KEY_GRADE_COLOR, 0).takeIf { it != 0 },
                homeworkColor = prefs.getInt(KEY_HOMEWORK_COLOR, 0).takeIf { it != 0 },
                controlColor = prefs.getInt(KEY_CONTROL_COLOR, 0).takeIf { it != 0 },
                numberColor = prefs.getInt(KEY_NUMBER_COLOR, 0).takeIf { it != 0 }
            )
            // Модель опознали — сразу фиксируем, чтобы пункт не пропал при
            // следующем запуске на часах, где рамку ещё не крутили.
            if (_settings.value.bezelSeen && !prefs.contains(KEY_BEZEL_SEEN)) {
                prefs.edit().putBoolean(KEY_BEZEL_SEEN, true).apply()
            }
            initialised = true
        }
    }

    /**
     * Есть ли вращающаяся рамка у этой модели часов.
     *
     * API для такого вопроса в Wear OS нет. Список — только те модели, у которых
     * рамка точно есть (Classic-линейки Samsung); для остальных остаётся
     * определение по событию вращения.
     */
    private fun deviceHasBezelByModel(): Boolean {
        val model = Build.MODEL.uppercase()
        return model.startsWith("SM-L5") ||
            model.startsWith("SM-R88") ||
            model.startsWith("SM-R89") ||
            model.startsWith("SM-R95") ||
            model.startsWith("SM-R96")
    }

    /**
     * Отмечает, что на часах есть вращающаяся рамка.
     *
     * Публичного API «есть ли безель» в Wear OS нет, поэтому определяем по
     * факту: пришло событие поворота — рамка есть. На часах без безеля таких
     * событий не бывает, и пункт настроек не показывается.
     */
    fun markBezelSeen(context: Context) {
        if (_settings.value.bezelSeen) return
        update(context, _settings.value.copy(bezelSeen = true))
    }

    fun update(context: Context, settings: Settings) {
        prefs(context).edit()
            .putString(KEY_THEME, if (settings.theme == Theme.LIGHT) "light" else "dark")
            .putBoolean(KEY_HOMEWORK, settings.showHomework)
            .putBoolean(KEY_GRADES, settings.showGrades)
            .putBoolean(KEY_ROOM, settings.showRoom)
            .putBoolean(KEY_HAPTICS, settings.bezelHaptics)
            .putBoolean(KEY_BEZEL_SEEN, settings.bezelSeen)
            .putString(KEY_DISPLAY_SHAPE, settings.displayShape.name)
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

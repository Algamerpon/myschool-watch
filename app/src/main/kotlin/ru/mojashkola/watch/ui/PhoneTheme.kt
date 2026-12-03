package ru.mojashkola.watch.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Цвета телефона. Один в один с палитрой часов, чтобы оба приложения
 * выглядели как одно целое: та же тёмная/светлая основа, те же акценты,
 * те же цвета оценок, домашки и номеров уроков.
 */
@Immutable
data class PhonePalette(
    val isDark: Boolean,
    val background: Color,
    val card: Color,
    val cardBorder: Color,
    val pill: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val number: Color,
    val numberSoft: Color,
    val homework: Color,
    val homeworkSoft: Color,
    val grade: Color,
    val gradeSoft: Color,
    val control: Color,
    val controlSoft: Color,
    val switchOff: Color,
    val switchKnob: Color
)

fun paletteFor(settings: PhoneSettings.Settings): PhonePalette {
    val base = basePalette(settings.theme)
    val accent = settings.accentColor?.let { Color(it) }
    val grade = settings.gradeColor?.let { Color(it) }
    val homework = settings.homeworkColor?.let { Color(it) }
    val control = settings.controlColor?.let { Color(it) }
    val number = settings.numberColor?.let { Color(it) }

    return base.copy(
        accent = accent ?: base.accent,
        accentSoft = accent?.let { base.tint(it) } ?: base.accentSoft,
        onAccent = accent?.let {
            if (it.luminance() > 0.45f) Color(0xFF04121C) else Color.White
        } ?: base.onAccent,
        number = number ?: base.number,
        numberSoft = number?.let { base.tint(it) } ?: base.numberSoft,
        grade = grade ?: base.grade,
        gradeSoft = grade?.let { base.tint(it) } ?: base.gradeSoft,
        control = control ?: base.control,
        controlSoft = control?.let { base.tint(it) } ?: base.controlSoft,
        homework = homework ?: base.homework,
        homeworkSoft = homework?.let { base.tint(it) } ?: base.homeworkSoft
    )
}

private fun PhonePalette.tint(color: Color): Color =
    color.copy(alpha = if (isDark) 0.20f else 0.14f)

private fun basePalette(theme: PhoneSettings.Theme): PhonePalette = when (theme) {
    PhoneSettings.Theme.DARK -> PhonePalette(
        isDark = true,
        background = Color(0xFF07080B),
        card = Color(0xFF15171E),
        cardBorder = Color(0xFF242833),
        pill = Color(0xFF1C1F28),
        primary = Color(0xFFF7F8FA),
        secondary = Color(0xFF9AA1AD),
        accent = Color(0xFF58C4FF),
        accentSoft = Color(0xFF142C3D),
        onAccent = Color(0xFF04121C),
        number = Color(0xFF58C4FF),
        numberSoft = Color(0xFF142C3D),
        homework = Color(0xFFFFC85C),
        homeworkSoft = Color(0xFF33290F),
        grade = Color(0xFF68E08C),
        gradeSoft = Color(0xFF12291A),
        control = Color(0xFFFF5C5C),
        controlSoft = Color(0xFF3B1B1B),
        switchOff = Color(0xFF2A2E39),
        switchKnob = Color(0xFF8B93A1)
    )

    PhoneSettings.Theme.LIGHT -> PhonePalette(
        isDark = false,
        background = Color(0xFFF2F4F8),
        card = Color(0xFFFFFFFF),
        cardBorder = Color(0xFFE1E6EF),
        pill = Color(0xFFE7ECF4),
        primary = Color(0xFF11141A),
        secondary = Color(0xFF616978),
        accent = Color(0xFF0A6FC2),
        accentSoft = Color(0xFFDCEBFA),
        onAccent = Color(0xFFFFFFFF),
        number = Color(0xFF0A6FC2),
        numberSoft = Color(0xFFDCEBFA),
        homework = Color(0xFF9A6200),
        homeworkSoft = Color(0xFFFDF0D5),
        grade = Color(0xFF15803D),
        gradeSoft = Color(0xFFDCF3E3),
        control = Color(0xFFD32F2F),
        controlSoft = Color(0xFFFBE3E3),
        switchOff = Color(0xFFCBD2DE),
        switchKnob = Color(0xFFFFFFFF)
    )
}

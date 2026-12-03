package ru.mojashkola.watch.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListState
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Text
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.update.AppUpdater
import ru.mojashkola.watch.shared.update.UpdateState
import ru.mojashkola.watch.shared.util.Dates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Экран часов.
 *
 * Два экрана: расписание (уроки + вход в настройки в конце списка) и сами настройки.
 * Круглый экран (Galaxy Watch, Pixel Watch) получает большие вертикальные поля,
 * квадратный (TicWatch, Oppo Watch) — плотные: на нём помещается больше уроков.
 *
 * Прокрутка безелем реализована через [onRotaryScrollEvent]: события поворота
 * безеля приходят в сфокусированный элемент, поэтому список получает фокус при
 * открытии. Без этого Samsung Galaxy Watch не реагирует на вращение рамки.
 */
/** Экраны приложения: расписание, настройки и выбор цвета. */
private enum class Page { SCHEDULE, SETTINGS, ACCENT_COLOR, GRADE_COLOR, HOMEWORK_COLOR, CONTROL_COLOR, NUMBER_COLOR }

private fun pageFor(target: WatchSettings.ColorTarget): Page = when (target) {
    WatchSettings.ColorTarget.ACCENT -> Page.ACCENT_COLOR
    WatchSettings.ColorTarget.GRADE -> Page.GRADE_COLOR
    WatchSettings.ColorTarget.HOMEWORK -> Page.HOMEWORK_COLOR
    WatchSettings.ColorTarget.CONTROL -> Page.CONTROL_COLOR
    WatchSettings.ColorTarget.NUMBER -> Page.NUMBER_COLOR
}

private fun colorTitle(target: WatchSettings.ColorTarget): String = when (target) {
    WatchSettings.ColorTarget.ACCENT -> "Цвет интерфейса"
    WatchSettings.ColorTarget.GRADE -> "Цвет оценок"
    WatchSettings.ColorTarget.HOMEWORK -> "Цвет домашки"
    WatchSettings.ColorTarget.CONTROL -> "Цвет контрольных работ"
    WatchSettings.ColorTarget.NUMBER -> "Цвет номеров"
}

private fun WatchPalette.colorOf(target: WatchSettings.ColorTarget): Color = when (target) {
    WatchSettings.ColorTarget.ACCENT -> accent
    WatchSettings.ColorTarget.GRADE -> grade
    WatchSettings.ColorTarget.HOMEWORK -> homework
    WatchSettings.ColorTarget.CONTROL -> control
    WatchSettings.ColorTarget.NUMBER -> number
}

@Composable
fun WearScreen(
    data: SchoolData,
    savedAt: Long,
    isRound: Boolean,
    settings: WatchSettings.Settings,
    updateState: UpdateState,
    onSettingsChange: (WatchSettings.Settings) -> Unit,
    onRefresh: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    val palette = paletteFor(settings)
    // Форма экрана: автоопределение системы или выбор в настройках часов.
    val round = when (settings.displayShape) {
        WatchSettings.DisplayShape.AUTO -> isRound
        WatchSettings.DisplayShape.ROUND -> true
        WatchSettings.DisplayShape.SQUARE -> false
    }
    var pageName by rememberSaveable { mutableStateOf(Page.SCHEDULE.name) }
    val page = Page.valueOf(pageName)

    BackHandler(enabled = page != Page.SCHEDULE) {
        pageName = if (page == Page.SETTINGS) Page.SCHEDULE.name else Page.SETTINGS.name
    }

    when (page) {
        Page.SCHEDULE -> ScheduleScreen(
            data = data,
            savedAt = savedAt,
            isRound = round,
            palette = palette,
            settings = settings,
            updateState = updateState,
            onRefresh = onRefresh,
            onCheckUpdate = onCheckUpdate,
            onDownloadUpdate = onDownloadUpdate,
            onInstallUpdate = onInstallUpdate,
            onOpenSettings = { pageName = Page.SETTINGS.name }
        )

        Page.SETTINGS -> SettingsScreen(
            palette = palette,
            isRound = round,
            detectedRound = isRound,
            settings = settings,
            savedAt = savedAt,
            updateState = updateState,
            onSettingsChange = onSettingsChange,
            onRefresh = onRefresh,
            onCheckUpdate = onCheckUpdate,
            onDownloadUpdate = onDownloadUpdate,
            onInstallUpdate = onInstallUpdate,
            onOpenColor = { target -> pageName = pageFor(target).name },
            onBack = { pageName = Page.SCHEDULE.name }
        )

        else -> {
            val target = when (page) {
                Page.ACCENT_COLOR -> WatchSettings.ColorTarget.ACCENT
                Page.HOMEWORK_COLOR -> WatchSettings.ColorTarget.HOMEWORK
                Page.CONTROL_COLOR -> WatchSettings.ColorTarget.CONTROL
                Page.NUMBER_COLOR -> WatchSettings.ColorTarget.NUMBER
                else -> WatchSettings.ColorTarget.GRADE
            }
            ColorPickerScreen(
                title = colorTitle(target),
                initial = palette.colorOf(target),
                palette = palette,
                isRound = round,
                haptics = settings.bezelHaptics,
                onApply = { argb ->
                    onSettingsChange(settings.withColor(target, argb))
                    pageName = Page.SETTINGS.name
                },
                onBack = { pageName = Page.SETTINGS.name }
            )
        }
    }
}

@Composable
private fun ScheduleScreen(
    data: SchoolData,
    savedAt: Long,
    isRound: Boolean,
    palette: WatchPalette,
    settings: WatchSettings.Settings,
    updateState: UpdateState,
    onRefresh: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val today = Dates.todayIso()
    val shown = pickDay(data, today)
    val listState = rememberScalingLazyListState()
    val rotary = rotaryScrollable(listState, settings.bezelHaptics)

    // При открытии и при смене дня возвращаемся к началу списка.
    LaunchedEffect(shown?.first) {
        runCatching { listState.scrollToItem(0) }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        ScreenGlow(palette)

        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().then(rotary),
            state = listState,
            contentPadding = PaddingValues(
                horizontal = if (isRound) 12.dp else 10.dp,
                vertical = if (isRound) 26.dp else 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isRound) 6.dp else 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                DayHeader(data = data, shown = shown, today = today, palette = palette)
            }

            val lessons = shown?.second?.lessons.orEmpty()
            if (lessons.isEmpty()) {
                item {
                    EmptyCard(palette = palette, onRefresh = onRefresh)
                }
            } else {
                items(lessons, key = { it.index }) { lesson ->
                    LessonCard(lesson = lesson, palette = palette, settings = settings)
                }
            }

            if (updateState is UpdateState.Available ||
                updateState is UpdateState.Downloading ||
                updateState is UpdateState.Ready ||
                updateState is UpdateState.Failed
            ) {
                item {
                    UpdateCard(
                        state = updateState,
                        palette = palette,
                        onCheck = onCheckUpdate,
                        onDownload = onDownloadUpdate,
                        onInstall = onInstallUpdate
                    )
                }
            }

            item {
                SettingsEntry(palette = palette, onClick = onOpenSettings)
            }

            item {
                RefreshPill(palette = palette, savedAt = savedAt, onClick = onRefresh)
            }
        }
    }
}

@Composable
private fun ScreenGlow(palette: WatchPalette) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to palette.glow.copy(alpha = if (palette.isDark) 0.55f else 0.85f),
                    0.30f to Color.Transparent
                )
            )
    )
}

@Composable
private fun DayHeader(data: SchoolData, shown: Pair<String, SchoolDay>?, today: String, palette: WatchPalette) {
    val iso = shown?.first ?: today
    val parts = Dates.human(iso).split(", ", limit = 2)
    val date = parts.getOrNull(0).orEmpty()
    val weekday = parts.getOrNull(1)
        ?.replaceFirstChar { it.uppercase() }
        .orEmpty()
    val lessonsCount = shown?.second?.lessons.orEmpty().size

    val subtitle = listOfNotNull(
        weekday.takeIf { it.isNotBlank() },
        data.className.takeIf { it.isNotBlank() },
        lessonsCount.takeIf { it > 0 }?.let { "$it ${lessonsWord(it)}" }
    ).joinToString(" · ")

    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(palette.accent)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = when {
                    shown == null || shown.first == today -> "СЕГОДНЯ"
                    shown.first > today -> "БЛИЖАЙШИЙ ДЕНЬ"
                    else -> "ОТКРЫТЫЙ ДЕНЬ"
                },
                color = palette.accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = date.ifBlank { Dates.human(today) },
            color = palette.primary,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                color = palette.secondary,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, palette: WatchPalette, settings: WatchSettings.Settings) {
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberBadge(index = lesson.index, palette = palette)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lesson.subject.ifBlank { "Урок" },
                    color = palette.primary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOf(
                    lesson.timeLabel,
                    lesson.room.takeIf { settings.showRoom && it.isNotBlank() }?.let { "каб. $it" }.orEmpty()
                ).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        color = palette.secondary,
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (settings.showGrades && lesson.hasGrade) {
                Spacer(Modifier.width(6.dp))
                GradeBadge(grade = lesson.grade, palette = palette)
            }
        }

        if (lesson.hasControl) {
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.controlSoft)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "КР",
                        color = palette.control,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = lesson.control,
                    modifier = Modifier.weight(1f),
                    color = palette.control,
                    fontSize = 10.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (settings.showHomework && lesson.hasHomework) {
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.homeworkSoft)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "ДЗ",
                        color = palette.homework,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = lesson.homework,
                    modifier = Modifier.weight(1f),
                    color = palette.homework,
                    fontSize = 10.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NumberBadge(index: Int, palette: WatchPalette) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(palette.numberSoft),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (index > 0) index.toString() else "•",
            color = palette.number,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GradeBadge(grade: String, palette: WatchPalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.gradeSoft)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = grade,
            color = palette.grade,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun EmptyCard(palette: WatchPalette, onRefresh: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .clickable(onClick = onRefresh)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Нет данных",
            color = palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Откройте дневник на телефоне и обновите",
            color = palette.secondary,
            fontSize = 9.5.sp,
            maxLines = 2
        )
    }
}

@Composable
internal fun SettingsEntry(palette: WatchPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Настройки",
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "›",
            color = palette.accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun RefreshPill(palette: WatchPalette, savedAt: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (savedAt > 0L) "Обновить · ${clockOf(savedAt)}" else "Обновить",
            color = palette.accent,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// --- Обновления -----------------------------------------------------------

@Composable
private fun UpdateCard(
    state: UpdateState,
    palette: WatchPalette,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.accentSoft)
            .border(1.dp, palette.accent, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (state) {
            is UpdateState.Available -> {
                Text(
                    text = "Обновление ${state.info.version}",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Скачать ${megabytes(state.info.apkSize)} на часы",
                    color = palette.secondary,
                    fontSize = 8.5.sp,
                    maxLines = 2
                )
                Spacer(Modifier.height(6.dp))
                WearButton("Скачать", palette, onDownload)
            }
            is UpdateState.Downloading -> {
                Text(
                    text = "Скачиваем ${state.info.version}…",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                DownloadProgress(state.downloaded, state.total, palette)
            }
            is UpdateState.Ready -> {
                Text(
                    text = "Обновление ${state.info.version} готово",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                WearButton("Установить", palette, onInstall)
            }
            is UpdateState.Failed -> {
                Text(
                    text = "Не удалось обновить",
                    color = palette.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = state.message,
                    color = palette.secondary,
                    fontSize = 8.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                WearButton("Повторить", palette, onCheck)
            }
            else -> Unit
        }
    }
}

@Composable
private fun UpdateSettings(
    state: UpdateState,
    palette: WatchPalette,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (state) {
            UpdateState.Idle -> {
                Text("Проверить обновления", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                WearButton("Проверить", palette, onCheck)
            }
            UpdateState.Checking -> {
                Text("Проверяем обновления…", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            is UpdateState.Available -> {
                Text("Доступна ${state.info.version}", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text("Скачать ${megabytes(state.info.apkSize)}", color = palette.secondary, fontSize = 8.5.sp)
                Spacer(Modifier.height(6.dp))
                WearButton("Скачать", palette, onDownload)
            }
            is UpdateState.Downloading -> {
                Text("Скачиваем ${state.info.version}…", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                DownloadProgress(state.downloaded, state.total, palette)
            }
            is UpdateState.Ready -> {
                Text("Версия ${state.info.version} скачана", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                WearButton("Установить", palette, onInstall)
            }
            is UpdateState.UpToDate -> {
                Text("Последняя версия", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text("Проверено только что", color = palette.secondary, fontSize = 8.5.sp)
                Spacer(Modifier.height(6.dp))
                WearButton("Проверить ещё", palette, onCheck)
            }
            is UpdateState.Failed -> {
                Text("Не удалось проверить", color = palette.primary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(state.message, color = palette.secondary, fontSize = 8.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                WearButton("Повторить", palette, onCheck)
            }
        }
    }
}

@Composable
private fun DownloadProgress(downloaded: Long, total: Long, palette: WatchPalette) {
    val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.pill)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(4.dp)
                .background(palette.accent)
        )
    }
    Spacer(Modifier.height(3.dp))
    Text(
        text = if (total > 0L) "${(fraction * 100).roundToInt()}%" else megabytes(downloaded),
        color = palette.secondary,
        fontSize = 8.sp
    )
}

@Composable
private fun WearButton(text: String, palette: WatchPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.accent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.onAccent, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun megabytes(bytes: Long): String {
    if (bytes <= 0L) return "APK"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.forLanguageTag("ru"), "%.1f МБ", mb)
}

@Composable
private fun SettingsScreen(
    palette: WatchPalette,
    isRound: Boolean,
    detectedRound: Boolean,
    settings: WatchSettings.Settings,
    savedAt: Long,
    updateState: UpdateState,
    onSettingsChange: (WatchSettings.Settings) -> Unit,
    onRefresh: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenColor: (WatchSettings.ColorTarget) -> Unit,
    onBack: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val rotary = rotaryScrollable(listState, settings.bezelHaptics)

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        ScreenGlow(palette)

        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().then(rotary),
            state = listState,
            contentPadding = PaddingValues(
                horizontal = if (isRound) 12.dp else 10.dp,
                vertical = if (isRound) 24.dp else 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isRound) 6.dp else 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.pill)
                            .clickable(onClick = onBack)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "‹",
                            color = palette.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Назад",
                            color = palette.primary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Настройки",
                        color = palette.primary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "крутите безель, чтобы листать",
                        color = palette.secondary,
                        fontSize = 9.sp
                    )
                }
            }

            item { SectionLabel(text = "ОФОРМЛЕНИЕ", palette = palette) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SegmentOption(
                        text = "Тёмная",
                        selected = settings.theme == WatchSettings.Theme.DARK,
                        palette = palette
                    ) { onSettingsChange(settings.copy(theme = WatchSettings.Theme.DARK)) }
                    SegmentOption(
                        text = "Светлая",
                        selected = settings.theme == WatchSettings.Theme.LIGHT,
                        palette = palette
                    ) { onSettingsChange(settings.copy(theme = WatchSettings.Theme.LIGHT)) }
                }
            }

            // Форма экрана: автоопределение система делает сама, но на части
            // моделей оно ошибается — тогда форму можно задать вручную.
            item { SectionLabel(text = "ЭКРАН", palette = palette) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentOption(
                        text = "Авто",
                        selected = settings.displayShape == WatchSettings.DisplayShape.AUTO,
                        palette = palette,
                        fontSize = 10.sp
                    ) { onSettingsChange(settings.copy(displayShape = WatchSettings.DisplayShape.AUTO)) }
                    SegmentOption(
                        text = "Круг",
                        selected = settings.displayShape == WatchSettings.DisplayShape.ROUND,
                        palette = palette,
                        fontSize = 10.sp
                    ) { onSettingsChange(settings.copy(displayShape = WatchSettings.DisplayShape.ROUND)) }
                    SegmentOption(
                        text = "Квадрат",
                        selected = settings.displayShape == WatchSettings.DisplayShape.SQUARE,
                        palette = palette,
                        fontSize = 10.sp
                    ) { onSettingsChange(settings.copy(displayShape = WatchSettings.DisplayShape.SQUARE)) }
                }
            }
            item {
                Text(
                    text = "Определён ${if (detectedRound) "круглый" else "квадратный"} экран",
                    color = palette.secondary,
                    fontSize = 8.5.sp
                )
            }

            item { SectionLabel(text = "НА ЭКРАНЕ", palette = palette) }
            item {
                SettingsToggle(
                    title = "Домашние задания",
                    checked = settings.showHomework,
                    palette = palette
                ) { onSettingsChange(settings.copy(showHomework = it)) }
            }
            item {
                SettingsToggle(
                    title = "Оценки",
                    checked = settings.showGrades,
                    palette = palette
                ) { onSettingsChange(settings.copy(showGrades = it)) }
            }
            item {
                SettingsToggle(
                    title = "Номер кабинета",
                    checked = settings.showRoom,
                    palette = palette
                ) { onSettingsChange(settings.copy(showRoom = it)) }
            }

            item { SectionLabel(text = "ЦВЕТА", palette = palette) }
            item {
                ColorRow(
                    title = "Интерфейс",
                    color = palette.accent,
                    custom = settings.accentColor != null,
                    palette = palette
                ) { onOpenColor(WatchSettings.ColorTarget.ACCENT) }
            }
            item {
                ColorRow(
                    title = "Оценки",
                    color = palette.grade,
                    custom = settings.gradeColor != null,
                    palette = palette
                ) { onOpenColor(WatchSettings.ColorTarget.GRADE) }
            }
            item {
                ColorRow(
                    title = "Домашние задания",
                    color = palette.homework,
                    custom = settings.homeworkColor != null,
                    palette = palette
                ) { onOpenColor(WatchSettings.ColorTarget.HOMEWORK) }
            }
            item {
                ColorRow(
                    title = "Контрольные работы",
                    color = palette.control,
                    custom = settings.controlColor != null,
                    palette = palette
                ) { onOpenColor(WatchSettings.ColorTarget.CONTROL) }
            }
            item {
                ColorRow(
                    title = "Номера уроков",
                    color = palette.number,
                    custom = settings.numberColor != null,
                    palette = palette
                ) { onOpenColor(WatchSettings.ColorTarget.NUMBER) }
            }

            // Пункт имеет смысл только на часах с вращающейся рамкой.
            if (settings.bezelSeen) {
                item { SectionLabel(text = "БЕЗЕЛЬ", palette = palette) }
                item {
                    SettingsToggle(
                        title = "Вибрация при прокрутке",
                        checked = settings.bezelHaptics,
                        palette = palette
                    ) { onSettingsChange(settings.copy(bezelHaptics = it)) }
                }
            }

            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.accentSoft)
                        .clickable(onClick = onRefresh)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (savedAt > 0L) "Обновить данные · ${clockOf(savedAt)}" else "Обновить данные",
                        color = palette.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            item { SectionLabel(text = "ОБНОВЛЕНИЕ", palette = palette) }
            item {
                UpdateSettings(
                    state = updateState,
                    palette = palette,
                    onCheck = onCheckUpdate,
                    onDownload = onDownloadUpdate,
                    onInstall = onInstallUpdate
                )
            }

            item {
                Text(
                    text = "Версия ${AppUpdater.currentVersion()} · Моя Школа:Часы",
                    color = palette.secondary,
                    fontSize = 8.5.sp
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, palette: WatchPalette) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 4.dp),
        color = palette.secondary,
        fontSize = 8.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp
    )
}

@Composable
private fun RowScope.SegmentOption(
    text: String,
    selected: Boolean,
    palette: WatchPalette,
    fontSize: TextUnit = 11.sp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .weight(1f)
            .clip(shape)
            .background(if (selected) palette.accentSoft else palette.pill)
            .border(1.dp, if (selected) palette.accent else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) palette.accent else palette.secondary,
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    palette: WatchPalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(8.dp))
        ToggleSwitch(checked = checked, palette = palette)
    }
}

@Composable
private fun ToggleSwitch(checked: Boolean, palette: WatchPalette) {
    val track by animateColorAsState(
        targetValue = if (checked) palette.accent else palette.switchOff,
        label = "switchTrack"
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        label = "switchKnob"
    )

    Box(
        modifier = Modifier
            .width(38.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(50))
            .background(track)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(16.dp)
                .clip(CircleShape)
                .background(if (checked) palette.onAccent else palette.switchKnob)
        )
    }
}

// --- Цвета: строка в настройках и экран выбора ---------------------------

@Composable
private fun ColorRow(
    title: String,
    color: Color,
    custom: Boolean,
    palette: WatchPalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, palette.cardBorder, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = if (custom) "свой" else "тема",
            color = palette.secondary,
            fontSize = 9.sp
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "›",
            color = palette.accent,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ColorPickerScreen(
    title: String,
    initial: Color,
    palette: WatchPalette,
    isRound: Boolean,
    haptics: Boolean,
    onApply: (Int?) -> Unit,
    onBack: () -> Unit
) {
    val start = remember {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) }
    }
    var hue by rememberSaveable { mutableStateOf(start[0]) }
    var saturation by rememberSaveable { mutableStateOf(start[1]) }
    var brightness by rememberSaveable { mutableStateOf(start[2]) }
    val selected = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness)))

    fun useColor(color: Color) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        brightness = hsv[2]
    }

    val listState = rememberScalingLazyListState()
    val rotary = rotaryScrollable(listState, haptics)

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        ScreenGlow(palette)

        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize().then(rotary),
            state = listState,
            contentPadding = PaddingValues(
                horizontal = if (isRound) 12.dp else 10.dp,
                vertical = if (isRound) 24.dp else 12.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isRound) 6.dp else 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.pill)
                            .clickable(onClick = onBack)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("‹", color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(5.dp))
                        Text("Назад", color = palette.primary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(title, color = palette.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("коснитесь круга", color = palette.secondary, fontSize = 9.sp)
                }
            }

            item {
                ColorWheel(
                    hue = hue,
                    saturation = saturation,
                    brightness = brightness,
                    modifier = Modifier.size(if (isRound) 132.dp else 116.dp)
                ) { h, s ->
                    hue = h
                    saturation = s
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "ЯРКОСТЬ",
                        color = palette.secondary,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                    ValueSlider(
                        value = brightness,
                        palette = palette,
                        onChange = { brightness = it }
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetColors.take(4).forEach { preset ->
                        PresetSwatch(
                            color = preset,
                            selected = preset.toArgb() == selected.toArgb(),
                            palette = palette
                        ) { useColor(preset) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presetColors.drop(4).forEach { preset ->
                        PresetSwatch(
                            color = preset,
                            selected = preset.toArgb() == selected.toArgb(),
                            palette = palette
                        ) { useColor(preset) }
                    }
                }
            }

            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(selected)
                            .border(1.dp, palette.cardBorder, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "R ${selected.red255()} · G ${selected.green255()} · B ${selected.blue255()}",
                        color = palette.secondary,
                        fontSize = 9.sp
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PickerButton(
                        text = "Сбросить",
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    ) { onApply(null) }
                    PickerButton(
                        text = "Готово",
                        highlighted = true,
                        palette = palette,
                        modifier = Modifier.weight(1f)
                    ) { onApply(selected.toArgb()) }
                }
            }
        }
    }
}

private val presetColors = listOf(
    Color(0xFFFF5C5C), Color(0xFFFF9F43), Color(0xFFFFD93D), Color(0xFF68E08C),
    Color(0xFF58C4FF), Color(0xFF7C6BFF), Color(0xFFFF6BD6), Color(0xFFF7F8FA)
)

/**
 * RGB-круг: угол — тон, расстояние от центра — насыщенность.
 * Яркость гасится затемнением и задаётся ползунком ниже.
 */
@Composable
private fun ColorWheel(
    hue: Float,
    saturation: Float,
    brightness: Float,
    modifier: Modifier = Modifier,
    onPick: (Float, Float) -> Unit
) {
    val hueColors = remember {
        (0..12).map { step ->
            Color(android.graphics.Color.HSVToColor(floatArrayOf((step * 30f) % 360f, 1f, 1f)))
        }
    }

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    pickHueSat(position, size.width.toFloat(), size.height.toFloat(), onPick)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        pickHueSat(position, size.width.toFloat(), size.height.toFloat(), onPick)
                    },
                    onDrag = { change, _ ->
                        pickHueSat(change.position, size.width.toFloat(), size.height.toFloat(), onPick)
                    }
                )
            }
    ) {
        val radius = min(size.width, size.height) / 2f
        drawCircle(
            brush = Brush.sweepGradient(hueColors, center),
            radius = radius,
            center = center
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White, Color.White.copy(alpha = 0f)),
                center = center,
                radius = radius
            ),
            radius = radius,
            center = center
        )
        if (brightness < 0.999f) {
            drawCircle(
                color = Color.Black.copy(alpha = (1f - brightness) * 0.85f),
                radius = radius,
                center = center
            )
        }

        val angle = Math.toRadians(hue.toDouble())
        val marker = Offset(
            x = center.x + cos(angle).toFloat() * saturation * radius,
            y = center.y + sin(angle).toFloat() * saturation * radius
        )
        drawCircle(color = Color.White, radius = 7.dp.toPx(), center = marker)
        drawCircle(
            color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))),
            radius = 4.5.dp.toPx(),
            center = marker
        )
    }
}

@Composable
private fun ValueSlider(
    value: Float,
    palette: WatchPalette,
    onChange: (Float) -> Unit
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    onChange((position.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        onChange((position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    },
                    onDrag = { change, _ ->
                        onChange((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                )
            }
    ) {
        val trackHeight = 8.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Color.Black, Color.White)),
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f)
        )
        val knob = 9.dp.toPx()
        val x = knob + value.coerceIn(0f, 1f) * (size.width - 2f * knob)
        drawCircle(color = palette.primary, radius = knob, center = Offset(x, size.height / 2f))
        drawCircle(color = palette.secondary, radius = knob - 3.dp.toPx(), center = Offset(x, size.height / 2f))
    }
}

@Composable
private fun PresetSwatch(
    color: Color,
    selected: Boolean,
    palette: WatchPalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.primary else palette.cardBorder,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun PickerButton(
    text: String,
    palette: WatchPalette,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) palette.accentSoft else palette.pill)
            .border(1.dp, if (highlighted) palette.accent else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (highlighted) palette.accent else palette.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Переводит точку касания в тон и насыщенность. */
private fun pickHueSat(
    position: Offset,
    width: Float,
    height: Float,
    onPick: (Float, Float) -> Unit
) {
    val radius = min(width, height) / 2f
    if (radius <= 0f) return
    val dx = position.x - width / 2f
    val dy = position.y - height / 2f
    val distance = sqrt(dx * dx + dy * dy)
    var hue = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
    if (hue < 0f) hue += 360f
    onPick(hue, (distance / radius).coerceIn(0f, 1f))
}

private fun Color.red255(): Int = (red * 255f).roundToInt()
private fun Color.green255(): Int = (green * 255f).roundToInt()
private fun Color.blue255(): Int = (blue * 255f).roundToInt()

/**
 * Прокрутка вращающимся безелем (Galaxy Watch Classic) и колесом мыши.
 *
 * События поворота получает только элемент с фокусом, поэтому список просит фокус
 * при открытии экрана. Каждые ~40 px поворота даём короткий тактильный отклик,
 * как в системных списках Samsung.
 */
@Composable
private fun rotaryScrollable(
    state: ScalingLazyListState,
    hapticsEnabled: Boolean
): Modifier {
    val focusRequester = remember { FocusRequester() }
    val haptics: HapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val smoothed = remember { RotarySmoother() }
    val accumulated = remember { FloatArray(1) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    return Modifier
        .onRotaryScrollEvent { event ->
            // Пришло вращение — на часах есть физическая рамка. Запоминаем это,
            // чтобы показать пункт «Вибрация при прокрутке» только тем, кому он нужен.
            if (event.verticalScrollPixels != 0f && !WatchSettings.settings.value.bezelSeen) {
                WatchSettings.markBezelSeen(context)
            }
            // Безель присылает резкие шаги. Копим их и проигрываем анимацией,
            // иначе список дёргается на каждый щелчок рамки.
            smoothed.add(event.verticalScrollPixels)
            smoothed.startIfIdle(scope, state)
            if (hapticsEnabled) {
                accumulated[0] += event.verticalScrollPixels
                if (abs(accumulated[0]) >= 40f) {
                    accumulated[0] = 0f
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            true
        }
        .focusRequester(focusRequester)
        .focusable()
}

/**
 * Сглаживает шаги безеля: копит пришедшие пиксели и проигрывает их
 * короткой линейной анимацией. Новая порция, пришедшая во время прокрутки,
 * докручивается следом, поэтому список не отстаёт и не дёргается.
 */
private class RotarySmoother {
    private var pending = 0f
    private var running = false

    private companion object {
        const val STEPS = 8
        const val FRAME_MS = 12L
    }

    fun add(delta: Float) {
        pending += delta
    }

    fun startIfIdle(scope: CoroutineScope, state: ScalingLazyListState) {
        if (running) return
        running = true
        scope.launch {
            try {
                while (pending != 0f) {
                    val delta = pending
                    pending = 0f
                    // Отдаём накопленное за 8 кадров с замедлением к концу:
                    // список трогается мягко и плавно останавливается.
                    var sent = 0f
                    for (step in 1..STEPS) {
                        val t = step.toFloat() / STEPS
                        val eased = 1f - (1f - t) * (1f - t)
                        val target = delta * eased
                        state.dispatchRawDelta(target - sent)
                        sent = target
                        delay(FRAME_MS)
                    }
                }
            } finally {
                running = false
            }
        }
    }
}

/** Время последней синхронизации: «10:35». */
private fun clockOf(millis: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(millis)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault("")

private fun lessonsWord(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod10 == 1 && mod100 != 11 -> "урок"
        mod10 in 2..4 && mod100 !in 12..14 -> "урока"
        else -> "уроков"
    }
}

/** Если на сегодня пусто (вечер, выходной) — показываем ближайший учебный день. */
private fun pickDay(data: SchoolData, today: String): Pair<String, SchoolDay>? {
    val todayDay = data.day(today)
    if (todayDay != null && todayDay.lessons.isNotEmpty()) return today to todayDay

    val next = data.days.toSortedMap()
        .entries
        .firstOrNull { it.key > today && it.value.lessons.isNotEmpty() }
    if (next != null) return next.key to next.value

    // Впереди пусто — показываем день, который последним открывали в дневнике,
    // а не «Нет данных» поверх уже прочитанного расписания.
    return data.days.toSortedMap()
        .entries
        .filter { it.value.lessons.isNotEmpty() }
        .maxByOrNull { it.value.updatedAt }
        ?.let { it.key to it.value }
}

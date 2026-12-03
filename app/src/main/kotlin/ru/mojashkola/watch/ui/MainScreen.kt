package ru.mojashkola.watch.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mojashkola.watch.collect.CollectorStatus
import ru.mojashkola.watch.collect.Diagnostics
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.parse.ManualScheduleParser
import ru.mojashkola.watch.shared.update.AppUpdater
import ru.mojashkola.watch.shared.update.UpdateState
import ru.mojashkola.watch.shared.util.Dates
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Экраны телефона: расписание, настройки и выбор цвета. */
private enum class Page {
    MAIN, SETTINGS, MANUAL, ACCENT_COLOR, GRADE_COLOR, HOMEWORK_COLOR, CONTROL_COLOR, NUMBER_COLOR
}

private fun pageFor(target: PhoneSettings.ColorTarget): Page = when (target) {
    PhoneSettings.ColorTarget.ACCENT -> Page.ACCENT_COLOR
    PhoneSettings.ColorTarget.GRADE -> Page.GRADE_COLOR
    PhoneSettings.ColorTarget.HOMEWORK -> Page.HOMEWORK_COLOR
    PhoneSettings.ColorTarget.CONTROL -> Page.CONTROL_COLOR
    PhoneSettings.ColorTarget.NUMBER -> Page.NUMBER_COLOR
}

private fun colorTitle(target: PhoneSettings.ColorTarget): String = when (target) {
    PhoneSettings.ColorTarget.ACCENT -> "Цвет интерфейса"
    PhoneSettings.ColorTarget.GRADE -> "Цвет оценок"
    PhoneSettings.ColorTarget.HOMEWORK -> "Цвет домашки"
    PhoneSettings.ColorTarget.CONTROL -> "Цвет контрольных работ"
    PhoneSettings.ColorTarget.NUMBER -> "Цвет номеров"
}

private fun PhonePalette.colorOf(target: PhoneSettings.ColorTarget): Color = when (target) {
    PhoneSettings.ColorTarget.ACCENT -> accent
    PhoneSettings.ColorTarget.GRADE -> grade
    PhoneSettings.ColorTarget.HOMEWORK -> homework
    PhoneSettings.ColorTarget.CONTROL -> control
    PhoneSettings.ColorTarget.NUMBER -> number
}

@Composable
fun MainScreen(
    data: SchoolData,
    lastSyncAt: Long,
    showDiagnostics: Boolean,
    onToggleDiagnostics: () -> Unit,
    status: CollectorStatus,
    message: String,
    settings: PhoneSettings.Settings,
    onSettingsChange: (PhoneSettings.Settings) -> Unit,
    onOpenJournal: () -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onShareDump: () -> Unit,
    onPushAgain: () -> Unit,
    onClear: () -> Unit,
    updateState: UpdateState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onSaveManualDay: (SchoolDay) -> Unit,
    onDeleteDay: (String) -> Unit,
    onVerifyDay: (SchoolDay) -> SchoolDay?
) {
    val palette = paletteFor(settings)
    var pageName by rememberSaveable { mutableStateOf(Page.MAIN.name) }
    var manualDate by rememberSaveable { mutableStateOf(Dates.todayIso()) }
    val page = Page.valueOf(pageName)

    BackHandler(enabled = page != Page.MAIN) {
        pageName = when (page) {
            Page.SETTINGS, Page.MANUAL -> Page.MAIN.name
            else -> Page.SETTINGS.name
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        when (page) {
            Page.MAIN -> MainPage(
                data = data,
                lastSyncAt = lastSyncAt,
                status = status,
                message = message,
                showDiagnostics = showDiagnostics,
                onToggleDiagnostics = onToggleDiagnostics,
                palette = palette,
                settings = settings,
                onOpenJournal = onOpenJournal,
                onGrantNotifications = onGrantNotifications,
                onGrantAccessibility = onGrantAccessibility,
                onShareDump = onShareDump,
                onPushAgain = onPushAgain,
                onClear = onClear,
                updateState = updateState,
                onCheckUpdate = onCheckUpdate,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate,
                onOpenSettings = { pageName = Page.SETTINGS.name },
                onOpenManual = { date ->
                    manualDate = date
                    pageName = Page.MANUAL.name
                }
            )

            Page.MANUAL -> ManualSchedulePage(
                data = data,
                initialDate = manualDate,
                palette = palette,
                onVerifyDay = onVerifyDay,
                onSave = { day ->
                    onSaveManualDay(day)
                    pageName = Page.MAIN.name
                },
                onDelete = { date ->
                    onDeleteDay(date)
                    pageName = Page.MAIN.name
                },
                onBack = { pageName = Page.MAIN.name }
            )

            Page.SETTINGS -> SettingsPage(
                palette = palette,
                settings = settings,
                updateState = updateState,
                onSettingsChange = onSettingsChange,
                onCheckUpdate = onCheckUpdate,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate,
                onOpenColor = { target -> pageName = pageFor(target).name },
                onBack = { pageName = Page.MAIN.name }
            )

            else -> {
                val target = when (page) {
                    Page.ACCENT_COLOR -> PhoneSettings.ColorTarget.ACCENT
                    Page.HOMEWORK_COLOR -> PhoneSettings.ColorTarget.HOMEWORK
                    Page.CONTROL_COLOR -> PhoneSettings.ColorTarget.CONTROL
                    Page.NUMBER_COLOR -> PhoneSettings.ColorTarget.NUMBER
                    else -> PhoneSettings.ColorTarget.GRADE
                }
                ColorPickerPage(
                    title = colorTitle(target),
                    initial = palette.colorOf(target),
                    palette = palette,
                    onApply = { argb ->
                        onSettingsChange(settings.withColor(target, argb))
                        pageName = Page.SETTINGS.name
                    },
                    onBack = { pageName = Page.SETTINGS.name }
                )
            }
        }
    }
}

// --- Расписание -----------------------------------------------------------

@Composable
private fun MainPage(
    data: SchoolData,
    lastSyncAt: Long,
    status: CollectorStatus,
    message: String,
    showDiagnostics: Boolean,
    onToggleDiagnostics: () -> Unit,
    palette: PhonePalette,
    settings: PhoneSettings.Settings,
    onOpenJournal: () -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onShareDump: () -> Unit,
    onPushAgain: () -> Unit,
    onClear: () -> Unit,
    updateState: UpdateState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenManual: (String) -> Unit
) {
    val today = Dates.todayIso()
    // Показываем день, который прочитан с экрана дневника последним, а не
    // всегда «сегодня»: иначе над уроками вчерашнего дня стоит сегодняшняя дата.
    val opened = data.days.values
        .filter { it.lessons.isNotEmpty() }
        .maxByOrNull { it.updatedAt }
    val shownDate = opened?.date ?: today
    val day = data.day(shownDate)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "МОЯ ШКОЛА → ЧАСЫ",
                        modifier = Modifier.weight(1f),
                        color = palette.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                    PillButton(text = "Настройки", palette = palette, onClick = onOpenSettings)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = Dates.human(shownDate),
                    color = palette.primary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                val subtitle = listOfNotNull(
                    data.className.takeIf { it.isNotBlank() },
                    day?.lessons?.size?.takeIf { it > 0 }?.let { "$it ${lessonsWord(it)}" }
                ).joinToString(" · ")
                Text(
                    text = subtitle.ifBlank { "расписание и домашние задания" },
                    color = palette.secondary,
                    fontSize = 12.sp
                )
            }
        }

        if (updateState is UpdateState.Available ||
            updateState is UpdateState.Downloading ||
            updateState is UpdateState.Ready ||
            updateState is UpdateState.Failed
        ) {
            item {
                UpdateBanner(
                    state = updateState,
                    palette = palette,
                    onCheck = onCheckUpdate,
                    onDownload = onDownloadUpdate,
                    onInstall = onInstallUpdate
                )
            }
        }

        item {
            Pane(palette = palette) {
                Text("Источники данных", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                PermissionRow(
                    title = "Уведомления «Моей школы»",
                    granted = status.notificationsGranted,
                    action = "Разрешить",
                    palette = palette,
                    onAction = onGrantNotifications
                )
                Spacer(Modifier.height(6.dp))
                PermissionRow(
                    title = "Чтение экрана дневника",
                    granted = status.accessibilityGranted,
                    action = "Включить",
                    palette = palette,
                    onAction = onGrantAccessibility
                )
                if (!status.journalInstalled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Приложение «Моя школа» не найдено — откроется веб-версия.",
                        color = palette.secondary,
                        fontSize = 11.sp
                    )
                }
            }
        }

        item {
            Pane(palette = palette) {
                Text("Как получить данные", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Откройте дневник и пролистайте расписание — текст прочитается сам. " +
                        "Пуши о новых ДЗ подхватываются в фоне.",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(text = "Открыть «Мою школу»", palette = palette, onClick = onOpenJournal)
                if (message.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(message, color = palette.accent, fontSize = 11.sp)
                }
            }
        }

        item {
            Pane(palette = palette) {
                Text("Расписание вручную", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Если дневник не читается, впишите уроки сами. Дата не даст " +
                        "перепутать дни, а домашка и оценки из дневника подтянутся " +
                        "к совпавшим урокам.",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    text = if (day != null && day.lessons.isNotEmpty()) {
                        "Изменить расписание на этот день"
                    } else {
                        "Заполнить расписание вручную"
                    },
                    palette = palette,
                    onClick = { onOpenManual(shownDate) }
                )
            }
        }

        if (day != null && day.lessons.isNotEmpty()) {
            item {
                Text(
                    text = if (Dates.isToday(shownDate)) "СЕГОДНЯ" else "ОТКРЫТЫЙ ДЕНЬ",
                    modifier = Modifier.padding(top = 4.dp),
                    color = palette.secondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp
                )
            }
            items(day.lessons, key = { it.index }) { lesson ->
                LessonCard(lesson = lesson, palette = palette, settings = settings)
            }
        } else {
            item {
                Pane(palette = palette) {
                    Text("Пока пусто", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "Откройте дневник на нужном дне — уроки появятся здесь и на часах.",
                        color = palette.secondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Pane(palette = palette) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Диагностика",
                        modifier = Modifier.weight(1f),
                        color = palette.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        formatTime(lastSyncAt),
                        color = palette.secondary,
                        fontSize = 10.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "Если уроки не появляются — посмотрите, что приложение видит на экране дневника.",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                GhostButton(
                    text = if (showDiagnostics) "Скрыть диагностику" else "Показать диагностику",
                    palette = palette,
                    onClick = onToggleDiagnostics
                )
                if (showDiagnostics) {
                    Spacer(Modifier.height(10.dp))
                    DiagnosticsBlock(data = data, palette = palette)
                }
                Spacer(Modifier.height(8.dp))
                GhostButton(text = "Отправить дамп экрана", palette = palette, onClick = onShareDump)
                Spacer(Modifier.height(8.dp))
                GhostButton(text = "Отправить данные на часы ещё раз", palette = palette, onClick = onPushAgain)
                Spacer(Modifier.height(8.dp))
                GhostButton(text = "Очистить данные", palette = palette, onClick = onClear)
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    action: String,
    palette: PhonePalette,
    onAction: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (granted) "✓" else "○",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (granted) palette.accent else palette.secondary
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 13.sp
        )
        if (granted) {
            Text("вкл", color = palette.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        } else {
            PillButton(text = action, palette = palette, onClick = onAction)
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, palette: PhonePalette, settings: PhoneSettings.Settings) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            NumberBadge(index = lesson.index, palette = palette)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lesson.subject.ifBlank { "Урок ${lesson.index}" },
                    color = palette.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = listOfNotNull(
                    lesson.timeLabel.takeIf { it.isNotBlank() },
                    lesson.room.takeIf { settings.showRoom && it.isNotBlank() }?.let { "каб. $it" }
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = palette.secondary, fontSize = 11.5.sp)
                }
            }
            if (settings.showGrades && lesson.hasGrade) {
                Spacer(Modifier.width(8.dp))
                GradeBadge(grade = lesson.grade, palette = palette)
            }
        }

        if (lesson.hasControl) {
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.controlSoft)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = lesson.control,
                    color = palette.control,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (settings.showHomework && lesson.hasHomework) {
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.homeworkSoft)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("ДЗ", color = palette.homework, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = lesson.homework,
                    modifier = Modifier.weight(1f),
                    color = palette.homework,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun NumberBadge(index: Int, palette: PhonePalette) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(palette.numberSoft),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (index > 0) index.toString() else "•",
            color = palette.number,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GradeBadge(grade: String, palette: PhonePalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.gradeSoft)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(grade, color = palette.grade, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun DiagnosticsBlock(data: SchoolData, palette: PhonePalette) {
    val report = remember(data) { Diagnostics.readStatusReport() }
    val context = LocalContext.current
    val dump = remember(data) { Diagnostics.read(context) }

    Column {
        Text(
            "Дней в базе: ${data.days.size} · источник: ${data.source.ifBlank { "—" }}",
            color = palette.primary,
            fontSize = 11.sp
        )
        Text(
            "Событий чтения экрана: ${report.events} · не нашлось уроков: ${report.emptyParses}",
            color = palette.primary,
            fontSize = 11.sp
        )
        Text(
            "Последний пакет: ${report.lastPackage.ifBlank { "—" }}",
            color = palette.secondary,
            fontSize = 10.sp
        )
        Text(
            "Последняя проблема: ${report.lastProblem.ifBlank { "—" }}",
            color = palette.secondary,
            fontSize = 10.sp
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (dump.isBlank()) {
                "Экран ещё не читался. Убедитесь, что включено «чтение экрана», откройте «Мою школу» и полистайте дневник."
            } else {
                "Разобрано из последнего экрана:"
            },
            color = palette.secondary,
            fontSize = 10.sp
        )
        if (data.days.isNotEmpty()) {
            Text(
                text = data.days.values
                    .flatMap { it.lessons }
                    .joinToString("\n") { l ->
                        val grade = if (l.grade.isBlank()) "" else "  [оценка ${l.grade}]"
                        "${l.index}. ${l.subject}  ${l.timeLabel}$grade"
                    },
                color = palette.primary,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            )
            Spacer(Modifier.height(8.dp))
        }
        if (dump.isNotBlank()) {
            Text(
                "Сырые строки экрана (первые 1200 символов):",
                color = palette.secondary,
                fontSize = 10.sp
            )
            Text(
                text = dump.take(1200),
                color = palette.primary,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

// --- Настройки ------------------------------------------------------------

@Composable
private fun ManualSchedulePage(
    data: SchoolData,
    initialDate: String,
    palette: PhonePalette,
    onSave: (SchoolDay) -> Unit,
    onDelete: (String) -> Unit,
    onVerifyDay: (SchoolDay) -> SchoolDay?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedDate by rememberSaveable(initialDate) { mutableStateOf(initialDate) }
    var dateText by rememberSaveable(initialDate) { mutableStateOf(displayDate(initialDate)) }
    var scheduleText by rememberSaveable(initialDate) {
        mutableStateOf(dayToText(data.day(initialDate)))
    }
    var dateError by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    var verifyMessage by remember { mutableStateOf("") }

    fun setDate(iso: String) {
        selectedDate = iso
        dateText = displayDate(iso)
        dateError = false
        confirmDelete = false
        verifyMessage = ""
        scheduleText = dayToText(data.day(iso))
    }

    fun openDatePicker() {
        val base = runCatching { LocalDate.parse(selectedDate) }.getOrElse { LocalDate.now() }
        DatePickerDialog(
            context,
            { _, year, month, day -> setDate(LocalDate.of(year, month + 1, day).toString()) },
            base.year,
            base.monthValue - 1,
            base.dayOfMonth
        ).show()
    }

    val parsed = remember(scheduleText, selectedDate) {
        runCatching { ManualScheduleParser.parse(scheduleText, selectedDate) }
            .getOrElse { SchoolDay(date = selectedDate) }
    }
    val existing = data.day(selectedDate)

    /** Сверка с «Моей школой»: уроки сравниваются по символам. */
    fun verify() {
        val current = parsed.copy(date = selectedDate)
        val checked = onVerifyDay(current)
        if (checked == null) {
            verifyMessage =
                "Дневник ещё не прочитан: откройте «Мою школу», полистайте дневник и сверьте снова."
            return
        }
        // Сверенный день сразу сохраняем: иначе домашка, оценки и контрольные
        // остаются только в тексте и пропадают при следующем открытии страницы.
        onSave(checked.copy(date = selectedDate))
        val filled = checked.withData
        if (filled == 0) {
            verifyMessage = "Совпадений не нашлось: дневник не про эти уроки."
            return
        }
        scheduleText = dayToText(checked)
        verifyMessage = buildString {
            append("Из дневника подставлено: ")
            append(filled).append(" ").append(lessonsWord(filled))
            val details = listOfNotNull(
                checked.lessons.count { it.hasHomework }
                    .takeIf { it > 0 }?.let { "ДЗ у $it" },
                checked.lessons.count { it.hasGrade }
                    .takeIf { it > 0 }?.let { "оценки у $it" },
                checked.lessons.count { it.hasControl }
                    .takeIf { it > 0 }?.let { "контрольные у $it" }
            )
            if (details.isNotEmpty()) append(" · ").append(details.joinToString(", "))
            append('.')
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = palette.primary,
        unfocusedTextColor = palette.primary,
        focusedContainerColor = palette.pill,
        unfocusedContainerColor = palette.pill,
        cursorColor = palette.accent,
        focusedBorderColor = palette.accent,
        unfocusedBorderColor = palette.cardBorder,
        errorBorderColor = palette.grade,
        focusedLabelColor = palette.accent,
        unfocusedLabelColor = palette.secondary,
        focusedPlaceholderColor = palette.secondary,
        unfocusedPlaceholderColor = palette.secondary
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                PillButton(text = "‹ Назад", palette = palette, onClick = onBack)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Расписание вручную",
                    color = palette.primary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "дата и уроки этого дня",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
            }
        }

        item {
            Pane(palette = palette) {
                Text("Дата", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Расписание сохранится именно на этот день и не смешается с другими.",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { input ->
                        dateText = input
                        val iso = parseDisplayDate(input)
                        dateError = iso == null
                        if (iso != null && iso != selectedDate) {
                            selectedDate = iso
                            confirmDelete = false
                            scheduleText = dayToText(data.day(iso))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = dateError,
                    label = { Text("ДД.ММ.ГГГГ") },
                    placeholder = { Text("03.12.2026") },
                    colors = fieldColors
                )
                if (dateError) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Дата в формате ДД.ММ.ГГГГ, например 03.12.2026",
                        color = palette.grade,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(text = "Сегодня", palette = palette) { setDate(Dates.todayIso()) }
                    PillButton(text = "Завтра", palette = palette) { setDate(Dates.tomorrowIso()) }
                    PillButton(text = "Выбрать", palette = palette) { openDatePicker() }
                }
            }
        }

        // Загрузка расписания фото: каждый квадратик дневника — один урок.
        photoScheduleSection(palette) { text -> scheduleText = text }

        item {
            Pane(palette = palette) {
                Text("Уроки", color = palette.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "По одному уроку в строке. Можно вставить текст из дневника " +
                        "или таблицу с разделителями «|».",
                    color = palette.secondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = scheduleText,
                    onValueChange = { scheduleText = it },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 8,
                    maxLines = 18,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = palette.primary,
                        fontSize = 13.sp
                    ),
                    placeholder = {
                        Text(
                            "1 урок, 08:30 – 09:15, каб. 12, Алгебра\n" +
                                "2 урок, 09:25 – 10:10, каб. 12, Геометрия",
                            color = palette.secondary,
                            fontSize = 12.sp
                        )
                    },
                    colors = fieldColors
                )
                Spacer(Modifier.height(8.dp))
                GhostButton(
                    text = "Сверить с «Моей школой»",
                    palette = palette,
                    onClick = { verify() }
                )
                if (verifyMessage.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        verifyMessage,
                        color = palette.accent,
                        fontSize = 11.sp
                    )
                }
            }
        }

        if (parsed.lessons.isNotEmpty()) {
            item {
                Pane(palette = palette) {
                    Text(
                        "Распознано ${parsed.lessons.size} ${lessonsWord(parsed.lessons.size)}",
                        color = palette.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    parsed.lessons.forEach { lesson ->
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            NumberBadge(index = lesson.index, palette = palette)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lesson.subject,
                                    color = palette.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val meta = listOfNotNull(
                                    lesson.timeLabel.takeIf { it.isNotBlank() },
                                    lesson.room.takeIf { it.isNotBlank() }?.let { "каб. $it" },
                                    lesson.teacher.takeIf { it.isNotBlank() }
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(meta, color = palette.secondary, fontSize = 11.sp)
                                }
                                if (lesson.homework.isNotBlank()) {
                                    Text(
                                        "ДЗ: ${lesson.homework}",
                                        color = palette.homework,
                                        fontSize = 11.sp
                                    )
                                }
                                if (lesson.grade.isNotBlank()) {
                                    Text(
                                        "оценка ${lesson.grade}",
                                        color = palette.grade,
                                        fontSize = 11.sp
                                    )
                                }
                                if (lesson.control.isNotBlank()) {
                                    Text(
                                        lesson.control,
                                        color = palette.control,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else if (scheduleText.isNotBlank()) {
            item {
                Pane(palette = palette) {
                    Text(
                        "Не удалось распознать уроки",
                        color = palette.primary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Проверьте, что в каждой строке есть предмет. Время и кабинет — по желанию.",
                        color = palette.secondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Pane(palette = palette) {
                if (parsed.lessons.isNotEmpty() && !dateError) {
                    PrimaryButton(
                        text = if (existing != null && existing.lessons.isNotEmpty()) {
                            "Сохранить изменения"
                        } else {
                            "Сохранить расписание"
                        },
                        palette = palette,
                        onClick = { onSave(parsed.copy(date = selectedDate)) }
                    )
                } else if (dateError) {
                    Text(
                        "Сначала исправьте дату — расписание должно знать, на какой день его сохранить.",
                        color = palette.secondary,
                        fontSize = 12.sp
                    )
                } else {
                    Text(
                        "Введите хотя бы один урок — тогда появится кнопка сохранения.",
                        color = palette.secondary,
                        fontSize = 12.sp
                    )
                }

                if (existing != null && existing.lessons.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    if (confirmDelete) {
                        Text(
                            "Удалить весь день ${Dates.short(selectedDate)}?",
                            color = palette.primary,
                            fontSize = 12.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton(text = "Да, удалить", palette = palette) { onDelete(selectedDate) }
                            PillButton(text = "Отмена", palette = palette) { confirmDelete = false }
                        }
                    } else {
                        GhostButton(
                            text = "Удалить этот день",
                            palette = palette,
                            onClick = { confirmDelete = true }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    "Домашка, оценки и контрольные из дневника автоматически подставятся к урокам " +
                        "с тем же предметом и временем. Ручное время и кабинет останутся.",
                    color = palette.secondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsPage(
    palette: PhonePalette,
    settings: PhoneSettings.Settings,
    updateState: UpdateState,
    onSettingsChange: (PhoneSettings.Settings) -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenColor: (PhoneSettings.ColorTarget) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                PillButton(text = "‹ Назад", palette = palette, onClick = onBack)
                Spacer(Modifier.height(12.dp))
                Text("Настройки", color = palette.primary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("вид расписания на телефоне", color = palette.secondary, fontSize = 12.sp)
            }
        }

        item { SectionLabel("ОФОРМЛЕНИЕ", palette) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeOption(
                    text = "Тёмная",
                    selected = settings.theme == PhoneSettings.Theme.DARK,
                    palette = palette
                ) { onSettingsChange(settings.copy(theme = PhoneSettings.Theme.DARK)) }
                ThemeOption(
                    text = "Светлая",
                    selected = settings.theme == PhoneSettings.Theme.LIGHT,
                    palette = palette
                ) { onSettingsChange(settings.copy(theme = PhoneSettings.Theme.LIGHT)) }
            }
        }

        item { SectionLabel("НА ЭКРАНЕ", palette) }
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

        item { SectionLabel("ЦВЕТА", palette) }
        item {
            ColorRow(
                title = "Интерфейс",
                color = palette.accent,
                custom = settings.accentColor != null,
                palette = palette
            ) { onOpenColor(PhoneSettings.ColorTarget.ACCENT) }
        }
        item {
            ColorRow(
                title = "Оценки",
                color = palette.grade,
                custom = settings.gradeColor != null,
                palette = palette
            ) { onOpenColor(PhoneSettings.ColorTarget.GRADE) }
        }
        item {
            ColorRow(
                title = "Домашние задания",
                color = palette.homework,
                custom = settings.homeworkColor != null,
                palette = palette
            ) { onOpenColor(PhoneSettings.ColorTarget.HOMEWORK) }
        }
        item {
            ColorRow(
                title = "Контрольные работы",
                color = palette.control,
                custom = settings.controlColor != null,
                palette = palette
            ) { onOpenColor(PhoneSettings.ColorTarget.CONTROL) }
        }
        item {
            ColorRow(
                title = "Номера уроков",
                color = palette.number,
                custom = settings.numberColor != null,
                palette = palette
            ) { onOpenColor(PhoneSettings.ColorTarget.NUMBER) }
        }

        if (AppUpdater.enabled) {
            item { SectionLabel("ОБНОВЛЕНИЯ", palette) }
            item {
                UpdateSettings(
                    state = updateState,
                    palette = palette,
                    onCheck = onCheckUpdate,
                    onDownload = onDownloadUpdate,
                    onInstall = onInstallUpdate
                )
            }
        }

        item {
            Text(
                "Версия ${AppUpdater.currentVersion()} · Моя Школа:Телефон",
                modifier = Modifier.padding(top = 8.dp),
                color = palette.secondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String, palette: PhonePalette) {
    Text(
        text = text,
        modifier = Modifier.padding(top = 6.dp),
        color = palette.secondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.3.sp
    )
}

@Composable
private fun RowScope.ThemeOption(
    text: String,
    selected: Boolean,
    palette: PhonePalette,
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
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) palette.accent else palette.secondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    checked: Boolean,
    palette: PhonePalette,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(8.dp))
        ToggleSwitch(checked = checked, palette = palette)
    }
}

@Composable
private fun ToggleSwitch(checked: Boolean, palette: PhonePalette) {
    val track by animateColorAsState(
        targetValue = if (checked) palette.accent else palette.switchOff,
        label = "switchTrack"
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        label = "switchKnob"
    )

    Box(
        modifier = Modifier
            .width(46.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(50))
            .background(track)
            .padding(3.dp)
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) palette.onAccent else palette.switchKnob)
        )
    }
}

@Composable
private fun ColorRow(
    title: String,
    color: Color,
    custom: Boolean,
    palette: PhonePalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.card)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, palette.cardBorder, CircleShape)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.primary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = if (custom) "свой" else "тема",
            color = palette.secondary,
            fontSize = 10.sp
        )
        Spacer(Modifier.width(6.dp))
        Text("›", color = palette.accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

// --- Выбор цвета ----------------------------------------------------------

private val presetColors = listOf(
    Color(0xFFFF5C5C), Color(0xFFFF9F43), Color(0xFFFFD93D), Color(0xFF68E08C),
    Color(0xFF58C4FF), Color(0xFF7C6BFF), Color(0xFFFF6BD6), Color(0xFFF7F8FA)
)

@Composable
private fun ColorPickerPage(
    title: String,
    initial: Color,
    palette: PhonePalette,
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                PillButton(text = "‹ Назад", palette = palette, onClick = onBack)
                Spacer(Modifier.height(12.dp))
                Text(title, color = palette.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("коснитесь круга или выберите готовый цвет", color = palette.secondary, fontSize = 12.sp)
            }
        }

        item {
            ColorWheel(
                hue = hue,
                saturation = saturation,
                brightness = brightness,
                modifier = Modifier.size(240.dp)
            ) { h, s ->
                hue = h
                saturation = s
            }
        }

        item {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "ЯРКОСТЬ",
                    color = palette.secondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.3.sp
                )
                ValueSlider(value = brightness, palette = palette, onChange = { brightness = it })
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(selected)
                        .border(1.dp, palette.cardBorder, CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "R ${selected.red255()} · G ${selected.green255()} · B ${selected.blue255()}",
                    color = palette.secondary,
                    fontSize = 11.sp
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
        drawCircle(brush = Brush.sweepGradient(hueColors, center), radius = radius, center = center)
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
        drawCircle(color = Color.White, radius = 9.dp.toPx(), center = marker)
        drawCircle(
            color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))),
            radius = 6.dp.toPx(),
            center = marker
        )
    }
}

@Composable
private fun ValueSlider(value: Float, palette: PhonePalette, onChange: (Float) -> Unit) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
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
        val trackHeight = 10.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(Color.Black, Color.White)),
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f)
        )
        val knob = 11.dp.toPx()
        val x = knob + value.coerceIn(0f, 1f) * (size.width - 2f * knob)
        drawCircle(color = palette.primary, radius = knob, center = Offset(x, size.height / 2f))
        drawCircle(color = palette.secondary, radius = knob - 4.dp.toPx(), center = Offset(x, size.height / 2f))
    }
}

@Composable
private fun PresetSwatch(
    color: Color,
    selected: Boolean,
    palette: PhonePalette,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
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
    palette: PhonePalette,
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
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (highlighted) palette.accent else palette.primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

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

// --- Обновления -----------------------------------------------------------

@Composable
private fun UpdateBanner(
    state: UpdateState,
    palette: PhonePalette,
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
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        when (state) {
            is UpdateState.Available -> {
                Text(
                    "Доступно обновление ${state.info.version}",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Скачать ${megabytes(state.info.apkSize)} и установить поверх текущей версии.",
                    color = palette.secondary,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Скачать обновление", palette, onDownload)
            }
            is UpdateState.Downloading -> {
                Text(
                    "Скачиваем ${state.info.version}…",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                DownloadProgress(state.downloaded, state.total, palette)
            }
            is UpdateState.Ready -> {
                Text(
                    "Обновление ${state.info.version} готово",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Нажмите «Установить» — Android попросит подтвердить.",
                    color = palette.secondary,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Установить", palette, onInstall)
            }
            is UpdateState.Failed -> {
                Text(
                    "Не удалось обновить приложение",
                    color = palette.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(state.message, color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                GhostButton("Проверить ещё раз", palette, onCheck)
            }
            else -> Unit
        }
    }
}

@Composable
private fun UpdateSettings(
    state: UpdateState,
    palette: PhonePalette,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit
) {
    Pane(palette = palette) {
        when (state) {
            UpdateState.Idle -> {
                Text("Проверить обновления", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Новые версии выходят на GitHub Releases.", color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                GhostButton("Проверить", palette, onCheck)
            }
            UpdateState.Checking -> {
                Text("Проверяем обновления…", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Это займёт пару секунд.", color = palette.secondary, fontSize = 11.sp)
            }
            is UpdateState.Available -> {
                Text("Доступна версия ${state.info.version}", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Сейчас установлена ${AppUpdater.currentVersion()}.", color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Скачать ${megabytes(state.info.apkSize)}", palette, onDownload)
            }
            is UpdateState.Downloading -> {
                Text("Скачиваем ${state.info.version}…", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                DownloadProgress(state.downloaded, state.total, palette)
            }
            is UpdateState.Ready -> {
                Text("Версия ${state.info.version} скачана", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Осталось подтвердить установку.", color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Установить", palette, onInstall)
            }
            is UpdateState.UpToDate -> {
                Text("Установлена последняя версия", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Проверено только что.", color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                GhostButton("Проверить ещё раз", palette, onCheck)
            }
            is UpdateState.Failed -> {
                Text("Не удалось проверить обновления", color = palette.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(state.message, color = palette.secondary, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                GhostButton("Повторить", palette, onCheck)
            }
        }
    }
}

@Composable
private fun DownloadProgress(downloaded: Long, total: Long, palette: PhonePalette) {
    val fraction = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(50))
            .background(palette.pill)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(6.dp)
                .background(palette.accent)
        )
    }
    Spacer(Modifier.height(6.dp))
    Text(
        text = if (total > 0L) {
            "${(fraction * 100).roundToInt()}% · ${megabytes(downloaded)} из ${megabytes(total)}"
        } else {
            megabytes(downloaded)
        },
        color = palette.secondary,
        fontSize = 10.sp
    )
}

private fun megabytes(bytes: Long): String {
    if (bytes <= 0L) return "APK"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.forLanguageTag("ru"), "%.1f МБ", mb)
}

// --- Мелкие элементы ------------------------------------------------------

@Composable
internal fun Pane(
    palette: PhonePalette,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.cardBorder, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
private fun PrimaryButton(text: String, palette: PhonePalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(palette.accent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.onAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun GhostButton(text: String, palette: PhonePalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(palette.pill)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.primary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PillButton(text: String, palette: PhonePalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(palette.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

// --- Утилиты --------------------------------------------------------------

/**
 * Урок → строка для поля ручного расписания.
 *
 * Домашка, оценка и контрольная тоже пишутся в строку: иначе после «Сверить
 * с «Моей школой»» текст пересобирался без них, и при сохранении данные
 * из дневника терялись. Формат — тот же, что понимает [ManualScheduleParser].
 */
private fun dayToText(day: SchoolDay?): String {
    if (day == null || day.lessons.isEmpty()) return ""
    return day.lessons.sortedBy { it.index }.joinToString("\n") { lesson ->
        buildString {
            append(lesson.index).append(". ")
            if (lesson.timeLabel.isNotBlank()) append(lesson.timeLabel).append(' ')
            append(lesson.subject)
            if (lesson.room.isNotBlank()) append(", каб. ").append(lesson.room)
            if (lesson.teacher.isNotBlank()) append(", ").append(lesson.teacher)
            // Контрольная идёт до домашки: иначе хвост «ДЗ: …» её проглотит.
            if (lesson.control.isNotBlank()) append(", ").append(lesson.control)
            if (lesson.homework.isNotBlank()) append(", ДЗ: ").append(lesson.homework)
            if (lesson.grade.isNotBlank()) append(", оценка ").append(lesson.grade)
        }.trim()
    }
}

private fun displayDate(iso: String): String =
    runCatching {
        LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    }.getOrDefault(iso)

private fun parseDisplayDate(text: String): String? {
    val value = text.trim()
    if (value.isEmpty()) return null
    val formats = listOf("dd.MM.yyyy", "d.M.yyyy", "dd.MM.yy", "d.M.yy", "yyyy-MM-dd")
    for (format in formats) {
        runCatching {
            LocalDate.parse(value, DateTimeFormatter.ofPattern(format))
        }.getOrNull()?.let { return it.toString() }
    }
    return null
}

private fun formatTime(millis: Long): String {
    if (millis <= 0L) return "нет данных"
    return runCatching {
        DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))
            .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

private fun lessonsWord(count: Int): String {
    val mod10 = count % 10
    val mod100 = count % 100
    return when {
        mod10 == 1 && mod100 != 11 -> "урок"
        mod10 in 2..4 && mod100 !in 12..14 -> "урока"
        else -> "уроков"
    }
}

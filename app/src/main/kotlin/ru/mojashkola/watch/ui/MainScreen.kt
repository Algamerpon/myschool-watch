package ru.mojashkola.watch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.mojashkola.watch.collect.CollectorStatus
import ru.mojashkola.watch.collect.Diagnostics
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.util.Dates
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MainScreen(
    data: SchoolData,
    lastSyncAt: Long,
    showDiagnostics: Boolean,
    onToggleDiagnostics: () -> Unit,
    status: CollectorStatus,
    message: String,
    onOpenJournal: () -> Unit,
    onGrantNotifications: () -> Unit,
    onGrantAccessibility: () -> Unit,
    onShareDump: () -> Unit,
    onPushAgain: () -> Unit,
    onClear: () -> Unit
) {
    val today = Dates.todayIso()
    val day = data.day(today)

    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        "Моя школа → часы",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Расписание и ДЗ подтягиваются с телефона на Wear OS автоматически",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { StatusCard(status, onGrantNotifications, onGrantAccessibility) }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Как получить данные", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Откройте дневник и пролистайте расписание — текст прочитается сам, " +
                                "без ввода руками. Пуш-уведомления о новых ДЗ подхватываются в фоне.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onOpenJournal, modifier = Modifier.fillMaxWidth()) {
                            Text("Открыть «Мою школу»")
                        }
                        if (message.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (day == null) "На сегодня данных нет" else "Сегодня · ${Dates.human(today)}",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatTime(lastSyncAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val lessons = day?.lessons.orEmpty()
            if (lessons.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Text(
                            "Пусто. Откройте дневник на нужном дне — уроки появятся здесь и на часах.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else {
                items(lessons, key = { it.index }) { lesson -> LessonCard(lesson) }
            }

            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Диагностика", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Если уроки не появляются — посмотрите, что приложение видит на экране дневника.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onToggleDiagnostics, modifier = Modifier.fillMaxWidth()) {
                            Text(if (showDiagnostics) "Скрыть диагностику" else "Показать диагностику")
                        }
                        if (showDiagnostics) {
                            Spacer(Modifier.height(8.dp))
                            DiagnosticsBlock(data)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onShareDump, modifier = Modifier.fillMaxWidth()) {
                            Text("Отправить дамп экрана")
                        }
                        OutlinedButton(onClick = onPushAgain, modifier = Modifier.fillMaxWidth()) {
                            Text("Отправить данные на часы ещё раз")
                        }
                        TextButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) {
                            Text("Очистить данные")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Экран самодиагностики: показывает, что реально пришло от службы чтения экрана,
 * и что из этого вытащил парсер. Позволяет понять причину без пересылки данных.
 */
@Composable
private fun DiagnosticsBlock(data: SchoolData) {
    val report = remember(data) { Diagnostics.readStatusReport() }
    val context = LocalContext.current
    val dump = remember(data) { Diagnostics.read(context) }

    Column {
        Text(
            "Дней в базе: ${data.days.size} · источник: ${data.source.ifBlank { "—" }}",
            style = MaterialTheme.typography.labelMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Событий чтения экрана: ${report.events} · не нашлось уроков: ${report.emptyParses}",
            style = MaterialTheme.typography.labelMedium
        )
        Text(
            "Последний пакет: ${report.lastPackage.ifBlank { "—" }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "Последняя проблема: ${report.lastProblem.ifBlank { "—" }}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (dump.isBlank()) {
                "Экран ещё не читался. Убедитесь, что включено «чтение экрана», откройте «Мою школу» и полистайте дневник."
            } else {
                "Разобрано из последнего экрана:"
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (data.days.isNotEmpty()) {
            // Компактный список: по нему сразу видно, куда приклеились оценки
            // и какие уроки задвоились. Это короткий текст, его удобно прислать.
            Text(
                text = data.days.values
                    .flatMap { it.lessons }
                    .joinToString("\n") { l ->
                        val grade = if (l.grade.isBlank()) "" else "  [оценка ${l.grade}]"
                        "${l.index}. ${l.subject}  ${l.timeLabel}$grade"
                    },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
            )
            Spacer(Modifier.height(8.dp))
        }
        if (dump.isNotBlank()) {
            Text(
                text = "Сырые строки экрана (первые 1200 символов):",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = dump.take(1200),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            )
        }
    }
}

@Composable
private fun StatusCard(
    status: CollectorStatus,
    onGrantNotifications: () -> Unit,
    onGrantAccessibility: () -> Unit
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Источники данных", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))

            PermissionRow(
                title = "Уведомления «Моей школы»",
                granted = status.notificationsGranted,
                action = "Разрешить",
                onAction = onGrantNotifications
            )
            Spacer(Modifier.height(8.dp))
            PermissionRow(
                title = "Чтение экрана дневника",
                granted = status.accessibilityGranted,
                action = "Включить",
                onAction = onGrantAccessibility
            )

            if (!status.journalInstalled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Само приложение «Моя школа» не найдено — откроется веб-версия.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    action: String,
    onAction: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = if (granted) "✓" else "○",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            Text("вкл", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "${lesson.index}.",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        lesson.subject.ifBlank { "Урок ${lesson.index}" },
                        style = MaterialTheme.typography.titleMedium
                    )
                    val meta = buildList {
                        if (lesson.timeLabel.isNotBlank()) add(lesson.timeLabel)
                        if (lesson.room.isNotBlank()) add("каб. ${lesson.room}")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (lesson.hasHomework) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "ДЗ: ${lesson.homework}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Оценка — в конце пункта этого урока, выделенным шрифтом.
            if (lesson.hasGrade) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Оценка:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = lesson.grade,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String {
    if (millis <= 0L) return "не синхронизировано"
    return runCatching {
        DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))
            .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
    }.getOrDefault("")
}

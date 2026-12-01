package ru.mojashkola.watch.wear

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Text
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.util.Dates

private val Background = Color.Black
private val PrimaryText = Color.White
private val SecondaryText = Color(0xFFB3B3B3)
private val Accent = Color(0xFF7FD1FF)
private val HomeworkColor = Color(0xFFFFD54F)
private val GradeColor = Color(0xFF8CFFB0)

/**
 * Экран часов. Два вида интерфейса:
 *  - круглый (Galaxy Watch, Pixel Watch) — узкие отступы, текст по центру,
 *    прокрутка колесиком безеля через ScalingLazyColumn;
 *  - прямоугольный — как раньше, с обычными отступами.
 */
@Composable
fun WearScreen(data: SchoolData, savedAt: Long, isRound: Boolean, onRefresh: () -> Unit) {
    val today = Dates.todayIso()
    val shown = pickDay(data, today)

    val listState = rememberScalingLazyListState()
    // При открытии возвращаемся к началу списка.
    LaunchedEffect(shown?.first) {
        runCatching { listState.scrollToItem(0) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .clickable { onRefresh() }
    ) {
        ScalingLazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = if (isRound) {
                PaddingValues(horizontal = 10.dp, vertical = 18.dp)
            } else {
                PaddingValues(horizontal = 8.dp, vertical = 14.dp)
            },
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (shown?.first == today) "Сегодня" else "Ближайший день",
                        color = PrimaryText,
                        fontSize = if (isRound) 14.sp else 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = shown?.first?.let { Dates.human(it) } ?: Dates.human(today),
                        color = SecondaryText,
                        fontSize = 11.sp
                    )
                }
            }

            val lessons = shown?.second?.lessons.orEmpty()
            if (lessons.isEmpty()) {
                item {
                    Text(
                        text = "Нет данных.\nОткройте дневник на телефоне.",
                        color = SecondaryText,
                        fontSize = 12.sp
                    )
                }
            } else {
                items(lessons, key = { it.index }) { lesson ->
                    LessonRow(lesson = lesson, isRound = isRound)
                }
            }

            item {
                Text(
                    text = if (savedAt > 0L) "офлайн · ${clockOf(savedAt)}" else "нет данных",
                    color = Color(0xFF6E6E6E),
                    fontSize = 9.sp
                )
            }
        }
    }
}

/** Время последней синхронизации: «обновлено 10:35». */
private fun clockOf(millis: Long): String = runCatching {
    java.time.Instant.ofEpochMilli(millis)
        .atZone(java.time.ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault("")

@Composable
private fun LessonRow(lesson: Lesson, isRound: Boolean) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${lesson.index}",
                color = Accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = lesson.subject.ifBlank { "Урок" },
                color = PrimaryText,
                fontSize = if (isRound) 12.sp else 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        val meta = listOf(
            lesson.timeLabel,
            lesson.room.takeIf { it.isNotBlank() }?.let { "каб. $it" }.orEmpty()
        ).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(text = meta, color = SecondaryText, fontSize = 10.sp)
        }

        if (lesson.hasHomework) {
            Text(
                text = "ДЗ: ${lesson.homework}",
                color = HomeworkColor,
                fontSize = 11.sp,
                maxLines = if (isRound) 3 else 4
            )
        }

        if (lesson.hasGrade) {
            Text(
                text = "Оценка: ${lesson.grade}",
                color = GradeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/** Если на сегодня пусто (вечер, выходной) — показываем ближайший учебный день. */
private fun pickDay(data: SchoolData, today: String): Pair<String, SchoolDay>? {
    val todayDay = data.day(today)
    if (todayDay != null && todayDay.lessons.isNotEmpty()) return today to todayDay

    return data.days.toSortedMap()
        .entries
        .firstOrNull { it.key >= today && it.value.lessons.isNotEmpty() }
        ?.let { it.key to it.value }
}

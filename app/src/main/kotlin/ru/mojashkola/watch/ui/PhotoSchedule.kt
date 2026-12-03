package ru.mojashkola.watch.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ru.mojashkola.watch.ocr.ScheduleOcr

/**
 * Загрузка фото расписания.
 *
 * В дневнике каждый урок — отдельный квадратик: предмет слева, кабинет справа.
 * Распознанные уроки попадают в поле ручного расписания, где их можно
 * поправить и сохранить.
 */
internal fun LazyListScope.photoScheduleSection(
    palette: PhonePalette,
    onRecognized: (String) -> Unit
) {
    item {
        val context = LocalContext.current
        // В собранном без русского языка APK распознавать нечем — блок не показываем.
        if (!ScheduleOcr.isAvailable(context)) return@item
        val scope = rememberCoroutineScope()
        var recognizing by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }

        val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                message = ""
                recognizing = true
                scope.launch {
                    val result = runCatching { ScheduleOcr.recognize(context, uri) }
                    recognizing = false
                    result
                        .onSuccess { text ->
                            onRecognized(text)
                            message = ""
                        }
                        .onFailure { error ->
                            message = error.message ?: "Не удалось распознать фото"
                        }
                }
            }
        }

        Pane(palette = palette) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Фото расписания",
                    color = palette.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(palette.controlSoft)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        "BETA",
                        color = palette.control,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Скриншот или ровное фото дневника: каждый квадратик — один урок, " +
                    "кабинет справа от предмета. Уроки распознаются сверху вниз и появятся " +
                    "в поле ниже — их можно поправить. Распознавание пока в бета-режиме: " +
                    "проверяйте результат перед сохранением.",
                color = palette.secondary,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            if (recognizing) {
                Text(
                    "Распознаю фото… это занимает несколько секунд.",
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                GhostButton(
                    text = "Загрузить фото",
                    palette = palette,
                    onClick = { pickPhoto.launch("image/*") }
                )
            }
            if (message.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(message, color = palette.grade, fontSize = 11.sp)
            }
        }
    }
}

package ru.mojashkola.watch.collect

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mojashkola.watch.data.DiaryStore
import ru.mojashkola.watch.data.SchoolStore
import ru.mojashkola.watch.shared.parse.JournalParser
import ru.mojashkola.watch.shared.parse.SchoolMerger
import ru.mojashkola.watch.shared.util.Dates

/**
 * Центральная точка: сюда стекаются данные из всех источников,
 * здесь они склеиваются и уезжают на часы.
 */
object CollectionPipeline {

    private const val TAG = "Collect"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()

    fun onScreenText(context: Context, pkg: String, raw: String) {
        val app = context.applicationContext
        scope.launch {
            try {
                val date = Dates.todayIso()
                val day = JournalParser.parseScreen(raw, date)
                if (day.lessons.isEmpty()) {
                    Diagnostics.recordEmptyParse(app, "экран прочитан, но уроков не найдено (${raw.length} симв.)")
                    _message.value = "Экран прочитан, уроков не нашёл — открыт другой раздел?"
                    return@launch
                }
                // Снимок дневника до склейки: по нему кнопка «Сверить
                // с «Моей школой»» заново подставляет домашку.
                DiaryStore.save(app, day)
                val merged = SchoolMerger.merge(SchoolStore.snapshot(app), day, "screen:$pkg")
                SchoolStore.save(app, merged)
                _message.value = "С экрана: ${day.lessons.size} уроков на ${Dates.short(day.date)}"
            } catch (t: Throwable) {
                Log.w(TAG, "не разобрал экран", t)
            }
        }
    }

    fun onNotification(context: Context, title: String, body: String) {
        val app = context.applicationContext
        scope.launch {
            try {
                val notice = JournalParser.parseHomeworkNotice(title, body) ?: return@launch
                val date = Dates.todayIso()
                val current = SchoolStore.snapshot(app)
                val updated = SchoolMerger.attachHomework(current, date, notice.subject, notice.text)
                if (updated === current) {
                    _message.value = "Уведомление есть, но привязать не к чему: «${title.take(48)}»"
                    return@launch
                }
                SchoolStore.save(app, updated)
                val subject = notice.subject.ifBlank { "предмету" }
                _message.value = "Из уведомления: ДЗ по $subject"
            } catch (t: Throwable) {
                Log.w(TAG, "не разобрал уведомление", t)
            }
        }
    }

    fun note(text: String) {
        _message.value = text
    }
}

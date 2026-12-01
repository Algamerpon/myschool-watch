package ru.mojashkola.watch.collect

import android.content.Context
import android.content.Intent
import java.io.File
import ru.mojashkola.watch.shared.model.SchoolData

/**
 * Сырые дампы экрана и статистика работы сборщиков.
 *
 * Нужны, чтобы откалибровать парсер под конкретную версию «Моей школы»:
 * видно, дошли ли данные от AccessibilityService и что именно в них было.
 */
object Diagnostics {

    private const val MAX_CHARS = 120_000
    private const val DIR = "dumps"
    private const val PREFS = "diagnostics"

    private const val KEY_EVENTS = "events"
    private const val KEY_EMPTY = "empty"
    private const val KEY_PKG = "last_pkg"
    private const val KEY_PROBLEM = "last_problem_at"

    data class StatusReport(
        val events: Int,
        val emptyParses: Int,
        val lastPackage: String,
        val lastProblem: String
    )

    /** Вызывается службой чтения экрана на каждом значимом событии. */
    fun recordEvent(context: Context, pkg: String, textLength: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt(KEY_EVENTS, prefs.getInt(KEY_EVENTS, 0) + 1)
            .putString(KEY_PKG, pkg)
            .apply()
    }

    /** Экран прочитан, но уроков в нём не нашлось — самая частая причина «нет данных». */
    fun recordEmptyParse(context: Context, reason: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val clock = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
        prefs.edit()
            .putInt(KEY_EMPTY, prefs.getInt(KEY_EMPTY, 0) + 1)
            .putString(KEY_PROBLEM, "${clock.format(java.util.Date())}: $reason")
            .apply()
    }

    fun readStatusReport(): StatusReport = StatusReport(
        events = prefs(APP_CONTEXT).getInt(KEY_EVENTS, 0),
        emptyParses = prefs(APP_CONTEXT).getInt(KEY_EMPTY, 0),
        lastPackage = prefs(APP_CONTEXT).getString(KEY_PKG, "").orEmpty(),
        lastProblem = prefs(APP_CONTEXT).getString(KEY_PROBLEM, "").orEmpty()
    )

    /**
     * Application-контекст, чтобы UI мог читать статистику без явной передачи Context.
     * Выставляется в [App.onCreate]; до этого метода обращения не бывает.
     */
    @Volatile
    private var APP_CONTEXT: Context? = null

    fun attach(context: Context) {
        APP_CONTEXT = context.applicationContext
    }

    private fun prefs(context: Context?) =
        (context ?: APP_CONTEXT)!!.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Текст нашего собственного экрана. Если он попал в событие доступности,
     * сохранять его как дамп нельзя: он затирает настоящий снимок дневника.
     */
    private val ownUiMarkers = listOf(
        "Источники данных",
        "Как получить данные",
        "Открыть «Мою школу»",
        "Показать диагностику",
        "Отправить данные на часы"
    )

    fun isOwnUi(text: String): Boolean = ownUiMarkers.any { text.contains(it) }

    fun save(context: Context, pkg: String, text: String) {
        if (isOwnUi(text)) return
        runCatching {
            val dir = File(context.filesDir, DIR).apply { mkdirs() }
            val body = text.take(MAX_CHARS)
            val stamp = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date())

            // Дневник храним отдельно от всего остального: даже если позже
            // что-то перезапишет last.txt, снимок журнала останется.
            if (TargetApps.matches(context, pkg)) {
                File(dir, "journal.txt").writeText("package: $pkg\nвремя: $stamp\n\n$body")
            }
            File(dir, "last.txt").writeText("package: $pkg\nвремя: $stamp\n\n$body")
        }
    }

    fun read(context: Context): String = runCatching {
        val dir = File(context.filesDir, DIR)
        val journal = File(dir, "journal.txt").takeIf { it.exists() }?.readText()
        val last = File(dir, "last.txt").takeIf { it.exists() }?.readText()
        journal?.takeIf { it.isNotBlank() } ?: last.orEmpty()
    }.getOrDefault("")

    fun directory(context: Context): String =
        File(context.filesDir, DIR).absolutePath

    fun share(context: Context) {
        val app = context.applicationContext
        val dump = read(app)
        val stats = readStatusReport()
        val text = if (dump.isBlank()) {
            buildString {
                appendLine("Дамп пуст: приложение ещё не читало экран «Моей школы».")
                appendLine("Событий чтения: ${stats.events}")
                appendLine("Последняя проблема: ${stats.lastProblem.ifBlank { "—" }}")
                append("Откройте дневник в «Моей школе» и вернитесь сюда.")
            }
        } else {
            buildString {
                appendLine("Событий чтения: ${stats.events}, без уроков: ${stats.emptyParses}")
                appendLine("Последняя проблема: ${stats.lastProblem.ifBlank { "—" }}")
                appendLine()
                appendLine("Экран «Моей школы»:")
                append(dump.take(MAX_CHARS))
            }
        }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Дамп экрана «Моей школы»")
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
    }

    /** Что приложение разобрало — короткий список для калибровки оценок и дублей. */
    fun lessonsDigest(data: SchoolData): String =
        data.days.values.flatMap { it.lessons }.joinToString("\n") { l ->
            val grade = if (l.grade.isBlank()) "" else "  [оценка ${l.grade}]"
            "${l.index}. ${l.subject}  ${l.timeLabel}$grade"
        }
}

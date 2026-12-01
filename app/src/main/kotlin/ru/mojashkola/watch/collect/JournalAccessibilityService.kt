package ru.mojashkola.watch.collect

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * Читает текст с экрана «Моей школы», когда она открыта.
 *
 * Работает только с приложениями из [TargetApps], ничего не делает в фоне
 * и не видит другие приложения. Событий много, поэтому есть грубый троттлинг:
 * не чаще одного разбора в 600 мс и только если текст реально изменился.
 */
class JournalAccessibilityService : AccessibilityService() {

    private var lastText: String = ""
    private var lastAt: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (!TargetApps.matches(this, pkg)) return

        // Плавный скролл внутри дневника: краткие паузы не отбрасываем, иначе
        // быстрое листание «проглатывает» целые разделы.
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val sinceLast = SystemClock.uptimeMillis() - lastAt
            if (sinceLast < SCROLL_DEBOUNCE_MS) return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastAt < MIN_INTERVAL_MS) return
        lastAt = now

        // Текст берём из двух мест: из самого события (там бывает текст WebView)
        // и из дерева узлов. На разных версиях «Моей школы» заполнено разное.
        val fromEvent = event.text?.joinToString("\n")?.trim().orEmpty()
        val fromTree = TextHarvester.collect(rootInActiveWindow)
        val text = listOf(fromEvent, fromTree)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        // Экран читается, но может не быть дневником (меню, вход, пустая страница).
        // Событие всё равно считаем — по нему видно, что служба видит приложение.
        Diagnostics.recordEvent(this, pkg, text.length)

        if (text.length < MIN_TEXT_LENGTH) {
            Diagnostics.recordEmptyParse(this, "текст слишком короткий (${text.length} симв.): открыт не дневник?")
            return
        }

        // Своё же приложение читать нельзя: его текст затирает дамп дневника
        // и может создавать ложные уроки из подписей интерфейса.
        if (Diagnostics.isOwnUi(text)) return

        if (text == lastText) return
        lastText = text

        Diagnostics.save(this, pkg, text)
        CollectionPipeline.onScreenText(this, pkg, text)
    }

    override fun onInterrupt() {
        lastText = ""
    }

    override fun onDestroy() {
        lastText = ""
        super.onDestroy()
    }

    private companion object {
        const val MIN_INTERVAL_MS = 600L
        const val SCROLL_DEBOUNCE_MS = 150L
        const val MIN_TEXT_LENGTH = 40
    }
}

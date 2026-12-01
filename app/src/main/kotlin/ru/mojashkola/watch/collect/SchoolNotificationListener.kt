package ru.mojashkola.watch.collect

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Ловит пуши «Моей школы»: «Домашнее задание по алгебре…», «Новая оценка…» и т.п.
 * Это бесплатный бонус к чтению экрана: работает, даже когда приложение закрыто.
 */
class SchoolNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (!TargetApps.matches(this, pkg)) return
        if (sbn.isOngoing) return

        val extras = runCatching { sbn.notification?.extras }.getOrNull() ?: return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val body = listOf(
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_SUMMARY_TEXT
        )
            .mapNotNull { key -> extras.getCharSequence(key)?.toString()?.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

        if (title.isEmpty() && body.isEmpty()) return
        CollectionPipeline.onNotification(this, title, body)
    }
}

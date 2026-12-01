package ru.mojashkola.watch.collect

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/**
 * Состояние разрешений. Проверяется при каждом возврате в приложение,
 * поэтому пользователь сразу видит, что ещё не включено.
 */
data class CollectorStatus(
    val notificationsGranted: Boolean,
    val accessibilityGranted: Boolean,
    val journalInstalled: Boolean
) {
    val ready: Boolean get() = notificationsGranted || accessibilityGranted

    companion object {
        fun read(context: Context): CollectorStatus {
            val notifications = runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context)
                    .contains(context.packageName)
            }.getOrDefault(false)

            return CollectorStatus(
                notificationsGranted = notifications,
                accessibilityGranted = isAccessibilityEnabled(context),
                journalInstalled = journalInstalled(context)
            )
        }

        fun isAccessibilityEnabled(context: Context): Boolean {
            val expected = ComponentName(context, JournalAccessibilityService::class.java)
                .flattenToString()
            val enabled = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull() ?: return false

            return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
        }

        fun journalInstalled(context: Context): Boolean {
            val pm = context.packageManager
            return TargetApps.packages(context).any { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
            }
        }
    }
}

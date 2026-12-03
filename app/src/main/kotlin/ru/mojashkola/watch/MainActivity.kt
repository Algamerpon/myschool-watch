package ru.mojashkola.watch

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.mojashkola.watch.collect.CollectionPipeline
import ru.mojashkola.watch.collect.CollectorStatus
import ru.mojashkola.watch.collect.Diagnostics
import ru.mojashkola.watch.collect.TargetApps
import ru.mojashkola.watch.data.DiaryStore
import ru.mojashkola.watch.data.SchoolStore
import ru.mojashkola.watch.shared.parse.ScheduleMatcher
import ru.mojashkola.watch.shared.parse.SchoolMerger
import ru.mojashkola.watch.shared.update.AppUpdater
import ru.mojashkola.watch.sync.WatchSync
import ru.mojashkola.watch.ui.MainScreen
import ru.mojashkola.watch.ui.PhoneSettings

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SchoolStore.init(this)
        PhoneSettings.init(this)
        // Имя APK для обновления задаётся сборкой в build.gradle.kts.
        AppUpdater.init(this, BuildConfig.UPDATE_APK)

        val activity = this

        setContent {
            var status by remember { mutableStateOf(CollectorStatus.read(activity)) }
            var showDiagnostics by remember { mutableStateOf(true) }
            val lifecycleOwner = LocalLifecycleOwner.current
            val scope = rememberCoroutineScope()

            // Тихая проверка при запуске: сеть не блокирует интерфейс,
            // а ошибки без запроса пользователя не показываются.
            LaunchedEffect(Unit) { AppUpdater.check() }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        status = CollectorStatus.read(activity)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val data by SchoolStore.data.collectAsStateWithLifecycle()
            val lastSync by SchoolStore.lastSyncAt.collectAsStateWithLifecycle()
            val message by CollectionPipeline.message.collectAsStateWithLifecycle()
            val settings by PhoneSettings.settings.collectAsStateWithLifecycle()
            val updateState by AppUpdater.state.collectAsStateWithLifecycle()

            MainScreen(
                data = data,
                lastSyncAt = lastSync,
                status = status,
                message = message,
                showDiagnostics = showDiagnostics,
                onToggleDiagnostics = { showDiagnostics = !showDiagnostics },
                settings = settings,
                onSettingsChange = { PhoneSettings.update(activity, it) },
                onOpenJournal = { openJournal() },
                onGrantNotifications = { openNotificationSettings() },
                onGrantAccessibility = { openAccessibilitySettings() },
                onShareDump = { Diagnostics.share(activity) },
                onPushAgain = { WatchSync.push(activity, SchoolStore.snapshot(activity)) },
                onClear = { SchoolStore.clear(activity) },
                updateState = updateState,
                onCheckUpdate = { scope.launch { AppUpdater.check(manual = true) } },
                onDownloadUpdate = { scope.launch { AppUpdater.download() } },
                onInstallUpdate = { AppUpdater.install() },
                onSaveManualDay = { day ->
                    val current = SchoolStore.snapshot(activity)
                    SchoolStore.save(activity, SchoolMerger.upsertManual(current, day))
                },
                onDeleteDay = { date ->
                    val current = SchoolStore.snapshot(activity)
                    SchoolStore.save(activity, SchoolMerger.removeDay(current, date))
                },
                onVerifyDay = { day ->
                    // Дневник мог быть прочитан раньше: сверяем по символам
                    // и подставляем домашку к совпавшим урокам.
                    val diary = DiaryStore.day(activity, day.date)
                    if (diary == null) null else ScheduleMatcher.attach(day, diary)
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Отправляем данные при каждом открытии приложения: так часы получают
        // актуальное расписание, даже если последняя правка была давно.
        WatchSync.pushIfAvailable(this, SchoolStore.snapshot(this))
    }

    private fun openJournal() {
        val launch = TargetApps.packages(this)
            .asSequence()
            .mapNotNull { pkg -> runCatching { packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() }
            .firstOrNull()

        if (launch != null) {
            runCatching { startActivity(launch) }
        } else {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TargetApps.webUrl))) }
        }
    }

    private fun openNotificationSettings() {
        runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
    }

    private fun openAccessibilitySettings() {
        runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    }
}

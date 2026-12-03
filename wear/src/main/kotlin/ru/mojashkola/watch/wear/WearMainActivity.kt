package ru.mojashkola.watch.wear

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import ru.mojashkola.watch.shared.update.AppUpdater

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchStore.init(this)
        WatchSettings.init(this)
        AppUpdater.init(this, "wear-release.apk")
        val activity = this
        // Круглый экран (Galaxy Watch, Pixel Watch) или прямоугольный.
        val isRound = resources.configuration.isScreenRound

        setContent {
            val data by WatchStore.data.collectAsStateWithLifecycle()
            val savedAt by WatchStore.savedAt.collectAsStateWithLifecycle()
            val settings by WatchSettings.settings.collectAsStateWithLifecycle()
            val updateState by AppUpdater.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            // На часах проверяем реже: сеть тут дороже, а обновления редкие.
            LaunchedEffect(Unit) { AppUpdater.check() }

            WearScreen(
                data = data,
                savedAt = savedAt,
                isRound = isRound,
                settings = settings,
                updateState = updateState,
                onSettingsChange = { WatchSettings.update(activity, it) },
                onRefresh = { WatchStore.refresh(activity) },
                onCheckUpdate = { scope.launch { AppUpdater.check(manual = true) } },
                onDownloadUpdate = { scope.launch { AppUpdater.download() } },
                onInstallUpdate = { AppUpdater.install() }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        WatchStore.refresh(this)
    }

    @Suppress("unused")
    private fun roundProbe(): Int =
        resources.configuration.screenLayout and Configuration.SCREENLAYOUT_ROUND_MASK
}

package ru.mojashkola.watch.wear

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchStore.init(this)
        WatchSettings.init(this)
        val activity = this
        // Круглый экран (Galaxy Watch, Pixel Watch) или прямоугольный.
        val isRound = resources.configuration.isScreenRound

        setContent {
            val data by WatchStore.data.collectAsStateWithLifecycle()
            val savedAt by WatchStore.savedAt.collectAsStateWithLifecycle()
            val settings by WatchSettings.settings.collectAsStateWithLifecycle()
            WearScreen(
                data = data,
                savedAt = savedAt,
                isRound = isRound,
                settings = settings,
                onSettingsChange = { WatchSettings.update(activity, it) },
                onRefresh = { WatchStore.refresh(activity) }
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

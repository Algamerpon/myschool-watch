package ru.mojashkola.watch.sync

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import ru.mojashkola.watch.data.SchoolStore

/**
 * Телефонная сторона Data Layer: отвечает часам, когда они просят данные.
 *
 * Без этого был баг «на часах пусто»: если часы открывались первыми,
 * телефон узнавал о запросе только при следующем изменении данных.
 */
class PhoneDataService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WatchSync.PATH_REQUEST -> {
                Log.i(TAG, "часы просят данные")
                val data = SchoolStore.snapshot(this)
                WatchSync.pushIfAvailable(this, data)
            }
            else -> Unit
        }
    }

    private companion object {
        const val TAG = "PhoneDataService"
    }
}

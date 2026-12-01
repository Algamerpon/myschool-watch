package ru.mojashkola.watch.wear

import android.content.Context
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService

/**
 * Принимает данные от телефона. Работает, даже когда приложение на часах закрыто.
 *
 * Слушаем ДВА пути с данными: DataItem (постоянный) и Message (быстрый).
 * На практике DataItem иногда придерживается Play Services, и тогда спасает message.
 */
class WearDataService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        try {
            for (event in dataEvents) {
                val item = event.dataItem
                if (event.type == DataEvent.TYPE_CHANGED && item.uri.path == WatchStore.PATH_DATA) {
                    val bytes = item.data ?: continue
                    WatchStore.save(this, String(bytes, Charsets.UTF_8))
                }
            }
        } finally {
            dataEvents.release()
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        when (messageEvent.path) {
            WatchStore.PATH_DATA -> {
                val text = String(messageEvent.data, Charsets.UTF_8)
                if (text.isNotBlank()) WatchStore.save(this, text)
            }
            WatchStore.PATH_REFRESH -> WatchStore.refresh(this)
        }
    }
}

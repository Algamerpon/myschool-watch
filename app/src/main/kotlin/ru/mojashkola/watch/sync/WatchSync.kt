package ru.mojashkola.watch.sync

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolJson

/**
 * Телефон -> часы через Wearable Data Layer.
 *
 * Отправляем тремя путями сразу, потому что на практике DataItem иногда
 * не доезжает (часы в сне, Play Services придерживает передачу):
 *  1. DataItem — переживёт перезагрузку и доедет позже;
 *  2. Message с самими данными — если DataItem придержали;
 *  3. короткий сигнал «обновись» — чтобы часы перерисовались сразу.
 */
object WatchSync {

    private const val TAG = "WatchSync"

    const val PATH_DATA = "/school/data"
    const val PATH_REFRESH = "/school/refresh"
    /** Часы просят данные (открылись раньше телефона). */
    const val PATH_REQUEST = "/school/request"

    fun push(context: Context, data: SchoolData) {
        val app = context.applicationContext
        val payload = SchoolJson.encode(data).toByteArray(Charsets.UTF_8)

        Wearable.getDataClient(app)
            .putDataItem(PutDataRequest.create(PATH_DATA).setData(payload))
            .addOnSuccessListener { Log.i(TAG, "DataItem отправлен: ${payload.size} байт") }
            .addOnFailureListener { Log.w(TAG, "DataItem не отправлен", it) }

        val messageClient = Wearable.getMessageClient(app)
        Wearable.getNodeClient(app).connectedNodes
            .addOnSuccessListener { nodes: List<Node> ->
                if (nodes.isEmpty()) Log.w(TAG, "нет подключённых часов")
                nodes.forEach { node ->
                    messageClient.sendMessage(node.id, PATH_DATA, payload)
                        .addOnFailureListener { Log.w(TAG, "message с данными не ушёл", it) }
                    messageClient.sendMessage(node.id, PATH_REFRESH, ByteArray(0))
                }
            }
            .addOnFailureListener { Log.w(TAG, "не удалось получить список часов", it) }
    }

    /** Ответ на запрос часов: они открылись первыми и просят данные. */
    fun pushIfAvailable(context: Context, data: SchoolData) {
        if (data.days.isEmpty()) return
        push(context, data)
    }
}

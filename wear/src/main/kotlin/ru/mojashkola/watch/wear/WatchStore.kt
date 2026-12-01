package ru.mojashkola.watch.wear

import android.content.Context
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolJson

/**
 * Локальное хранилище на часах. Данные приходят от телефона через Data Layer
 * и кешируются, чтобы часы показывали расписание без телефона.
 */
object WatchStore {

    const val PATH_DATA = "/school/data"
    const val PATH_REFRESH = "/school/refresh"
    const val PATH_REQUEST = "/school/request"

    private const val PREFS = "watch_store_v1"
    private const val KEY_DATA = "data"
    private const val KEY_SAVED_AT = "saved_at"

    private val _data = MutableStateFlow(SchoolData())
    val data: StateFlow<SchoolData> = _data.asStateFlow()

    /** Когда последний раз приходили данные с телефона — для офлайн-подписи. */
    private val _savedAt = MutableStateFlow(0L)
    val savedAt: StateFlow<Long> = _savedAt.asStateFlow()

    @Volatile
    private var initialised = false

    fun init(context: Context) {
        if (initialised) return
        synchronized(this) {
            if (initialised) return
            val prefs = prefs(context)
            val raw = prefs.getString(KEY_DATA, null)
            _data.value = SchoolJson.decode(raw) ?: SchoolData()
            _savedAt.value = prefs.getLong(KEY_SAVED_AT, 0L)
            initialised = true
        }
    }

    fun save(context: Context, rawJson: String) {
        val app = context.applicationContext
        val parsed = SchoolJson.decode(rawJson) ?: return
        val now = System.currentTimeMillis()
        prefs(app).edit()
            .putString(KEY_DATA, rawJson)
            .putLong(KEY_SAVED_AT, now)
            .apply()
        _data.value = parsed
        _savedAt.value = now
    }

    /**
     * Просит данные у телефона и одновременно читает последний DataItem.
     * Вызывается при открытии приложения и при возврате на экран.
     */
    fun refresh(context: Context) {
        val app = context.applicationContext

        Wearable.getDataClient(app).dataItems
            .addOnSuccessListener { buffer ->
                try {
                    for (item in buffer) {
                        if (item.uri.path == PATH_DATA) {
                            val bytes = item.data ?: continue
                            save(app, String(bytes, Charsets.UTF_8))
                        }
                    }
                } finally {
                    buffer.release()
                }
            }

        // Часы могли открыться раньше телефона — просим свежие данные.
        val messageClient = Wearable.getMessageClient(app)
        Wearable.getNodeClient(app).connectedNodes
            .addOnSuccessListener { nodes: List<Node> ->
                nodes.forEach { node ->
                    messageClient.sendMessage(node.id, PATH_REQUEST, ByteArray(0))
                }
            }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

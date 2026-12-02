package ru.mojashkola.watch.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.mojashkola.watch.shared.model.SchoolData
import ru.mojashkola.watch.shared.model.SchoolJson
import ru.mojashkola.watch.sync.WatchSync

/**
 * Единственное хранилище данных на телефоне.
 * Любая запись автоматически уезжает на часы — отдельной кнопки «синхронизировать» не требуется.
 */
object SchoolStore {

    // v2: прежняя версия парсера могла положить оценки не на те уроки и
    // смешать расписания разных дней. Старый кэш не используем — данные
    // заново прочитаются с экрана «Моей школы».
    private const val PREFS = "school_store_v2"
    private const val LEGACY_PREFS = "school_store_v1"
    private const val KEY_DATA = "data"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val KEY_MIGRATED = "migrated_from_v1"

    private val _data = MutableStateFlow(SchoolData())
    val data: StateFlow<SchoolData> = _data.asStateFlow()

    private val _lastSyncAt = MutableStateFlow(0L)
    val lastSyncAt: StateFlow<Long> = _lastSyncAt.asStateFlow()

    @Volatile
    private var initialised = false

    fun init(context: Context) {
        if (initialised) return
        synchronized(this) {
            if (initialised) return
            val prefs = prefs(context)
            _data.value = SchoolJson.decode(prefs.getString(KEY_DATA, null)) ?: SchoolData()
            _lastSyncAt.value = prefs.getLong(KEY_LAST_SYNC, 0L)
            if (!prefs.getBoolean(KEY_MIGRATED, false)) {
                migrateFromLegacy(context.applicationContext, prefs)
            }
            initialised = true
        }
    }

    /**
     * Переход со старого хранилища.
     *
     * В v1 могли лежать оценки не на своих уроках. Новый кэш пуст, но часы
     * ещё помнят старые данные — отправляем им актуальное состояние (обычно
     * пустое), чтобы чужие оценки исчезли сразу, а не после открытия дневника.
     */
    private fun migrateFromLegacy(app: Context, prefs: android.content.SharedPreferences) {
        prefs.edit().putBoolean(KEY_MIGRATED, true).apply()
        val legacy = app.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (!legacy.contains(KEY_DATA)) return
        legacy.edit().clear().apply()
        runCatching { WatchSync.push(app, _data.value) }
    }

    fun snapshot(context: Context): SchoolData {
        init(context)
        return _data.value
    }

    fun save(context: Context, data: SchoolData) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        prefs(app).edit()
            .putString(KEY_DATA, SchoolJson.encode(data))
            .putLong(KEY_LAST_SYNC, now)
            .apply()
        _data.value = data
        _lastSyncAt.value = now
        WatchSync.push(app, data)
    }

    fun clear(context: Context) {
        val app = context.applicationContext
        prefs(app).edit().clear().apply()
        _data.value = SchoolData()
        _lastSyncAt.value = 0L
        WatchSync.push(app, SchoolData())
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

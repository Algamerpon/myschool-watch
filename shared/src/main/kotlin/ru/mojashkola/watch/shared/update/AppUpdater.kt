package ru.mojashkola.watch.shared.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Обновление приложения через GitHub Releases.
 *
 * Один общий код для телефона и часов: приложение знает только имя своего
 * APK-ассета (`app-release.apk` или `wear-release.apk`), скачивает его в
 * cache/updates и отдаёт системному установщику через FileProvider.
 * Подпись у обеих сборок одна и та же (debug-ключ), поэтому Android
 * принимает обновление поверх установленной версии.
 */
data class UpdateInfo(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long
)

sealed interface UpdateState {
    /** Проверка ещё не запускалась или о ней нечего сообщать. */
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val downloaded: Long, val total: Long) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class UpToDate(val version: String) : UpdateState
    data class Failed(val message: String) : UpdateState
}

object AppUpdater {

    private const val API_URL =
        "https://api.github.com/repos/Algamerpon/myschool-watch/releases/latest"
    private const val PREFS = "app_updater"
    private const val KEY_LAST_CHECK = "last_check"
    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L
    private const val USER_AGENT = "MoyashkolaWatch-Updater"

    /** Ответ на ручную проверку в сборке без публикуемого релиза. */
    const val SELF_UPDATE_OFF =
        "Эта сборка обновляется вручную: в GitHub её нет."

    private lateinit var appContext: Context
    private lateinit var assetName: String

    /**
     * Есть ли смысл проверять обновления. Имя APK приходит из сборки;
     * пустое имя выключает проверку (сборка без публикуемого релиза).
     */
    var enabled: Boolean = true
        private set

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun init(context: Context, assetName: String) {
        appContext = context.applicationContext
        this.assetName = assetName
        enabled = assetName.isNotBlank()
    }

    fun currentVersion(): String = runCatching {
        @Suppress("DEPRECATION")
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /**
     * Проверяет последний релиз. При [manual] = false сетевая ошибка не
     * показывается: приложение просто остаётся в обычном состоянии.
     */
    suspend fun check(manual: Boolean = false) {
        if (!::appContext.isInitialized) return
        if (!enabled) {
            if (manual) _state.value = UpdateState.Failed(SELF_UPDATE_OFF)
            return
        }
        if (!manual && recentlyChecked()) return

        _state.value = UpdateState.Checking
        try {
            val info = withContext(Dispatchers.IO) { fetchLatest() }
            val current = currentVersion()
            _state.value = if (isNewer(info.version, current)) {
                UpdateState.Available(info)
            } else {
                UpdateState.UpToDate(current)
            }
            markChecked()
        } catch (e: Exception) {
            _state.value = if (manual) {
                UpdateState.Failed(readableError(e))
            } else {
                UpdateState.Idle
            }
        }
    }

    /** Скачивает APK, обновляя прогресс в [state]. */
    suspend fun download() {
        if (!enabled) return
        val available = _state.value as? UpdateState.Available ?: return
        _state.value = UpdateState.Downloading(available.info, 0L, available.info.apkSize)
        try {
            val file = withContext(Dispatchers.IO) { downloadApk(available.info) }
            _state.value = UpdateState.Ready(available.info, file)
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(readableError(e))
        }
    }

    /**
     * Открывает системный установщик. Если Android ещё не разрешил установку
     * из этого приложения — отправляет в нужный раздел настроек.
     */
    fun install() {
        val ready = _state.value as? UpdateState.Ready ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appContext.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                appContext.startActivity(intent)
                toast("Разрешите установку и нажмите «Установить» ещё раз")
            } catch (e: Exception) {
                toast("Разрешите установку APK в настройках системы")
            }
            return
        }

        try {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.updates",
                ready.file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            toast("Не удалось открыть установщик: ${e.message}")
        }
    }

    // --- сеть -------------------------------------------------------------

    private fun fetchLatest(): UpdateInfo {
        val json = JSONObject(httpGet(API_URL))
        val version = normalizeVersion(json.optString("tag_name"))
        if (version.isBlank()) throw IOException("В релизе нет номера версии")

        val assets = json.optJSONArray("assets") ?: throw IOException("В релизе нет файлов")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name") == assetName) {
                val url = asset.optString("browser_download_url")
                if (url.isBlank()) throw IOException("У $assetName нет ссылки на скачивание")
                return UpdateInfo(
                    version = version,
                    notes = json.optString("body"),
                    apkUrl = url,
                    apkSize = asset.optLong("size")
                )
            }
        }
        throw IOException("В релизе нет $assetName")
    }

    private fun httpGet(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("GitHub ответил $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadApk(info: UpdateInfo): File {
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, assetName)
        val temp = File(dir, "$assetName.part")
        temp.delete()

        val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("User-Agent", USER_AGENT)
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("Сервер ответил $code")
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: info.apkSize
            var downloaded = 0L

            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        _state.value = UpdateState.Downloading(info, downloaded, total)
                    }
                }
            }

            if (info.apkSize > 0L && temp.length() != info.apkSize) {
                val actual = temp.length()
                temp.delete()
                throw IOException("Файл скачался не полностью: $actual из ${info.apkSize} байт")
            }
        } catch (e: Exception) {
            temp.delete()
            throw e
        } finally {
            connection.disconnect()
        }

        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) throw IOException("Не удалось сохранить APK")
        return target
    }

    // --- версии -----------------------------------------------------------

    fun isNewer(remote: String, current: String): Boolean {
        val a = parseVersion(remote) ?: return false
        val b = parseVersion(current) ?: return true
        for (i in 0..2) {
            if (a[i] != b[i]) return a[i] > b[i]
        }
        return false
    }

    private fun normalizeVersion(raw: String): String =
        Regex("""\d+\.\d+\.\d+""").find(raw)?.value.orEmpty()

    private fun parseVersion(raw: String): IntArray? {
        val match = Regex("""(\d+)\.(\d+)\.(\d+)""").find(raw) ?: return null
        return intArrayOf(
            match.groupValues[1].toInt(),
            match.groupValues[2].toInt(),
            match.groupValues[3].toInt()
        )
    }

    // --- служебное --------------------------------------------------------

    private fun recentlyChecked(): Boolean {
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return System.currentTimeMillis() - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS
    }

    private fun markChecked() {
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .apply()
    }

    private fun readableError(e: Exception): String = when (e) {
        is IOException -> e.message ?: "Нет связи с GitHub"
        else -> e.message ?: "Не удалось проверить обновления"
    }

    private fun toast(text: String) {
        Toast.makeText(appContext, text, Toast.LENGTH_LONG).show()
    }
}

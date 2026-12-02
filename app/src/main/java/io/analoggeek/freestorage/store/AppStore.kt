package io.analoggeek.freestorage.store

import android.content.Context
import io.analoggeek.freestorage.model.AppSettings
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.LogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class AppStore(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val dataDir: File = File(appContext.filesDir, "freestorage").apply { mkdirs() }
    val settingsFile: File = File(dataDir, "settings.json")
    val rcloneConfigFile: File = File(dataDir, "rclone.conf").apply {
        if (!exists()) {
            writeText("", Charsets.UTF_8)
        }
        setReadable(false, false)
        setReadable(true, true)
        setWritable(false, false)
        setWritable(true, true)
    }
    val logDir: File = File(appContext.filesDir, "logs").apply { mkdirs() }
    val vfsCacheRoot: File = File(appContext.cacheDir, "vfs").apply { mkdirs() }
    val safStageDir: File = File(appContext.cacheDir, "saf_stage").apply { mkdirs() }
    val vaultsDir: File = File(dataDir, "vaults").apply { mkdirs() }

    private val _drives = MutableStateFlow<List<DriveConfig>>(emptyList())
    val drives: StateFlow<List<DriveConfig>> = _drives.asStateFlow()

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val lock = Any()
    private var saveJob: Job? = null

    init {
        loadFromDisk()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            try {
                if (!settingsFile.exists()) return
                val root = JSONObject(settingsFile.readText(Charsets.UTF_8))
                _settings.value = AppSettings.fromJson(root.optJSONObject("settings"))
                val arr = root.optJSONArray("drives") ?: JSONArray()
                val loadedDrives = mutableListOf<DriveConfig>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    runCatching { DriveConfig.fromJson(obj) }.getOrNull()?.let { loadedDrives.add(it) }
                }
                _drives.value = loadedDrives
            } catch (e: Exception) {
                log("store", "Resetting corrupted settings state: ${e.message}")
            }
        }
    }

    fun persistNow() {
        synchronized(lock) {
            try {
                dataDir.mkdirs()
                val root = JSONObject().apply {
                    put("version", 1)
                    put("settings", _settings.value.toJson())
                    val drivesArr = JSONArray()
                    _drives.value.forEach { drivesArr.put(it.toJson()) }
                    put("drives", drivesArr)
                }
                val tmp = File(dataDir, "settings.json.tmp")
                tmp.writeText(root.toString(2), Charsets.UTF_8)
                if (!tmp.renameTo(settingsFile)) {
                    settingsFile.writeText(root.toString(2), Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (e: Exception) {
                log("store", "Could not persist settings: ${e.message}")
            }
        }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(150L)
            persistNow()
        }
    }

    fun findDrive(id: String): DriveConfig? =
        _drives.value.firstOrNull { it.id == id }

    fun addDrive(drive: DriveConfig) {
        synchronized(lock) {
            _drives.value = _drives.value + drive
        }
        scheduleSave()
    }

    fun updateDrive(id: String, transform: (DriveConfig) -> DriveConfig): DriveConfig? {
        var updated: DriveConfig? = null
        synchronized(lock) {
            _drives.value = _drives.value.map { current ->
                if (current.id == id) {
                    transform(current).also { updated = it }
                } else {
                    current
                }
            }
        }
        if (updated != null) scheduleSave()
        return updated
    }

    fun removeDrive(id: String) {
        synchronized(lock) {
            _drives.value = _drives.value.filterNot { it.id == id }
        }
        scheduleSave()
    }

    fun moveDrive(id: String, delta: Int) {
        synchronized(lock) {
            val list = _drives.value.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return
            val target = (idx + delta).coerceIn(0, list.lastIndex)
            if (target == idx) return
            val item = list.removeAt(idx)
            list.add(target, item)
            _drives.value = list
        }
        scheduleSave()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings): AppSettings {
        val next = synchronized(lock) {
            val updated = transform(_settings.value)
            _settings.value = updated
            updated
        }
        scheduleSave()
        return next
    }

    fun log(scopeName: String, message: String) {
        val iso = isoFormatter().format(Date())
        val safeMsg = Formatters.redactSecrets(message.trim())
        val entry = LogEntry(timestampIso = iso, scope = scopeName, message = safeMsg)
        synchronized(lock) {
            val next = (_logs.value + entry).takeLast(600)
            _logs.value = next
        }
        scope.launch {
            runCatching {
                val day = iso.substring(0, 10)
                val logFile = File(logDir, "freestorage-$day.log")
                logFile.appendText("$iso [$scopeName] $safeMsg\n", Charsets.UTF_8)
            }
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            _logs.value = emptyList()
        }
    }

    fun exportDiagnosticsText(engineVersion: String?): String {
        val sb = StringBuilder()
        sb.appendLine("=== FreeStorage Android Diagnostics ===")
        sb.appendLine("Engine: ${engineVersion ?: "unknown"}")
        sb.appendLine("Drives configured: ${_drives.value.size}")
        sb.appendLine("Theme: ${_settings.value.theme.wire} / ${_settings.value.accent.wire}")
        sb.appendLine("Low bandwidth: ${_settings.value.lowBandwidthMode} | Cache age: ${_settings.value.cacheMaxAge}")
        sb.appendLine("--- Recent Events ---")
        _logs.value.takeLast(120).forEach { entry ->
            sb.appendLine("${entry.timestampIso} [${entry.scope}] ${entry.message}")
        }
        return sb.toString()
    }

    private fun isoFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
}

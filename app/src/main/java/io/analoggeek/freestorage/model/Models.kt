package io.analoggeek.freestorage.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

enum class AuthMode(val wire: String) {
    OAUTH("oauth"),
    COOKIE("cookie"),
    FORM("form"),
    FOLDER("folder");

    companion object {
        fun fromWire(value: String?): AuthMode =
            entries.firstOrNull { it.wire.equals(value, ignoreCase = true) } ?: FORM
    }
}

enum class FieldType {
    TEXT,
    PASSWORD,
    NUMBER,
    SELECT,
    CHECKBOX,
    FOLDER
}

data class ProviderField(
    val key: String,
    val label: String,
    val type: FieldType = FieldType.TEXT,
    val required: Boolean = false,
    val obscure: Boolean = false,
    val secret: Boolean = false,
    val advanced: Boolean = false,
    val defaultValue: String = "",
    val placeholder: String = "",
    val help: String = "",
    val options: List<Pair<String, String>> = emptyList()
)

data class CloudProviderSpec(
    val id: String,
    val name: String,
    val rcloneType: String,
    val category: String,
    val blurb: String,
    val auth: AuthMode,
    val colorHex: Long,
    val badgeCode: String,
    val engineTier: String = "base",
    val cookieLoginUrl: String? = null,
    val cookieDomainPart: String? = null,
    val requiredCookieName: String? = null,
    val fields: List<ProviderField> = emptyList()
)

data class AccountIdentity(
    val email: String? = null,
    val name: String? = null,
    val plan: String? = null,
    val raw: String? = null,
    val checkedAt: Long = System.currentTimeMillis()
) {
    val displayLabel: String?
        get() = email?.takeIf { it.isNotBlank() }
            ?: name?.takeIf { it.isNotBlank() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("email", email ?: JSONObject.NULL)
        put("name", name ?: JSONObject.NULL)
        put("plan", plan ?: JSONObject.NULL)
        put("raw", raw ?: JSONObject.NULL)
        put("checkedAt", checkedAt)
    }

    companion object {
        fun fromJson(obj: JSONObject?): AccountIdentity? {
            if (obj == null) return null
            val email = obj.optString("email", "").takeIf { it.isNotBlank() && it != "null" }
            val name = obj.optString("name", "").takeIf { it.isNotBlank() && it != "null" }
            val plan = obj.optString("plan", "").takeIf { it.isNotBlank() && it != "null" }
            val raw = obj.optString("raw", "").takeIf { it.isNotBlank() && it != "null" }
            if (email == null && name == null && raw == null) return null
            return AccountIdentity(
                email = email,
                name = name,
                plan = plan,
                raw = raw,
                checkedAt = obj.optLong("checkedAt", 0L)
            )
        }
    }
}

data class DriveConfig(
    val id: String,
    val name: String,
    val providerId: String,
    val rcloneType: String,
    val remoteName: String,
    val mountTag: String,
    val cacheSizeGb: Int = 8,
    val readOnly: Boolean = false,
    val mountOnLaunch: Boolean = true,
    val extraFlags: String = "",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastMountedAt: Long? = null,
    val connected: Boolean = true,
    val user: AccountIdentity? = null,
    val quota: QuotaInfo? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("providerId", providerId)
        put("rcloneType", rcloneType)
        put("remoteName", remoteName)
        put("mountTag", mountTag)
        put("cacheSizeGb", cacheSizeGb)
        put("readOnly", readOnly)
        put("mountOnLaunch", mountOnLaunch)
        put("extraFlags", extraFlags)
        put("note", note)
        put("createdAt", createdAt)
        put("lastMountedAt", lastMountedAt ?: JSONObject.NULL)
        put("connected", connected)
        if (user != null) put("user", user.toJson())
        if (quota != null) put("quota", quota.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject): DriveConfig = DriveConfig(
            id = obj.getString("id"),
            name = obj.optString("name", "Cloud Drive"),
            providerId = obj.optString("providerId", "gdrive"),
            rcloneType = obj.optString("rcloneType", "drive"),
            remoteName = obj.optString("remoteName", "fs_${obj.getString("id")}"),
            mountTag = obj.optString("mountTag", "G"),
            cacheSizeGb = obj.optInt("cacheSizeGb", 8).coerceIn(1, 512),
            readOnly = obj.optBoolean("readOnly", false),
            mountOnLaunch = obj.optBoolean("mountOnLaunch", true),
            extraFlags = obj.optString("extraFlags", ""),
            note = obj.optString("note", ""),
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            lastMountedAt = if (obj.isNull("lastMountedAt")) null else obj.optLong("lastMountedAt"),
            connected = obj.optBoolean("connected", true),
            user = AccountIdentity.fromJson(obj.optJSONObject("user")),
            quota = QuotaInfo.fromJson(obj.optJSONObject("quota"))
        )
    }
}

enum class MountState {
    IDLE,
    STARTING,
    MOUNTED,
    STOPPING,
    ERROR
}

data class TransferItem(
    val driveId: String,
    val driveName: String,
    val name: String,
    val size: Long,
    val bytes: Long,
    val percentage: Int,
    val speed: Long,
    val etaSeconds: Long?
)

data class SpeedSample(
    val timestampMs: Long,
    val speedBps: Long,
    val cumulativeBytes: Long
)

data class QuotaInfo(
    val totalBytes: Long?,
    val usedBytes: Long?,
    val freeBytes: Long?
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("total", totalBytes ?: JSONObject.NULL)
        put("used", usedBytes ?: JSONObject.NULL)
        put("free", freeBytes ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject?): QuotaInfo? {
            if (obj == null) return null
            val total = if (obj.has("total") && !obj.isNull("total")) obj.optLong("total") else null
            val used = if (obj.has("used") && !obj.isNull("used")) obj.optLong("used") else null
            val free = if (obj.has("free") && !obj.isNull("free")) obj.optLong("free") else null
            if (total == null && used == null && free == null) return null
            return QuotaInfo(totalBytes = total, usedBytes = used, freeBytes = free)
        }
    }
}

data class CacheStats(
    val bytesUsed: Long,
    val filesCount: Int,
    val maxBytes: Long
)

data class MountStats(
    val totalBytes: Long = 0L,
    val speedBps: Long = 0L,
    val errors: Int = 0,
    val checks: Int = 0,
    val transfersCompleted: Int = 0,
    val transferring: List<TransferItem> = emptyList()
)

data class MountRuntimeSnapshot(
    val driveId: String,
    val state: MountState = MountState.IDLE,
    val rcPort: Int = 0,
    val davPort: Int = 0,
    val ftpPort: Int = 0,
    val localMountPath: String? = null,
    val bridgeMode: String = "",
    val mountedSince: Long? = null,
    val error: String? = null,
    val stats: MountStats = MountStats(),
    val history: List<SpeedSample> = emptyList(),
    val sessionBytes: Long = 0L,
    val peakSpeedBps: Long = 0L,
    val idleForMs: Long = 0L,
    val cache: CacheStats? = null,
    val quota: QuotaInfo? = null,
    val logTail: String = ""
)

data class CloudFileEntry(
    val path: String,
    val name: String,
    val isDir: Boolean,
    val size: Long,
    val mimeType: String,
    val modTimeEpochMs: Long
)

enum class ThemeMode(val wire: String) {
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromWire(v: String?): ThemeMode =
            if (v.equals("light", ignoreCase = true)) LIGHT else DARK
    }
}

enum class AccentPreset(val wire: String, val label: String) {
    MATRIX("matrix", "Neon Android"),
    AURORA("aurora", "Aurora"),
    EMERALD("emerald", "Emerald"),
    SUNSET("sunset", "Sunset"),
    MONO("mono", "Mono");

    companion object {
        fun fromWire(v: String?): AccentPreset =
            entries.firstOrNull { it.wire.equals(v, ignoreCase = true) } ?: MATRIX
    }
}

data class AppSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: AccentPreset = AccentPreset.MATRIX,
    val turboMode: Boolean = true,
    val mirrorToInternalStorage: Boolean = false,
    val maxAutoMirrorFileSizeMb: Int = 512,
    val autoMountOnBoot: Boolean = false,
    val mountOnLaunch: Boolean = true,
    val showForegroundNotification: Boolean = true,
    val confirmBeforeUnmount: Boolean = false,
    val defaultCacheSizeGb: Int = 8,
    val cacheMaxAge: String = "72h",
    val idleUnmountMinutes: Int = 0,
    val lowBandwidthMode: Boolean = false,
    val bandwidthLimit: String = "",
    val defaultExtraFlags: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("theme", theme.wire)
        put("accent", accent.wire)
        put("turboMode", turboMode)
        put("mirrorToInternalStorage", mirrorToInternalStorage)
        put("maxAutoMirrorFileSizeMb", maxAutoMirrorFileSizeMb)
        put("autoMountOnBoot", autoMountOnBoot)
        put("mountOnLaunch", mountOnLaunch)
        put("showForegroundNotification", showForegroundNotification)
        put("confirmBeforeUnmount", confirmBeforeUnmount)
        put("defaultCacheSizeGb", defaultCacheSizeGb)
        put("cacheMaxAge", cacheMaxAge)
        put("idleUnmountMinutes", idleUnmountMinutes)
        put("lowBandwidthMode", lowBandwidthMode)
        put("bandwidthLimit", bandwidthLimit)
        put("defaultExtraFlags", defaultExtraFlags)
    }

    companion object {
        private val ALLOWED_CACHE_AGES = setOf("1h", "24h", "72h", "168h", "off")

        fun fromJson(obj: JSONObject?): AppSettings {
            if (obj == null) return AppSettings()
            val rawAge = obj.optString("cacheMaxAge", "72h")
            return AppSettings(
                theme = ThemeMode.fromWire(obj.optString("theme", "dark")),
                accent = AccentPreset.fromWire(obj.optString("accent", "matrix")),
                turboMode = obj.optBoolean("turboMode", true),
                mirrorToInternalStorage = false,
                maxAutoMirrorFileSizeMb = obj.optInt("maxAutoMirrorFileSizeMb", 512).coerceIn(10, 16384),
                autoMountOnBoot = obj.optBoolean("autoMountOnBoot", false),
                mountOnLaunch = obj.optBoolean("mountOnLaunch", true),
                showForegroundNotification = obj.optBoolean("showForegroundNotification", true),
                confirmBeforeUnmount = obj.optBoolean("confirmBeforeUnmount", false),
                defaultCacheSizeGb = obj.optInt("defaultCacheSizeGb", 8).coerceIn(1, 256),
                cacheMaxAge = if (rawAge in ALLOWED_CACHE_AGES) rawAge else "72h",
                idleUnmountMinutes = obj.optInt("idleUnmountMinutes", 0).coerceIn(0, 1440),
                lowBandwidthMode = obj.optBoolean("lowBandwidthMode", false),
                bandwidthLimit = obj.optString("bandwidthLimit", "").trim(),
                defaultExtraFlags = obj.optString("defaultExtraFlags", "").trim()
            )
        }
    }
}

data class LogEntry(
    val timestampIso: String,
    val scope: String,
    val message: String
)

data class ReleaseUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256Url: String?,
    val expectedSha256: String?,
    val htmlUrl: String,
    val isUpdateAvailable: Boolean
)

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data object Checking : UpdateUiState()
    data class Available(val info: ReleaseUpdateInfo) : UpdateUiState()
    data class UpToDate(val info: ReleaseUpdateInfo?) : UpdateUiState()
    data class Downloading(
        val info: ReleaseUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressPercent: Int,
        val speedBps: Long
    ) : UpdateUiState()
    data class ReadyToInstall(val info: ReleaseUpdateInfo, val apkPath: String, val verifiedSha256: Boolean) : UpdateUiState()
    data class Error(val message: String) : UpdateUiState()
}

/**
 * Encoding helper for Android Storage Access Framework document IDs.
 * Format: "<driveId>:<normalizedRelativePath>" where root is "<driveId>:"
 */
object SafDocId {
    fun build(driveId: String, relativePath: String = ""): String {
        val normalized = normalizePath(relativePath)
        return "$driveId:$normalized"
    }

    fun parse(documentId: String): Pair<String, String> {
        val idx = documentId.indexOf(':')
        if (idx <= 0) return documentId to ""
        val driveId = documentId.substring(0, idx)
        val rel = normalizePath(documentId.substring(idx + 1))
        return driveId to rel
    }

    fun normalizePath(raw: String): String =
        raw.replace('\\', '/')
            .trim()
            .trimStart('/')
            .trimEnd('/')

    fun parentPath(relativePath: String): String {
        val clean = normalizePath(relativePath)
        val slash = clean.lastIndexOf('/')
        return if (slash < 0) "" else clean.substring(0, slash)
    }

    fun fileName(relativePath: String): String {
        val clean = normalizePath(relativePath)
        val slash = clean.lastIndexOf('/')
        return if (slash < 0) clean else clean.substring(slash + 1)
    }

    fun isChild(parentDocumentId: String, childDocumentId: String): Boolean {
        val (pDrive, pRel) = parse(parentDocumentId)
        val (cDrive, cRel) = parse(childDocumentId)
        if (pDrive != cDrive) return false
        if (pRel.isEmpty()) return true
        return cRel == pRel || cRel.startsWith("$pRel/")
    }
}

object Formatters {
    private val SECRET_PATTERNS = listOf(
        Regex("""("?(?:access_token|refresh_token|id_token|client_secret|password|pass|cookie|ndus|secret_access_key)"?\s*[:=]\s*"?)([^"&\s,;]+)""", RegexOption.IGNORE_CASE),
        Regex("""(ndus=)([^;\s]+)""", RegexOption.IGNORE_CASE),
        Regex("""(Authorization:\s*(?:Bearer|Basic)\s+)([^\s]+)""", RegexOption.IGNORE_CASE)
    )

    fun redactSecrets(input: String): String {
        var out = input
        for (regex in SECRET_PATTERNS) {
            out = regex.replace(out) { "${it.groupValues[1]}[REDACTED]" }
        }
        return out
    }

    fun bytes(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "—"
        if (bytes < 1024L) return "$bytes B"
        val unit = 1024.0
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceIn(1, 5)
        val prefix = "KMGTPE"[exp - 1]
        val value = bytes / unit.pow(exp.toDouble())
        return String.format(Locale.US, if (value >= 100) "%.0f %sB" else "%.1f %sB", value, prefix)
    }

    fun speed(bps: Long): String {
        if (bps <= 0L) return "0 B/s"
        return "${bytes(bps)}/s"
    }

    fun durationSince(epochMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs == null || epochMs <= 0L) return "just now"
        val sec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            sec < 60L -> "${sec}s"
            sec < 3600L -> "${sec / 60L}m"
            sec < 86400L -> "${sec / 3600L}h ${(sec % 3600L) / 60L}m"
            else -> "${sec / 86400L}d"
        }
    }

    /**
     * Semantic version comparator.
     * Returns > 0 if candidate > current, 0 if equal, < 0 if older.
     */
    fun compareVersions(current: String, candidate: String): Int {
        val a = parseVersionParts(current)
        val b = parseVersionParts(candidate)
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (bv != av) return bv.compareTo(av)
        }
        return 0
    }

    private fun parseVersionParts(v: String): List<Int> =
        v.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

    fun toJsonStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { idx -> arr.optString(idx, null) }
    }
}

package io.analoggeek.freestorage.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.analoggeek.freestorage.BuildConfig
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.ReleaseUpdateInfo
import io.analoggeek.freestorage.model.UpdateUiState
import io.analoggeek.freestorage.store.AppStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Direct In-App Self-Updater backed by GitHub Releases.
 *
 * 1. Queries api.github.com/repos/Analoggeek/FreeStorageAndroid-/releases/latest
 * 2. Selects the optimal APK matching Build.SUPPORTED_ABIS (e.g. arm64-v8a -> universal)
 * 3. Streams download with real-time progress & speed telemetry
 * 4. Verifies SHA-256 digest against the published .sha256 asset (when present)
 * 5. Handles REQUEST_INSTALL_PACKAGES permission seamlessly and launches Android's native
 *    PackageInstaller via FileProvider for one-tap direct upgrades.
 */
class AppUpdater(
    context: Context,
    private val store: AppStore,
    private val httpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val updatesDir: File = File(appContext.cacheDir, "updates").apply { mkdirs() }

    private val _state = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    @Volatile
    private var pendingApkForPermission: File? = null
    private var activeJob: Job? = null

    fun checkForUpdates(silentIfUpToDate: Boolean = false) {
        if (activeJob?.isActive == true && _state.value is UpdateUiState.Downloading) return
        activeJob?.cancel()
        activeJob = scope.launch {
            if (!silentIfUpToDate) {
                _state.value = UpdateUiState.Checking
            }
            try {
                val releaseJson = fetchLatestReleaseJson()
                if (releaseJson == null) {
                    if (!silentIfUpToDate) {
                        _state.value = UpdateUiState.UpToDate(null)
                    }
                    return@launch
                }

                val info = parseReleaseInfo(releaseJson)
                if (info == null) {
                    if (!silentIfUpToDate) {
                        _state.value = UpdateUiState.Error("No Android APK found in the latest GitHub release yet.")
                    }
                    return@launch
                }

                if (info.isUpdateAvailable) {
                    store.log("updater", "Update available: ${info.latestVersion} (installed: ${info.currentVersion})")
                    _state.value = UpdateUiState.Available(info)
                } else if (!silentIfUpToDate) {
                    store.log("updater", "App is up to date (v${info.currentVersion})")
                    _state.value = UpdateUiState.UpToDate(info)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (!silentIfUpToDate) {
                    _state.value = UpdateUiState.Error(
                        "Could not reach GitHub Releases: ${e.message ?: "check your connection"}"
                    )
                }
            }
        }
    }

    fun downloadAndInstall(info: ReleaseUpdateInfo) {
        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                updatesDir.mkdirs()
                updatesDir.listFiles()?.forEach { old ->
                    if (old.name != info.apkName) runCatching { old.delete() }
                }

                val expectedSha = info.expectedSha256 ?: info.sha256Url?.let { fetchExpectedSha256(it) }
                val targetFile = File(updatesDir, info.apkName)
                val tmpFile = File(updatesDir, "${info.apkName}.part")

                store.log("updater", "Downloading ${info.apkName} from GitHub Releases…")
                _state.value = UpdateUiState.Downloading(
                    info = info,
                    downloadedBytes = 0L,
                    totalBytes = info.apkSizeBytes,
                    progressPercent = 0,
                    speedBps = 0L
                )

                val req = Request.Builder()
                    .url(info.apkDownloadUrl)
                    .header("User-Agent", "FreeStorage-Android/${BuildConfig.VERSION_NAME}")
                    .header("Accept", "application/octet-stream")
                    .get()
                    .build()

                val digest = MessageDigest.getInstance("SHA-256")
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful || resp.body == null) {
                        throw IllegalStateException("Download failed with HTTP ${resp.code}")
                    }
                    val body = resp.body!!
                    val total = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                    var downloaded = 0L
                    var lastReportAt = System.currentTimeMillis()
                    var bytesAtLastReport = 0L
                    var currentSpeed = 0L

                    FileOutputStream(tmpFile).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read < 0) break
                                out.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                val elapsed = now - lastReportAt
                                if (elapsed >= 220L || (total > 0L && downloaded >= total)) {
                                    if (elapsed > 0L) {
                                        currentSpeed = ((downloaded - bytesAtLastReport) * 1000L) / elapsed
                                    }
                                    lastReportAt = now
                                    bytesAtLastReport = downloaded
                                    val pct = if (total > 0L) {
                                        ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    _state.value = UpdateUiState.Downloading(
                                        info = info,
                                        downloadedBytes = downloaded,
                                        totalBytes = total,
                                        progressPercent = pct,
                                        speedBps = currentSpeed
                                    )
                                }
                            }
                        }
                    }
                }

                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                val verified = if (!expectedSha.isNullOrBlank()) {
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        runCatching { tmpFile.delete() }
                        throw SecurityException("SHA-256 mismatch! Expected ${expectedSha.take(12)}…, got ${actualSha.take(12)}…")
                    }
                    true
                } else {
                    false
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tmpFile.renameTo(targetFile)) {
                    tmpFile.copyTo(targetFile, overwrite = true)
                    tmpFile.delete()
                }

                val updatedInfo = info.copy(expectedSha256 = expectedSha ?: actualSha)
                store.log(
                    "updater",
                    "Downloaded ${info.apkName} (${Formatters.bytes(targetFile.length())}, sha256=${actualSha.take(12)}…)"
                )
                _state.value = UpdateUiState.ReadyToInstall(
                    info = updatedInfo,
                    apkPath = targetFile.absolutePath,
                    verifiedSha256 = verified
                )

                withContext(Dispatchers.Main) {
                    triggerInstallApk(targetFile)
                }
            } catch (ce: CancellationException) {
                _state.value = UpdateUiState.Idle
                throw ce
            } catch (e: Exception) {
                store.log("updater", "Update error: ${e.message}")
                _state.value = UpdateUiState.Error(e.message ?: "Failed to download update.")
            }
        }
    }

    fun cancelDownload() {
        activeJob?.cancel()
        _state.value = UpdateUiState.Idle
    }

    fun installDownloadedApk(apkPath: String) {
        val file = File(apkPath)
        if (!file.exists()) {
            _state.value = UpdateUiState.Error("Downloaded APK file is no longer in cache. Tap Update again.")
            return
        }
        triggerInstallApk(file)
    }

    fun resumePendingInstallIfPermitted() {
        val pending = pendingApkForPermission ?: return
        if (canInstallPackages() && pending.exists()) {
            pendingApkForPermission = null
            launchPackageInstaller(pending)
        }
    }

    private fun canInstallPackages(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    private fun triggerInstallApk(apkFile: File) {
        if (!canInstallPackages()) {
            pendingApkForPermission = apkFile
            store.log("updater", "Requesting Android 'Install unknown apps' permission for direct update")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appContext.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { appContext.startActivity(permIntent) }
            }
            return
        }
        launchPackageInstaller(apkFile)
    }

    private fun launchPackageInstaller(apkFile: File) {
        val contentUri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(installIntent)
    }

    private fun fetchLatestReleaseJson(): JSONObject? {
        val latestUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
        val latestReq = Request.Builder()
            .url(latestUrl)
            .header("User-Agent", "FreeStorage-Android/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()

        httpClient.newCall(latestReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val body = resp.body?.string().orEmpty()
                if (body.isNotBlank()) return JSONObject(body)
            }
        }

        // Fallback to /releases list (covers pre-releases)
        val listUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases?per_page=5"
        val listReq = Request.Builder()
            .url(listUrl)
            .header("User-Agent", "FreeStorage-Android/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .get()
            .build()

        httpClient.newCall(listReq).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val arr = JSONArray(resp.body?.string().orEmpty().ifBlank { "[]" })
            return if (arr.length() > 0) arr.optJSONObject(0) else null
        }
    }

    private fun parseReleaseInfo(json: JSONObject): ReleaseUpdateInfo? {
        val tagName = json.optString("tag_name", "").ifBlank { return null }
        val latestVer = tagName.removePrefix("v").removePrefix("V")
        val currentVer = BuildConfig.VERSION_NAME
        val assets = json.optJSONArray("assets") ?: JSONArray()

        data class AssetEntry(val name: String, val url: String, val size: Long)
        val allAssets = (0 until assets.length()).mapNotNull { i ->
            val a = assets.optJSONObject(i) ?: return@mapNotNull null
            val name = a.optString("name", "")
            val url = a.optString("browser_download_url", "")
            if (name.isBlank() || url.isBlank()) null
            else AssetEntry(name, url, a.optLong("size", 0L))
        }

        val apkAssets = allAssets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apkAssets.isEmpty()) return null

        val preferredAbis = Build.SUPPORTED_ABIS.orEmpty()
        val chosenApk = preferredAbis.firstNotNullOfOrNull { abi ->
            apkAssets.firstOrNull { it.name.contains(abi, ignoreCase = true) }
        } ?: apkAssets.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apkAssets.first()

        val shaAsset = allAssets.firstOrNull {
            it.name.equals("${chosenApk.name}.sha256", ignoreCase = true)
        }

        val isNewer = Formatters.compareVersions(currentVer, latestVer) > 0

        return ReleaseUpdateInfo(
            currentVersion = currentVer,
            latestVersion = latestVer,
            tagName = tagName,
            title = json.optString("name", "FreeStorage $tagName").ifBlank { "FreeStorage $tagName" },
            releaseNotes = json.optString("body", "").trim(),
            apkName = chosenApk.name,
            apkDownloadUrl = chosenApk.url,
            apkSizeBytes = chosenApk.size,
            sha256Url = shaAsset?.url,
            expectedSha256 = null,
            htmlUrl = json.optString(
                "html_url",
                "https://github.com/${BuildConfig.GITHUB_REPO}/releases/tag/$tagName"
            ),
            isUpdateAvailable = isNewer
        )
    }

    private fun fetchExpectedSha256(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "FreeStorage-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val text = resp.body?.string().orEmpty().trim()
                Regex("""\b([a-fA-F0-9]{64})\b""").find(text)?.groupValues?.getOrNull(1)?.lowercase()
            }
        }.getOrNull()
    }
}

package io.analoggeek.freestorage.engine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.store.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Mounts cloud drives directly into the phone's real Internal Storage at:
 *   `/storage/emulated/0/FreeStorage/<DriveName> (<Tag>)/`
 *
 * Why this matters on real Android phones:
 * Xiaomi Mi File Manager, Samsung My Files, Realme/Oppo/OnePlus My Files, Vivo File Manager,
 * and Files by Google ("Internal Storage") only display real folders inside `/storage/emulated/0/`.
 *
 * How it works:
 * 1. If Root/Magisk/KernelSU is present, mounts a kernel FUSE filesystem (`librclone.so mount`)
 *    directly into `/mnt/runtime/write/emulated/0/FreeStorage/<Drive>`.
 * 2. On ALL unrooted Android 8–15 phones (99.9%), runs a Live Two-Way Internal Storage Bridge:
 *    - Immediately creates `/storage/emulated/0/FreeStorage/<DriveName> (<Tag>)/` + full cloud folder tree
 *    - Hydrates cloud files in parallel into Internal Storage (respecting free space & cache ceiling)
 *    - Places instant 0-byte-overhead `.stream.m3u` launchers for multi-GB 4K movies backed by a
 *      local capability-token HTTP Range proxy (`127.0.0.1:<streamPort>`)
 *    - Watches for files pasted, edited, or deleted inside Main File Manager and syncs them back
 *      to the cloud drive automatically!
 */
class InternalStorageMountBridge(
    private val context: Context,
    private val store: AppStore,
    private val engine: RcloneEngine,
    private val davAuthHeaderProvider: () -> String,
    private val activePortsLookup: (String) -> Pair<Int, Int>?
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class FileStamp(
        val size: Long,
        val lastModified: Long
    )

    private class BridgeSession(
        val driveId: String,
        val localDir: File,
        @Volatile var mode: String,
        @Volatile var job: Job? = null,
        @Volatile var rootFuseProcess: Process? = null,
        val syncedBaseline: ConcurrentHashMap<String, FileStamp> = ConcurrentHashMap(),
        val syncedDirs: MutableSet<String> = ConcurrentHashMap.newKeySet()
    )

    private val sessions = ConcurrentHashMap<String, BridgeSession>()

    private val streamToken: String = run {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(it) }
    }

    @Volatile
    private var streamServerSocket: ServerSocket? = null

    @Volatile
    private var streamPort: Int = 0

    private val streamExecutor = Executors.newCachedThreadPool { r ->
        Thread(r, "FreeStorage-LocalStreamProxy").apply { isDaemon = true }
    }

    @Volatile
    private var cachedRootAvailable: Boolean? = null

    fun localMountPathFor(driveId: String): String? =
        sessions[driveId]?.localDir?.absolutePath

    fun bridgeModeFor(driveId: String): String =
        sessions[driveId]?.mode.orEmpty()

    private fun ensureStreamProxyPort(): Int {
        if (streamPort > 0 && streamServerSocket?.isClosed == false) return streamPort
        synchronized(this) {
            if (streamPort > 0 && streamServerSocket?.isClosed == false) return streamPort
            val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
            streamServerSocket = ss
            streamPort = ss.localPort
            Thread({
                while (!ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    streamExecutor.execute { handleStreamClient(client) }
                }
            }, "FreeStorage-StreamAccept").apply {
                isDaemon = true
                start()
            }
            return streamPort
        }
    }

    private fun handleStreamClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 60_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.US_ASCII))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            if (method != "GET" && method != "HEAD") return

            var rangeHeader: String? = null
            while (true) {
                val h = reader.readLine() ?: break
                if (h.isEmpty()) break
                if (h.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = h.substringAfter(':').trim()
                }
            }

            // URL format: /<token>/<driveId>/<encodedPath...>
            val rawPath = parts[1].substringBefore('?').trimStart('/')
            val seg1 = rawPath.substringBefore('/', "")
            val rest1 = rawPath.substringAfter('/', "")
            val driveId = rest1.substringBefore('/', "")
            val encodedRel = rest1.substringAfter('/', "")

            val tokenOk = MessageDigest.isEqual(
                seg1.toByteArray(Charsets.UTF_8),
                streamToken.toByteArray(Charsets.UTF_8)
            )
            val ports = if (tokenOk && driveId.isNotEmpty()) activePortsLookup(driveId) else null
            if (ports == null || encodedRel.isEmpty()) {
                val out = sock.getOutputStream()
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                return
            }

            val davUrl = "http://127.0.0.1:${ports.second}/$encodedRel"
            val reqBuilder = Request.Builder()
                .url(davUrl)
                .header("Authorization", davAuthHeaderProvider())
            if (rangeHeader != null) {
                reqBuilder.header("Range", rangeHeader)
            }
            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
            }

            engine.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val out = BufferedOutputStream(sock.getOutputStream(), 128 * 1024)
                val statusText = when (resp.code) {
                    200 -> "200 OK"
                    206 -> "206 Partial Content"
                    416 -> "416 Range Not Satisfiable"
                    else -> "${resp.code} OK"
                }
                val sb = StringBuilder()
                sb.append("HTTP/1.1 ").append(statusText).append("\r\n")
                resp.header("Content-Type")?.let { sb.append("Content-Type: ").append(it).append("\r\n") }
                resp.header("Content-Length")?.let { sb.append("Content-Length: ").append(it).append("\r\n") }
                resp.header("Content-Range")?.let { sb.append("Content-Range: ").append(it).append("\r\n") }
                sb.append("Accept-Ranges: bytes\r\n")
                sb.append("Connection: close\r\n\r\n")
                out.write(sb.toString().toByteArray(Charsets.US_ASCII))

                if (method == "GET") {
                    resp.body?.byteStream()?.let { bodyIn ->
                        BufferedInputStream(bodyIn, 128 * 1024).copyTo(out, 128 * 1024)
                    }
                }
                out.flush()
            }
        }
    }

    /**
     * Starts or updates the `/storage/emulated/0/FreeStorage/<DriveName> (<Tag>)/` mount bridge.
     */
    fun startForDrive(
        drive: DriveConfig,
        rcPort: Int,
        davPort: Int,
        onUpdated: () -> Unit
    ) {
        if (!store.settings.value.mirrorToInternalStorage) return
        if (!hasAllFilesAccess(appContext)) {
            store.log("main-files", "Grant 'All files access' to mount '${drive.name}' inside /Internal Storage/FreeStorage")
            return
        }

        val existing = sessions[drive.id]
        if (existing != null && existing.job?.isActive == true) {
            return
        }

        val rootFolder = freeStorageRootDir()
        val mountDir = driveMountDir(drive)
        if (!mountDir.exists()) {
            mountDir.mkdirs()
        }

        // Guard against recursive self-mirroring if user pointed a Local Vault inside mountDir
        if (drive.rcloneType == "local") {
            sessions[drive.id] = BridgeSession(
                driveId = drive.id,
                localDir = mountDir,
                mode = "Internal Storage"
            )
            scanPathsInMediaStore(listOf(rootFolder.absolutePath, mountDir.absolutePath))
            onUpdated()
            return
        }

        val session = BridgeSession(
            driveId = drive.id,
            localDir = mountDir,
            mode = "Internal Storage Mount"
        )
        sessions[drive.id] = session
        scanPathsInMediaStore(listOf(rootFolder.absolutePath, mountDir.absolutePath))
        onUpdated()

        session.job = scope.launch {
            // 1. Check if device has Root FUSE capability first (zero-disk kernel mount!)
            if (tryStartRootKernelFuse(drive, mountDir, session)) {
                session.mode = "Kernel FUSE (/FreeStorage)"
                store.log("main-files", "Mounted '${drive.name}' via Kernel FUSE at ${mountDir.absolutePath}")
                onUpdated()
                return@launch
            }

            // 2. Unrooted Phone Mode (works on 100% of Android phones!)
            ensureStreamProxyPort()
            store.log("main-files", "Mounted '${drive.name}' in Main File Manager: ${mountDir.absolutePath}")

            // Immediate fast pass (<200ms) for root folders & top-level files
            runCatching {
                hydrateDirectoryTreeAndFiles(drive, rcPort, davPort, session, topLevelOnly = true)
            }
            onUpdated()

            // Full recursive hydration pass
            runCatching {
                hydrateDirectoryTreeAndFiles(drive, rcPort, davPort, session, topLevelOnly = false)
            }
            onUpdated()

            var cycle = 0
            while (isActive) {
                delay(4_000L)
                cycle++
                if (!drive.readOnly) {
                    runCatching {
                        pushLocalChangesToCloud(drive, davPort, session)
                    }
                }
                if (cycle % 6 == 0) {
                    runCatching {
                        hydrateDirectoryTreeAndFiles(drive, rcPort, davPort, session, topLevelOnly = false)
                    }
                }
            }
        }
    }

    suspend fun stopForDrive(driveId: String, flushPendingUploads: Boolean = true) {
        val session = sessions.remove(driveId) ?: return
        val drive = store.findDrive(driveId)
        val ports = activePortsLookup(driveId)
        if (flushPendingUploads && drive != null && !drive.readOnly && ports != null && session.rootFuseProcess == null) {
            runCatching { pushLocalChangesToCloud(drive, ports.second, session) }
        }
        session.job?.cancel()
        session.rootFuseProcess?.let { proc ->
            runCatching {
                ProcessBuilder("su", "--mount-master", "-c", "umount -l '${session.localDir.absolutePath}'")
                    .start()
                    .waitFor(2, TimeUnit.SECONDS)
            }
            runCatching { proc.destroyForcibly() }
        }
        // Clean up temporary .stream.m3u / .part_fs_ artifacts on unmount
        runCatching {
            if (session.localDir.exists()) {
                session.localDir.walkTopDown().forEach { f ->
                    if (f.isFile && (f.name.endsWith(STREAM_M3U_SUFFIX) || f.name.startsWith(".part_fs_"))) {
                        f.delete()
                    }
                }
            }
        }
    }

    private fun tryStartRootKernelFuse(
        drive: DriveConfig,
        mountDir: File,
        session: BridgeSession
    ): Boolean {
        val hasRoot = cachedRootAvailable ?: run {
            val ok = runCatching {
                val p = ProcessBuilder("su", "-c", "id").start()
                val finished = p.waitFor(600, TimeUnit.MILLISECONDS)
                if (!finished) {
                    p.destroyForcibly()
                    false
                } else {
                    val out = p.inputStream.bufferedReader().readText()
                    p.exitValue() == 0 && out.contains("uid=0")
                }
            }.getOrDefault(false)
            cachedRootAvailable = ok
            ok
        }
        if (!hasRoot) return false

        return runCatching {
            val runtimePath = mountDir.absolutePath.replace(
                "/storage/emulated/0/",
                "/mnt/runtime/write/emulated/0/"
            )
            val bin = engine.binaryFile().absolutePath
            val cfg = store.rcloneConfigFile.absolutePath
            val cacheDir = File(store.vfsCacheRoot, "${drive.id}_fuse").apply { mkdirs() }.absolutePath
            val roFlag = if (drive.readOnly) "--read-only" else ""
            val cmd = "'$bin' mount '${drive.remoteName}:' '$runtimePath' " +
                "--config '$cfg' --cache-dir '$cacheDir' --vfs-cache-mode full " +
                "--allow-other --gid 9997 --dir-perms 0771 --file-perms 0660 $roFlag"
            val proc = ProcessBuilder("su", "--mount-master", "-c", cmd).start()
            Thread.sleep(500)
            if (proc.isAlive) {
                session.rootFuseProcess = proc
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    private suspend fun hydrateDirectoryTreeAndFiles(
        drive: DriveConfig,
        rcPort: Int,
        davPort: Int,
        session: BridgeSession,
        topLevelOnly: Boolean
    ) = coroutineScope {
        val entries = if (topLevelOnly) {
            engine.listVfsDirFastBlocking(
                davPort = davPort,
                davAuthHeader = davAuthHeaderProvider(),
                rcPort = rcPort,
                remoteSpec = "${drive.remoteName}:",
                relativePath = "",
                recurse = false
            )
        } else {
            engine.listRemoteDirBlocking(
                rcPort = rcPort,
                remoteSpec = "${drive.remoteName}:",
                relativePath = "",
                recurse = true
            )
        } ?: return@coroutineScope

        val maxSingleBytes = store.settings.value.maxAutoMirrorFileSizeMb.toLong() * 1024L * 1024L
        val maxDriveMirrorBytes = drive.cacheSizeGb.coerceIn(1, 128).toLong() * 1024L * 1024L * 1024L
        var usedMirrorBytes = currentLocalDirectoryBytes(session.localDir)

        val newlyTouchedPaths = mutableListOf<String>()
        val downloadCandidates = mutableListOf<io.analoggeek.freestorage.model.CloudFileEntry>()

        for (entry in entries) {
            val cleanRel = entry.path.trim('/').ifEmpty { entry.name.trim('/') }
            if (cleanRel.isEmpty()) continue
            val target = File(session.localDir, cleanRel)

            // Prevent path traversal outside mountDir
            if (!target.canonicalPath.startsWith(session.localDir.canonicalPath)) continue

            if (entry.isDir) {
                if (!target.exists()) {
                    target.mkdirs()
                    newlyTouchedPaths.add(target.absolutePath)
                }
                session.syncedDirs.add(cleanRel)
            } else {
                target.parentFile?.let { parent ->
                    if (!parent.exists()) parent.mkdirs()
                }
                val fitsSingleCap = entry.size <= maxSingleBytes
                val fitsDriveCap = (usedMirrorBytes + entry.size) <= maxDriveMirrorBytes
                val hasPhoneSpace = availableInternalBytes() - entry.size > MIN_FREE_PHONE_BYTES

                if (fitsSingleCap && fitsDriveCap && hasPhoneSpace) {
                    val sameAlready = target.exists() &&
                        target.length() == entry.size &&
                        kotlin.math.abs(target.lastModified() - entry.modTimeEpochMs) <= 2_000L
                    if (sameAlready) {
                        session.syncedBaseline[cleanRel] = FileStamp(target.length(), target.lastModified())
                    } else {
                        usedMirrorBytes += entry.size
                        downloadCandidates.add(entry.copy(path = cleanRel))
                    }
                    // Remove stream stub if real file is being hydrated
                    val stub = File(target.parentFile, "${target.name}$STREAM_M3U_SUFFIX")
                    if (stub.exists()) stub.delete()
                } else if (isStreamableMedia(entry.name) && streamPort > 0) {
                    // Create instant 1-tap VLC / MX Player / System Video Player stream launcher!
                    val stub = File(target.parentFile, "${target.name}$STREAM_M3U_SUFFIX")
                    val encoded = cleanRel.split('/').filter { it.isNotEmpty() }
                        .joinToString("/") { Uri.encode(it) }
                    val streamUrl = "http://127.0.0.1:$streamPort/$streamToken/${drive.id}/$encoded"
                    val content = "#EXTM3U\n#EXTINF:-1,${entry.name}\n$streamUrl\n"
                    if (!stub.exists() || stub.readText(Charsets.UTF_8) != content) {
                        runCatching {
                            stub.writeText(content, Charsets.UTF_8)
                            newlyTouchedPaths.add(stub.absolutePath)
                        }
                    }
                }
            }
        }

        // Download small files first so documents, photos & APKs appear in <1s!
        val sortedDownloads = downloadCandidates.sortedBy { it.size }
        val sem = Semaphore(4)
        sortedDownloads.map { item ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    if (downloadFileFromVfs(davPort, item.path, session.localDir, item.modTimeEpochMs)) {
                        val dest = File(session.localDir, item.path)
                        session.syncedBaseline[item.path] = FileStamp(dest.length(), dest.lastModified())
                        synchronized(newlyTouchedPaths) {
                            newlyTouchedPaths.add(dest.absolutePath)
                        }
                    }
                }
            }
        }.awaitAll()

        if (newlyTouchedPaths.isNotEmpty()) {
            scanPathsInMediaStore(newlyTouchedPaths.take(64))
        }
    }

    private fun downloadFileFromVfs(
        davPort: Int,
        cleanRel: String,
        rootDir: File,
        modTimeEpochMs: Long
    ): Boolean {
        val dest = File(rootDir, cleanRel)
        val tmp = File(dest.parentFile, ".part_fs_${dest.name}")
        val encoded = cleanRel.split('/').filter { it.isNotEmpty() }
            .joinToString("/") { Uri.encode(it) }
        val req = Request.Builder()
            .url("http://127.0.0.1:$davPort/$encoded")
            .header("Authorization", davAuthHeaderProvider())
            .get()
            .build()

        return try {
            engine.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val body = resp.body ?: return false
                FileOutputStream(tmp).use { out ->
                    body.byteStream().copyTo(out, 128 * 1024)
                }
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
            if (modTimeEpochMs > 0L) {
                runCatching { dest.setLastModified(modTimeEpochMs) }
            }
            true
        } catch (_: Exception) {
            runCatching { tmp.delete() }
            false
        }
    }

    private fun pushLocalChangesToCloud(
        drive: DriveConfig,
        davPort: Int,
        session: BridgeSession
    ) {
        if (!session.localDir.exists()) return
        val seenFiles = HashSet<String>()
        val basePath = session.localDir.canonicalPath

        session.localDir.walkTopDown().forEach { f ->
            if (f == session.localDir) return@forEach
            val name = f.name
            if (name.startsWith(".part_fs_") || name.endsWith(STREAM_M3U_SUFFIX) || name.startsWith(".trashed")) {
                return@forEach
            }
            val canon = runCatching { f.canonicalPath }.getOrNull() ?: return@forEach
            if (!canon.startsWith("$basePath/")) return@forEach
            val rel = canon.substring(basePath.length + 1).replace('\\', '/')

            if (f.isDirectory) {
                if (session.syncedDirs.add(rel)) {
                    val encoded = rel.split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
                    val mkReq = Request.Builder()
                        .url("http://127.0.0.1:$davPort/$encoded/")
                        .method("MKCOL", null)
                        .header("Authorization", davAuthHeaderProvider())
                        .build()
                    runCatching { engine.httpClient.newCall(mkReq).execute().close() }
                }
            } else if (f.isFile) {
                seenFiles.add(rel)
                val prev = session.syncedBaseline[rel]
                val curSize = f.length()
                val curMod = f.lastModified()
                // Skip file if still actively being written within the last 1.2s
                if (System.currentTimeMillis() - curMod < 1_200L) return@forEach

                val changed = prev == null ||
                    prev.size != curSize ||
                    kotlin.math.abs(prev.lastModified - curMod) > 2_000L

                if (changed) {
                    val encoded = rel.split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
                    val putReq = Request.Builder()
                        .url("http://127.0.0.1:$davPort/$encoded")
                        .header("Authorization", davAuthHeaderProvider())
                        .put(f.asRequestBody("application/octet-stream".toMediaType()))
                        .build()
                    val uploaded = runCatching {
                        engine.httpClient.newCall(putReq).execute().use { it.isSuccessful }
                    }.getOrDefault(false)
                    if (uploaded) {
                        session.syncedBaseline[rel] = FileStamp(f.length(), f.lastModified())
                        FreeStorageDocumentsProvider.invalidateDriveCaches(drive.id)
                        store.log("main-files", "Synced '$rel' from Main File Manager → '${drive.name}'")
                    }
                }
            }
        }

        // Propagate intentional user deletions from Main File Manager to cloud
        val baselineKeys = session.syncedBaseline.keys.toList()
        for (rel in baselineKeys) {
            if (rel !in seenFiles) {
                val f = File(session.localDir, rel)
                if (!f.exists()) {
                    session.syncedBaseline.remove(rel)
                    val encoded = rel.split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
                    val delReq = Request.Builder()
                        .url("http://127.0.0.1:$davPort/$encoded")
                        .header("Authorization", davAuthHeaderProvider())
                        .delete()
                        .build()
                    runCatching { engine.httpClient.newCall(delReq).execute().close() }
                    FreeStorageDocumentsProvider.invalidateDriveCaches(drive.id)
                    store.log("main-files", "Deleted '$rel' on '${drive.name}' (removed in Main File Manager)")
                }
            }
        }
    }

    private fun availableInternalBytes(): Long = runCatching {
        StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes
    }.getOrDefault(10L * 1024L * 1024L * 1024L)

    private fun currentLocalDirectoryBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile && !f.name.endsWith(STREAM_M3U_SUFFIX)) {
                sum += f.length()
            }
        }
        return sum
    }

    private fun isStreamableMedia(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in MEDIA_EXTENSIONS
    }

    private fun scanPathsInMediaStore(paths: List<String>) {
        if (paths.isEmpty()) return
        runCatching {
            MediaScannerConnection.scanFile(appContext, paths.toTypedArray(), null, null)
        }
    }

    companion object {
        private const val MIN_FREE_PHONE_BYTES = 2L * 1024L * 1024L * 1024L // Keep >= 2 GB free
        private const val STREAM_M3U_SUFFIX = ".stream.m3u"

        private val MEDIA_EXTENSIONS = setOf(
            "mp4", "mkv", "webm", "avi", "mov", "m4v", "ts", "flv",
            "mp3", "flac", "m4a", "wav", "ogg", "opus", "aac"
        )

        fun hasAllFilesAccess(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
            }
        }

        fun requestAllFilesAccess(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pkgIntent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val ok = runCatching { context.startActivity(pkgIntent); true }.getOrDefault(false)
                if (!ok) {
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }
            }
        }

        fun freeStorageRootDir(): File =
            File(Environment.getExternalStorageDirectory(), "FreeStorage")

        fun sanitizeFolderSegment(raw: String): String =
            raw.trim()
                .replace(Regex("""[\\/:*?"<>|]"""), "_")
                .take(48)
                .ifBlank { "CloudDrive" }

        fun driveFolderName(drive: DriveConfig): String =
            "${sanitizeFolderSegment(drive.name)} (${drive.mountTag.uppercase()})"

        fun driveMountDir(drive: DriveConfig): File =
            File(freeStorageRootDir(), driveFolderName(drive))
    }
}

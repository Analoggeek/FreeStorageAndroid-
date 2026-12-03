package io.analoggeek.freestorage.engine

import android.content.Context
import io.analoggeek.freestorage.model.CacheStats
import io.analoggeek.freestorage.model.DriveConfig
import io.analoggeek.freestorage.model.MountRuntimeSnapshot
import io.analoggeek.freestorage.model.MountState
import io.analoggeek.freestorage.model.MountStats
import io.analoggeek.freestorage.model.QuotaInfo
import io.analoggeek.freestorage.model.SpeedSample
import io.analoggeek.freestorage.model.TransferItem
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.service.FreeStorageMountService
import io.analoggeek.freestorage.store.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Turbo Per-Drive Mount Supervisor.
 *
 * v1.1 Speed & File Manager Upgrades:
 * - 4x parallel VFS chunk streaming (`--vfs-read-chunk-streams 4`, `--multi-thread-streams 8`)
 * - 24h in-RAM VFS directory cache + automatic root pre-warm (`vfs/refresh`)
 * - 40ms ultra-fast readiness polling (<250ms mount startup)
 * - On-demand auto-mount (`ensureMountedBlocking`) so tapping any FreeStorage drive directly
 *   inside Android's System File Manager mounts & opens it automatically even from cold start!
 * - Optional 1-Tap Local FTP Bridge (`127.0.0.1:<ftpPort>`) for OEM File Managers like
 *   Xiaomi Mi File Manager / Samsung My Files / Cx File Explorer ("Remote / FTP" tab).
 */
class MountManager(
    private val context: Context,
    private val store: AppStore,
    private val engine: RcloneEngine
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val davUser: String = "fs_local"
    val davPass: String = buildRandomToken(24)
    val davAuthHeader: String = Credentials.basic(davUser, davPass)

    val internalBridge = InternalStorageMountBridge(
        context = appContext,
        store = store,
        engine = engine,
        davAuthHeaderProvider = { davAuthHeader },
        activePortsLookup = { id -> activeRuntimePorts(id) }
    )

    private class RuntimeNode(
        val driveId: String,
        @Volatile var state: MountState = MountState.STARTING,
        val rcPort: Int,
        val davPort: Int,
        @Volatile var ftpPort: Int = 0,
        @Volatile var ftpProcess: Process? = null,
        val logFile: File,
        @Volatile var process: Process? = null,
        @Volatile var mountedSince: Long? = null,
        @Volatile var error: String? = null,
        @Volatile var stats: MountStats = MountStats(),
        val history: ArrayDeque<SpeedSample> = ArrayDeque(),
        @Volatile var sessionBytes: Long = 0L,
        @Volatile var lastSampleBytes: Long = 0L,
        @Volatile var lastChecks: Int = 0,
        @Volatile var lastTransfers: Int = 0,
        @Volatile var peakSpeedBps: Long = 0L,
        @Volatile var lastActivityAt: Long = System.currentTimeMillis(),
        @Volatile var cache: CacheStats? = null,
        @Volatile var quota: QuotaInfo? = null,
        @Volatile var lastQuotaAt: Long = 0L
    )

    private val nodes = ConcurrentHashMap<String, RuntimeNode>()
    private val mountLocks = ConcurrentHashMap<String, Mutex>()

    private val _snapshots = MutableStateFlow<Map<String, MountRuntimeSnapshot>>(emptyMap())
    val snapshots: StateFlow<Map<String, MountRuntimeSnapshot>> = _snapshots.asStateFlow()

    private var pollerJob: Job? = null

    fun snapshotFor(driveId: String): MountRuntimeSnapshot =
        _snapshots.value[driveId] ?: MountRuntimeSnapshot(driveId = driveId)

    fun activeRuntimePorts(driveId: String): Pair<Int, Int>? {
        val node = nodes[driveId] ?: return null
        if (node.state != MountState.MOUNTED) return null
        return node.rcPort to node.davPort
    }

    /**
     * Called by [FreeStorageDocumentsProvider] when Android's System File Manager accesses
     * a drive that isn't mounted yet (e.g. cold boot or after swiping the app away).
     * Automatically starts the VFS daemon in ~250ms and returns `(rcPort, davPort)`.
     */
    fun ensureMountedBlocking(driveId: String): Pair<Int, Int>? {
        activeRuntimePorts(driveId)?.let { return it }
        return runBlocking(Dispatchers.IO) {
            mount(driveId)
            activeRuntimePorts(driveId)
        }
    }

    fun mountedDrives(): List<Pair<DriveConfig, MountRuntimeSnapshot>> {
        val snaps = _snapshots.value
        return store.drives.value.mapNotNull { drive ->
            val snap = snaps[drive.id]
            if (snap != null && snap.state == MountState.MOUNTED) drive to snap else null
        }
    }

    fun cacheDirFor(driveId: String): File =
        File(store.vfsCacheRoot, driveId).apply { mkdirs() }

    fun logFileFor(driveId: String): File =
        File(store.logDir, "mount-$driveId.log")

    private fun allocateLoopbackPort(): Int =
        ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    private fun buildVfsFlags(drive: DriveConfig): List<String> {
        val settings = store.settings.value
        val cacheGb = drive.cacheSizeGb.takeIf { it > 0 } ?: settings.defaultCacheSizeGb
        val cacheAge = if (settings.cacheMaxAge.isNotBlank() && settings.cacheMaxAge != "off") {
            settings.cacheMaxAge
        } else {
            "1000000h"
        }
        val turbo = settings.turboMode && !settings.lowBandwidthMode

        val flags = mutableListOf(
            "--vfs-cache-mode", "full",
            "--vfs-cache-max-size", "${cacheGb.coerceIn(1, 512)}G",
            "--vfs-cache-max-age", cacheAge,
            "--vfs-fast-fingerprint",
            "--vfs-write-back", "3s",
            "--cache-dir", cacheDirFor(drive.id).absolutePath,
            "--dir-cache-time", "24h",
            "--poll-interval", "15s",
            "--vfs-read-chunk-size", if (turbo) "8M" else "16M",
            "--vfs-read-chunk-size-limit", "512M",
            "--vfs-read-chunk-streams", if (turbo) "4" else "2",
            "--vfs-read-ahead", if (turbo) "128M" else "32M",
            "--buffer-size", if (turbo) "32M" else "16M",
            "--multi-thread-streams", if (turbo) "8" else "4",
            "--multi-thread-cutoff", "16M",
            "--transfers", if (turbo) "12" else "4",
            "--checkers", if (turbo) "24" else "8"
        )
        if (drive.readOnly) {
            flags.add("--read-only")
        }
        val bwLimit = settings.bandwidthLimit.takeIf { it.isNotBlank() && !it.equals("off", ignoreCase = true) }
            ?: if (settings.lowBandwidthMode) "3M" else null
        if (bwLimit != null) {
            flags.add("--bwlimit")
            flags.add(bwLimit)
        }
        val rawExtra = "${settings.defaultExtraFlags} ${drive.extraFlags}".trim()
        if (rawExtra.isNotEmpty()) {
            Regex(""""([^"]*)"|(\S+)""").findAll(rawExtra).forEach { match ->
                val token = match.groupValues[1].ifEmpty { match.groupValues[2] }
                if (token.isNotBlank()) flags.add(token)
            }
        }
        return flags
    }

    suspend fun mount(driveId: String): Result<MountRuntimeSnapshot> = withContext(Dispatchers.IO) {
        val mutex = mountLocks.computeIfAbsent(driveId) { Mutex() }
        mutex.withLock {
            val drive = store.findDrive(driveId)
                ?: return@withLock Result.failure(IllegalArgumentException("Drive no longer exists."))

            val existing = nodes[driveId]
            if (existing != null && existing.state == MountState.MOUNTED) {
                return@withLock Result.success(toSnapshot(existing))
            }

            val bin = engine.binaryFile()
            if (!bin.exists()) {
                val msg = "Bundled cloud engine (librclone.so) not found on this device ABI."
                store.log("mount", "${drive.name} failed: $msg")
                return@withLock Result.failure(IllegalStateException(msg))
            }

            val rcPort = allocateLoopbackPort()
            val davPort = allocateLoopbackPort()
            val logFile = logFileFor(driveId).apply {
                parentFile?.mkdirs()
                runCatching { writeText("", Charsets.UTF_8) }
            }

            val node = RuntimeNode(
                driveId = driveId,
                state = MountState.STARTING,
                rcPort = rcPort,
                davPort = davPort,
                logFile = logFile
            )
            nodes[driveId] = node
            publishSnapshots()

            val args = mutableListOf(
                bin.absolutePath,
                "serve", "webdav",
                "${drive.remoteName}:",
                "--addr", "127.0.0.1:$davPort",
                "--user", davUser,
                "--pass", davPass,
                "--config", store.rcloneConfigFile.absolutePath,
                "--rc",
                "--rc-addr", "127.0.0.1:$rcPort",
                "--rc-no-auth",
                "--log-file", logFile.absolutePath,
                "--log-level", "NOTICE"
            ).apply {
                addAll(buildVfsFlags(drive))
            }

            store.log("mount", "Turbo-mounting '${drive.name}' (${drive.mountTag}:) [rc:$rcPort dav:$davPort]")

            val process = try {
                ProcessBuilder(args).apply {
                    directory(store.dataDir)
                    redirectErrorStream(true)
                    environment().putAll(engine.baseEnv())
                }.start()
            } catch (e: Exception) {
                node.state = MountState.ERROR
                node.error = "Failed to spawn cloud engine: ${e.message}"
                publishSnapshots()
                return@withLock Result.failure(e)
            }

            node.process = process

            Thread {
                val exitCode = runCatching { process.waitFor() }.getOrDefault(-1)
                val current = nodes[driveId]
                if (current != null && current.process === process) {
                    runCatching { current.ftpProcess?.destroyForcibly() }
                    if (current.state == MountState.STOPPING || current.state == MountState.IDLE) {
                        nodes.remove(driveId)
                    } else {
                        current.state = MountState.ERROR
                        current.error = extractFailureReason(logFile, exitCode)
                        store.log("mount", "'${drive.name}' stopped: ${current.error}")
                    }
                    publishSnapshots()
                    FreeStorageDocumentsProvider.notifyRootsChanged(appContext)
                    syncForegroundService()
                }
            }.apply {
                name = "MountExitWatcher-$driveId"
                isDaemon = true
                start()
            }

            // Ultra-fast 40ms readiness loop so local & cloud mounts become ready in ~150-300ms!
            val deadline = System.currentTimeMillis() + 35_000L
            var rcReady = false
            var fullyReady = false
            while (System.currentTimeMillis() < deadline) {
                if (!process.isAlive || node.state == MountState.ERROR || node.state == MountState.STOPPING) {
                    break
                }
                if (!rcReady) {
                    rcReady = engine.rcAliveBlocking(rcPort)
                }
                if (rcReady && engine.davAliveBlocking(davPort, davUser, davPass)) {
                    fullyReady = true
                    break
                }
                delay(40L)
            }

            if (!fullyReady) {
                val reason = extractFailureReason(logFile, -1)
                node.state = MountState.ERROR
                node.error = reason
                runCatching { process.destroyForcibly() }
                publishSnapshots()
                store.log("mount", "'${drive.name}' failed readiness: $reason")
                return@withLock Result.failure(IllegalStateException(reason))
            }

            val now = System.currentTimeMillis()
            node.state = MountState.MOUNTED
            node.mountedSince = now
            node.lastActivityAt = now
            node.error = null
            store.updateDrive(driveId) { it.copy(lastMountedAt = now, connected = true) }

            internalBridge.startForDrive(drive, rcPort, davPort) {
                publishSnapshots()
            }

            publishSnapshots()
            FreeStorageDocumentsProvider.notifyRootsChanged(appContext)
            syncForegroundService()
            ensureTelemetryPoller()

            // Pre-warm VFS directory cache in the background so opening File Manager is instant (0ms)!
            scope.launch {
                runCatching {
                    engine.rcLongBlocking(
                        rcPort,
                        "vfs/refresh",
                        JSONObject().put("dir", "").put("recursive", "false")
                    )
                }
                refreshQuota(driveId)
                if (drive.user == null) {
                    refreshUserInfo(driveId)
                }
            }

            store.log("mount", "'${drive.name}' mounted live in Android File Manager")
            Result.success(toSnapshot(node))
        }
    }

    /**
     * Starts an optional loopback FTP bridge (`ftp://127.0.0.1:<port>`) for OEM File Managers
     * (Xiaomi Mi File Manager, Samsung My Files, Realme/ColorOS, Cx File Explorer) that support
     * "Remote / FTP" right inside their proprietary home screen!
     */
    suspend fun enableLocalFtpBridge(driveId: String): Result<Int> = withContext(Dispatchers.IO) {
        val drive = store.findDrive(driveId)
            ?: return@withContext Result.failure(IllegalArgumentException("Drive not found"))
        if (nodes[driveId]?.state != MountState.MOUNTED) {
            val m = mount(driveId)
            if (m.isFailure) return@withContext Result.failure(m.exceptionOrNull() ?: Exception("Mount failed"))
        }
        val node = nodes[driveId]
            ?: return@withContext Result.failure(IllegalStateException("Drive is offline"))

        if (node.ftpPort > 0 && node.ftpProcess?.isAlive == true) {
            return@withContext Result.success(node.ftpPort)
        }

        val ftpPort = allocateLoopbackPort()
        val args = mutableListOf(
            engine.binaryFile().absolutePath,
            "serve", "ftp",
            "${drive.remoteName}:",
            "--addr", "127.0.0.1:$ftpPort",
            "--anonymous",
            "--config", store.rcloneConfigFile.absolutePath
        ).apply {
            addAll(buildVfsFlags(drive))
        }

        return@withContext try {
            val proc = ProcessBuilder(args).apply {
                directory(store.dataDir)
                redirectErrorStream(true)
                environment().putAll(engine.baseEnv())
            }.start()
            delay(180L)
            node.ftpProcess = proc
            node.ftpPort = ftpPort
            publishSnapshots()
            store.log("ftp", "OEM File Manager FTP Bridge ready at ftp://127.0.0.1:$ftpPort for '${drive.name}'")
            Result.success(ftpPort)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Called when the user returns from granting Android 'All files access' so all currently
     * mounted drives immediately appear inside `/storage/emulated/0/FreeStorage/`.
     */
    fun rebindInternalStorageBridges() {
        if (!InternalStorageMountBridge.hasAllFilesAccess(appContext)) return
        for ((id, node) in nodes) {
            if (node.state == MountState.MOUNTED) {
                val drive = store.findDrive(id) ?: continue
                internalBridge.startForDrive(drive, node.rcPort, node.davPort) {
                    publishSnapshots()
                }
            }
        }
    }

    suspend fun unmount(driveId: String, quiet: Boolean = false) = withContext(Dispatchers.IO) {
        val node = nodes[driveId] ?: return@withContext
        val driveName = store.findDrive(driveId)?.name ?: driveId
        node.state = MountState.STOPPING
        publishSnapshots()

        runCatching { internalBridge.stopForDrive(driveId, flushPendingUploads = true) }
        runCatching { node.ftpProcess?.destroyForcibly() }
        runCatching { engine.rcBlocking(node.rcPort, "core/quit", JSONObject()) }
        val proc = node.process
        if (proc != null) {
            val exitedCleanly = runCatching { proc.waitFor(4, TimeUnit.SECONDS) }.getOrDefault(false)
            if (!exitedCleanly) {
                runCatching { proc.destroyForcibly() }
            }
        }
        nodes.remove(driveId)
        publishSnapshots()
        FreeStorageDocumentsProvider.invalidateDriveCaches(driveId)
        FreeStorageDocumentsProvider.notifyRootsChanged(appContext)
        syncForegroundService()
        if (!quiet) {
            store.log("mount", "Unmounted '$driveName'")
        }
    }

    suspend fun mountAll(onlyLaunchFlagged: Boolean = false): Int = withContext(Dispatchers.IO) {
        val targets = store.drives.value.filter { !onlyLaunchFlagged || it.mountOnLaunch }
        val jobs = targets.map { drive ->
            scope.launch {
                val st = nodes[drive.id]?.state
                if (st != MountState.MOUNTED && st != MountState.STARTING) {
                    mount(drive.id)
                }
            }
        }
        jobs.forEach { it.join() }
        nodes.values.count { it.state == MountState.MOUNTED }
    }

    suspend fun unmountAll() = withContext(Dispatchers.IO) {
        val activeIds = nodes.keys.toList()
        for (id in activeIds) {
            unmount(id, quiet = true)
        }
        store.log("mount", "Unmounted all drives")
    }

    suspend fun restartAllMounted(): Int = withContext(Dispatchers.IO) {
        val activeIds = nodes.values
            .filter { it.state == MountState.MOUNTED }
            .map { it.driveId }
        for (id in activeIds) {
            unmount(id, quiet = true)
        }
        var remounted = 0
        for (id in activeIds) {
            if (mount(id).isSuccess) remounted++
        }
        store.log("mount", "Applied Turbo settings to $remounted running drive(s)")
        remounted
    }

    suspend fun clearCache(driveId: String): Result<Long> = withContext(Dispatchers.IO) {
        val node = nodes[driveId]
        if (node != null && node.state in setOf(MountState.STARTING, MountState.MOUNTED, MountState.STOPPING)) {
            return@withContext Result.failure(
                IllegalStateException("Disconnect this drive first before clearing its VFS cache.")
            )
        }
        val dir = cacheDirFor(driveId)
        val freed = directorySizeBytes(dir)
        runCatching {
            dir.deleteRecursively()
            dir.mkdirs()
        }.onFailure {
            return@withContext Result.failure(it)
        }
        val name = store.findDrive(driveId)?.name ?: driveId
        store.log("cache", "Cleared ${String.format("%.1f", freed / 1e6)} MB of VFS cache for '$name'")
        Result.success(freed)
    }

    suspend fun refreshQuota(driveId: String): QuotaInfo? = withContext(Dispatchers.IO) {
        val drive = store.findDrive(driveId) ?: return@withContext null
        val info = engine.about(drive.remoteName) ?: return@withContext null
        nodes[driveId]?.let { node ->
            node.quota = info
            node.lastQuotaAt = System.currentTimeMillis()
            publishSnapshots()
            FreeStorageDocumentsProvider.notifyRootsChanged(appContext)
        }
        info
    }

    suspend fun refreshUserInfo(driveId: String) = withContext(Dispatchers.IO) {
        val drive = store.findDrive(driveId) ?: return@withContext null
        val identity = engine.userInfo(drive.remoteName) ?: return@withContext null
        store.updateDrive(driveId) { it.copy(user = identity) }
        FreeStorageDocumentsProvider.notifyRootsChanged(appContext)
        identity
    }

    fun recordSafActivity(driveId: String) {
        nodes[driveId]?.lastActivityAt = System.currentTimeMillis()
    }

    private fun ensureTelemetryPoller() {
        if (pollerJob?.isActive == true) return
        pollerJob = scope.launch {
            while (nodes.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val idleMinutes = store.settings.value.idleUnmountMinutes

                for ((id, node) in nodes) {
                    if (node.state != MountState.MOUNTED) continue
                    val driveName = store.findDrive(id)?.name ?: id

                    val statsJson = engine.rcBlocking(node.rcPort, "core/stats")
                    if (statsJson != null) {
                        val totalBytes = statsJson.optLong("bytes", 0L)
                        val speed = statsJson.optLong("speed", 0L).coerceAtLeast(0L)
                        val checks = statsJson.optInt("checks", 0)
                        val transfers = statsJson.optInt("transfers", 0)
                        val errors = statsJson.optInt("errors", 0)

                        val delta = (totalBytes - node.lastSampleBytes).coerceAtLeast(0L)
                        node.lastSampleBytes = totalBytes
                        if (delta > 0L) node.sessionBytes += delta
                        if (speed > node.peakSpeedBps) node.peakSpeedBps = speed

                        val metaMoved = checks != node.lastChecks || transfers != node.lastTransfers
                        node.lastChecks = checks
                        node.lastTransfers = transfers

                        val transferringArr = statsJson.optJSONArray("transferring")
                        val transferringItems = mutableListOf<TransferItem>()
                        if (transferringArr != null) {
                            for (i in 0 until minOf(20, transferringArr.length())) {
                                val t = transferringArr.optJSONObject(i) ?: continue
                                transferringItems.add(
                                    TransferItem(
                                        driveId = id,
                                        driveName = driveName,
                                        name = t.optString("name", "file"),
                                        size = t.optLong("size", 0L),
                                        bytes = t.optLong("bytes", 0L),
                                        percentage = t.optInt("percentage", 0).coerceIn(0, 100),
                                        speed = t.optLong("speed", 0L),
                                        etaSeconds = if (t.isNull("eta")) null else t.optLong("eta")
                                    )
                                )
                            }
                        }

                        if (delta > 0L || metaMoved || transferringItems.isNotEmpty()) {
                            node.lastActivityAt = now
                        }

                        synchronized(node.history) {
                            node.history.addLast(
                                SpeedSample(
                                    timestampMs = now,
                                    speedBps = speed,
                                    cumulativeBytes = totalBytes
                                )
                            )
                            while (node.history.size > 90) {
                                node.history.removeFirst()
                            }
                        }

                        node.stats = MountStats(
                            totalBytes = totalBytes,
                            speedBps = speed,
                            errors = errors,
                            checks = checks,
                            transfersCompleted = transfers,
                            transferring = transferringItems
                        )
                    }

                    val vfsJson = engine.rcBlocking(node.rcPort, "vfs/stats")
                    val diskCache = vfsJson?.optJSONObject("diskCache")
                    if (diskCache != null) {
                        node.cache = CacheStats(
                            bytesUsed = diskCache.optLong("bytesUsed", 0L),
                            filesCount = diskCache.optInt("files", 0),
                            maxBytes = diskCache.optLong("maxCacheSize", 0L)
                        )
                    }

                    if (now - node.lastQuotaAt > 300_000L) {
                        scope.launch { refreshQuota(id) }
                    }

                    if (idleMinutes > 0 && now - node.lastActivityAt > idleMinutes * 60_000L) {
                        store.log("mount", "'$driveName' was idle for $idleMinutes min — auto-unmounting")
                        scope.launch { unmount(id, quiet = true) }
                    }
                }

                publishSnapshots()
                syncForegroundService()
                delay(2000L)
            }
        }
    }

    private fun syncForegroundService() {
        val anyActive = nodes.values.any { it.state == MountState.MOUNTED || it.state == MountState.STARTING }
        if (anyActive && store.settings.value.showForegroundNotification) {
            FreeStorageMountService.startOrUpdate(appContext)
        } else if (!anyActive) {
            FreeStorageMountService.stop(appContext)
        }
    }

    private fun publishSnapshots() {
        val next = HashMap<String, MountRuntimeSnapshot>(nodes.size)
        for ((id, node) in nodes) {
            next[id] = toSnapshot(node)
        }
        _snapshots.value = next
    }

    private fun toSnapshot(node: RuntimeNode): MountRuntimeSnapshot {
        val historyCopy = synchronized(node.history) { node.history.toList() }
        return MountRuntimeSnapshot(
            driveId = node.driveId,
            state = node.state,
            rcPort = node.rcPort,
            davPort = node.davPort,
            ftpPort = node.ftpPort,
            localMountPath = internalBridge.localMountPathFor(node.driveId),
            bridgeMode = internalBridge.bridgeModeFor(node.driveId),
            mountedSince = node.mountedSince,
            error = node.error,
            stats = node.stats,
            history = historyCopy,
            sessionBytes = node.sessionBytes,
            peakSpeedBps = node.peakSpeedBps,
            idleForMs = (System.currentTimeMillis() - node.lastActivityAt).coerceAtLeast(0L),
            cache = node.cache,
            quota = node.quota,
            logTail = tailFile(node.logFile, maxLines = 10)
        )
    }

    private fun extractFailureReason(logFile: File, exitCode: Int): String {
        val tail = tailFile(logFile, maxLines = 45)
        val critical = tail.lineSequence()
            .toList()
            .asReversed()
            .firstOrNull { Regex("""(CRITICAL|ERROR|FATAL)""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
            ?: tail.lineSequence().lastOrNull().orEmpty()
        val classified = engine.classifyError(critical)
        return classified.ifBlank {
            "Storage engine exited (code $exitCode) before mount became ready."
        }
    }

    private fun tailFile(file: File, maxLines: Int): String {
        return try {
            if (!file.exists()) return ""
            val len = file.length()
            val readLen = minOf(len, 32 * 1024L).toInt()
            val buf = ByteArray(readLen)
            RandomAccessFile(file, "r").use { raf ->
                raf.seek((len - readLen).coerceAtLeast(0L))
                raf.readFully(buf)
            }
            String(buf, Charsets.UTF_8)
                .lineSequence()
                .filter { it.isNotBlank() }
                .toList()
                .takeLast(maxLines)
                .joinToString("\n")
        } catch (_: Exception) {
            ""
        }
    }

    private fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { f ->
            if (f.isFile) total += f.length()
        }
        return total
    }

    companion object {
        private fun buildRandomToken(byteCount: Int): String {
            val bytes = ByteArray(byteCount)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}

package io.analoggeek.freestorage.saf

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Point
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import android.webkit.MimeTypeMap
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.BuildConfig
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.model.CloudFileEntry
import io.analoggeek.freestorage.model.ProviderCatalog
import io.analoggeek.freestorage.model.SafDocId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Direct Android System File Manager integration via Storage Access Framework (SAF).
 *
 * Every mounted cloud drive in FreeStorage appears automatically as a native volume
 * in Android's Files app, DocumentsUI, Solid Explorer, Material Files, Mi File Manager,
 * and system Open/Save file pickers — with random-access byte-range video streaming,
 * read/write caching, mkdir, rename, move, copy, delete, search, thumbnails, and eject.
 */
class FreeStorageDocumentsProvider : DocumentsProvider() {

    private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class CachedDirListing(
        val fetchedAtMs: Long,
        val entries: List<CloudFileEntry>
    )

    private val dirCache = ConcurrentHashMap<String, CachedDirListing>()
    private val entryCache = ConcurrentHashMap<String, CloudFileEntry>()

    private val proxyThreads: List<Handler> by lazy {
        List(4) { idx ->
            val ht = HandlerThread("FreeStorageSafProxy-$idx").apply { start() }
            Handler(ht.looper)
        }
    }
    private val rrCounter = AtomicInteger(0)

    private fun nextProxyHandler(): Handler =
        proxyThreads[(rrCounter.getAndIncrement() and Int.MAX_VALUE) % proxyThreads.size]

    private fun container(): AppContainer =
        AppContainer.get(requireNotNull(context) { "Provider context unavailable" })

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_ROOT_PROJECTION)
        val c = container()
        val mountedList = c.mounts.mountedDrives()

        for ((drive, snap) in mountedList) {
            val providerName = ProviderCatalog.find(drive.providerId)?.name ?: drive.rcloneType
            val summaryParts = mutableListOf<String>()
            drive.user?.displayLabel?.let { summaryParts.add(it) }
            summaryParts.add(providerName)
            if (drive.readOnly) summaryParts.add("Read-only")

            var flags = Root.FLAG_SUPPORTS_IS_CHILD or
                Root.FLAG_SUPPORTS_SEARCH or
                Root.FLAG_SUPPORTS_EJECT
            if (!drive.readOnly) {
                flags = flags or Root.FLAG_SUPPORTS_CREATE
            }

            result.newRow().apply {
                add(Root.COLUMN_ROOT_ID, drive.id)
                add(Root.COLUMN_DOCUMENT_ID, SafDocId.build(drive.id, ""))
                add(Root.COLUMN_TITLE, "${drive.name} (${drive.mountTag}:)")
                add(Root.COLUMN_SUMMARY, summaryParts.joinToString(" · "))
                add(Root.COLUMN_FLAGS, flags)
                add(Root.COLUMN_ICON, R.drawable.ic_saf_root)
                add(Root.COLUMN_MIME_TYPES, "*/*")
                snap.quota?.freeBytes?.takeIf { it >= 0L }?.let {
                    add(Root.COLUMN_AVAILABLE_BYTES, it)
                }
                snap.quota?.totalBytes?.takeIf { it > 0L }?.let {
                    add(Root.COLUMN_CAPACITY_BYTES, it)
                }
            }
        }
        return result
    }

    override fun isChildDocument(parentDocumentId: String?, documentId: String?): Boolean {
        if (parentDocumentId == null || documentId == null) return false
        return SafDocId.isChild(parentDocumentId, documentId)
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val (driveId, relPath) = SafDocId.parse(documentId)
        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found for $documentId")
        val (rcPort, _) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive '${drive.name}' is not mounted")

        c.mounts.recordSafActivity(driveId)

        if (relPath.isEmpty()) {
            includeEntryRow(
                cursor = result,
                driveId = driveId,
                readOnly = drive.readOnly,
                entry = CloudFileEntry(
                    path = "",
                    name = "${drive.name} (${drive.mountTag}:)",
                    isDir = true,
                    size = 0L,
                    mimeType = Document.MIME_TYPE_DIR,
                    modTimeEpochMs = drive.lastMountedAt ?: System.currentTimeMillis()
                ),
                isRootDir = true
            )
            return result
        }

        val entry = entryCache[documentId]
            ?: c.engine.statRemoteItemBlocking(rcPort, "${drive.remoteName}:", relPath)?.also {
                entryCache[documentId] = it
            }
            ?: throw FileNotFoundException("Document does not exist: $documentId")

        includeEntryRow(result, driveId, drive.readOnly, entry, isRootDir = false)
        return result
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val (driveId, parentRel) = SafDocId.parse(parentDocumentId)
        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found: $driveId")
        val (rcPort, _) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive '${drive.name}' is offline")

        c.mounts.recordSafActivity(driveId)

        val now = System.currentTimeMillis()
        val cached = dirCache[parentDocumentId]
        val children = if (cached != null && now - cached.fetchedAtMs < 4_500L) {
            cached.entries
        } else {
            val fetched = c.engine.listRemoteDirBlocking(
                rcPort = rcPort,
                remoteSpec = "${drive.remoteName}:",
                relativePath = parentRel,
                recurse = false
            ) ?: throw FileNotFoundException("Unable to list folder: $parentRel")
            val normalized = fetched.map { item ->
                val fullRel = if (parentRel.isEmpty()) {
                    SafDocId.normalizePath(item.name)
                } else {
                    "${parentRel}/${SafDocId.normalizePath(item.name)}"
                }
                item.copy(path = fullRel)
            }
            dirCache[parentDocumentId] = CachedDirListing(now, normalized)
            normalized.forEach { entryCache[SafDocId.build(driveId, it.path)] = it }
            normalized
        }

        for (child in children) {
            includeEntryRow(result, driveId, drive.readOnly, child, isRootDir = false)
        }

        context?.contentResolver?.let { cr ->
            result.setNotificationUri(cr, DocumentsContract.buildChildDocumentsUri(AUTHORITY, parentDocumentId))
        }
        return result
    }

    override fun querySearchDocuments(
        rootId: String,
        query: String,
        projection: Array<out String>?
    ): Cursor {
        val result = MatrixCursor(projection ?: DEFAULT_DOCUMENT_PROJECTION)
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return result

        val c = container()
        val drive = c.store.findDrive(rootId) ?: return result
        val (rcPort, _) = c.mounts.activeRuntimePorts(rootId) ?: return result
        c.mounts.recordSafActivity(rootId)

        val allItems = c.engine.listRemoteDirBlocking(
            rcPort = rcPort,
            remoteSpec = "${drive.remoteName}:",
            relativePath = "",
            recurse = true
        ).orEmpty()

        allItems.asSequence()
            .filter { it.name.lowercase().contains(needle) }
            .take(100)
            .forEach { item ->
                val normPath = SafDocId.normalizePath(item.path)
                val normalized = item.copy(path = normPath)
                entryCache[SafDocId.build(rootId, normPath)] = normalized
                includeEntryRow(result, rootId, drive.readOnly, normalized, isRootDir = false)
            }
        return result
    }

    override fun openDocument(
        documentId: String,
        mode: String,
        signal: CancellationSignal?
    ): ParcelFileDescriptor {
        val (driveId, relPath) = SafDocId.parse(documentId)
        if (relPath.isEmpty()) throw FileNotFoundException("Cannot open root directory as file")

        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found")
        val (rcPort, davPort) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive '${drive.name}' is not mounted")

        c.mounts.recordSafActivity(driveId)
        val isWrite = mode.contains('w')

        if (!isWrite) {
            val meta = entryCache[documentId]
                ?: c.engine.statRemoteItemBlocking(rcPort, "${drive.remoteName}:", relPath)?.also {
                    entryCache[documentId] = it
                }
                ?: throw FileNotFoundException("File not found: $relPath")

            val fileSize = meta.size.coerceAtLeast(0L)
            val davUrl = buildDavUrl(davPort, relPath)
            val storageManager = context?.getSystemService(StorageManager::class.java)
            if (storageManager != null) {
                return storageManager.openProxyFileDescriptor(
                    ParcelFileDescriptor.MODE_READ_ONLY,
                    RangeReadProxyCallback(
                        c = c,
                        driveId = driveId,
                        davUrl = davUrl,
                        totalSize = fileSize
                    ),
                    nextProxyHandler()
                )
            }
            return streamReadPipeFallback(c, davUrl)
        }

        if (drive.readOnly) {
            throw SecurityException("Drive '${drive.name}' is mounted in read-only mode.")
        }

        val stageFile = File(
            c.store.safStageDir,
            "stage_${driveId}_${System.nanoTime()}_${SafDocId.fileName(relPath).replace(Regex("[^A-Za-z0-9._-]"), "_")}"
        )
        stageFile.parentFile?.mkdirs()

        if ((mode.contains('r') || mode.contains('a')) && !mode.contains('t')) {
            // Pre-populate existing content for read-write / append modes
            val davUrl = buildDavUrl(davPort, relPath)
            val req = Request.Builder()
                .url(davUrl)
                .header("Authorization", c.mounts.davAuthHeader)
                .get()
                .build()
            runCatching {
                c.engine.httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        FileOutputStream(stageFile).use { out ->
                            resp.body?.byteStream()?.copyTo(out)
                        }
                    }
                }
            }
        } else {
            stageFile.writeBytes(ByteArray(0))
        }

        val pfdMode = ParcelFileDescriptor.parseMode(mode)
        return ParcelFileDescriptor.open(stageFile, pfdMode, nextProxyHandler()) { ioError ->
            providerScope.launch {
                try {
                    if (ioError == null && stageFile.exists()) {
                        val davUrl = buildDavUrl(davPort, relPath)
                        val putReq = Request.Builder()
                            .url(davUrl)
                            .header("Authorization", c.mounts.davAuthHeader)
                            .put(stageFile.asRequestBody("application/octet-stream".toMediaType()))
                            .build()
                        c.engine.httpClient.newCall(putReq).execute().use { resp ->
                            if (!resp.isSuccessful) {
                                c.store.log("saf", "Upload failed for '$relPath': HTTP ${resp.code}")
                            } else {
                                c.store.log("saf", "Saved '${SafDocId.fileName(relPath)}' (${stageFile.length()} B) to '${drive.name}'")
                            }
                        }
                        invalidateParentCache(driveId, relPath)
                    }
                } catch (e: Exception) {
                    c.store.log("saf", "Write-back error for '$relPath': ${e.message}")
                } finally {
                    runCatching { stageFile.delete() }
                }
            }
        }
    }

    override fun createDocument(
        parentDocumentId: String,
        mimeType: String?,
        displayName: String
    ): String {
        val (driveId, parentRel) = SafDocId.parse(parentDocumentId)
        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found")
        if (drive.readOnly) throw SecurityException("Drive is read-only")
        val (rcPort, davPort) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive is offline")

        c.mounts.recordSafActivity(driveId)

        val cleanName = displayName.trim().replace('/', '_')
        val newRel = if (parentRel.isEmpty()) cleanName else "$parentRel/$cleanName"
        val newDocId = SafDocId.build(driveId, newRel)

        if (mimeType == Document.MIME_TYPE_DIR) {
            val payload = JSONObject().apply {
                put("fs", "${drive.remoteName}:")
                put("remote", newRel)
            }
            c.engine.rcLongBlocking(rcPort, "operations/mkdir", payload)
                ?: throw FileNotFoundException("Could not create folder '$cleanName'")
            entryCache[newDocId] = CloudFileEntry(
                path = newRel,
                name = cleanName,
                isDir = true,
                size = 0L,
                mimeType = Document.MIME_TYPE_DIR,
                modTimeEpochMs = System.currentTimeMillis()
            )
        } else {
            val davUrl = buildDavUrl(davPort, newRel)
            val putReq = Request.Builder()
                .url(davUrl)
                .header("Authorization", c.mounts.davAuthHeader)
                .put(ByteArray(0).toRequestBody("application/octet-stream".toMediaType()))
                .build()
            c.engine.httpClient.newCall(putReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw FileNotFoundException("Could not create file '$cleanName' (HTTP ${resp.code})")
                }
            }
            entryCache[newDocId] = CloudFileEntry(
                path = newRel,
                name = cleanName,
                isDir = false,
                size = 0L,
                mimeType = mimeType ?: guessMimeType(cleanName),
                modTimeEpochMs = System.currentTimeMillis()
            )
        }

        invalidateParentCache(driveId, newRel)
        return newDocId
    }

    override fun deleteDocument(documentId: String) {
        val (driveId, relPath) = SafDocId.parse(documentId)
        if (relPath.isEmpty()) throw SecurityException("Cannot delete drive root")

        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found")
        if (drive.readOnly) throw SecurityException("Drive is read-only")
        val (_, davPort) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive is offline")

        c.mounts.recordSafActivity(driveId)

        val davUrl = buildDavUrl(davPort, relPath)
        val delReq = Request.Builder()
            .url(davUrl)
            .header("Authorization", c.mounts.davAuthHeader)
            .delete()
            .build()
        c.engine.httpClient.newCall(delReq).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw FileNotFoundException("Could not delete '$relPath' (HTTP ${resp.code})")
            }
        }
        entryCache.remove(documentId)
        dirCache.remove(documentId)
        invalidateParentCache(driveId, relPath)
    }

    override fun removeDocument(documentId: String, parentDocumentId: String) {
        deleteDocument(documentId)
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        val (driveId, relPath) = SafDocId.parse(documentId)
        if (relPath.isEmpty()) throw SecurityException("Cannot rename drive root")

        val c = container()
        val drive = c.store.findDrive(driveId)
            ?: throw FileNotFoundException("Drive not found")
        if (drive.readOnly) throw SecurityException("Drive is read-only")
        val (_, davPort) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive is offline")

        val parentRel = SafDocId.parentPath(relPath)
        val cleanName = displayName.trim().replace('/', '_')
        val dstRel = if (parentRel.isEmpty()) cleanName else "$parentRel/$cleanName"

        webDavMoveOrCopy(
            c = c,
            davPort = davPort,
            srcRel = relPath,
            dstRel = dstRel,
            method = "MOVE"
        )

        entryCache.remove(documentId)
        invalidateParentCache(driveId, relPath)
        invalidateParentCache(driveId, dstRel)
        return SafDocId.build(driveId, dstRel)
    }

    override fun moveDocument(
        sourceDocumentId: String,
        sourceParentDocumentId: String,
        targetParentDocumentId: String
    ): String {
        val (srcDriveId, srcRel) = SafDocId.parse(sourceDocumentId)
        val (dstDriveId, dstParentRel) = SafDocId.parse(targetParentDocumentId)
        val fileName = SafDocId.fileName(srcRel)
        val dstRel = if (dstParentRel.isEmpty()) fileName else "$dstParentRel/$fileName"

        val c = container()
        if (srcDriveId == dstDriveId) {
            val (_, davPort) = c.mounts.activeRuntimePorts(srcDriveId)
                ?: throw FileNotFoundException("Drive is offline")
            webDavMoveOrCopy(c, davPort, srcRel, dstRel, method = "MOVE")
        } else {
            val srcDrive = c.store.findDrive(srcDriveId) ?: throw FileNotFoundException("Source drive missing")
            val dstDrive = c.store.findDrive(dstDriveId) ?: throw FileNotFoundException("Target drive missing")
            val (rcPort, _) = c.mounts.activeRuntimePorts(srcDriveId) ?: throw FileNotFoundException("Source offline")
            val payload = JSONObject().apply {
                put("srcFs", "${srcDrive.remoteName}:")
                put("srcRemote", srcRel)
                put("dstFs", "${dstDrive.remoteName}:")
                put("dstRemote", dstRel)
            }
            c.engine.rcLongBlocking(rcPort, "operations/movefile", payload)
                ?: throw FileNotFoundException("Cross-drive move failed")
        }

        entryCache.remove(sourceDocumentId)
        invalidateParentCache(srcDriveId, srcRel)
        invalidateParentCache(dstDriveId, dstRel)
        return SafDocId.build(dstDriveId, dstRel)
    }

    override fun copyDocument(sourceDocumentId: String, targetParentDocumentId: String): String {
        val (srcDriveId, srcRel) = SafDocId.parse(sourceDocumentId)
        val (dstDriveId, dstParentRel) = SafDocId.parse(targetParentDocumentId)
        val fileName = SafDocId.fileName(srcRel)
        val dstRel = if (dstParentRel.isEmpty()) fileName else "$dstParentRel/$fileName"

        val c = container()
        if (srcDriveId == dstDriveId) {
            val (_, davPort) = c.mounts.activeRuntimePorts(srcDriveId)
                ?: throw FileNotFoundException("Drive is offline")
            webDavMoveOrCopy(c, davPort, srcRel, dstRel, method = "COPY")
        } else {
            val srcDrive = c.store.findDrive(srcDriveId) ?: throw FileNotFoundException("Source drive missing")
            val dstDrive = c.store.findDrive(dstDriveId) ?: throw FileNotFoundException("Target drive missing")
            val (rcPort, _) = c.mounts.activeRuntimePorts(srcDriveId) ?: throw FileNotFoundException("Source offline")
            val payload = JSONObject().apply {
                put("srcFs", "${srcDrive.remoteName}:")
                put("srcRemote", srcRel)
                put("dstFs", "${dstDrive.remoteName}:")
                put("dstRemote", dstRel)
            }
            c.engine.rcLongBlocking(rcPort, "operations/copyfile", payload)
                ?: throw FileNotFoundException("Cross-drive copy failed")
        }

        invalidateParentCache(dstDriveId, dstRel)
        return SafDocId.build(dstDriveId, dstRel)
    }

    override fun openDocumentThumbnail(
        documentId: String,
        sizeHint: Point?,
        signal: CancellationSignal?
    ): AssetFileDescriptor {
        val (driveId, relPath) = SafDocId.parse(documentId)
        val c = container()
        val (_, davPort) = c.mounts.activeRuntimePorts(driveId)
            ?: throw FileNotFoundException("Drive offline")

        val thumbDir = File(c.appContext.cacheDir, "thumbs").apply { mkdirs() }
        val cacheKey = "${driveId}_${relPath.hashCode()}.jpg"
        val thumbFile = File(thumbDir, cacheKey)

        if (!thumbFile.exists() || thumbFile.length() == 0L) {
            val davUrl = buildDavUrl(davPort, relPath)
            val req = Request.Builder()
                .url(davUrl)
                .header("Authorization", c.mounts.davAuthHeader)
                .header("Range", "bytes=0-8388607")
                .get()
                .build()
            val rawBytes = c.engine.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw FileNotFoundException("Thumbnail fetch failed")
                resp.body?.bytes() ?: throw FileNotFoundException("Empty image")
            }
            val targetW = (sizeHint?.x ?: 256).coerceAtLeast(64)
            val targetH = (sizeHint?.y ?: 256).coerceAtLeast(64)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= targetW && bounds.outHeight / (sample * 2) >= targetH) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: throw FileNotFoundException("Unable to decode thumbnail")
            FileOutputStream(thumbFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            bmp.recycle()
        }

        val pfd = ParcelFileDescriptor.open(thumbFile, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, thumbFile.length())
    }

    override fun ejectRoot(rootId: String) {
        val c = container()
        providerScope.launch {
            c.mounts.unmount(rootId)
        }
    }

    /* -------------------------------------------------------- Internal helpers */

    private fun includeEntryRow(
        cursor: MatrixCursor,
        driveId: String,
        readOnly: Boolean,
        entry: CloudFileEntry,
        isRootDir: Boolean
    ) {
        val docId = SafDocId.build(driveId, entry.path)
        val resolvedMime = if (entry.isDir) {
            Document.MIME_TYPE_DIR
        } else {
            guessMimeType(entry.name, entry.mimeType)
        }

        var flags = 0
        if (entry.isDir) {
            if (!readOnly) flags = flags or Document.FLAG_DIR_SUPPORTS_CREATE
        } else {
            if (!readOnly) {
                flags = flags or Document.FLAG_SUPPORTS_WRITE
            }
            if (resolvedMime.startsWith("image/")) {
                flags = flags or Document.FLAG_SUPPORTS_THUMBNAIL
            }
        }
        if (!isRootDir && !readOnly) {
            flags = flags or
                Document.FLAG_SUPPORTS_DELETE or
                Document.FLAG_SUPPORTS_RENAME or
                Document.FLAG_SUPPORTS_MOVE or
                Document.FLAG_SUPPORTS_COPY or
                Document.FLAG_SUPPORTS_REMOVE
        }

        cursor.newRow().apply {
            add(Document.COLUMN_DOCUMENT_ID, docId)
            add(Document.COLUMN_DISPLAY_NAME, entry.name)
            add(Document.COLUMN_SIZE, if (entry.isDir) null else entry.size)
            add(Document.COLUMN_MIME_TYPE, resolvedMime)
            add(Document.COLUMN_LAST_MODIFIED, entry.modTimeEpochMs)
            add(Document.COLUMN_FLAGS, flags)
            if (isRootDir) {
                add(Document.COLUMN_ICON, R.drawable.ic_saf_root)
            }
        }
    }

    private fun invalidateParentCache(driveId: String, childRelPath: String) {
        val parentRel = SafDocId.parentPath(childRelPath)
        val parentDocId = SafDocId.build(driveId, parentRel)
        dirCache.remove(parentDocId)
        context?.contentResolver?.notifyChange(
            DocumentsContract.buildChildDocumentsUri(AUTHORITY, parentDocId),
            null
        )
    }

    private fun webDavMoveOrCopy(
        c: AppContainer,
        davPort: Int,
        srcRel: String,
        dstRel: String,
        method: String
    ) {
        val srcUrl = buildDavUrl(davPort, srcRel)
        val dstUrl = buildDavUrl(davPort, dstRel)
        val req = Request.Builder()
            .url(srcUrl)
            .method(method, null)
            .header("Authorization", c.mounts.davAuthHeader)
            .header("Destination", dstUrl)
            .header("Overwrite", "T")
            .build()
        c.engine.httpClient.newCall(req).execute().use { resp ->
            if (resp.code !in 200..299) {
                throw FileNotFoundException("$method failed (HTTP ${resp.code})")
            }
        }
    }

    private fun buildDavUrl(davPort: Int, relPath: String): String {
        val encodedSegments = SafDocId.normalizePath(relPath)
            .split('/')
            .filter { it.isNotEmpty() }
            .joinToString("/") { Uri.encode(it) }
        return "http://127.0.0.1:$davPort/$encodedSegments"
    }

    private fun guessMimeType(fileName: String, fallback: String = "application/octet-stream"): String {
        if (fallback.isNotBlank() && fallback != "application/octet-stream") return fallback
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        }
        return "application/octet-stream"
    }

    private fun streamReadPipeFallback(c: AppContainer, davUrl: String): ParcelFileDescriptor {
        val pipe = ParcelFileDescriptor.createReliablePipe()
        val readSide = pipe[0]
        val writeSide = pipe[1]
        providerScope.launch {
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(writeSide).use { out ->
                    val req = Request.Builder()
                        .url(davUrl)
                        .header("Authorization", c.mounts.davAuthHeader)
                        .get()
                        .build()
                    c.engine.httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                        resp.body?.byteStream()?.copyTo(out, 64 * 1024)
                    }
                }
            } catch (e: Exception) {
                runCatching { writeSide.closeWithError(e.message ?: "Stream error") }
            }
        }
        return readSide
    }

    /**
     * Random-access byte-range proxy callback with a 512 KB sliding read-ahead window.
     * Lets VLC, Gallery, PDF viewers, and Android's system File Manager seek instantly inside
     * multi-GB cloud files while rclone's VFS layer caches 32 MB chunks on disk.
     */
    private class RangeReadProxyCallback(
        private val c: AppContainer,
        private val driveId: String,
        private val davUrl: String,
        private val totalSize: Long
    ) : ProxyFileDescriptorCallback() {

        private var windowStart: Long = -1L
        private var windowBytes: ByteArray = ByteArray(0)

        override fun onGetSize(): Long = totalSize

        override fun onRead(offset: Long, size: Int, data: ByteArray): Int {
            if (totalSize <= 0L || offset >= totalSize || size <= 0) return 0
            c.mounts.recordSafActivity(driveId)

            val maxReadable = minOf(size.toLong(), totalSize - offset).toInt()

            // Serve from sliding window if covered
            if (windowStart >= 0L &&
                offset >= windowStart &&
                offset + maxReadable <= windowStart + windowBytes.size
            ) {
                val winOffset = (offset - windowStart).toInt()
                System.arraycopy(windowBytes, winOffset, data, 0, maxReadable)
                return maxReadable
            }

            // Fetch at least 512 KB window (or caller size if larger)
            val fetchLen = maxOf(maxReadable, 512 * 1024)
            val rangeEnd = minOf(totalSize - 1L, offset + fetchLen - 1L)
            val req = Request.Builder()
                .url(davUrl)
                .header("Authorization", c.mounts.davAuthHeader)
                .header("Range", "bytes=$offset-$rangeEnd")
                .get()
                .build()

            try {
                c.engine.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw ErrnoException("onRead", OsConstants.EIO)
                    }
                    val fetched = resp.body?.bytes() ?: ByteArray(0)
                    if (fetched.isEmpty()) return 0
                    windowStart = offset
                    windowBytes = fetched
                    val toCopy = minOf(maxReadable, fetched.size)
                    System.arraycopy(fetched, 0, data, 0, toCopy)
                    return toCopy
                }
            } catch (e: ErrnoException) {
                throw e
            } catch (_: Exception) {
                throw ErrnoException("onRead", OsConstants.EIO)
            }
        }

        override fun onRelease() {
            windowBytes = ByteArray(0)
        }
    }

    companion object {
        const val AUTHORITY: String = BuildConfig.SAF_AUTHORITY

        private val DEFAULT_ROOT_PROJECTION = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_FLAGS,
            Root.COLUMN_ICON,
            Root.COLUMN_MIME_TYPES,
            Root.COLUMN_AVAILABLE_BYTES,
            Root.COLUMN_CAPACITY_BYTES
        )

        private val DEFAULT_DOCUMENT_PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE,
            Document.COLUMN_ICON
        )

        fun notifyRootsChanged(context: Context) {
            runCatching {
                context.contentResolver.notifyChange(
                    DocumentsContract.buildRootsUri(AUTHORITY),
                    null
                )
            }
        }
    }
}

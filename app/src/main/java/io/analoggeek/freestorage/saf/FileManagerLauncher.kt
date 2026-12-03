package io.analoggeek.freestorage.saf

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.MainActivity
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.engine.InternalStorageMountBridge
import io.analoggeek.freestorage.model.DriveConfig

object FileManagerLauncher {

    private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    private val OEM_MAIN_FILE_MANAGERS = listOf(
        "com.mi.android.globalFileexplorer", // Xiaomi / Redmi / POCO Main File Manager
        "com.sec.android.app.myfiles",       // Samsung My Files
        "com.coloros.filemanager",           // Realme / Oppo / OnePlus My Files
        "com.oplus.filemanager",             // OnePlus / Oppo OxygenOS & ColorOS
        "com.vivo.filemanager",              // Vivo / iQOO File Manager
        "com.android.filemanager",           // Generic OEM File Manager
        "me.zhanghai.android.files",         // Material Files
        "pl.solidexplorer2",                 // Solid Explorer
        "com.cxinventor.file.explorer",      // CX File Explorer
        "com.alphainventor.filemanager",     // File Manager +
        "com.google.android.apps.nbu.files", // Files by Google
        "com.google.android.documentsui",    // Android System Files (Mainline)
        "com.android.documentsui"            // Android System Files (AOSP)
    )

    private val DOCUMENTS_UI_PACKAGES = listOf(
        "com.google.android.documentsui",
        "com.android.documentsui",
        "me.zhanghai.android.files"
    )

    /**
     * Opens the mounted Cloud Drive directly inside the user's REAL Phone Main File Manager
     * (`/Internal Storage/FreeStorage/<DriveName> (<Tag>)/`).
     *
     * If 'All files access' has not been granted yet on Android 11+, guides the user to the
     * 1-tap toggle so `/Internal Storage/FreeStorage` can be mounted immediately!
     */
    fun openMountedDriveInFileManager(context: Context, driveId: String?): Boolean {
        val container = AppContainer.get(context)
        val drive = driveId?.let { container.store.findDrive(it) }

        if (container.store.settings.value.mirrorToInternalStorage) {
            if (!InternalStorageMountBridge.hasAllFilesAccess(context)) {
                Toast.makeText(
                    context,
                    "Enable 'All files access' once so FreeStorage mounts inside your Main File Manager!",
                    Toast.LENGTH_LONG
                ).show()
                InternalStorageMountBridge.requestAllFilesAccess(context)
                return true
            }

            val rootDir = InternalStorageMountBridge.freeStorageRootDir().apply { mkdirs() }
            val targetDir = if (drive != null) {
                InternalStorageMountBridge.driveMountDir(drive).apply { mkdirs() }
            } else {
                rootDir
            }

            // Ensure bridge is actively running if drive is mounted
            container.mounts.rebindInternalStorageBridges()

            val relSubPath = if (drive != null) {
                "FreeStorage/${InternalStorageMountBridge.driveFolderName(drive)}"
            } else {
                "FreeStorage"
            }

            val extDocUri = DocumentsContract.buildDocumentUri(
                EXTERNAL_STORAGE_AUTHORITY,
                "primary:$relSubPath"
            )

            // 1. Try opening exact Internal Storage directory in OEM / System File Managers
            for (pkg in OEM_MAIN_FILE_MANAGERS) {
                val dirIntent = Intent(Intent.ACTION_VIEW).apply {
                    setPackage(pkg)
                    setDataAndType(extDocUri, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (tryStart(context, dirIntent)) {
                    Toast.makeText(
                        context,
                        "Mounted at: Internal Storage / $relSubPath",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }

                val rootModeIntent = Intent(Intent.ACTION_VIEW).apply {
                    setPackage(pkg)
                    setDataAndType(extDocUri, "resource/folder")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                if (tryStart(context, rootModeIntent)) {
                    return true
                }
            }

            // 2. Generic directory VIEW intent across any installed File Manager
            val genericDir = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(extDocUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, genericDir)) return true

            // 3. Launch the phone's installed OEM Main File Manager app directly and show exact path!
            for (pkg in OEM_MAIN_FILE_MANAGERS) {
                val launch = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (tryStart(context, launch)) {
                        Toast.makeText(
                            context,
                            "Open Internal Storage → $relSubPath (${targetDir.absolutePath})",
                            Toast.LENGTH_LONG
                        ).show()
                        return true
                    }
                }
            }
        }

        return openSafVirtualVolume(context, driveId)
    }

    /**
     * Opens Android's zero-disk Virtual SAF Volume (`DocumentsUI` / `FreeStorageDocumentsProvider`)
     * for instant byte-range streaming of huge cloud libraries without using phone storage.
     */
    fun openSafVirtualVolume(context: Context, driveId: String?): Boolean {
        val rootUri: Uri = if (!driveId.isNullOrBlank()) {
            DocumentsContract.buildRootUri(FreeStorageDocumentsProvider.AUTHORITY, driveId)
        } else {
            DocumentsContract.buildRootsUri(FreeStorageDocumentsProvider.AUTHORITY)
        }

        for (pkg in DOCUMENTS_UI_PACKAGES) {
            val pkgViewIntent = Intent(Intent.ACTION_VIEW).apply {
                setPackage(pkg)
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, pkgViewIntent)) return true

            val pkgBrowseIntent = Intent("android.provider.action.BROWSE").apply {
                setPackage(pkg)
                data = rootUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, pkgBrowseIntent)) return true
        }

        val genericRoot = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (tryStart(context, genericRoot)) return true

        val genericBrowse = Intent("android.provider.action.BROWSE").apply {
            data = rootUri
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(context, genericBrowse)) return true

        Toast.makeText(
            context,
            "Mounted at Internal Storage / FreeStorage — open any File Manager to browse!",
            Toast.LENGTH_LONG
        ).show()
        return false
    }

    /**
     * Pins a direct shortcut onto the user's Android Home Screen that opens the mounted
     * Cloud Drive inside their Main File Manager!
     */
    fun pinDriveToHomeScreen(context: Context, drive: DriveConfig) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return
        if (!sm.isRequestPinShortcutSupported) {
            Toast.makeText(context, "Launcher does not support pinned shortcuts.", Toast.LENGTH_SHORT).show()
            return
        }

        val targetIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_DRIVE_IN_FILES
            putExtra(MainActivity.EXTRA_DRIVE_ID, drive.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        runCatching {
            val shortcut = ShortcutInfo.Builder(context, "saf_drive_${drive.id}")
                .setShortLabel("${drive.name} (${drive.mountTag}:)")
                .setLongLabel("Open ${drive.name} in File Manager")
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(targetIntent)
                .build()

            val requested = sm.requestPinShortcut(shortcut, null)
            if (requested) {
                Toast.makeText(context, "Pinning '${drive.name}' to Home Screen…", Toast.LENGTH_SHORT).show()
            }
        }.onFailure { err ->
            Toast.makeText(context, "Shortcut error: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun openUrlInCustomTab(context: Context, url: String) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
        runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            customTabs.launchUrl(context, uri)
            return
        }
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}

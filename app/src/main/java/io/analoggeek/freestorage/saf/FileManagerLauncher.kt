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
import io.analoggeek.freestorage.MainActivity
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.model.DriveConfig

/**
 * Launches Android's native External Storage File Manager (`DocumentsUI` / `Files`)
 * directly into the mounted Virtual External Storage Volume (`G:`, `T:`, `M:`) —
 * ZERO local folders created on phone storage, 100% virtual External Storage mount!
 */
object FileManagerLauncher {

    private val EXTERNAL_STORAGE_FILE_MANAGERS = listOf(
        "com.google.android.documentsui", // Android 10–15 System Storage & Files Manager
        "com.android.documentsui",        // AOSP System Storage & Files Manager
        "me.zhanghai.android.files",      // Material Files (Native SAF External Roots)
        "com.google.android.apps.nbu.files"
    )

    fun openMountedDriveInFileManager(context: Context, driveId: String?): Boolean {
        return openSafVirtualVolume(context, driveId)
    }

    /**
     * Opens the mounted Cloud Drive as a separate Virtual External Storage Volume
     * (alongside Internal Storage & SD Card / USB OTG) inside Android's System Storage Manager.
     */
    fun openSafVirtualVolume(context: Context, driveId: String?): Boolean {
        FreeStorageDocumentsProvider.notifyRootsChanged(context)

        val rootUri: Uri = if (!driveId.isNullOrBlank()) {
            DocumentsContract.buildRootUri(FreeStorageDocumentsProvider.AUTHORITY, driveId)
        } else {
            DocumentsContract.buildRootsUri(FreeStorageDocumentsProvider.AUTHORITY)
        }

        // 1. Target Android's native System Storage File Manager (DocumentsUI) exported root viewer
        for (pkg in EXTERNAL_STORAGE_FILE_MANAGERS) {
            val pkgViewIntent = Intent(Intent.ACTION_VIEW).apply {
                setPackage(pkg)
                addCategory(Intent.CATEGORY_DEFAULT)
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, pkgViewIntent)) return true

            val pkgBrowseIntent = Intent("android.provider.action.BROWSE").apply {
                setPackage(pkg)
                addCategory(Intent.CATEGORY_DEFAULT)
                data = rootUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, pkgBrowseIntent)) return true
        }

        // 2. Generic External Root VIEW intent
        val genericRoot = Intent(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (tryStart(context, genericRoot)) return true

        val genericBrowse = Intent("android.provider.action.BROWSE").apply {
            data = rootUri
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(context, genericBrowse)) return true

        // 3. Direct System Files app launcher fallback
        for (pkg in EXTERNAL_STORAGE_FILE_MANAGERS) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStart(context, launch)) {
                    Toast.makeText(
                        context,
                        "Tap ☰ top-left menu to switch between Internal Storage & Mounted External Cloud Volumes!",
                        Toast.LENGTH_LONG
                    ).show()
                    return true
                }
            }
        }

        Toast.makeText(
            context,
            "Could not launch System External Storage viewer — use 'Mi/Samsung Network Mount' for OEM File Managers.",
            Toast.LENGTH_LONG
        ).show()
        return false
    }

    /**
     * Pins Android's External Storage File Manager onto the phone's Home Screen
     * (essential on Xiaomi, Realme, Oppo, Vivo & Samsung where OEM skins hide the native
     * Android `Files` External Storage Manager icon from the launcher!).
     */
    fun pinExternalStorageManagerToHomeScreen(context: Context, firstDriveId: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return
        if (!sm.isRequestPinShortcutSupported) {
            Toast.makeText(context, "Launcher does not support pinned shortcuts.", Toast.LENGTH_SHORT).show()
            return
        }

        val targetIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_DRIVE_IN_FILES
            if (!firstDriveId.isNullOrBlank()) {
                putExtra(MainActivity.EXTRA_DRIVE_ID, firstDriveId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        runCatching {
            val shortcut = ShortcutInfo.Builder(context, "external_storage_manager_hub")
                .setShortLabel("External Storage")
                .setLongLabel("Open Mounted Cloud External Storage")
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(targetIntent)
                .build()

            if (sm.requestPinShortcut(shortcut, null)) {
                Toast.makeText(
                    context,
                    "Pinning 'External Storage' File Manager to Home Screen…",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }.onFailure { err ->
            Toast.makeText(context, "Shortcut error: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Pins a specific External Cloud Volume (e.g. `Work Drive (G:)`) onto the Home Screen!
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
                .setLongLabel("Open ${drive.name} External Storage")
                .setIcon(Icon.createWithResource(context, R.mipmap.ic_launcher))
                .setIntent(targetIntent)
                .build()

            if (sm.requestPinShortcut(shortcut, null)) {
                Toast.makeText(context, "Pinning '${drive.name} (${drive.mountTag}:)' External Volume…", Toast.LENGTH_SHORT).show()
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

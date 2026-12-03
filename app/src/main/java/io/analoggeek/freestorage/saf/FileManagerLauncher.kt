package io.analoggeek.freestorage.saf

import android.content.ComponentName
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
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.model.DriveConfig

object FileManagerLauncher {

    private val DOCUMENTS_UI_PACKAGES = listOf(
        "com.google.android.documentsui",
        "com.android.documentsui"
    )

    private val THIRD_PARTY_SAF_MANAGERS = listOf(
        "me.zhanghai.android.files",
        "com.google.android.apps.nbu.files"
    )

    /**
     * Opens Android's REAL System File Manager (`DocumentsUI` / `Files`) directly inside
     * the mounted FreeStorage drive root — bypassing OEM intent hijackers so the user lands
     * straight inside their mounted Cloud Drive in the native Android File Manager!
     */
    fun openMountedDriveInFileManager(context: Context, driveId: String?): Boolean {
        val rootUri: Uri = if (!driveId.isNullOrBlank()) {
            DocumentsContract.buildRootUri(FreeStorageDocumentsProvider.AUTHORITY, driveId)
        } else {
            DocumentsContract.buildRootsUri(FreeStorageDocumentsProvider.AUTHORITY)
        }

        // 1. Target exact DocumentsUI FilesActivity component (works on Pixel, Xiaomi MIUI/HyperOS,
        //    Realme/Oppo/OnePlus ColorOS, Vivo, Motorola, Nothing, Samsung Android 10–15!)
        for (pkg in DOCUMENTS_UI_PACKAGES) {
            val componentIntent = Intent(Intent.ACTION_VIEW).apply {
                component = ComponentName(pkg, "com.android.documentsui.files.FilesActivity")
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, componentIntent)) return true

            val browseComponent = Intent("android.provider.action.BROWSE").apply {
                component = ComponentName(pkg, "com.android.documentsui.files.FilesActivity")
                data = rootUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, browseComponent)) return true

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

        // 2. Try Material Files / Files by Google if installed
        for (pkg in THIRD_PARTY_SAF_MANAGERS) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setPackage(pkg)
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, intent)) return true
        }

        // 3. Generic ACTION_VIEW & BROWSE on rootUri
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

        // 4. Launch DocumentsUI launcher entry directly
        for (pkg in DOCUMENTS_UI_PACKAGES) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (tryStart(context, launch)) {
                    Toast.makeText(
                        context,
                        "Tap ☰ top-left menu to select your mounted FreeStorage drive!",
                        Toast.LENGTH_LONG
                    ).show()
                    return true
                }
            }
        }

        Toast.makeText(
            context,
            "Tip: On Xiaomi/Samsung File Manager, tap 'FTP Bridge' on the card to mount directly inside Remote/FTP!",
            Toast.LENGTH_LONG
        ).show()
        return false
    }

    /**
     * Pins a direct shortcut onto the user's Android Home Screen that opens Android's
     * System File Manager straight inside the mounted Cloud Drive!
     */
    fun pinDriveToHomeScreen(context: Context, drive: DriveConfig) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return
        if (!sm.isRequestPinShortcutSupported) {
            Toast.makeText(context, "Launcher does not support pinned shortcuts.", Toast.LENGTH_SHORT).show()
            return
        }

        val targetIntent = Intent(context, io.analoggeek.freestorage.MainActivity::class.java).apply {
            action = io.analoggeek.freestorage.MainActivity.ACTION_OPEN_DRIVE_IN_FILES
            putExtra(io.analoggeek.freestorage.MainActivity.EXTRA_DRIVE_ID, drive.id)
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

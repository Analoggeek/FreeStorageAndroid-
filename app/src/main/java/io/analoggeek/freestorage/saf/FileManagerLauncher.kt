package io.analoggeek.freestorage.saf

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent

object FileManagerLauncher {

    private val DOCUMENTS_UI_PACKAGES = listOf(
        "com.google.android.documentsui",
        "com.android.documentsui"
    )

    /**
     * Opens Android's native system File Manager (DocumentsUI / Files) directly inside
     * the specified mounted FreeStorage drive root, with multi-OEM fallbacks for
     * Pixel, Samsung OneUI, Xiaomi HyperOS/MIUI, OnePlus, Vivo, and Realme.
     */
    fun openMountedDriveInFileManager(context: Context, driveId: String?): Boolean {
        val rootUri: Uri = if (!driveId.isNullOrBlank()) {
            DocumentsContract.buildRootUri(FreeStorageDocumentsProvider.AUTHORITY, driveId)
        } else {
            DocumentsContract.buildRootsUri(FreeStorageDocumentsProvider.AUTHORITY)
        }

        // 1. Try direct ACTION_VIEW against system DocumentsUI packages
        for (pkg in DOCUMENTS_UI_PACKAGES) {
            val explicit = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
                setPackage(pkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (tryStart(context, explicit)) return true
        }

        // 2. Try generic ACTION_VIEW on the SAF root URI
        val genericRoot = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(rootUri, DocumentsContract.Root.MIME_TYPE_ITEM)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (tryStart(context, genericRoot)) return true

        // 3. Try ACTION_VIEW on buildTreeDocumentUri / root document
        if (!driveId.isNullOrBlank()) {
            val docUri = DocumentsContract.buildDocumentUri(
                FreeStorageDocumentsProvider.AUTHORITY,
                "$driveId:"
            )
            val browseDoc = Intent("android.provider.action.BROWSE").apply {
                data = rootUri
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, browseDoc)) return true

            // 4. Fallback: launch DocumentsUI picker pre-focused on our SAF root via EXTRA_INITIAL_URI
            val pickerFallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, docUri)
                }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (tryStart(context, pickerFallback)) return true
        }

        Toast.makeText(
            context,
            "Open your Files app → tap ☰ sidebar to browse mounted FreeStorage drives.",
            Toast.LENGTH_LONG
        ).show()
        return false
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

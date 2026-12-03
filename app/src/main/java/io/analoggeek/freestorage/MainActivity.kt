package io.analoggeek.freestorage

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import io.analoggeek.freestorage.saf.FileManagerLauncher
import io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider
import io.analoggeek.freestorage.ui.FreeStorageScreen
import io.analoggeek.freestorage.ui.theme.FreeStorageTheme

class MainActivity : ComponentActivity() {

    private val permissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        AppContainer.get(this).mounts.rebindInternalStorageBridges()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = AppContainer.get(this)
        FreeStorageDocumentsProvider.notifyRootsChanged(this)

        if (handleShortcutIntent(intent)) {
            finish()
            return
        }

        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
        if (needed.isNotEmpty()) {
            permissionsLauncher.launch(needed.toTypedArray())
        }

        // Silent background check so the Update button lights up automatically when a new APK is released
        container.updater.checkForUpdates(silentIfUpToDate = true)

        setContent {
            val settings by container.store.settings.collectAsState()
            FreeStorageTheme(
                themeMode = settings.theme,
                accent = settings.accent
            ) {
                FreeStorageScreen(container = container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?): Boolean {
        if (intent?.action == ACTION_OPEN_DRIVE_IN_FILES) {
            val driveId = intent.getStringExtra(EXTRA_DRIVE_ID)
            FileManagerLauncher.openMountedDriveInFileManager(this, driveId)
            return true
        }
        return false
    }

    override fun onResume() {
        super.onResume()
        val container = AppContainer.get(this)
        container.mounts.rebindInternalStorageBridges()
        container.updater.resumePendingInstallIfPermitted()
    }

    companion object {
        const val ACTION_OPEN_DRIVE_IN_FILES = "io.analoggeek.freestorage.OPEN_DRIVE_IN_FILES"
        const val EXTRA_DRIVE_ID = "drive_id"
    }
}

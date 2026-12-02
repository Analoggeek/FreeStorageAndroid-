package io.analoggeek.freestorage

import android.Manifest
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
import io.analoggeek.freestorage.ui.FreeStorageScreen
import io.analoggeek.freestorage.ui.theme.FreeStorageTheme

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional — SAF mounts work even if notifications are declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = AppContainer.get(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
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

    override fun onResume() {
        super.onResume()
        // If user just granted "Install unknown apps" permission, resume direct APK installation automatically
        AppContainer.get(this).updater.resumePendingInstallIfPermitted()
    }
}

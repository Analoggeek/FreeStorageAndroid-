package io.analoggeek.freestorage.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.analoggeek.freestorage.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val container = AppContainer.get(context)
        val shouldMount = if (action == Intent.ACTION_BOOT_COMPLETED) {
            container.store.settings.value.autoMountOnBoot
        } else {
            // After an in-app update (MY_PACKAGE_REPLACED), restore launch-flagged mounts
            container.store.settings.value.mountOnLaunch
        }
        if (!shouldMount) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                container.store.log("boot", "Triggering auto-mount after $action")
                container.mounts.mountAll(onlyLaunchFlagged = true)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

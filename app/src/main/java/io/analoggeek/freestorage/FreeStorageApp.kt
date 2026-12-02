package io.analoggeek.freestorage

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FreeStorageApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val container = AppContainer.get(this)
        container.store.log("app", "FreeStorage v${BuildConfig.VERSION_NAME} initialized")

        if (container.store.settings.value.mountOnLaunch) {
            appScope.launch {
                container.mounts.mountAll(onlyLaunchFlagged = true)
            }
        }
    }
}

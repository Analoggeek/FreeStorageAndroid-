package io.analoggeek.freestorage

import android.content.Context
import io.analoggeek.freestorage.engine.MountManager
import io.analoggeek.freestorage.engine.RcloneEngine
import io.analoggeek.freestorage.store.AppStore
import io.analoggeek.freestorage.update.AppUpdater

/**
 * Thread-safe singleton container accessible safely even when Android initializes
 * [io.analoggeek.freestorage.saf.FreeStorageDocumentsProvider] before [FreeStorageApp.onCreate].
 */
class AppContainer private constructor(context: Context) {
    val appContext: Context = context.applicationContext
    val store: AppStore = AppStore(appContext)
    val engine: RcloneEngine = RcloneEngine(appContext, store)
    val mounts: MountManager = MountManager(appContext, store, engine)
    val updater: AppUpdater = AppUpdater(appContext, store, engine.httpClient)

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun get(context: Context): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(context.applicationContext).also { instance = it }
            }
        }
    }
}

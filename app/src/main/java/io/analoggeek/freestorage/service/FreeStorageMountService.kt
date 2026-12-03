package io.analoggeek.freestorage.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.analoggeek.freestorage.AppContainer
import io.analoggeek.freestorage.MainActivity
import io.analoggeek.freestorage.R
import io.analoggeek.freestorage.model.Formatters
import io.analoggeek.freestorage.model.MountState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps mounted External Storage Volumes running at 100% full internet throughput
 * even when FreeStorage is in the background by holding a Low-Latency High-Performance
 * Wi-Fi Lock + Partial CPU WakeLock while drives are mounted.
 */
class FreeStorageMountService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        acquireHighSpeedNetworkLocks()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = AppContainer.get(this)

        when (intent?.action) {
            ACTION_UNMOUNT_ALL -> {
                serviceScope.launch {
                    c.mounts.unmountAll()
                    releaseHighSpeedNetworkLocks()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                releaseHighSpeedNetworkLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        acquireHighSpeedNetworkLocks()

        val notification = buildStatusNotification(c)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        releaseHighSpeedNetworkLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun acquireHighSpeedNetworkLocks() {
        runCatching {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "FreeStorage:FullSpeedWifiLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wifiLock?.isHeld == false) {
                wifiLock?.acquire()
            }
        }

        runCatching {
            if (wakeLock == null) {
                val pm = applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FreeStorage:MountCpuWakeLock")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                // Renew up to 12 hours at a time; refreshed on every service update
                wakeLock?.acquire(12 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseHighSpeedNetworkLocks() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildStatusNotification(c: AppContainer): Notification {
        val snaps = c.mounts.snapshots.value.values
        val mountedSnaps = snaps.filter { it.state == MountState.MOUNTED }
        val mountedCount = mountedSnaps.size
        val startingCount = snaps.count { it.state == MountState.STARTING }
        val totalSpeed = mountedSnaps.sumOf { it.stats.speedBps }
        val sessionTotal = snaps.sumOf { it.sessionBytes }

        val title = when {
            mountedCount > 0 -> "FreeStorage · $mountedCount External Storage Volume${if (mountedCount == 1) "" else "s"} Mounted"
            startingCount > 0 -> "FreeStorage · Mounting External Storage…"
            else -> "FreeStorage · Ready"
        }

        val contentText = buildString {
            append("Full-Speed Direct Cloud Mount")
            if (totalSpeed > 0L) {
                append(" · ⚡ ${Formatters.speed(totalSpeed)}")
            } else if (sessionTotal > 0L) {
                append(" · ${Formatters.bytes(sessionTotal)} streamed")
            }
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val firstDriveId = mountedSnaps.firstOrNull()?.driveId
        val openStorageIntent = PendingIntent.getActivity(
            this,
            102,
            Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_DRIVE_IN_FILES
                if (firstDriveId != null) putExtra(MainActivity.EXTRA_DRIVE_ID, firstDriveId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val unmountIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, FreeStorageMountService::class.java).apply {
                action = ACTION_UNMOUNT_ALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Open External Storage", openStorageIntent)
            .addAction(0, "Unmount All", unmountIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "freestorage_mounts"
        private const val NOTIFICATION_ID = 4701
        const val ACTION_UPDATE = "io.analoggeek.freestorage.action.UPDATE_NOTIFICATION"
        const val ACTION_UNMOUNT_ALL = "io.analoggeek.freestorage.action.UNMOUNT_ALL"
        const val ACTION_STOP = "io.analoggeek.freestorage.action.STOP_SERVICE"

        fun startOrUpdate(context: Context) {
            runCatching {
                val intent = Intent(context, FreeStorageMountService::class.java).apply {
                    action = ACTION_UPDATE
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FreeStorageMountService::class.java))
            }
        }
    }
}

package io.analoggeek.freestorage.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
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

class FreeStorageMountService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = AppContainer.get(this)

        when (intent?.action) {
            ACTION_UNMOUNT_ALL -> {
                serviceScope.launch {
                    c.mounts.unmountAll()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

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
        serviceScope.cancel()
        super.onDestroy()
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
        val mountedCount = snaps.count { it.state == MountState.MOUNTED }
        val startingCount = snaps.count { it.state == MountState.STARTING }
        val totalSpeed = snaps.sumOf { it.stats.speedBps }
        val sessionTotal = snaps.sumOf { it.sessionBytes }

        val title = when {
            mountedCount > 0 -> "FreeStorage · $mountedCount drive${if (mountedCount == 1) "" else "s"} mounted"
            startingCount > 0 -> "FreeStorage · Mounting cloud storage…"
            else -> "FreeStorage · Ready"
        }

        val contentText = buildString {
            append("Available in Android File Manager")
            if (totalSpeed > 0L) {
                append(" · ▲ ${Formatters.speed(totalSpeed)}")
            } else if (sessionTotal > 0L) {
                append(" · ${Formatters.bytes(sessionTotal)} moved")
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
            .addAction(0, "Open App", openAppIntent)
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

package pro.opencode.mobile.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import pro.opencode.mobile.MainActivity
import pro.opencode.mobile.R

/**
 * Foreground service that keeps the app process (and its SSE connection) alive while the
 * app is in background. The user controls the duration in Settings → Background work.
 */
class BackgroundService : Service() {
    companion object {
        private const val CHANNEL = "opencode_background"
        private const val NOTIFICATION_ID = 7401
        private const val ACTION_START = "pro.opencode.mobile.action.BACKGROUND_START"
        private const val ACTION_STOP = "pro.opencode.mobile.action.BACKGROUND_STOP"
        private const val EXTRA_MINUTES = "minutes"

        /** True between [start] and [stop]/[onDestroy]; stops a never-started service from lingering. */
        @Volatile private var startRequested = false

        /** [minutes]: -1 = unlimited, >0 = stop automatically after this many minutes. */
        fun start(context: Context, minutes: Int) {
            if (minutes == 0) return
            val intent = Intent(context, BackgroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MINUTES, minutes)
            }
            startRequested = true
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            }.onFailure { startRequested = false }
        }

        fun stop(context: Context) {
            if (!startRequested) return
            startRequested = false
            // Do not call stopService() while a startForegroundService() request is still pending:
            // Android then crashes with ForegroundServiceDidNotStartInTimeException without ever
            // delivering onStartCommand(). Sending ACTION_STOP lets the service call
            // startForeground() first and then stop itself cleanly.
            val intent = Intent(context, BackgroundService::class.java).setAction(ACTION_STOP)
            runCatching { context.startService(intent) }
                .onFailure { runCatching { context.stopService(intent.setAction(null)) } }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable { stopSelf() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val minutes = intent?.getIntExtra(EXTRA_MINUTES, 60) ?: 60
        val stop = intent?.action == ACTION_STOP || minutes == 0
        ensureChannel()
        // Always enter foreground before anything else: a pending startForegroundService()
        // request (including one stopped right after launch) must satisfy its deadline.
        runCatching {
            val notification = buildNotification(if (stop) -1 else minutes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
            return START_NOT_STICKY
        }
        if (stop) {
            handler.removeCallbacks(stopRunnable)
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(stopRunnable)
        if (minutes > 0) {
            handler.postDelayed(stopRunnable, minutes * 60_000L)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf()
    }

    override fun onDestroy() {
        startRequested = false
        handler.removeCallbacks(stopRunnable)
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "Работа в фоне", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Постоянное уведомление, пока приложение поддерживает соединение в фоне"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(minutes: Int): android.app.Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, BackgroundService::class.java).setAction(ACTION_STOP)
        val stopPi = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val duration = if (minutes < 0) "без ограничения по времени" else "$minutes мин"
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle("OC V2 работает в фоне")
            .setContentText("Соединение поддерживается · $duration")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openPi)
            .addAction(0, "Остановить", stopPi)
            .build()
    }
}

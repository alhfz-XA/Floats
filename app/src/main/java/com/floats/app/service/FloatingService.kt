package com.floats.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.floats.app.MainActivity
import com.floats.app.R
import com.floats.app.data.AppRepository
import com.floats.app.data.OverlayPrefs
import com.floats.app.overlay.OverlayController
import com.floats.app.state.OverlayStateManager

class FloatingService : Service() {

    private lateinit var prefs: OverlayPrefs
    private lateinit var repository: AppRepository
    private lateinit var controller: OverlayController
    private var isForegroundStarted = false

    override fun onCreate() {
        super.onCreate()
        prefs = OverlayPrefs(this)
        repository = AppRepository(this, prefs)
        controller = OverlayController(this, prefs, repository)
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                controller.hide()
                OverlayStateManager.setServiceRunning(false)
                isForegroundStarted = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RELOAD_CONFIG -> {
                if (!Settings.canDrawOverlays(this)) {
                    OverlayStateManager.setServiceRunning(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                val config = prefs.loadConfig()
                OverlayStateManager.updateConfig(config)
                controller.reloadConfig(config)
                OverlayStateManager.setServiceRunning(true)
                return START_STICKY
            }
            ACTION_START, null -> {
                if (!Settings.canDrawOverlays(this)) {
                    OverlayStateManager.setServiceRunning(false)
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                val config = prefs.loadConfig()
                OverlayStateManager.updateConfig(config)
                controller.show()
                OverlayStateManager.setServiceRunning(true)
                return START_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        controller.hide()
        isForegroundStarted = false
        OverlayStateManager.setServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForegroundStarted = true
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.app_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.status_service_running)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_floats_notif)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.status_service_running))
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.action_stop_service), stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.floats.app.action.START"
        const val ACTION_STOP = "com.floats.app.action.STOP"
        const val ACTION_RELOAD_CONFIG = "com.floats.app.action.RELOAD_CONFIG"
        private const val CHANNEL_ID = "floats_overlay_channel"
        private const val NOTIFICATION_ID = 1001
    }
}

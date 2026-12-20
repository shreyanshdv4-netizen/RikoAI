package com.riko.ai.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.riko.ai.MainActivity
import com.riko.ai.R

/**
 * Foreground microphone service keeping Riko AI awake in the background so the user can say:
 * - "Riko open YouTube"
 * - "Riko install <app>"
 * - "Riko search what is a star"
 * even while on the Android Home Screen or inside other apps.
 */
class RikoBackgroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_BACKGROUND -> {
                RikoAssistantCoordinator.setBackgroundControlEnabled(this, false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_LISTEN_NOW -> {
                RikoAssistantCoordinator.initialize(this)
                RikoAssistantCoordinator.startInteractiveVoiceTurn(fromWakeWord = true)
            }
        }

        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        val startedOk = runCatching {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        }.getOrDefault(false)

        if (!startedOk) {
            stopSelf()
            return START_NOT_STICKY
        }

        RikoAssistantCoordinator.initialize(this)
        RikoAssistantCoordinator.setMicPermissionGranted(true)
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Riko AI Background Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Riko AI listening for the 'Riko' wake word and phone control commands in the background."
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val listenIntent = Intent(this, RikoBackgroundService::class.java).apply {
            action = ACTION_LISTEN_NOW
        }
        val listenPending = PendingIntent.getService(
            this,
            101,
            listenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RikoBackgroundService::class.java).apply {
            action = ACTION_STOP_BACKGROUND
        }
        val stopPending = PendingIntent.getService(
            this,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("Riko AI Background Control Active")
            .setContentText("Say “Riko open YouTube”, “Riko install…”, or “Riko search…”")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_btn_speak_now, "Talk Now", listenPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "riko_background_assistant_channel"
        private const val NOTIFICATION_ID = 4102
        const val ACTION_LISTEN_NOW = "com.riko.ai.action.LISTEN_NOW"
        const val ACTION_STOP_BACKGROUND = "com.riko.ai.action.STOP_BACKGROUND"
    }
}

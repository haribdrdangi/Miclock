package com.example.service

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
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.MicLockApplication
import com.example.R

class MicRoutingForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) {
            (application as? MicLockApplication)?.container?.coordinator?.setEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val outputLabel = intent?.getStringExtra(EXTRA_OUTPUT_LABEL) ?: "Speaker"
        val engineLabel = intent?.getStringExtra(EXTRA_ENGINE_LABEL) ?: "Standard"

        ensureNotificationChannel()
        val notification = buildNotification(outputLabel, engineLabel)

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }

        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.onFailure {
            stopSelf()
        }

        return START_STICKY
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(outputLabel: String, engineLabel: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val turnOffIntent = Intent(this, MicRoutingForegroundService::class.java).apply {
            action = ACTION_TURN_OFF
        }
        val turnOffPending = PendingIntent.getService(
            this,
            1,
            turnOffIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_qs_phone_mic)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text_format, outputLabel, engineLabel))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notif_action_turn_off), turnOffPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "miclock_routing_active"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_TURN_OFF = "com.example.action.TURN_OFF_MICLOCK"
        private const val EXTRA_OUTPUT_LABEL = "extra_output_label"
        private const val EXTRA_ENGINE_LABEL = "extra_engine_label"

        fun startOrUpdate(context: Context, outputLabel: String, engineLabel: String) {
            val intent = Intent(context, MicRoutingForegroundService::class.java).apply {
                putExtra(EXTRA_OUTPUT_LABEL, outputLabel)
                putExtra(EXTRA_ENGINE_LABEL, engineLabel)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MicRoutingForegroundService::class.java))
        }
    }
}

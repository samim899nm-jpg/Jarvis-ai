package com.example.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VoiceForegroundServiceState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val statusText: String = "Background voice service inactive",
    val triggerCount: Int = 0
)

class JarvisVoiceForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _serviceState.value = VoiceForegroundServiceState(
                    isRunning = false,
                    isPaused = false,
                    statusText = "Background voice service stopped"
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                val cur = _serviceState.value
                val nextPaused = !cur.isPaused
                _serviceState.value = cur.copy(
                    isRunning = true,
                    isPaused = nextPaused,
                    statusText = if (nextPaused) "Paused — tap Resume in notification" else "Active — tap Listen Now to speak"
                )
                startForeground(NOTIFICATION_ID, buildNotification(_serviceState.value))
            }
            ACTION_LISTEN_TRIGGER -> {
                val cur = _serviceState.value
                _serviceState.value = cur.copy(
                    isRunning = true,
                    isPaused = false,
                    statusText = "Voice trigger dispatched to JARVIS",
                    triggerCount = cur.triggerCount + 1
                )
                startForeground(NOTIFICATION_ID, buildNotification(_serviceState.value))
                // Bring MainActivity forward or signal active listener
                val launch = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_VOICE_TRIGGER, true)
                }
                startActivity(launch)
            }
            else -> {
                _serviceState.value = _serviceState.value.copy(
                    isRunning = true,
                    isPaused = false,
                    statusText = "JARVIS persistent microphone service ready"
                )
                startForeground(NOTIFICATION_ID, buildNotification(_serviceState.value))
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _serviceState.value = _serviceState.value.copy(
            isRunning = false,
            statusText = "Background voice service stopped"
        )
        super.onDestroy()
    }

    private fun buildNotification(state: VoiceForegroundServiceState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val listenIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_LISTEN_TRIGGER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, JarvisVoiceForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("JARVIS AI Voice Assistant")
            .setContentText(state.statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Listen Now", listenIntent)
            .addAction(0, if (state.isPaused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Background Voice Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent foreground notification for voice assistant controls"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "jarvis_voice_fg_channel"
        private const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.action.VOICE_FG_START"
        const val ACTION_PAUSE = "com.example.action.VOICE_FG_PAUSE"
        const val ACTION_STOP = "com.example.action.VOICE_FG_STOP"
        const val ACTION_LISTEN_TRIGGER = "com.example.action.VOICE_FG_LISTEN"
        const val EXTRA_VOICE_TRIGGER = "extra_voice_trigger"

        private val _serviceState = MutableStateFlow(VoiceForegroundServiceState())
        val serviceState: StateFlow<VoiceForegroundServiceState> = _serviceState.asStateFlow()

        fun startService(context: Context) {
            val intent = Intent(context, JarvisVoiceForegroundService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, JarvisVoiceForegroundService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}

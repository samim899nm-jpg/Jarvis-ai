package com.example.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages real-time Android heads-up notifications strictly for:
 * 1. Assistant replies that finish while the app is in the background.
 * 2. User-scheduled reminders.
 * Never posts trivial status updates.
 */
object JarvisTaskNotifier {

    const val CHANNEL_ID = "jarvis_assistant_alerts"
    const val CHANNEL_NAME = "Jarvis Replies & Reminders"
    const val EXTRA_SESSION_ID = "extra_session_id"
    const val EXTRA_OPEN_CHAT = "extra_open_chat"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"

    private val nextId = AtomicInteger(5200)

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)
    }

    fun buildOpenConversationIntent(
        context: Context,
        sessionId: Long
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_SESSION_ID, sessionId)
            putExtra(EXTRA_OPEN_CHAT, true)
        }
    }

    fun buildOpenConversationPendingIntent(
        context: Context,
        sessionId: Long,
        requestCode: Int
    ): PendingIntent {
        return PendingIntent.getActivity(
            context,
            requestCode,
            buildOpenConversationIntent(context, sessionId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    /**
     * Posts a high-priority heads-up notification when an assistant reply completes
     * while the app is in the background. Tapping opens the exact conversation [sessionId].
     */
    fun notifyBackgroundReply(
        context: Context,
        sessionId: Long,
        title: String,
        replyText: String,
        isError: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val notifId = nextId.incrementAndGet()
        val openPending = buildOpenConversationPendingIntent(context, sessionId, notifId)

        val cleanMsg = replyText.trim().ifBlank { "Assistant reply ready." }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title.ifBlank { if (isError) "Jarvis Alert" else "Jarvis Reply" })
            .setContentText(cleanMsg.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanMsg.take(1200)))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openPending)

        if (!isError && cleanMsg.isNotBlank()) {
            val copyIntent = Intent(context, JarvisNotificationActionReceiver::class.java).apply {
                action = JarvisNotificationActionReceiver.ACTION_COPY_TEXT
                putExtra(JarvisNotificationActionReceiver.EXTRA_COPY_TEXT, cleanMsg.take(8000))
            }
            val copyPending = PendingIntent.getBroadcast(
                context,
                notifId + 10_000,
                copyIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Copy", copyPending)
        }

        runCatching { nm.notify(notifId, builder.build()) }
    }

    /**
     * Posts a high-priority heads-up notification for a scheduled user reminder.
     */
    fun notifyReminder(
        context: Context,
        reminderId: Long,
        title: String,
        message: String,
        sessionId: Long = 0L
    ) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val notifId = 80_000 + (reminderId % 10_000L).toInt()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (sessionId > 0L) {
                putExtra(EXTRA_SESSION_ID, sessionId)
                putExtra(EXTRA_OPEN_CHAT, true)
            }
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cleanTitle = title.trim().ifBlank { "Jarvis Reminder" }
        val cleanBody = message.trim().ifBlank { cleanTitle }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Reminder: $cleanTitle")
            .setContentText(cleanBody.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanBody.take(900)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        runCatching { nm.notify(notifId, notification) }
    }

    /**
     * Posts a heads-up notification with a one-tap Open button when Android restricts
     * launching an activity from the background.
     */
    fun notifyOpenAppAction(
        context: Context,
        appName: String,
        launchIntent: Intent,
        detail: String = "Tap Open to launch $appName."
    ) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val notifId = nextId.incrementAndGet()
        val cleanIntent = Intent(launchIntent).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            cleanIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Open $appName")
            .setContentText(detail.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail.take(500)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .addAction(0, "Open", openPending)
            .build()

        runCatching { nm.notify(notifId, notification) }
    }

    /**
     * Posts an actionable alert when background listening is blocked by lock screen,
     * microphone conflict, or revoked permission.
     */
    fun notifyMicBlockedAlert(
        context: Context,
        title: String,
        body: String,
        fixIntent: Intent? = null,
        fixLabel: String = "Open Settings"
    ) {
        if (!hasNotificationPermission(context)) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val notifId = 91_002
        val defaultIntent = fixIntent ?: Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            notifId,
            defaultIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.take(600)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .addAction(0, fixLabel, pending)
            .build()

        runCatching { nm.notify(notifId, notification) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null || existing.importance < NotificationManager.IMPORTANCE_HIGH) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Heads-up alerts for background Jarvis replies and scheduled reminders."
                    enableVibration(true)
                    enableLights(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}

class JarvisNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_COPY_TEXT) {
            val text = intent.getStringExtra(EXTRA_COPY_TEXT).orEmpty()
            if (text.isNotBlank()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("JARVIS Copy", text))
                Toast.makeText(context, "Copied output to clipboard", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val ACTION_COPY_TEXT = "com.example.action.NOTIF_COPY_TEXT"
        const val EXTRA_COPY_TEXT = "extra_copy_text"
    }
}

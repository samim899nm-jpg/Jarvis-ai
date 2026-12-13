package com.example.services

import android.Manifest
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
 * Posts rich Android task notifications for every JARVIS action, background command,
 * website/app launch, Gemini Vision summary, and code error fix — with one-tap Copy & Open actions.
 */
object JarvisTaskNotifier {

    private const val CHANNEL_ID = "jarvis_task_alerts"
    private const val CHANNEL_NAME = "JARVIS Task & AI Alerts"
    private val nextId = AtomicInteger(5200)

    fun notifyAction(
        context: Context,
        title: String,
        message: String,
        copyText: String? = null,
        isError: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val notifId = nextId.incrementAndGet()
        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cleanMsg = message.trim().ifBlank { "Task completed." }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isError) "JARVIS Alert: $title" else "JARVIS: $title")
            .setContentText(cleanMsg.take(120))
            .setStyle(NotificationCompat.BigTextStyle().bigText(cleanMsg.take(900)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        if (!copyText.isNullOrBlank()) {
            val copyIntent = Intent(context, JarvisNotificationActionReceiver::class.java).apply {
                action = JarvisNotificationActionReceiver.ACTION_COPY_TEXT
                putExtra(JarvisNotificationActionReceiver.EXTRA_COPY_TEXT, copyText.take(8000))
            }
            val copyPending = PendingIntent.getBroadcast(
                context,
                notifId + 10_000,
                copyIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "Copy Output", copyPending)
        }

        runCatching { nm.notify(notifId, builder.build()) }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts when JARVIS executes background commands, opens apps/sites, or fixes code."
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
                Toast.makeText(context, "Copied JARVIS output to clipboard", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val ACTION_COPY_TEXT = "com.example.action.NOTIF_COPY_TEXT"
        const val EXTRA_COPY_TEXT = "extra_copy_text"
    }
}

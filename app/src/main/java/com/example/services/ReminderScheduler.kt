package com.example.services

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.JarvisDatabase
import com.example.data.local.ReminderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Schedules and restores user reminders across app restarts and device reboots
 * using Room persistence + AlarmManager (exact alarm when allowed, inexact allow-while-idle fallback).
 */
object ReminderScheduler {

    const val ACTION_FIRE_REMINDER = "com.example.action.FIRE_JARVIS_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_TITLE = "extra_reminder_title"
    const val EXTRA_MESSAGE = "extra_reminder_message"
    const val EXTRA_SESSION_ID = "extra_reminder_session_id"

    suspend fun scheduleNewReminder(
        context: Context,
        title: String,
        message: String = "",
        triggerAtMs: Long,
        sessionId: Long = 0L
    ): Long {
        val db = JarvisDatabase.getInstance(context)
        val cleanTitle = title.trim().ifBlank { "Jarvis Reminder" }
        val cleanMessage = message.trim().ifBlank { cleanTitle }
        val safeTrigger = triggerAtMs.coerceAtLeast(System.currentTimeMillis() + 5_000L)

        val id = db.reminderDao().insert(
            ReminderEntity(
                title = cleanTitle,
                message = cleanMessage,
                triggerAtMs = safeTrigger,
                sessionId = sessionId
            )
        )
        scheduleAlarm(
            context = context,
            reminderId = id,
            title = cleanTitle,
            message = cleanMessage,
            triggerAtMs = safeTrigger,
            sessionId = sessionId
        )
        return id
    }

    fun scheduleAlarm(
        context: Context,
        reminderId: Long,
        title: String,
        message: String,
        triggerAtMs: Long,
        sessionId: Long = 0L
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = buildReminderPendingIntent(
            context = context,
            reminderId = reminderId,
            title = title,
            message = message,
            sessionId = sessionId
        )

        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { am.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }

        runCatching {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pending)
            }
        }
    }

    suspend fun cancelReminder(context: Context, reminderId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
        }
        val pending = PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
        )
        if (pending != null) {
            runCatching { am?.cancel(pending) }
            runCatching { pending.cancel() }
        }
        JarvisDatabase.getInstance(context).reminderDao().deleteById(reminderId)
    }

    suspend fun rescheduleAllPending(context: Context) {
        val dao = JarvisDatabase.getInstance(context).reminderDao()
        val now = System.currentTimeMillis()
        val pendingList = dao.getPendingRemindersSnapshot()
        for (item in pendingList) {
            if (item.triggerAtMs <= now - 15_000L) {
                // Missed while powered off or updating: deliver promptly and mark completed
                JarvisTaskNotifier.notifyReminder(
                    context = context,
                    reminderId = item.id,
                    title = item.title,
                    message = item.message,
                    sessionId = item.sessionId
                )
                dao.markCompleted(item.id)
            } else {
                scheduleAlarm(
                    context = context,
                    reminderId = item.id,
                    title = item.title,
                    message = item.message,
                    triggerAtMs = item.triggerAtMs.coerceAtLeast(now + 2_000L),
                    sessionId = item.sessionId
                )
            }
        }
    }

    private fun buildReminderPendingIntent(
        context: Context,
        reminderId: Long,
        title: String,
        message: String,
        sessionId: Long
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(reminderId),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun requestCodeFor(reminderId: Long): Int = 90_000 + (reminderId % 10_000L).toInt()
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ReminderScheduler.ACTION_FIRE_REMINDER) return
        val reminderId = intent.getLongExtra(ReminderScheduler.EXTRA_REMINDER_ID, 0L)
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty()
        val message = intent.getStringExtra(ReminderScheduler.EXTRA_MESSAGE).orEmpty()
        val sessionId = intent.getLongExtra(ReminderScheduler.EXTRA_SESSION_ID, 0L)

        JarvisTaskNotifier.notifyReminder(
            context = context,
            reminderId = reminderId,
            title = title,
            message = message,
            sessionId = sessionId
        )

        if (reminderId > 0L) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    JarvisDatabase.getInstance(context).reminderDao().markCompleted(reminderId)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderScheduler.rescheduleAllPending(context.applicationContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

package com.example.services

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.model.CapturedNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reads active status bar notifications ONLY when explicitly enabled by the user
 * in Android's Notification Access settings.
 */
class JarvisNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        _notifications.value = emptyList()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNotifications()
    }

    fun refreshNotifications() {
        try {
            val active = activeNotifications ?: emptyArray()
            val pm = applicationContext.packageManager
            val mapped = active.mapNotNull { sbn ->
                val extras = sbn.notification?.extras ?: return@mapNotNull null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                    ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                    ?: ""
                if (title.isBlank() && text.isBlank()) return@mapNotNull null
                val appLabel = runCatching {
                    val ai = pm.getApplicationInfo(sbn.packageName, 0)
                    pm.getApplicationLabel(ai).toString()
                }.getOrDefault(sbn.packageName)

                CapturedNotification(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    appLabel = appLabel,
                    title = title.ifBlank { appLabel },
                    text = text.ifBlank { "(No preview text)" },
                    postTime = sbn.postTime
                )
            }.sortedByDescending { it.postTime }
            _notifications.value = mapped
        } catch (_: SecurityException) {
            _notifications.value = emptyList()
        } catch (_: Exception) {
            // Keep existing snapshot on transient system binder errors
        }
    }

    companion object {
        @Volatile
        private var instance: JarvisNotificationListenerService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

        fun isEnabled(context: Context): Boolean {
            if (instance != null && _isConnected.value) return true
            val expected = ComponentName(context, JarvisNotificationListenerService::class.java)
            val flat = expected.flattenToString()
            val shortFlat = expected.flattenToShortString()
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return enabledListeners.split(':').any {
                it.equals(flat, ignoreCase = true) || it.equals(shortFlat, ignoreCase = true)
            }
        }

        fun requestRefresh() {
            instance?.refreshNotifications()
        }

        fun dismissNotification(key: String) {
            runCatching { instance?.cancelNotification(key) }
            instance?.refreshNotifications()
        }

        fun clearAllNotifications() {
            runCatching { instance?.cancelAllNotifications() }
            instance?.refreshNotifications()
        }
    }
}

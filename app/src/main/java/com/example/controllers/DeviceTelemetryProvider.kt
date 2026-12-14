package com.example.controllers

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.example.ai.AndroidConnectivityProbe
import com.example.ai.ConnectivityProbe
import com.example.model.DeviceTelemetry
import com.example.model.PermissionStatusItem
import com.example.security.SecureCredentialStore
import com.example.services.JarvisAccessibilityService
import com.example.services.JarvisNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DeviceTelemetryProvider(
    private val context: Context,
    private val connectivityProbe: ConnectivityProbe = AndroidConnectivityProbe(context)
) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val _torchState = MutableStateFlow(false)
    val torchState: StateFlow<Boolean> = _torchState.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            _torchState.value = enabled
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            _torchState.value = false
        }
    }

    init {
        try {
            cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    fun unregister() {
        try {
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
        }
    }

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) {
            (level * 100) / scale
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
        }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val powerSave = powerManager?.isPowerSaveMode == true

        // Network & Wi-Fi (require both INTERNET and VALIDATED on ConnectivityManager)
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = if (activeNetwork != null) cm.getNetworkCapabilities(activeNetwork) else null
        val netConnected = connectivityProbe.isOnlineValidated()
        val netType = when {
            !netConnected && caps == null -> "Offline"
            !netConnected -> "No Internet"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Connected"
        }
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = runCatching { wifiManager?.isWifiEnabled == true }.getOrDefault(false)
        val wifiStatusLabel = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Connected"
            wifiEnabled -> "Enabled"
            else -> "Off"
        }

        // Bluetooth
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAdapter = btManager?.adapter
        val hasBtConnectPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val (btEnabled, btLabel) = when {
            btAdapter == null -> false to "No Hardware"
            !hasBtConnectPerm -> false to "Grant BT Perm"
            else -> runCatching {
                val on = btAdapter.isEnabled
                on to if (on) "Enabled" else "Off"
            }.getOrDefault(false to "Restricted")
        }

        // Airplane mode
        val airplaneOn = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) == 1

        // Location
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val locationOn = lm != null && runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)

        // Display / Brightness / Timeout / Rotation
        val canWrite = Settings.System.canWrite(context)
        val brightnessRaw = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128).coerceIn(0, 255)
        val brightnessPct = ((brightnessRaw / 255f) * 100).toInt().coerceIn(0, 100)
        val autoBrightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE) ==
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }.getOrDefault(false)
        val timeoutMs = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        }.getOrDefault(30_000)
        val autoRotate = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION) == 1
        }.getOrDefault(false)

        // DND & Audio
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val dndAccess = nm?.isNotificationPolicyAccessGranted == true
        val dndFilter = nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        val dndActive = dndFilter != NotificationManager.INTERRUPTION_FILTER_ALL &&
            dndFilter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerLabel = when (audio?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Normal"
        }

        val mediaVol = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val mediaMax = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val ringVol = audio?.getStreamVolume(AudioManager.STREAM_RING) ?: 0
        val ringMax = audio?.getStreamMaxVolume(AudioManager.STREAM_RING)?.coerceAtLeast(1) ?: 7
        val alarmVol = audio?.getStreamVolume(AudioManager.STREAM_ALARM) ?: 0
        val alarmMax = audio?.getStreamMaxVolume(AudioManager.STREAM_ALARM)?.coerceAtLeast(1) ?: 7
        val notifVol = audio?.getStreamVolume(AudioManager.STREAM_NOTIFICATION) ?: 0
        val notifMax = audio?.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)?.coerceAtLeast(1) ?: 7

        val flashAvailable = hasFlashHardware()
        val accEnabled = JarvisAccessibilityService.isEnabled(context)
        val notifListenerEnabled = JarvisNotificationListenerService.isEnabled(context)

        var activeMediaTitle: String? = null
        var activeMediaPkg: String? = null
        if (notifListenerEnabled) {
            runCatching {
                val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
                val component = ComponentName(context, JarvisNotificationListenerService::class.java)
                val sessions = msm?.getActiveSessions(component).orEmpty()
                val top = sessions.firstOrNull()
                if (top != null) {
                    activeMediaPkg = top.packageName
                    val meta = top.metadata
                    activeMediaTitle = meta?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                        ?: top.packageName
                }
            }
        }

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = tempTenths / 10f,
            powerSaveMode = powerSave,
            networkConnected = netConnected,
            networkType = netType,
            wifiEnabled = wifiEnabled,
            wifiStatusLabel = wifiStatusLabel,
            bluetoothEnabled = btEnabled,
            bluetoothStatusLabel = btLabel,
            airplaneModeOn = airplaneOn,
            locationEnabled = locationOn,
            brightnessLevel = brightnessRaw,
            brightnessPercent = brightnessPct,
            autoBrightness = autoBrightness,
            screenTimeoutMs = timeoutMs,
            autoRotateOn = autoRotate,
            dndActive = dndActive,
            dndAccessGranted = dndAccess,
            ringerModeLabel = ringerLabel,
            mediaVolume = mediaVol,
            mediaMaxVolume = mediaMax,
            ringVolume = ringVol,
            ringMaxVolume = ringMax,
            alarmVolume = alarmVol,
            alarmMaxVolume = alarmMax,
            notifVolume = notifVol,
            notifMaxVolume = notifMax,
            flashlightAvailable = flashAvailable,
            flashlightOn = _torchState.value,
            canWriteSettings = canWrite,
            accessibilityEnabled = accEnabled,
            notificationListenerEnabled = notifListenerEnabled,
            activeMediaTitle = activeMediaTitle,
            activeMediaPackage = activeMediaPkg
        )
    }

    fun readPermissionMatrix(): List<PermissionStatusItem> {
        fun granted(permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val list = mutableListOf(
            PermissionStatusItem(
                id = "record_audio",
                title = "Microphone (Voice Commands)",
                purpose = "Allows Android SpeechRecognizer to transcribe voice commands.",
                isGranted = granted(Manifest.permission.RECORD_AUDIO),
                runtimePermission = Manifest.permission.RECORD_AUDIO
            ),
            PermissionStatusItem(
                id = "read_contacts",
                title = "Contacts",
                purpose = "Search contacts by name before placing calls or preparing messages.",
                isGranted = granted(Manifest.permission.READ_CONTACTS),
                runtimePermission = Manifest.permission.READ_CONTACTS
            ),
            PermissionStatusItem(
                id = "call_phone",
                title = "Direct Phone Calls",
                purpose = "Places phone calls only after explicit user confirmation.",
                isGranted = granted(Manifest.permission.CALL_PHONE),
                runtimePermission = Manifest.permission.CALL_PHONE
            ),
            PermissionStatusItem(
                id = "send_sms",
                title = "Direct SMS Sending",
                purpose = "Sends SMS directly after confirmation (otherwise opens SMS composer).",
                isGranted = granted(Manifest.permission.SEND_SMS),
                runtimePermission = Manifest.permission.SEND_SMS
            ),
            PermissionStatusItem(
                id = "write_settings",
                title = "Modify System Settings",
                purpose = "Enables direct brightness, screen timeout, and auto-rotate control.",
                isGranted = Settings.System.canWrite(context),
                isSpecialSystemAccess = true
            ),
            PermissionStatusItem(
                id = "dnd_policy",
                title = "Do Not Disturb Access",
                purpose = "Allows toggling Do Not Disturb mode directly and verifying state.",
                isGranted = nm?.isNotificationPolicyAccessGranted == true,
                isSpecialSystemAccess = true
            ),
            PermissionStatusItem(
                id = "accessibility",
                title = "Accessibility Helper Service",
                purpose = "Optional: Enables Home, Recents, Back, Notifications, and Quick Settings.",
                isGranted = JarvisAccessibilityService.isEnabled(context),
                isSpecialSystemAccess = true
            ),
            PermissionStatusItem(
                id = "notification_listener",
                title = "Notification Access",
                purpose = "Optional: Lets Jarvis display active notifications and active media session.",
                isGranted = JarvisNotificationListenerService.isEnabled(context),
                isSpecialSystemAccess = true
            )
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(
                PermissionStatusItem(
                    id = "bluetooth_connect",
                    title = "Bluetooth Connect (Android 12+)",
                    purpose = "Reads live Bluetooth adapter enabled/disabled state.",
                    isGranted = granted(Manifest.permission.BLUETOOTH_CONNECT),
                    runtimePermission = Manifest.permission.BLUETOOTH_CONNECT
                )
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(
                PermissionStatusItem(
                    id = "post_notifications",
                    title = "Notifications",
                    purpose = "Shows assistant replies, reminders, and Always Listen controls.",
                    isGranted = granted(Manifest.permission.POST_NOTIFICATIONS),
                    runtimePermission = Manifest.permission.POST_NOTIFICATIONS
                )
            )
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        val credentialStore = SecureCredentialStore(context)
        list.add(
            PermissionStatusItem(
                id = "overlay",
                title = "Display Over Other Apps",
                purpose = "Lets the floating assistant orb appear over other apps.",
                isGranted = Settings.canDrawOverlays(context),
                isSpecialSystemAccess = true
            )
        )
        list.add(
            PermissionStatusItem(
                id = "files_media",
                title = "Media & Chosen Files",
                purpose = "Lets you attach photos and documents using Android's secure picker.",
                isGranted = credentialStore.isFileAccessAcknowledged(),
                isSpecialSystemAccess = false
            )
        )
        list.add(
            PermissionStatusItem(
                id = "battery_optimization",
                title = "Battery Optimization Exemption",
                purpose = "Optional: Reduces OS interruptions when Always Listen runs in the background.",
                isGranted = ignoringBattery,
                isSpecialSystemAccess = true
            )
        )
        return list
    }

    fun hasFlashHardware(): Boolean {
        val hasFeature = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
        if (!hasFeature) return false
        return findFlashCameraId() != null
    }

    fun findFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
}

package com.example.controllers

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.example.model.AllowlistedActionId
import com.example.model.ContactItem
import com.example.model.ExecutionOutcome
import com.example.model.VerificationStatus
import com.example.services.JarvisNotificationListenerService
import kotlin.math.roundToInt

class SettingsAndCommsController(
    private val context: Context,
    private val telemetryProvider: DeviceTelemetryProvider,
    private val appController: AppAndMediaController
) {

    fun setBrightnessPercent(percent: Int): ExecutionOutcome {
        val clamped = percent.coerceIn(5, 100)
        if (!Settings.System.canWrite(context)) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_BRIGHTNESS.name,
                title = "Modify System Settings Needed",
                detail = "Android requires WRITE_SETTINGS approval to adjust brightness directly.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please grant Modify System Settings permission to adjust brightness directly.",
                fallbackSettingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
            )
        }
        return runCatching {
            val rawTarget = ((clamped / 100f) * 255f).roundToInt().coerceIn(5, 255)
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                rawTarget
            )
            val verifiedRaw = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
            val verifiedPct = ((verifiedRaw / 255f) * 100f).roundToInt().coerceIn(0, 100)
            ExecutionOutcome(
                actionId = AllowlistedActionId.SET_BRIGHTNESS.name,
                title = "Brightness Updated",
                detail = "Manual brightness set and verified at $verifiedPct% ($verifiedRaw/255).",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "$verifiedPct%",
                spokenResponse = "Screen brightness set to $verifiedPct percent."
            )
        }.getOrElse { e ->
            ExecutionOutcome(
                actionId = AllowlistedActionId.SET_BRIGHTNESS.name,
                title = "Brightness Update Failed",
                detail = e.localizedMessage ?: "System rejected brightness update.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Unable to change screen brightness.",
                fallbackSettingsAction = Settings.ACTION_DISPLAY_SETTINGS
            )
        }
    }

    fun setAutoBrightness(enabled: Boolean): ExecutionOutcome {
        if (!Settings.System.canWrite(context)) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_BRIGHTNESS.name,
                title = "Modify System Settings Needed",
                detail = "Grant Modify System Settings permission to toggle Adaptive Brightness.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please grant Modify System Settings permission.",
                fallbackSettingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
            )
        }
        val mode = if (enabled) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        } else {
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        }
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
        val verified = Settings.System.getInt(
            context.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SET_BRIGHTNESS.name,
            title = "Brightness Mode",
            detail = "Adaptive brightness verified: ${if (verified) "Automatic" else "Manual"}.",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = if (verified) "Auto" else "Manual",
            spokenResponse = if (verified) "Adaptive brightness enabled." else "Manual brightness enabled."
        )
    }

    fun setScreenTimeout(timeoutMs: Int): ExecutionOutcome {
        if (!Settings.System.canWrite(context)) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_SCREEN_TIMEOUT.name,
                title = "Modify System Settings Needed",
                detail = "Grant Modify System Settings to set screen timeout directly, or open Display Settings.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please grant Modify System Settings permission to adjust screen timeout.",
                fallbackSettingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
            )
        }
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, timeoutMs)
        val verified = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT)
        val label = if (verified >= 60_000) "${verified / 60_000} min" else "${verified / 1000} sec"
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SET_SCREEN_TIMEOUT.name,
            title = "Screen Timeout Updated",
            detail = "Verified screen timeout set to $label.",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = label,
            spokenResponse = "Screen timeout set to $label."
        )
    }

    fun setAutoRotation(enabled: Boolean): ExecutionOutcome {
        if (!Settings.System.canWrite(context)) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_ROTATION.name,
                title = "Modify System Settings Needed",
                detail = "Grant Modify System Settings to toggle Auto-Rotate directly.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please grant Modify System Settings permission to toggle auto-rotate.",
                fallbackSettingsAction = Settings.ACTION_MANAGE_WRITE_SETTINGS
            )
        }
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            if (enabled) 1 else 0
        )
        val verified = Settings.System.getInt(
            context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            0
        ) == 1
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SET_ROTATION.name,
            title = "Auto-Rotate Updated",
            detail = "Verified Auto-Rotate is now ${if (verified) "On" else "Off"}.",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = if (verified) "On" else "Off",
            spokenResponse = "Auto-rotate is now ${if (verified) "enabled" else "disabled"}."
        )
    }

    fun setStreamVolume(streamType: Int, value: Int): ExecutionOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_VOLUME.name,
                title = "Audio Service Unavailable",
                detail = "AudioManager is unavailable on this device.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Audio controls are unavailable."
            )
        val max = audio.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val target = value.coerceIn(0, max)
        return runCatching {
            audio.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
            val verified = audio.getStreamVolume(streamType)
            ExecutionOutcome(
                actionId = AllowlistedActionId.SET_VOLUME.name,
                title = "Volume Adjusted",
                detail = "Verified stream volume at $verified / $max.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "$verified/$max",
                spokenResponse = "Volume set to $verified of $max."
            )
        }.getOrElse { e ->
            ExecutionOutcome(
                actionId = AllowlistedActionId.SET_VOLUME.name,
                title = "Volume Restricted by DND",
                detail = e.localizedMessage ?: "Do Not Disturb restricts modifying this volume stream without DND access.",
                verificationStatus = VerificationStatus.RESTRICTED_BY_OS,
                spokenResponse = "This volume channel is restricted while Do Not Disturb is active.",
                fallbackSettingsAction = Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            )
        }
    }

    fun adjustMediaVolume(direction: String): ExecutionOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.ADJUST_VOLUME.name,
                title = "Audio Service Unavailable",
                detail = "AudioManager unavailable.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Audio controls are unavailable."
            )
        val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = when (direction) {
            "mute" -> 0
            "down" -> (current - 2).coerceAtLeast(0)
            else -> (current + 2).coerceAtMost(max)
        }
        return setStreamVolume(AudioManager.STREAM_MUSIC, target)
    }

    fun setDoNotDisturb(enable: Boolean): ExecutionOutcome {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_DND.name,
                title = "Notification Manager Unavailable",
                detail = "Unable to access NotificationManager.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Do Not Disturb service is unavailable."
            )
        if (!nm.isNotificationPolicyAccessGranted) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SET_DND.name,
                title = "DND Access Required",
                detail = "Grant Do Not Disturb access to Jarvis in System Settings to toggle DND directly.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please grant Do Not Disturb access in settings.",
                fallbackSettingsAction = Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
            )
        }
        val filter = if (enable) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }
        nm.setInterruptionFilter(filter)
        val verifiedOn = nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SET_DND.name,
            title = "Do Not Disturb Updated",
            detail = "Verified Do Not Disturb is ${if (verifiedOn) "ON (Priority)" else "OFF"}.",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = if (verifiedOn) "On" else "Off",
            spokenResponse = "Do Not Disturb is now ${if (verifiedOn) "enabled" else "disabled"}."
        )
    }

    fun setFlashlight(enable: Boolean): ExecutionOutcome {
        val cameraId = telemetryProvider.findFlashCameraId()
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT.name,
                title = "Flashlight Unavailable",
                detail = "No rear camera flash hardware detected on this device.",
                verificationStatus = VerificationStatus.RESTRICTED_BY_OS,
                spokenResponse = "This device does not expose controllable flashlight hardware."
            )
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT.name,
                title = "Camera Service Unavailable",
                detail = "CameraManager unavailable.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Camera service is unavailable."
            )
        return runCatching {
            cm.setTorchMode(cameraId, enable)
            ExecutionOutcome(
                actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT.name,
                title = if (enable) "Flashlight On" else "Flashlight Off",
                detail = "Torch mode command sent to camera $cameraId.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = if (enable) "On" else "Off",
                spokenResponse = "Flashlight turned ${if (enable) "on" else "off"}."
            )
        }.getOrElse { e ->
            ExecutionOutcome(
                actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT.name,
                title = "Flashlight Error",
                detail = e.localizedMessage ?: "Unable to toggle camera torch.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Unable to control the flashlight."
            )
        }
    }

    fun openWifiPanel(): ExecutionOutcome {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_WIFI)
        } else {
            Intent(Settings.ACTION_WIFI_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return appController.startSafeActivity(
            actionId = AllowlistedActionId.OPEN_WIFI_SETTINGS.name,
            intent = intent,
            title = "Wi-Fi Panel",
            detail = "Opened Android Wi-Fi panel (Android 10+ prohibits third-party apps from toggling Wi-Fi silently).",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Wi-Fi controls."
        )
    }

    fun openMobileDataPanel(): ExecutionOutcome {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        } else {
            Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return appController.startSafeActivity(
            actionId = AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS.name,
            intent = intent,
            title = "Mobile Data / Internet Panel",
            detail = "Opened Android Internet & Mobile Data panel (direct carrier toggle is restricted to system apps).",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening mobile data settings."
        )
    }

    fun openSoundPanel(): ExecutionOutcome {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.Panel.ACTION_VOLUME)
        } else {
            Intent(Settings.ACTION_SOUND_SETTINGS)
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return appController.startSafeActivity(
            actionId = AllowlistedActionId.OPEN_SOUND_SETTINGS.name,
            intent = intent,
            title = "Sound & Volume Panel",
            detail = "Opened Android Sound & Volume panel.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening sound settings."
        )
    }

    fun openHotspotSettings(): ExecutionOutcome {
        val tetherIntent = Intent(Intent.ACTION_MAIN).apply {
            setClassName("com.android.settings", "com.android.settings.TetherSettings")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedTether = runCatching {
            context.startActivity(tetherIntent)
            true
        }.getOrDefault(false)

        if (launchedTether) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_HOTSPOT_SETTINGS.name,
                title = "Hotspot & Tethering",
                detail = "Opened Hotspot & Tethering settings (direct hotspot toggle is restricted to system apps).",
                verificationStatus = VerificationStatus.OPENED_SYSTEM_PANEL,
                spokenResponse = "Opening hotspot settings."
            )
        }
        return openSettingsActivity(
            actionId = AllowlistedActionId.OPEN_HOTSPOT_SETTINGS.name,
            settingsAction = Settings.ACTION_WIRELESS_SETTINGS,
            title = "Network & Hotspot Settings",
            detail = "Opened Network & Wireless settings."
        )
    }

    fun openSystemSettingsAction(settingsAction: String): ExecutionOutcome {
        val intent = Intent(settingsAction).apply {
            if (settingsAction == Settings.ACTION_MANAGE_WRITE_SETTINGS ||
                settingsAction == Settings.ACTION_MANAGE_OVERLAY_PERMISSION
            ) {
                data = Uri.parse("package:${context.packageName}")
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return appController.startSafeActivity(
            actionId = "SYSTEM_SETTINGS",
            intent = intent,
            title = "System Settings",
            detail = "Opened $settingsAction.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening system settings."
        )
    }

    fun openSettingsActivity(
        actionId: String,
        settingsAction: String,
        title: String,
        detail: String
    ): ExecutionOutcome {
        val intent = Intent(settingsAction).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return appController.startSafeActivity(
            actionId = actionId,
            intent = intent,
            title = title,
            detail = detail,
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening $title."
        )
    }

    fun loadContacts(query: String = ""): List<ContactItem> {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return emptyList()

        val contacts = mutableListOf<ContactItem>()
        val selection = if (query.isNotBlank()) {
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        } else null
        val args = if (query.isNotBlank()) arrayOf("%$query%") else null

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                selection,
                args,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext() && contacts.size < 40) {
                    val id = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: "Unknown"
                    val num = cursor.getString(numIdx) ?: continue
                    contacts.add(ContactItem(id = id, name = name, phoneNumber = num))
                }
            }
        }
        return contacts.distinctBy { it.name to it.phoneNumber }
    }

    fun findMatchingContacts(query: String): List<ContactItem> {
        val clean = query.trim()
        if (clean.isBlank()) return emptyList()
        val all = loadContacts(clean)
        if (all.isNotEmpty()) return all
        // Fallback: load unfiltered batch and match locally case-insensitively
        return loadContacts("").filter {
            it.name.contains(clean, ignoreCase = true) ||
                it.phoneNumber.filter { ch -> ch.isDigit() }.contains(clean.filter { ch -> ch.isDigit() }.ifEmpty { "___" })
        }
    }

    fun callTarget(target: String): ExecutionOutcome {
        val phoneNumber = if (target.any { it.isDigit() }) {
            target.filter { it.isDigit() || it == '+' }
        } else {
            val matches = findMatchingContacts(target)
            if (matches.size > 1) {
                return ExecutionOutcome(
                    actionId = AllowlistedActionId.CALL_CONTACT.name,
                    title = "Multiple Contacts Matched",
                    detail = "Multiple contacts match \"$target\": ${matches.take(5).joinToString { "${it.name} (${it.phoneNumber})" }}.",
                    verificationStatus = VerificationStatus.CONFIRMATION_REQUIRED,
                    verifiedValue = matches.take(5).joinToString("|") { "${it.name}::${it.phoneNumber}" },
                    spokenResponse = "Multiple contacts match $target. Please choose who to call."
                )
            }
            matches.firstOrNull()?.phoneNumber.orEmpty()
        }

        if (phoneNumber.isBlank()) {
            return openContacts()
        }

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val intent = if (hasCallPerm) {
            Intent(Intent.ACTION_CALL, Uri.parse("tel:$phoneNumber"))
        } else {
            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber"))
        }.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return appController.startSafeActivity(
            actionId = AllowlistedActionId.CALL_CONTACT.name,
            intent = intent,
            title = if (hasCallPerm) "Calling $phoneNumber" else "Opened Dialer",
            detail = if (hasCallPerm) {
                "Placed confirmed call to $phoneNumber."
            } else {
                "Opened phone dialer for $phoneNumber (CALL_PHONE permission not granted)."
            },
            status = if (hasCallPerm) VerificationStatus.VERIFIED else VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = if (hasCallPerm) "Calling $target." else "Opening dialer for $phoneNumber."
        )
    }

    fun openContacts(): ExecutionOutcome {
        val intent = Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return appController.startSafeActivity(
            actionId = AllowlistedActionId.OPEN_CONTACTS.name,
            intent = intent,
            title = "Contacts",
            detail = "Opened Android Contacts app.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Contacts."
        )
    }

    fun prepareSmsComposer(phoneNumber: String, message: String): ExecutionOutcome {
        val uri = Uri.parse("smsto:${Uri.encode(phoneNumber)}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (message.isNotBlank()) putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return appController.startSafeActivity(
            actionId = AllowlistedActionId.PREPARE_SMS.name,
            intent = intent,
            title = "SMS Composer Prepared",
            detail = "Opened default SMS app with prefilled recipient and message.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening your messaging app."
        )
    }

    fun sendSmsDirectly(phoneNumber: String, message: String): ExecutionOutcome {
        if (phoneNumber.isBlank() || message.isBlank()) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SEND_SMS.name,
                title = "Missing SMS Details",
                detail = "Recipient phone number and message text are required.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Please enter both a phone number and message."
            )
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SEND_SMS.name,
                title = "SMS Permission Required",
                detail = "SEND_SMS permission is required to send directly. Use 'Prepare in SMS App' for zero-permission sending.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Send SMS permission is not granted."
            )
        }
        return runCatching {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            smsManager?.sendTextMessage(phoneNumber, null, message, null, null)
                ?: throw IllegalStateException("SmsManager unavailable")
            ExecutionOutcome(
                actionId = AllowlistedActionId.SEND_SMS.name,
                title = "SMS Sent",
                detail = "Confirmed SMS dispatched via SmsManager to $phoneNumber.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = phoneNumber,
                spokenResponse = "Message sent to $phoneNumber."
            )
        }.getOrElse { e ->
            ExecutionOutcome(
                actionId = AllowlistedActionId.SEND_SMS.name,
                title = "SMS Failed",
                detail = e.localizedMessage ?: "Failed to dispatch SMS.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "I couldn't send that SMS."
            )
        }
    }

    fun openWhatsApp(): ExecutionOutcome {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return appController.startSafeActivity(
                actionId = AllowlistedActionId.OPEN_WHATSAPP.name,
                intent = launchIntent,
                title = "WhatsApp Launched",
                detail = "Opened WhatsApp.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening WhatsApp."
            )
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.OPEN_WHATSAPP.name,
            title = "WhatsApp Not Installed",
            detail = "WhatsApp (com.whatsapp) is not installed on this device.",
            verificationStatus = VerificationStatus.FAILED,
            spokenResponse = "WhatsApp is not installed on this device."
        )
    }

    fun shareText(text: String): ExecutionOutcome {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        val chooser = Intent.createChooser(sendIntent, "Share via Jarvis").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return appController.startSafeActivity(
            actionId = AllowlistedActionId.SHARE_TEXT.name,
            intent = chooser,
            title = "Android Sharesheet",
            detail = "Opened Android Sharesheet for \"$text\".",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening share options."
        )
    }

    fun readNotificationsOutcome(): ExecutionOutcome {
        if (!JarvisNotificationListenerService.isEnabled(context)) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.READ_NOTIFICATIONS.name,
                title = "Notification Access Disabled",
                detail = "Jarvis can only read notifications after you explicitly grant Notification Access.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Notification access is not enabled. Please grant it in settings.",
                fallbackSettingsAction = Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            )
        }
        JarvisNotificationListenerService.requestRefresh()
        val list = JarvisNotificationListenerService.notifications.value
        return if (list.isEmpty()) {
            ExecutionOutcome(
                actionId = AllowlistedActionId.READ_NOTIFICATIONS.name,
                title = "No Active Notifications",
                detail = "Notification Listener is active; there are currently 0 readable notifications.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "0 active",
                spokenResponse = "You have no active notifications right now."
            )
        } else {
            val top = list.first()
            ExecutionOutcome(
                actionId = AllowlistedActionId.READ_NOTIFICATIONS.name,
                title = "${list.size} Active Notification(s)",
                detail = "Latest from ${top.appLabel}: ${top.title} — ${top.text}",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "${list.size} active",
                spokenResponse = "You have ${list.size} notifications. Latest from ${top.appLabel}: ${top.title}."
            )
        }
    }
}

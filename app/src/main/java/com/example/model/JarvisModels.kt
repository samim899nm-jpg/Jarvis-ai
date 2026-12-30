package com.example.model

import android.graphics.Bitmap

enum class ActionCategory {
    APP_CONTROL,
    SETTINGS,
    COMMUNICATION,
    MEDIA,
    UTILITY,
    ACCESSIBILITY,
    BLOCKED
}

enum class AllowlistedActionId {
    // 1. Application Control
    OPEN_APP,
    OPEN_LAST_APP,
    OPEN_ANOTHER_BROWSER,
    SEARCH_APPS,
    GO_HOME,
    OPEN_RECENTS,
    OPEN_APP_SETTINGS,
    SHOW_APP_INFO,

    // 2. Phone Settings Control
    OPEN_WIFI_SETTINGS,
    OPEN_BLUETOOTH_SETTINGS,
    OPEN_MOBILE_DATA_SETTINGS,
    OPEN_AIRPLANE_SETTINGS,
    SET_BRIGHTNESS,
    ADJUST_BRIGHTNESS,
    SET_SCREEN_TIMEOUT,
    OPEN_SCREEN_TIMEOUT_SETTINGS,
    OPEN_SOUND_SETTINGS,
    SET_VOLUME,
    ADJUST_VOLUME,
    OPEN_DISPLAY_SETTINGS,
    OPEN_BATTERY_SAVER_SETTINGS,
    OPEN_LOCATION_SETTINGS,
    OPEN_HOTSPOT_SETTINGS,
    SET_DND,
    TOGGLE_FLASHLIGHT,
    SET_ROTATION,

    // 3. Communication Control
    CALL_CONTACT,
    OPEN_CONTACTS,
    PREPARE_SMS,
    SEND_SMS,
    OPEN_WHATSAPP,
    SHARE_TEXT,
    READ_NOTIFICATIONS,
    OPEN_NOTIFICATION_ACCESS,

    // 4. Media & Utility Control
    MEDIA_PLAY_PAUSE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    OPEN_YOUTUBE,
    SEARCH_YOUTUBE,
    OPEN_WEBSITE,
    WEB_SEARCH,
    SEARCH_IN_BROWSER,
    GET_BATTERY_STATUS,
    SET_ALARM,
    DISMISS_ALARM,
    CREATE_NOTE,
    OPEN_NOTES,
    OPEN_CAMERA,
    DEVICE_STATUS_REPORT,

    // 5. Extended System Settings & Standard Android Apps
    OPEN_SYSTEM_SETTINGS,
    OPEN_GALLERY,
    OPEN_MAPS,
    OPEN_PLAY_STORE,
    OPEN_FILES,
    OPEN_CLOCK,
    OPEN_CALCULATOR,
    OPEN_CALENDAR,
    OPEN_EMAIL
}

enum class CommandSource {
    VOICE,
    TEXT,
    MANUAL
}

enum class VerificationStatus {
    VERIFIED,
    OPENED_SYSTEM_PANEL,
    NEEDS_PERMISSION,
    CONFIRMATION_REQUIRED,
    RESTRICTED_BY_OS,
    BLOCKED,
    FAILED
}

enum class CallState(val label: String) {
    IDLE("Ready"),
    CONNECTING("Connecting"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    ENDING("Ending")
}

data class StructuredAction(
    val actionId: AllowlistedActionId,
    val category: ActionCategory,
    val parameters: Map<String, String> = emptyMap(),
    val requiresConfirmation: Boolean = false,
    val confirmationReason: String? = null,
    val summary: String
)

data class AiInterpretationResult(
    val rawInput: String,
    val isSampleMode: Boolean,
    val noticeBanner: String,
    val intentLabel: String,
    val structuredJsonPreview: String,
    val action: StructuredAction?,
    val isAllowed: Boolean,
    val blockReason: String? = null,
    val spokenReply: String
)

data class ExecutionOutcome(
    val actionId: String,
    val title: String,
    val detail: String,
    val verificationStatus: VerificationStatus,
    val verifiedValue: String? = null,
    val spokenResponse: String,
    val fallbackSettingsAction: String? = null
)

data class DeviceTelemetry(
    val batteryPercent: Int = 0,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val powerSaveMode: Boolean = false,
    val networkConnected: Boolean = false,
    val networkType: String = "Offline",
    val wifiEnabled: Boolean = false,
    val wifiStatusLabel: String = "Unknown",
    val bluetoothEnabled: Boolean = false,
    val bluetoothStatusLabel: String = "Unavailable",
    val airplaneModeOn: Boolean = false,
    val locationEnabled: Boolean = false,
    val brightnessLevel: Int = 128,
    val brightnessPercent: Int = 50,
    val autoBrightness: Boolean = false,
    val screenTimeoutMs: Int = 30_000,
    val autoRotateOn: Boolean = false,
    val dndActive: Boolean = false,
    val dndAccessGranted: Boolean = false,
    val ringerModeLabel: String = "Normal",
    val mediaVolume: Int = 0,
    val mediaMaxVolume: Int = 15,
    val ringVolume: Int = 0,
    val ringMaxVolume: Int = 7,
    val alarmVolume: Int = 0,
    val alarmMaxVolume: Int = 7,
    val notifVolume: Int = 0,
    val notifMaxVolume: Int = 7,
    val flashlightAvailable: Boolean = false,
    val flashlightOn: Boolean = false,
    val canWriteSettings: Boolean = false,
    val accessibilityEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val activeMediaTitle: String? = null,
    val activeMediaPackage: String? = null
)

data class PermissionStatusItem(
    val id: String,
    val title: String,
    val purpose: String,
    val isGranted: Boolean,
    val isSpecialSystemAccess: Boolean = false,
    val runtimePermission: String? = null
)

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val isSystemApp: Boolean,
    val iconBitmap: Bitmap?,
    val launchActivityName: String = "",
    val isEnabled: Boolean = true,
    val isBrowser: Boolean = false,
    val categoryLabel: String = "App"
)

data class RecentLaunchedApp(
    val packageName: String,
    val appName: String,
    val launchedAtMs: Long
)

data class AppDisambiguationState(
    val query: String,
    val reason: String,
    val candidates: List<InstalledAppInfo>
)

data class ContactDisambiguationState(
    val query: String,
    val mode: String, // "call" | "sms"
    val bodyText: String = "",
    val candidates: List<ContactItem>
)

data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val source: String
)

data class ContactItem(
    val id: String,
    val name: String,
    val phoneNumber: String
)

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTime: Long
)

enum class SensitiveConfirmationCategory(val label: String) {
    MESSAGES("Messages & Emails"),
    CALLS("Phone Calls"),
    PURCHASES("Payments & Purchases"),
    DELETIONS("Deleting Files or Data"),
    PERMISSIONS("Changing Permissions"),
    SHARE_PERSONAL("Sharing Personal Info"),
    GENERAL("Sensitive Action")
}

data class PendingConfirmation(
    val action: StructuredAction,
    val source: CommandSource,
    val promptTitle: String,
    val promptDetail: String,
    val category: SensitiveConfirmationCategory = SensitiveConfirmationCategory.GENERAL
)

package com.example.ai

import android.provider.Settings
import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.StructuredAction

object JarvisAiDirectiveParser {

    private val COMPLETE_TAG_REGEX = Regex("""\[\[JARVIS_ACTION:\s*(\{.*?\})\s*\]\]""", RegexOption.DOT_MATCHES_ALL)

    fun stripTagsForDisplay(rawText: String): String {
        val withoutComplete = COMPLETE_TAG_REGEX.replace(rawText, "")
        val partialIdx = withoutComplete.indexOf("[[JARVIS_ACTION")
        val cleaned = if (partialIdx >= 0) {
            withoutComplete.substring(0, partialIdx)
        } else {
            val bracketIdx = withoutComplete.lastIndexOf("[[")
            if (bracketIdx >= 0 && withoutComplete.length - bracketIdx < 20) {
                withoutComplete.substring(0, bracketIdx)
            } else {
                withoutComplete
            }
        }
        return cleaned.trimEnd()
    }

    fun extractDirectives(rawText: String): Pair<String, List<AutomationStepSpec>> {
        val steps = mutableListOf<AutomationStepSpec>()
        COMPLETE_TAG_REGEX.findAll(rawText).forEach { match ->
            val jsonStr = match.groupValues.getOrNull(1).orEmpty()
            val type = extractJsonStringField(jsonStr, "actionType").trim().uppercase()
            if (type.isNotBlank()) {
                steps += AutomationStepSpec(
                    actionType = type,
                    target = extractJsonStringField(jsonStr, "target").trim(),
                    codeOrText = extractJsonStringField(jsonStr, "codeOrText").trim(),
                    sensitiveCategory = extractJsonStringField(jsonStr, "sensitiveCategory")
                        .ifBlank { "NONE" }
                        .trim()
                        .uppercase()
                )
            }
        }
        val cleanText = stripTagsForDisplay(rawText)
        return cleanText to steps
    }

    private fun extractJsonStringField(json: String, fieldName: String): String {
        val pattern = Regex(""""${Regex.escape(fieldName)}"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        val rawVal = pattern.find(json)?.groupValues?.getOrNull(1) ?: return ""
        return rawVal
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")
    }

    fun resolveSystemSettingsAction(rawTarget: String): Pair<String, String> {
        val t = rawTarget.trim()
        if (t.startsWith("android.settings.") || t == "android.intent.action.POWER_USAGE_SUMMARY") {
            val friendly = t.substringAfterLast('.').replace('_', ' ').lowercase()
                .replaceFirstChar { it.uppercase() }
            return t to friendly
        }
        val norm = t.lowercase()
        return when {
            norm.contains("wifi") || norm.contains("wi-fi") ->
                Settings.ACTION_WIFI_SETTINGS to "Wi-Fi Settings"
            norm.contains("bluetooth") ->
                Settings.ACTION_BLUETOOTH_SETTINGS to "Bluetooth Settings"
            norm.contains("mobile") || norm.contains("internet") || norm.contains("data") || norm.contains("wireless") ->
                Settings.ACTION_WIRELESS_SETTINGS to "Network & Internet Settings"
            norm.contains("airplane") || norm.contains("flight") ->
                Settings.ACTION_AIRPLANE_MODE_SETTINGS to "Airplane Mode Settings"
            norm.contains("display") || norm.contains("brightness") || norm.contains("timeout") ->
                Settings.ACTION_DISPLAY_SETTINGS to "Display Settings"
            norm.contains("sound") || norm.contains("volume") || norm.contains("audio") ->
                Settings.ACTION_SOUND_SETTINGS to "Sound Settings"
            norm.contains("battery_saver") || norm.contains("battery saver") ->
                Settings.ACTION_BATTERY_SAVER_SETTINGS to "Battery Saver Settings"
            norm.contains("battery") || norm.contains("power") ->
                "android.intent.action.POWER_USAGE_SUMMARY" to "Battery Usage Settings"
            norm.contains("storage") ->
                Settings.ACTION_INTERNAL_STORAGE_SETTINGS to "Storage Settings"
            norm.contains("location") || norm.contains("gps") ->
                Settings.ACTION_LOCATION_SOURCE_SETTINGS to "Location Settings"
            norm.contains("accessibility") ->
                Settings.ACTION_ACCESSIBILITY_SETTINGS to "Accessibility Settings"
            norm.contains("security") || norm.contains("lock") || norm.contains("biometric") ->
                Settings.ACTION_SECURITY_SETTINGS to "Security Settings"
            norm.contains("privacy") ->
                Settings.ACTION_PRIVACY_SETTINGS to "Privacy Settings"
            norm.contains("default_app") || norm.contains("default app") ->
                Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS to "Default Apps Settings"
            norm.contains("app") ->
                Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS to "Apps Settings"
            norm.contains("notification_listener") || norm.contains("notification access") ->
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS to "Notification Access"
            norm.contains("dnd") || norm.contains("do not disturb") || norm.contains("policy") ->
                Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS to "Do Not Disturb Access"
            norm.contains("notification") ->
                Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS to "Notification Settings"
            norm.contains("date") || norm.contains("time") ->
                Settings.ACTION_DATE_SETTINGS to "Date & Time Settings"
            norm.contains("keyboard") || norm.contains("input") ->
                Settings.ACTION_INPUT_METHOD_SETTINGS to "Keyboard Settings"
            norm.contains("language") || norm.contains("locale") ->
                Settings.ACTION_LOCALE_SETTINGS to "Language Settings"
            norm.contains("dev") || norm.contains("usb") ->
                Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS to "Developer Options"
            norm.contains("about") || norm.contains("device_info") || norm.contains("device info") ->
                Settings.ACTION_DEVICE_INFO_SETTINGS to "About Phone"
            norm.contains("nfc") ->
                Settings.ACTION_NFC_SETTINGS to "NFC Settings"
            norm.contains("cast") ->
                Settings.ACTION_CAST_SETTINGS to "Cast Settings"
            norm.contains("sync") || norm.contains("account") ->
                Settings.ACTION_SYNC_SETTINGS to "Accounts & Sync"
            norm.contains("usage") ->
                Settings.ACTION_USAGE_ACCESS_SETTINGS to "Usage Access"
            norm.contains("overlay") ->
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION to "Display Over Other Apps"
            else -> Settings.ACTION_SETTINGS to "System Settings"
        }
    }

    fun toValidatedStructuredAction(step: AutomationStepSpec): StructuredAction? {
        val type = step.actionType.uppercase()
        val target = step.target.trim()
        val rawAction = when (type) {
            "OPEN_APP" -> if (target.isNotBlank()) StructuredAction(
                AllowlistedActionId.OPEN_APP, ActionCategory.APP_CONTROL, mapOf("appName" to target),
                summary = "Open $target"
            ) else null
            "OPEN_LAST_APP" -> StructuredAction(AllowlistedActionId.OPEN_LAST_APP, ActionCategory.APP_CONTROL, summary = "Open last used app")
            "OPEN_ANOTHER_BROWSER" -> StructuredAction(AllowlistedActionId.OPEN_ANOTHER_BROWSER, ActionCategory.APP_CONTROL, summary = "Open another browser")
            "SEARCH_IN_BROWSER" -> StructuredAction(
                AllowlistedActionId.SEARCH_IN_BROWSER,
                ActionCategory.UTILITY,
                mapOf("query" to step.codeOrText.ifBlank { target }, "browser" to target),
                summary = "Search & open in browser"
            )
            "CREATE_NOTE" -> StructuredAction(
                AllowlistedActionId.CREATE_NOTE,
                ActionCategory.UTILITY,
                mapOf("content" to step.codeOrText.ifBlank { target }),
                summary = "Save note"
            )
            "OPEN_NOTES" -> StructuredAction(AllowlistedActionId.OPEN_NOTES, ActionCategory.UTILITY, summary = "Open Notes")
            "DISMISS_ALARM" -> StructuredAction(AllowlistedActionId.DISMISS_ALARM, ActionCategory.UTILITY, summary = "Dismiss alarm")
            "OPEN_SYSTEM_SETTINGS", "OPEN_SETTINGS" -> {
                val (action, title) = resolveSystemSettingsAction(target)
                StructuredAction(
                    AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                    ActionCategory.SETTINGS,
                    mapOf("settingsAction" to action, "title" to title),
                    summary = "Open $title"
                )
            }
            "OPEN_WIFI_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_WIFI_SETTINGS, ActionCategory.SETTINGS, summary = "Open Wi-Fi Settings")
            "OPEN_BLUETOOTH_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_BLUETOOTH_SETTINGS, ActionCategory.SETTINGS, summary = "Open Bluetooth Settings")
            "OPEN_MOBILE_DATA_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS, ActionCategory.SETTINGS, summary = "Open Mobile Data Settings")
            "OPEN_AIRPLANE_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_AIRPLANE_SETTINGS, ActionCategory.SETTINGS, summary = "Open Airplane Mode Settings")
            "OPEN_DISPLAY_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_DISPLAY_SETTINGS, ActionCategory.SETTINGS, summary = "Open Display Settings")
            "OPEN_SOUND_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_SOUND_SETTINGS, ActionCategory.SETTINGS, summary = "Open Sound Settings")
            "OPEN_BATTERY_SAVER_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_BATTERY_SAVER_SETTINGS, ActionCategory.SETTINGS, summary = "Open Battery Saver Settings")
            "OPEN_LOCATION_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_LOCATION_SETTINGS, ActionCategory.SETTINGS, summary = "Open Location Settings")
            "OPEN_HOTSPOT_SETTINGS" -> StructuredAction(AllowlistedActionId.OPEN_HOTSPOT_SETTINGS, ActionCategory.SETTINGS, summary = "Open Hotspot Settings")
            "OPEN_GALLERY" -> StructuredAction(AllowlistedActionId.OPEN_GALLERY, ActionCategory.APP_CONTROL, summary = "Open Gallery / Photos")
            "OPEN_MAPS" -> StructuredAction(AllowlistedActionId.OPEN_MAPS, ActionCategory.UTILITY, mapOf("query" to target), summary = if (target.isBlank()) "Open Maps" else "Search Maps: $target")
            "OPEN_PLAY_STORE" -> StructuredAction(AllowlistedActionId.OPEN_PLAY_STORE, ActionCategory.APP_CONTROL, mapOf("query" to target), summary = if (target.isBlank()) "Open Play Store" else "Search Play Store: $target")
            "OPEN_FILES" -> StructuredAction(AllowlistedActionId.OPEN_FILES, ActionCategory.UTILITY, mapOf("downloads" to target.contains("download", true).toString()), summary = "Open Files")
            "OPEN_CLOCK" -> StructuredAction(AllowlistedActionId.OPEN_CLOCK, ActionCategory.UTILITY, mapOf("timers" to target.contains("timer", true).toString()), summary = "Open Clock")
            "OPEN_CALCULATOR" -> StructuredAction(AllowlistedActionId.OPEN_CALCULATOR, ActionCategory.UTILITY, summary = "Open Calculator")
            "OPEN_CALENDAR" -> StructuredAction(AllowlistedActionId.OPEN_CALENDAR, ActionCategory.UTILITY, summary = "Open Calendar")
            "OPEN_EMAIL" -> StructuredAction(AllowlistedActionId.OPEN_EMAIL, ActionCategory.COMMUNICATION, summary = "Open Email")
            "OPEN_CAMERA" -> StructuredAction(AllowlistedActionId.OPEN_CAMERA, ActionCategory.APP_CONTROL, summary = "Open Camera")
            "OPEN_CONTACTS" -> StructuredAction(AllowlistedActionId.OPEN_CONTACTS, ActionCategory.COMMUNICATION, summary = "Open Contacts")
            "OPEN_WHATSAPP" -> StructuredAction(AllowlistedActionId.OPEN_WHATSAPP, ActionCategory.COMMUNICATION, summary = "Open WhatsApp")
            "OPEN_YOUTUBE" -> StructuredAction(AllowlistedActionId.OPEN_YOUTUBE, ActionCategory.MEDIA, summary = "Open YouTube")
            "SEARCH_YOUTUBE" -> StructuredAction(AllowlistedActionId.SEARCH_YOUTUBE, ActionCategory.MEDIA, mapOf("query" to target.ifBlank { "music" }), summary = "Search YouTube for $target")
            "OPEN_WEBSITE" -> if (target.isNotBlank()) StructuredAction(AllowlistedActionId.OPEN_WEBSITE, ActionCategory.UTILITY, mapOf("url" to target), summary = "Open $target") else null
            "WEB_SEARCH" -> if (target.isNotBlank()) StructuredAction(AllowlistedActionId.WEB_SEARCH, ActionCategory.UTILITY, mapOf("query" to target), summary = "Search web for $target") else null
            "TOGGLE_FLASHLIGHT" -> {
                val st = when {
                    target.equals("off", true) -> "off"
                    target.equals("on", true) -> "on"
                    else -> "toggle"
                }
                StructuredAction(AllowlistedActionId.TOGGLE_FLASHLIGHT, ActionCategory.SETTINGS, mapOf("state" to st), summary = "Flashlight $st")
            }
            "SET_BRIGHTNESS" -> StructuredAction(AllowlistedActionId.SET_BRIGHTNESS, ActionCategory.SETTINGS, mapOf("percent" to (target.toIntOrNull()?.coerceIn(5, 100)?.toString() ?: "60")), summary = "Set brightness")
            "ADJUST_VOLUME" -> {
                val dir = when {
                    target.contains("down", true) -> "down"
                    target.contains("mute", true) -> "mute"
                    else -> "up"
                }
                StructuredAction(AllowlistedActionId.ADJUST_VOLUME, ActionCategory.MEDIA, mapOf("direction" to dir), summary = "Adjust volume $dir")
            }
            "MEDIA_PLAY_PAUSE" -> StructuredAction(AllowlistedActionId.MEDIA_PLAY_PAUSE, ActionCategory.MEDIA, summary = "Media Play/Pause")
            "MEDIA_NEXT" -> StructuredAction(AllowlistedActionId.MEDIA_NEXT, ActionCategory.MEDIA, summary = "Next Track")
            "MEDIA_PREVIOUS" -> StructuredAction(AllowlistedActionId.MEDIA_PREVIOUS, ActionCategory.MEDIA, summary = "Previous Track")
            "GO_HOME" -> StructuredAction(AllowlistedActionId.GO_HOME, ActionCategory.ACCESSIBILITY, summary = "Go Home")
            "OPEN_RECENTS" -> StructuredAction(AllowlistedActionId.OPEN_RECENTS, ActionCategory.ACCESSIBILITY, summary = "Open Recents")
            "CALL_CONTACT" -> StructuredAction(
                AllowlistedActionId.CALL_CONTACT, ActionCategory.COMMUNICATION, mapOf("target" to target),
                requiresConfirmation = true, confirmationReason = "Confirm calling $target?", summary = "Call $target"
            )
            "PREPARE_SMS" -> StructuredAction(
                AllowlistedActionId.PREPARE_SMS, ActionCategory.COMMUNICATION,
                mapOf("phone" to target, "body" to step.codeOrText),
                requiresConfirmation = true, confirmationReason = "Confirm opening SMS composer?", summary = "Prepare SMS"
            )
            "SET_ALARM" -> {
                val parts = Regex("(\\d{1,2}):(\\d{2})").find(target)
                val hr = parts?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 7
                val min = parts?.groupValues?.getOrNull(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
                StructuredAction(
                    AllowlistedActionId.SET_ALARM, ActionCategory.UTILITY,
                    mapOf("hour" to hr.toString(), "minute" to min.toString(), "label" to "Jarvis Alarm"),
                    summary = String.format("Set alarm %02d:%02d", hr, min)
                )
            }
            else -> null
        } ?: return null

        val validation = ActionAllowlistValidator.validateAction(rawAction)
        return if (validation.isAllowed) rawAction else null
    }
}

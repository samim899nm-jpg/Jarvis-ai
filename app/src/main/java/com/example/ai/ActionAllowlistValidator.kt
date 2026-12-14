package com.example.ai

import com.example.model.ActionCategory
import com.example.model.AllowlistedActionId
import com.example.model.StructuredAction

data class AllowlistValidationResult(
    val isAllowed: Boolean,
    val reason: String? = null
)

object ActionAllowlistValidator {

    private val prohibitedShellOrCodePatterns = listOf(
        "rm -rf", "su ", "sudo ", "chmod ", "chown ", "adb ", "/system/bin",
        "sh -c", "bash ", "runtime.getruntime", "processbuilder", "eval(",
        "dexclassloader", "loadlibrary", "shell command", "execute code", "run script"
    )

    private val allowedActions: Set<AllowlistedActionId> = AllowlistedActionId.entries.toSet()

    fun validateRawInputSafety(rawInput: String): AllowlistValidationResult {
        val normalized = rawInput.trim().lowercase()
        if (normalized.isBlank()) {
            return AllowlistValidationResult(false, "Empty command received.")
        }
        val matchedPattern = prohibitedShellOrCodePatterns.firstOrNull { pattern ->
            normalized.contains(pattern)
        }
        if (matchedPattern != null) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Blocked by Jarvis Allowlist: Arbitrary shell commands or dynamic code execution ('$matchedPattern') are strictly prohibited."
            )
        }
        return AllowlistValidationResult(isAllowed = true)
    }

    val allowedSystemSettingsActions: Set<String> = setOf(
        "android.settings.SETTINGS",
        "android.settings.WIFI_SETTINGS",
        "android.settings.BLUETOOTH_SETTINGS",
        "android.settings.WIRELESS_SETTINGS",
        "android.settings.AIRPLANE_MODE_SETTINGS",
        "android.settings.DISPLAY_SETTINGS",
        "android.settings.SOUND_SETTINGS",
        "android.settings.BATTERY_SAVER_SETTINGS",
        "android.intent.action.POWER_USAGE_SUMMARY",
        "android.settings.INTERNAL_STORAGE_SETTINGS",
        "android.settings.LOCATION_SOURCE_SETTINGS",
        "android.settings.ACCESSIBILITY_SETTINGS",
        "android.settings.SECURITY_SETTINGS",
        "android.settings.PRIVACY_SETTINGS",
        "android.settings.APPLICATION_SETTINGS",
        "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS",
        "android.settings.ALL_APPS_NOTIFICATION_SETTINGS",
        "android.settings.NOTIFICATION_LISTENER_SETTINGS",
        "android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS",
        "android.settings.DATE_SETTINGS",
        "android.settings.LOCALE_SETTINGS",
        "android.settings.INPUT_METHOD_SETTINGS",
        "android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
        "android.settings.DEVICE_INFO_SETTINGS",
        "android.settings.NFC_SETTINGS",
        "android.settings.CAST_SETTINGS",
        "android.settings.MANAGE_DEFAULT_APPS_SETTINGS",
        "android.settings.SYNC_SETTINGS",
        "android.settings.USAGE_ACCESS_SETTINGS",
        "android.settings.MANAGE_OVERLAY_PERMISSION",
        "android.settings.DATA_ROAMING_SETTINGS",
        "android.settings.panel.action.WIFI",
        "android.settings.panel.action.INTERNET_CONNECTIVITY",
        "android.settings.panel.action.VOLUME",
        "android.settings.panel.action.NFC"
    )

    fun validateAction(action: StructuredAction?): AllowlistValidationResult {
        if (action == null) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Command did not match an allowlisted Android device action."
            )
        }
        if (action.category == ActionCategory.BLOCKED || action.actionId !in allowedActions) {
            return AllowlistValidationResult(
                isAllowed = false,
                reason = "Action ${action.actionId} is not in the permitted Android API allowlist."
            )
        }
        if (action.actionId == AllowlistedActionId.OPEN_SYSTEM_SETTINGS) {
            val targetSetting = action.parameters["settingsAction"].orEmpty()
            if (targetSetting.isNotBlank() && targetSetting !in allowedSystemSettingsActions) {
                return AllowlistValidationResult(
                    isAllowed = false,
                    reason = "Settings target '$targetSetting' is not in the safe Android Settings allowlist."
                )
            }
        }
        return AllowlistValidationResult(isAllowed = true)
    }
}

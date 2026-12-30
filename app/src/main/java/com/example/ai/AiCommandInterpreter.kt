package com.example.ai

import com.example.model.ActionCategory
import com.example.model.AiInterpretationResult
import com.example.model.AllowlistedActionId
import com.example.model.StructuredAction

/**
 * Local allowlisted device command interpreter.
 * Matches explicit Android system actions locally while delegating natural language chat to Gemini.
 */
interface AiCommandInterpreter {
    suspend fun interpretCommand(input: String): AiInterpretationResult
}

class SampleAiCommandInterpreter : AiCommandInterpreter {

    companion object {
        const val SAMPLE_NOTICE =
            "Local Command Matcher: Cloud reasoning uses your Google Gemini API key. Matched allowlisted Android actions execute locally."
    }

    override suspend fun interpretCommand(input: String): AiInterpretationResult {
        val raw = input.trim()
        val safetyCheck = ActionAllowlistValidator.validateRawInputSafety(raw)
        if (!safetyCheck.isAllowed) {
            val reason = escapeJson(safetyCheck.reason.orEmpty())
            val blockedJson = """
                |{
                |  "mode": "sample_ai_preview",
                |  "intent": "BLOCKED_UNSAFE_REQUEST",
                |  "allowlisted": false,
                |  "reason": "$reason"
                |}
            """.trimMargin()
            return AiInterpretationResult(
                rawInput = raw,
                isSampleMode = true,
                noticeBanner = SAMPLE_NOTICE,
                intentLabel = "BLOCKED_UNSAFE_REQUEST",
                structuredJsonPreview = blockedJson,
                action = null,
                isAllowed = false,
                blockReason = safetyCheck.reason,
                spokenReply = safetyCheck.reason ?: "That command is blocked by security policy."
            )
        }

        val cleaned = raw
            .lowercase()
            .replace(Regex("^(hey\\s+|ok\\s+|hi\\s+|hello\\s+)?jarvis[,:\\s]*"), "")
            .trim()
            .trimEnd('.', '!', '?', '।')
            .trim()

        val (intentLabel, action, reply) = mapSampleIntent(cleaned, raw)
        val validation = ActionAllowlistValidator.validateAction(action)

        val jsonPreview = buildString {
            appendLine("{")
            appendLine("""  "mode": "sample_ai_preview",""")
            appendLine("""  "intent": "${escapeJson(intentLabel)}",""")
            appendLine("""  "allowlisted": ${validation.isAllowed}${if (action != null) "," else ""}""")
            if (action != null) {
                appendLine("""  "actionId": "${action.actionId.name}",""")
                appendLine("""  "category": "${action.category.name}",""")
                appendLine("""  "requiresConfirmation": ${action.requiresConfirmation},""")
                val paramsJson = action.parameters.entries.joinToString(", ") { (k, v) ->
                    """"${escapeJson(k)}": "${escapeJson(v)}""""
                }
                appendLine("""  "parameters": {$paramsJson}""")
            }
            append("}")
        }

        return AiInterpretationResult(
            rawInput = raw,
            isSampleMode = true,
            noticeBanner = SAMPLE_NOTICE,
            intentLabel = intentLabel,
            structuredJsonPreview = jsonPreview,
            action = if (validation.isAllowed) action else null,
            isAllowed = validation.isAllowed,
            blockReason = validation.reason,
            spokenReply = if (validation.isAllowed) reply else (validation.reason ?: reply)
        )
    }

    private fun extractOpenTarget(cleaned: String): String? {
        if (cleaned.isBlank()) return null
        val isMultiStep = Regex("\\b(and|then|ar|tarpor|এবং|তারপর)\\b").containsMatchIn(cleaned) &&
            Regex("\\b(open|launch|kholo|search|type|write|click|tap|send|play)\\b")
                .findAll(cleaned)
                .count() >= 2
        if (isMultiStep) return null

        val normalized = cleaned
            .replace(Regex("^(can you|could you|would you|will you|please|kindly|jarvis)\\s+"), "")
            .replace(Regex("^(amake|amar|amr|tumi|apni|please|kindly|ektu|ekto|bhai|দয়া করে|আমার|আমাকে|তুমি|আপনি)\\s+"), "")
            .trim()

        val prefixMatch = Regex("^(open|launch|start|run|kholo|khule dao|khule debe|khulun|chalu koro|chalu korbe|chalao|go to|visit|খোলো|খুলে দাও|খুলে দেবে|খুলুন|ওপেন করো|চালু করো)\\s+(.+)$")
            .find(normalized)
        if (prefixMatch != null) {
            return prefixMatch.groupValues[2]
                .trimEnd('.', '!', '?', '।', ',')
                .replace(Regex("\\s+(koro|kor|korbe|debe|please|dao|ektu)$"), "")
                .trim()
                .ifBlank { null }
        }

        val suffixMatch = Regex("^(.+?)\\s+(open koro|open kor|open korbe|open|launch koro|launch|chalu koro|chalu korbe|chalao|kholo|khule dao|khule debe|khulun|e jao|ta kholo|খোলো|খুলে দাও|খুলে দেবে|খুলুন|ওপেন করো|ওপেন কর|চালু করো|চালাও)$")
            .find(normalized)
        if (suffixMatch != null) {
            return suffixMatch.groupValues[1]
                .replace(Regex("^(can you|could you|would you|amake|amar|amr|tumi|please|আমার|আমাকে|তুমি)\\s+"), "")
                .trimEnd('.', '!', '?', '।', ',')
                .trim()
                .ifBlank { null }
        }

        return null
    }

    private fun isQuestionAboutFeature(raw: String, cleaned: String): Boolean {
        val politeActionRequest = Regex("^(can you|could you|would you|will you)\\s+(open|launch|start|turn|set|call|play|search|dismiss|take)\\b").containsMatchIn(cleaned) ||
            Regex("(খুলে দেবে|চালু করবে|খুলবে|open korbe|khule debe)").containsMatchIn(cleaned)
        if (politeActionRequest) return false
        if (raw.contains('?')) return true
        return Regex("\\b(how to|how do|what is|why |keno|kivabe|কিভাবে|কেন)\\b").containsMatchIn(cleaned)
    }

    private fun mapSampleIntent(
        cleaned: String,
        original: String
    ): Triple<String, StructuredAction?, String> {
        val openTarget = extractOpenTarget(cleaned)
        val isQuestion = isQuestionAboutFeature(original, cleaned)

        // If the user is asking a how/why/what question (unless explicit direct "open ..."), let Gemini Chat answer
        if (isQuestion && openTarget == null && !cleaned.startsWith("battery") && !cleaned.contains("battery status")) {
            return Triple(
                "UNMAPPED_COMMAND",
                null,
                "Delegating question to Gemini Chat."
            )
        }

        val originalNormalized = original
            .replace(Regex("^(hey\\s+|ok\\s+|hi\\s+|hello\\s+)?jarvis[,:\\s]*", RegexOption.IGNORE_CASE), "")
            .trim()
            .trimEnd('.', '!', '?', '।')
            .trim()

        // Specific JARVIS 5.0 priority commands: last used app, another browser, search & open in named browser, notes, dismiss alarm
        val searchInBrowserMatch = Regex("""^(?:search|look up|find)\s+(.+?)\s+(?:and\s+open\s+in|open\s+in|in)\s+(chrome|firefox|brave|edge|opera|samsung internet|browser)$""", RegexOption.IGNORE_CASE)
            .find(originalNormalized)
        if (searchInBrowserMatch != null) {
            val q = searchInBrowserMatch.groupValues[1].trim()
            val browser = searchInBrowserMatch.groupValues[2].trim()
            return Triple(
                "SEARCH_IN_BROWSER",
                StructuredAction(
                    actionId = AllowlistedActionId.SEARCH_IN_BROWSER,
                    category = ActionCategory.UTILITY,
                    parameters = mapOf("query" to q, "browser" to browser),
                    summary = "Search \"$q\" and open in $browser"
                ),
                "Searching for $q and opening in $browser."
            )
        }

        if (Regex("(application i used earlier|app i used earlier|last used app|previous app|last app|আগের অ্যাপ|আগের অ্যাপটা)").containsMatchIn(cleaned)) {
            return Triple(
                "OPEN_LAST_APP",
                StructuredAction(
                    actionId = AllowlistedActionId.OPEN_LAST_APP,
                    category = ActionCategory.APP_CONTROL,
                    summary = "Open previously launched application"
                ),
                "Opening the application you used earlier."
            )
        }

        if (Regex("(another browser|other browser|switch browser|অন্য ব্রাউজার|दूसरा ब्राउज़र)").containsMatchIn(cleaned)) {
            return Triple(
                "OPEN_ANOTHER_BROWSER",
                StructuredAction(
                    actionId = AllowlistedActionId.OPEN_ANOTHER_BROWSER,
                    category = ActionCategory.APP_CONTROL,
                    summary = "Open an alternate installed browser"
                ),
                "Checking installed browsers."
            )
        }

        val noteCreateMatch = Regex("""^(?:take a note|create a note|make a note|note down|save note|নোট লেখো|নোট করো)[:,\s]+(.+)$""", RegexOption.IGNORE_CASE)
            .find(original.replace(Regex("^(hey\\s+|ok\\s+)?jarvis[,:\\s]*", RegexOption.IGNORE_CASE), "").trim())
        if (noteCreateMatch != null) {
            val body = noteCreateMatch.groupValues[1].trim()
            return Triple(
                "CREATE_NOTE",
                StructuredAction(
                    actionId = AllowlistedActionId.CREATE_NOTE,
                    category = ActionCategory.UTILITY,
                    parameters = mapOf("content" to body),
                    summary = "Save voice note"
                ),
                "Saved your note."
            )
        }

        if (openTarget in setOf("notes", "my notes", "note", "নোটস") || cleaned in setOf("open notes", "show notes", "my notes")) {
            return Triple(
                "OPEN_NOTES",
                StructuredAction(
                    actionId = AllowlistedActionId.OPEN_NOTES,
                    category = ActionCategory.UTILITY,
                    summary = "Open Notes & Tasks"
                ),
                "Opening your notes."
            )
        }

        if (cleaned.contains("alarm") && (cleaned.contains("dismiss") || cleaned.contains("cancel") || cleaned.contains("stop") || cleaned.contains("বন্ধ"))) {
            return Triple(
                "DISMISS_ALARM",
                StructuredAction(
                    actionId = AllowlistedActionId.DISMISS_ALARM,
                    category = ActionCategory.UTILITY,
                    summary = "Dismiss alarm in Clock"
                ),
                "Opening Clock to dismiss alarm."
            )
        }

        return when {
            // Battery & Device Telemetry
            cleaned.contains("battery") && (cleaned.contains("saver") || cleaned.contains("settings")) ->
                Triple(
                    "OPEN_BATTERY_SAVER_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_BATTERY_SAVER_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Battery Saver settings"
                    ),
                    "Opening Battery Saver settings."
                )

            cleaned.contains("battery") && (cleaned.contains("usage") || cleaned.contains("health")) ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.intent.action.POWER_USAGE_SUMMARY",
                            "title" to "Battery Usage Settings"
                        ),
                        summary = "Open Battery Usage settings"
                    ),
                    "Opening Battery Usage settings."
                )

            cleaned.contains("battery") ->
                Triple(
                    "QUERY_BATTERY_STATUS",
                    StructuredAction(
                        actionId = AllowlistedActionId.GET_BATTERY_STATUS,
                        category = ActionCategory.UTILITY,
                        summary = "Read device battery percentage & charging telemetry"
                    ),
                    "Checking battery telemetry."
                )

            cleaned == "status" || cleaned.contains("device status") || cleaned.contains("telemetry") || cleaned.contains("status report") ->
                Triple(
                    "DEVICE_STATUS_REPORT",
                    StructuredAction(
                        actionId = AllowlistedActionId.DEVICE_STATUS_REPORT,
                        category = ActionCategory.UTILITY,
                        summary = "Generate live device telemetry summary"
                    ),
                    "Compiling device telemetry report."
                )

            // Flashlight
            cleaned.contains("flashlight") || cleaned.contains("torch") ||
                cleaned.contains("টর্চ") || cleaned.contains("ফ্ল্যাশ") -> {
                val turnOff = cleaned.contains("off") || cleaned.contains("disable") ||
                    cleaned.contains("বন্ধ") || cleaned.contains("অফ")
                val turnOn = cleaned.contains("on") || cleaned.contains("enable") ||
                    cleaned.contains("অন") || cleaned.contains("চালু") || cleaned.contains("জ্বালাও")
                val state = when {
                    turnOff -> "off"
                    turnOn -> "on"
                    else -> "toggle"
                }
                Triple(
                    "CONTROL_FLASHLIGHT",
                    StructuredAction(
                        actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf("state" to state),
                        summary = "Set flashlight state: $state"
                    ),
                    "Adjusting device flashlight ($state)."
                )
            }

            // Brightness
            cleaned.contains("brightness") -> {
                val pctMatch = Regex("(\\d{1,3})\\s*%?").find(cleaned)
                when {
                    pctMatch != null && (cleaned.contains("set") || cleaned.contains("to")) -> {
                        val pct = pctMatch.groupValues[1].toInt().coerceIn(5, 100)
                        Triple(
                            "SET_BRIGHTNESS",
                            StructuredAction(
                                actionId = AllowlistedActionId.SET_BRIGHTNESS,
                                category = ActionCategory.SETTINGS,
                                parameters = mapOf("percent" to pct.toString()),
                                summary = "Set screen brightness to $pct%"
                            ),
                            "Setting brightness to $pct%."
                        )
                    }
                    cleaned.contains("down") || cleaned.contains("decrease") || cleaned.contains("lower") || cleaned.contains("dim") ->
                        Triple(
                            "DECREASE_BRIGHTNESS",
                            StructuredAction(
                                actionId = AllowlistedActionId.ADJUST_BRIGHTNESS,
                                category = ActionCategory.SETTINGS,
                                parameters = mapOf("direction" to "down"),
                                summary = "Decrease screen brightness"
                            ),
                            "Decreasing screen brightness."
                        )
                    else ->
                        Triple(
                            "INCREASE_BRIGHTNESS",
                            StructuredAction(
                                actionId = AllowlistedActionId.ADJUST_BRIGHTNESS,
                                category = ActionCategory.SETTINGS,
                                parameters = mapOf("direction" to "up"),
                                summary = "Increase screen brightness"
                            ),
                            "Increasing screen brightness."
                        )
                }
            }

            // Do Not Disturb
            cleaned.contains("do not disturb settings") || cleaned.contains("dnd settings") || cleaned.contains("dnd access") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS",
                            "title" to "Do Not Disturb Access"
                        ),
                        summary = "Open Do Not Disturb Access settings"
                    ),
                    "Opening Do Not Disturb settings."
                )

            cleaned.contains("do not disturb") || cleaned.contains("dnd") -> {
                val disable = cleaned.contains("off") || cleaned.contains("disable") || cleaned.contains("turn off")
                val mode = if (disable) "off" else "on"
                Triple(
                    "SET_DO_NOT_DISTURB",
                    StructuredAction(
                        actionId = AllowlistedActionId.SET_DND,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf("mode" to mode),
                        requiresConfirmation = true,
                        confirmationReason = "Confirm changing Do Not Disturb mode to $mode.",
                        summary = "Set Do Not Disturb: $mode"
                    ),
                    "Requesting confirmation to turn Do Not Disturb $mode."
                )
            }

            // Volume
            cleaned.contains("volume") || cleaned.contains("mute") -> {
                val direction = when {
                    cleaned.contains("mute") -> "mute"
                    cleaned.contains("down") || cleaned.contains("decrease") || cleaned.contains("lower") -> "down"
                    else -> "up"
                }
                Triple(
                    "ADJUST_VOLUME",
                    StructuredAction(
                        actionId = AllowlistedActionId.ADJUST_VOLUME,
                        category = ActionCategory.MEDIA,
                        parameters = mapOf("direction" to direction, "stream" to "media"),
                        summary = "Adjust media volume ($direction)"
                    ),
                    "Adjusting media volume ($direction)."
                )
            }

            // Dedicated Android System Settings Pages (all open via zero-risk system Intents)
            cleaned.contains("wifi") || cleaned.contains("wi-fi") ->
                Triple(
                    "OPEN_WIFI_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WIFI_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Wi-Fi settings panel"
                    ),
                    "Opening Wi-Fi settings panel."
                )

            cleaned.contains("bluetooth") ->
                Triple(
                    "OPEN_BLUETOOTH_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_BLUETOOTH_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Bluetooth settings"
                    ),
                    "Opening Bluetooth settings."
                )

            cleaned.contains("mobile data") || cleaned.contains("cellular") ->
                Triple(
                    "OPEN_MOBILE_DATA_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Mobile Data & Internet settings"
                    ),
                    "Opening Mobile Data settings."
                )

            cleaned.contains("airplane") || cleaned.contains("flight mode") ->
                Triple(
                    "OPEN_AIRPLANE_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_AIRPLANE_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Airplane mode settings"
                    ),
                    "Opening Airplane mode settings."
                )

            cleaned.contains("screen timeout") || cleaned.contains("sleep setting") ->
                Triple(
                    "OPEN_SCREEN_TIMEOUT_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SCREEN_TIMEOUT_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Display & Screen Timeout settings"
                    ),
                    "Opening screen timeout settings."
                )

            cleaned.contains("sound setting") || cleaned == "sound" || openTarget == "sound" ->
                Triple(
                    "OPEN_SOUND_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SOUND_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Sound & Vibration settings"
                    ),
                    "Opening Sound settings."
                )

            cleaned.contains("display setting") || cleaned == "display" || openTarget == "display" ->
                Triple(
                    "OPEN_DISPLAY_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_DISPLAY_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Display settings"
                    ),
                    "Opening Display settings."
                )

            cleaned.contains("location") || cleaned.contains("gps setting") ->
                Triple(
                    "OPEN_LOCATION_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_LOCATION_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Location settings"
                    ),
                    "Opening Location settings."
                )

            cleaned.contains("hotspot") || cleaned.contains("tether") ->
                Triple(
                    "OPEN_HOTSPOT_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_HOTSPOT_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Hotspot & Tethering settings"
                    ),
                    "Opening Hotspot settings."
                )

            cleaned.contains("rotation") || cleaned.contains("auto rotate") || cleaned.contains("auto-rotate") -> {
                val enable = !cleaned.contains("off") && !cleaned.contains("disable")
                Triple(
                    "SET_ROTATION",
                    StructuredAction(
                        actionId = AllowlistedActionId.SET_ROTATION,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf("enabled" to enable.toString()),
                        summary = "Set auto-rotate: $enable"
                    ),
                    "Updating auto-rotate preference."
                )
            }

            cleaned.contains("developer option") || cleaned.contains("developer setting") || cleaned.contains("usb debugging") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
                            "title" to "Developer Options"
                        ),
                        summary = "Open Developer Options"
                    ),
                    "Opening Developer Options."
                )

            cleaned.contains("storage setting") || openTarget?.contains("storage") == true || cleaned.contains("স্টোরেজ") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.INTERNAL_STORAGE_SETTINGS",
                            "title" to "Storage Settings"
                        ),
                        summary = "Open Storage settings"
                    ),
                    "Opening Storage settings."
                )

            cleaned.contains("security setting") || openTarget == "security" || openTarget == "security settings" ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.SECURITY_SETTINGS",
                            "title" to "Security Settings"
                        ),
                        summary = "Open Security settings"
                    ),
                    "Opening Security settings."
                )

            cleaned.contains("privacy setting") || openTarget == "privacy" || openTarget == "privacy settings" ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.PRIVACY_SETTINGS",
                            "title" to "Privacy Settings"
                        ),
                        summary = "Open Privacy settings"
                    ),
                    "Opening Privacy settings."
                )

            cleaned.contains("accessibility") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.ACCESSIBILITY_SETTINGS",
                            "title" to "Accessibility Settings"
                        ),
                        summary = "Open Accessibility settings"
                    ),
                    "Opening Accessibility settings."
                )

            cleaned.contains("manage app") || cleaned.contains("apps setting") || cleaned.contains("app manager") ||
                cleaned.contains("application setting") || openTarget == "all apps" || openTarget == "apps" ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS",
                            "title" to "Apps & App Manager"
                        ),
                        summary = "Open Installed Apps settings"
                    ),
                    "Opening Apps settings."
                )

            cleaned.contains("default app") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.MANAGE_DEFAULT_APPS_SETTINGS",
                            "title" to "Default Apps Settings"
                        ),
                        summary = "Open Default Apps settings"
                    ),
                    "Opening Default Apps settings."
                )

            cleaned.contains("date and time") || cleaned.contains("date time") || cleaned.contains("time setting") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.DATE_SETTINGS",
                            "title" to "Date & Time Settings"
                        ),
                        summary = "Open Date & Time settings"
                    ),
                    "Opening Date and Time settings."
                )

            cleaned.contains("language setting") || cleaned.contains("keyboard setting") || openTarget == "language" || openTarget == "keyboard settings" ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to if (cleaned.contains("keyboard")) "android.settings.INPUT_METHOD_SETTINGS" else "android.settings.LOCALE_SETTINGS",
                            "title" to if (cleaned.contains("keyboard")) "Keyboard & Input Settings" else "Language Settings"
                        ),
                        summary = "Open Language / Input settings"
                    ),
                    "Opening Language settings."
                )

            cleaned.contains("about phone") || cleaned.contains("about device") || cleaned.contains("device info") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.DEVICE_INFO_SETTINGS",
                            "title" to "About Phone"
                        ),
                        summary = "Open About Phone settings"
                    ),
                    "Opening About Phone."
                )

            cleaned.contains("nfc") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.NFC_SETTINGS",
                            "title" to "NFC Settings"
                        ),
                        summary = "Open NFC settings"
                    ),
                    "Opening NFC settings."
                )

            cleaned.contains("screen cast") || openTarget == "cast" || cleaned.contains("wireless display") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.CAST_SETTINGS",
                            "title" to "Cast / Wireless Display"
                        ),
                        summary = "Open Cast settings"
                    ),
                    "Opening Cast settings."
                )

            cleaned.contains("notification setting") || cleaned.contains("notifications setting") ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.ALL_APPS_NOTIFICATION_SETTINGS",
                            "title" to "Notification Settings"
                        ),
                        summary = "Open Notification settings"
                    ),
                    "Opening Notification settings."
                )

            openTarget in setOf("settings", "setting", "phone settings", "system settings", "সেটিংস") ||
                cleaned == "settings" || cleaned == "open settings" || cleaned == "settings kholo" ->
                Triple(
                    "OPEN_SYSTEM_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf(
                            "settingsAction" to "android.settings.SETTINGS",
                            "title" to "System Settings"
                        ),
                        summary = "Open Android System Settings"
                    ),
                    "Opening System Settings."
                )

            // Alarm
            cleaned.contains("alarm") -> {
                val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(cleaned)
                if (timeMatch == null && (openTarget != null || cleaned.contains("alarms"))) {
                    Triple(
                        "OPEN_CLOCK",
                        StructuredAction(
                            actionId = AllowlistedActionId.OPEN_CLOCK,
                            category = ActionCategory.UTILITY,
                            parameters = mapOf("timers" to "false"),
                            summary = "Open Clock & Alarms"
                        ),
                        "Opening Clock and Alarms."
                    )
                } else {
                    var hour = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 7
                    val minute = timeMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    val amPm = timeMatch?.groupValues?.getOrNull(3).orEmpty()
                    if (amPm == "pm" && hour in 1..11) hour += 12
                    if (amPm == "am" && hour == 12) hour = 0
                    hour = hour.coerceIn(0, 23)
                    Triple(
                        "SET_ALARM",
                        StructuredAction(
                            actionId = AllowlistedActionId.SET_ALARM,
                            category = ActionCategory.UTILITY,
                            parameters = mapOf(
                                "hour" to hour.toString(),
                                "minute" to minute.toString(),
                                "label" to "Jarvis Alarm"
                            ),
                            summary = String.format("Set alarm for %02d:%02d", hour, minute)
                        ),
                        String.format("Setting alarm for %02d:%02d.", hour, minute)
                    )
                }
            }

            // YouTube & Media
            cleaned.contains("youtube") && (cleaned.contains("search") || cleaned.contains("chalao") || cleaned.contains("dekhao")) -> {
                val query = cleaned
                    .substringAfter("search", cleaned)
                    .replace("youtube", "")
                    .replace("for", "")
                    .replace("e ", " ")
                    .replace("chalao", "")
                    .replace("dekhao", "")
                    .trim()
                    .ifBlank { "technology news" }
                Triple(
                    "SEARCH_YOUTUBE",
                    StructuredAction(
                        actionId = AllowlistedActionId.SEARCH_YOUTUBE,
                        category = ActionCategory.MEDIA,
                        parameters = mapOf("query" to query),
                        summary = "Search YouTube for \"$query\""
                    ),
                    "Searching YouTube for $query."
                )
            }

            cleaned.contains("youtube") && (openTarget != null || cleaned == "youtube") ->
                Triple(
                    "OPEN_YOUTUBE",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_YOUTUBE,
                        category = ActionCategory.MEDIA,
                        summary = "Launch YouTube"
                    ),
                    "Opening YouTube."
                )

            cleaned == "play" || cleaned == "pause" || cleaned == "resume" ||
                cleaned.contains("play music") || cleaned.contains("pause music") ||
                cleaned.contains("play media") || cleaned.contains("pause media") ->
                Triple(
                    "MEDIA_PLAY_PAUSE",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_PLAY_PAUSE,
                        category = ActionCategory.MEDIA,
                        summary = "Toggle media play/pause"
                    ),
                    "Toggling media playback."
                )

            cleaned.contains("next") && (cleaned.contains("track") || cleaned.contains("song") || cleaned.contains("music") || cleaned.contains("media")) ->
                Triple(
                    "MEDIA_NEXT",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_NEXT,
                        category = ActionCategory.MEDIA,
                        summary = "Skip to next media track"
                    ),
                    "Skipping to next track."
                )

            cleaned.contains("previous") && (cleaned.contains("track") || cleaned.contains("song") || cleaned.contains("music") || cleaned.contains("media")) ->
                Triple(
                    "MEDIA_PREVIOUS",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_PREVIOUS,
                        category = ActionCategory.MEDIA,
                        summary = "Return to previous media track"
                    ),
                    "Returning to previous track."
                )

            // Play Store (launch or search)
            cleaned.contains("play store") || cleaned.contains("playstore") || cleaned.contains("google play") -> {
                val query = cleaned
                    .replace(Regex("^(open|launch|search|kholo)\\s+"), "")
                    .replace("google play store", "")
                    .replace("play store", "")
                    .replace("playstore", "")
                    .replace("google play", "")
                    .trim()
                    .replace(Regex("^(for|search|theke|e)\\s+"), "")
                    .replace(Regex("\\s+(open|kholo|koro|open koro)$"), "")
                    .trim()
                Triple(
                    "OPEN_PLAY_STORE",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_PLAY_STORE,
                        category = ActionCategory.APP_CONTROL,
                        parameters = mapOf("query" to query),
                        summary = if (query.isBlank()) "Open Google Play Store" else "Search Play Store for \"$query\""
                    ),
                    if (query.isBlank()) "Opening Google Play Store." else "Searching Play Store for $query."
                )
            }

            // Google Maps (launch or search location)
            cleaned.contains("google maps") || openTarget?.startsWith("map") == true ||
                Regex("^(maps|map)\\b").containsMatchIn(cleaned) -> {
                val query = (openTarget ?: cleaned)
                    .replace(Regex("^(google maps|maps|map)\\s*(for|e|search|navigate to)?\\s*"), "")
                    .trim()
                Triple(
                    "OPEN_MAPS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_MAPS,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("query" to query),
                        summary = if (query.isBlank()) "Open Google Maps" else "Open Maps for \"$query\""
                    ),
                    if (query.isBlank()) "Opening Google Maps." else "Showing $query on Google Maps."
                )
            }

            // Gallery / Photos
            openTarget in setOf("gallery", "photos", "google photos", "photo gallery", "album", "গ্যালারি") ||
                cleaned in setOf("gallery", "open gallery", "gallery kholo", "photos kholo", "গ্যালারি খোলো") ->
                Triple(
                    "OPEN_GALLERY",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_GALLERY,
                        category = ActionCategory.APP_CONTROL,
                        summary = "Open Photos / Gallery"
                    ),
                    "Opening Gallery."
                )

            // Files / Downloads
            openTarget in setOf("files", "file manager", "my files", "downloads", "download", "ফাইল", "ডাউনলোড") ||
                cleaned in setOf("files", "file manager", "my files", "downloads") -> {
                val isDownloads = cleaned.contains("download") || cleaned.contains("ডাউনলোড")
                Triple(
                    "OPEN_FILES",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_FILES,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("downloads" to isDownloads.toString()),
                        summary = if (isDownloads) "Open Downloads" else "Open File Manager"
                    ),
                    if (isDownloads) "Opening Downloads." else "Opening File Manager."
                )
            }

            // Clock / Timer / Stopwatch
            openTarget in setOf("clock", "timer", "timers", "stopwatch", "ঘড়ি") ->
                Triple(
                    "OPEN_CLOCK",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CLOCK,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("timers" to cleaned.contains("timer").toString()),
                        summary = "Open Clock"
                    ),
                    "Opening Clock."
                )

            // Calculator
            openTarget in setOf("calculator", "calc", "ক্যালকুলেটর") || cleaned == "calculator" ->
                Triple(
                    "OPEN_CALCULATOR",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CALCULATOR,
                        category = ActionCategory.UTILITY,
                        summary = "Open Calculator"
                    ),
                    "Opening Calculator."
                )

            // Calendar
            openTarget in setOf("calendar", "ক্যালেন্ডার") || cleaned == "calendar" ->
                Triple(
                    "OPEN_CALENDAR",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CALENDAR,
                        category = ActionCategory.UTILITY,
                        summary = "Open Calendar"
                    ),
                    "Opening Calendar."
                )

            // Email / Gmail
            openTarget in setOf("gmail", "email", "mail", "ইমেইল") || cleaned == "gmail" ->
                Triple(
                    "OPEN_EMAIL",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_EMAIL,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Open Gmail / Email"
                    ),
                    "Opening Email."
                )

            // Accessibility / Home / Recents
            cleaned == "go home" || cleaned.contains("home screen") ->
                Triple(
                    "GO_HOME",
                    StructuredAction(
                        actionId = AllowlistedActionId.GO_HOME,
                        category = ActionCategory.ACCESSIBILITY,
                        summary = "Navigate to Android Home screen"
                    ),
                    "Returning to home screen."
                )

            cleaned.contains("recent apps") || cleaned == "recents" || openTarget == "recents" ->
                Triple(
                    "OPEN_RECENTS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_RECENTS,
                        category = ActionCategory.ACCESSIBILITY,
                        summary = "Open Recent Apps overview"
                    ),
                    "Requesting Recent Apps via Accessibility Service."
                )

            // Communication
            cleaned.startsWith("call ") -> {
                val target = cleaned.substringAfter("call ").trim().ifBlank { "selected contact" }
                Triple(
                    "CALL_CONTACT",
                    StructuredAction(
                        actionId = AllowlistedActionId.CALL_CONTACT,
                        category = ActionCategory.COMMUNICATION,
                        parameters = mapOf("target" to target),
                        requiresConfirmation = true,
                        confirmationReason = "Confirm placing a phone call to \"$target\".",
                        summary = "Place call to $target"
                    ),
                    "Confirmation required before calling $target."
                )
            }

            cleaned.contains("sms") || cleaned.contains("text message") || cleaned.contains("send message") -> {
                Triple(
                    "PREPARE_SMS",
                    StructuredAction(
                        actionId = AllowlistedActionId.PREPARE_SMS,
                        category = ActionCategory.COMMUNICATION,
                        parameters = mapOf("raw" to original),
                        requiresConfirmation = true,
                        confirmationReason = "Confirm opening SMS composer or sending message.",
                        summary = "Prepare SMS message"
                    ),
                    "Opening SMS composer after confirmation."
                )
            }

            openTarget == "whatsapp" || cleaned == "whatsapp" ->
                Triple(
                    "OPEN_WHATSAPP",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WHATSAPP,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Open WhatsApp"
                    ),
                    "Opening WhatsApp."
                )

            openTarget in setOf("contacts", "contact") || cleaned == "open contacts" || cleaned == "contacts" ->
                Triple(
                    "OPEN_CONTACTS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CONTACTS,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Open Contacts"
                    ),
                    "Opening Contacts."
                )

            cleaned.startsWith("share ") -> {
                val textToShare = original.substringAfter("share ", "").trim().ifBlank { original }
                Triple(
                    "SHARE_TEXT",
                    StructuredAction(
                        actionId = AllowlistedActionId.SHARE_TEXT,
                        category = ActionCategory.COMMUNICATION,
                        parameters = mapOf("text" to textToShare),
                        summary = "Share text via Android Sharesheet"
                    ),
                    "Opening Android Sharesheet."
                )
            }

            cleaned.contains("read notification") || cleaned.contains("check notification") ->
                Triple(
                    "READ_NOTIFICATIONS",
                    StructuredAction(
                        actionId = AllowlistedActionId.READ_NOTIFICATIONS,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Read active notifications (requires Notification Access)"
                    ),
                    "Checking captured notifications."
                )

            openTarget in setOf("camera", "ক্যামেরা") ||
                cleaned in setOf("camera", "ক্যামেরা খোলো", "ক্যামেরা") ||
                cleaned.contains("ক্যামেরা খোলো") || cleaned.contains("कैमरा") ->
                Triple(
                    "OPEN_CAMERA",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CAMERA,
                        category = ActionCategory.APP_CONTROL,
                        summary = "Open system Camera"
                    ),
                    "Launching Camera."
                )

            openTarget != null &&
                (openTarget.contains("http://") || openTarget.contains("https://") ||
                    Regex("\\b[a-z0-9-]+\\.(com|org|net|io|dev|in|bd|ai|co)\\b").containsMatchIn(openTarget)) -> {
                Triple(
                    "OPEN_WEBSITE",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WEBSITE,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("url" to openTarget),
                        summary = "Open website: $openTarget"
                    ),
                    "Opening $openTarget."
                )
            }

            cleaned.startsWith("google ") || cleaned.startsWith("search web ") ||
                cleaned.startsWith("search for ") || cleaned.startsWith("search ") -> {
                val q = original
                    .replace(Regex("^(hey\\s+|ok\\s+)?jarvis[,:\\s]*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("^(google|search web|search for|search)\\s+", RegexOption.IGNORE_CASE), "")
                    .trim()
                Triple(
                    "WEB_SEARCH",
                    StructuredAction(
                        actionId = AllowlistedActionId.WEB_SEARCH,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("query" to q),
                        summary = "Web search for \"$q\""
                    ),
                    "Searching the web for $q."
                )
            }

            openTarget != null -> {
                Triple(
                    "OPEN_APP",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_APP,
                        category = ActionCategory.APP_CONTROL,
                        parameters = mapOf("appName" to openTarget),
                        summary = "Launch installed app: $openTarget"
                    ),
                    "Searching and launching $openTarget."
                )
            }

            cleaned.startsWith("search app") || cleaned.startsWith("find app") -> {
                val appQuery = cleaned
                    .replace("search apps", "")
                    .replace("search app", "")
                    .replace("find app", "")
                    .trim()
                Triple(
                    "SEARCH_APPS",
                    StructuredAction(
                        actionId = AllowlistedActionId.SEARCH_APPS,
                        category = ActionCategory.APP_CONTROL,
                        parameters = mapOf("query" to appQuery),
                        summary = "Search installed applications for \"$appQuery\""
                    ),
                    "Searching installed apps for $appQuery."
                )
            }

            else -> Triple(
                "UNMAPPED_COMMAND",
                null,
                "Command not matched to an allowlisted device action."
            )
        }
    }

    private fun escapeJson(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
}

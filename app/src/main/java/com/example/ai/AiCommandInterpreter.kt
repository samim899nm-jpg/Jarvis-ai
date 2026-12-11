package com.example.ai

import com.example.model.ActionCategory
import com.example.model.AiInterpretationResult
import com.example.model.AllowlistedActionId
import com.example.model.StructuredAction

/**
 * Single AI command-interpretation contract.
 * Currently backed by [SampleAiCommandInterpreter] because Firebase AI Logic was not enabled.
 */
interface AiCommandInterpreter {
    suspend fun interpretCommand(input: String): AiInterpretationResult
}

class SampleAiCommandInterpreter : AiCommandInterpreter {

    companion object {
        const val SAMPLE_NOTICE =
            "Sample AI Mode: Cloud natural-language reasoning requires Firebase AI Logic. Showing sample intent preview + real allowlisted local execution."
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
            .replace(Regex("^(hey\\s+|ok\\s+)?jarvis[,:\\s]*"), "")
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

    private fun mapSampleIntent(
        cleaned: String,
        original: String
    ): Triple<String, StructuredAction?, String> {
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
                    "[Sample AI] Opening Battery Saver settings."
                )

            cleaned.contains("battery") ->
                Triple(
                    "QUERY_BATTERY_STATUS",
                    StructuredAction(
                        actionId = AllowlistedActionId.GET_BATTERY_STATUS,
                        category = ActionCategory.UTILITY,
                        summary = "Read device battery percentage & charging telemetry"
                    ),
                    "[Sample AI] Checking battery telemetry."
                )

            cleaned.contains("status") || cleaned.contains("telemetry") || cleaned.contains("report") ->
                Triple(
                    "DEVICE_STATUS_REPORT",
                    StructuredAction(
                        actionId = AllowlistedActionId.DEVICE_STATUS_REPORT,
                        category = ActionCategory.UTILITY,
                        summary = "Generate live device telemetry summary"
                    ),
                    "[Sample AI] Compiling device telemetry report."
                )

            // Flashlight
            cleaned.contains("flashlight") || cleaned.contains("torch") -> {
                val turnOff = cleaned.contains("off") || cleaned.contains("disable")
                val turnOn = cleaned.contains("on") || cleaned.contains("enable")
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
                    "[Sample AI] Adjusting device flashlight ($state)."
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
                            "[Sample AI] Setting brightness to $pct%."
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
                            "[Sample AI] Decreasing screen brightness."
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
                            "[Sample AI] Increasing screen brightness."
                        )
                }
            }

            // Do Not Disturb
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
                    "[Sample AI] Requesting confirmation to turn Do Not Disturb $mode."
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
                    "[Sample AI] Adjusting media volume ($direction)."
                )
            }

            // Settings panels
            cleaned.contains("wifi") || cleaned.contains("wi-fi") ->
                Triple(
                    "OPEN_WIFI_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WIFI_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Wi-Fi settings panel"
                    ),
                    "[Sample AI] Opening Wi-Fi settings panel."
                )

            cleaned.contains("bluetooth") ->
                Triple(
                    "OPEN_BLUETOOTH_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_BLUETOOTH_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Bluetooth settings"
                    ),
                    "[Sample AI] Opening Bluetooth settings."
                )

            cleaned.contains("mobile data") || cleaned.contains("cellular") ->
                Triple(
                    "OPEN_MOBILE_DATA_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Mobile Data & Internet settings"
                    ),
                    "[Sample AI] Opening Mobile Data settings."
                )

            cleaned.contains("airplane") ->
                Triple(
                    "OPEN_AIRPLANE_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_AIRPLANE_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Airplane mode settings"
                    ),
                    "[Sample AI] Opening Airplane mode settings."
                )

            cleaned.contains("screen timeout") || cleaned.contains("sleep") ->
                Triple(
                    "OPEN_SCREEN_TIMEOUT_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SCREEN_TIMEOUT_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Display & Screen Timeout settings"
                    ),
                    "[Sample AI] Opening screen timeout settings."
                )

            cleaned.contains("sound") ->
                Triple(
                    "OPEN_SOUND_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_SOUND_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Sound & Vibration settings"
                    ),
                    "[Sample AI] Opening Sound settings."
                )

            cleaned.contains("display") ->
                Triple(
                    "OPEN_DISPLAY_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_DISPLAY_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Display settings"
                    ),
                    "[Sample AI] Opening Display settings."
                )

            cleaned.contains("location") || cleaned.contains("gps") ->
                Triple(
                    "OPEN_LOCATION_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_LOCATION_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Location settings"
                    ),
                    "[Sample AI] Opening Location settings."
                )

            cleaned.contains("hotspot") || cleaned.contains("tether") ->
                Triple(
                    "OPEN_HOTSPOT_SETTINGS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_HOTSPOT_SETTINGS,
                        category = ActionCategory.SETTINGS,
                        summary = "Open Hotspot & Tethering settings"
                    ),
                    "[Sample AI] Opening Hotspot settings."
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
                    "[Sample AI] Updating auto-rotate preference."
                )
            }

            // Alarm
            cleaned.contains("alarm") -> {
                val timeMatch = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(cleaned)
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
                    String.format("[Sample AI] Setting alarm for %02d:%02d.", hour, minute)
                )
            }

            // YouTube & Media
            cleaned.contains("youtube") && cleaned.contains("search") -> {
                val query = cleaned
                    .substringAfter("search", "")
                    .replace("youtube", "")
                    .replace("for", "")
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
                    "[Sample AI] Searching YouTube for $query."
                )
            }

            cleaned.contains("youtube") ->
                Triple(
                    "OPEN_YOUTUBE",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_YOUTUBE,
                        category = ActionCategory.MEDIA,
                        summary = "Launch YouTube"
                    ),
                    "[Sample AI] Opening YouTube."
                )

            cleaned.contains("play") || cleaned.contains("pause") || cleaned.contains("resume") ->
                Triple(
                    "MEDIA_PLAY_PAUSE",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_PLAY_PAUSE,
                        category = ActionCategory.MEDIA,
                        summary = "Toggle media play/pause"
                    ),
                    "[Sample AI] Toggling media playback."
                )

            cleaned.contains("next") && (cleaned.contains("track") || cleaned.contains("song") || cleaned.contains("music") || cleaned.contains("media")) ->
                Triple(
                    "MEDIA_NEXT",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_NEXT,
                        category = ActionCategory.MEDIA,
                        summary = "Skip to next media track"
                    ),
                    "[Sample AI] Skipping to next track."
                )

            cleaned.contains("previous") && (cleaned.contains("track") || cleaned.contains("song") || cleaned.contains("music") || cleaned.contains("media")) ->
                Triple(
                    "MEDIA_PREVIOUS",
                    StructuredAction(
                        actionId = AllowlistedActionId.MEDIA_PREVIOUS,
                        category = ActionCategory.MEDIA,
                        summary = "Return to previous media track"
                    ),
                    "[Sample AI] Returning to previous track."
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
                    "[Sample AI] Returning to home screen."
                )

            cleaned.contains("recent") ->
                Triple(
                    "OPEN_RECENTS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_RECENTS,
                        category = ActionCategory.ACCESSIBILITY,
                        summary = "Open Recent Apps overview"
                    ),
                    "[Sample AI] Requesting Recent Apps via Accessibility Service."
                )

            // Communication
            cleaned.startsWith("call ") || cleaned.contains("call ") -> {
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
                    "[Sample AI] Confirmation required before calling $target."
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
                    "[Sample AI] Opening SMS composer after confirmation."
                )
            }

            cleaned.contains("whatsapp") ->
                Triple(
                    "OPEN_WHATSAPP",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WHATSAPP,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Open WhatsApp"
                    ),
                    "[Sample AI] Opening WhatsApp."
                )

            cleaned.contains("contact") ->
                Triple(
                    "OPEN_CONTACTS",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CONTACTS,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Open Contacts"
                    ),
                    "[Sample AI] Opening Contacts."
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
                    "[Sample AI] Opening Android Sharesheet."
                )
            }

            cleaned.contains("notification") ->
                Triple(
                    "READ_NOTIFICATIONS",
                    StructuredAction(
                        actionId = AllowlistedActionId.READ_NOTIFICATIONS,
                        category = ActionCategory.COMMUNICATION,
                        summary = "Read active notifications (requires Notification Access)"
                    ),
                    "[Sample AI] Checking captured notifications."
                )

            cleaned.contains("camera") || cleaned.contains("ক্যামেরা") || cleaned.contains("कैमरा") ->
                Triple(
                    "OPEN_CAMERA",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_CAMERA,
                        category = ActionCategory.APP_CONTROL,
                        summary = "Open system Camera"
                    ),
                    "Launching Camera."
                )

            cleaned.contains("টর্চ") || cleaned.contains("ফ্ল্যাশ") -> {
                val off = cleaned.contains("বন্ধ") || cleaned.contains("অফ") || cleaned.contains("off")
                val state = if (off) "off" else "on"
                Triple(
                    "CONTROL_FLASHLIGHT",
                    StructuredAction(
                        actionId = AllowlistedActionId.TOGGLE_FLASHLIGHT,
                        category = ActionCategory.SETTINGS,
                        parameters = mapOf("state" to state),
                        summary = "Set flashlight state: $state"
                    ),
                    "Flashlight $state."
                )
            }

            (cleaned.startsWith("open ") || cleaned.startsWith("go to ") || cleaned.startsWith("visit ")) &&
                (cleaned.contains("http://") || cleaned.contains("https://") ||
                    Regex("\\b[a-z0-9-]+\\.(com|org|net|io|dev|in|bd|ai|co)\\b").containsMatchIn(cleaned)) -> {
                val targetUrl = original
                    .replace(Regex("^(hey\\s+|ok\\s+)?jarvis[,:\\s]*", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("^(open|go to|visit)\\s+", RegexOption.IGNORE_CASE), "")
                    .trim()
                Triple(
                    "OPEN_WEBSITE",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_WEBSITE,
                        category = ActionCategory.UTILITY,
                        parameters = mapOf("url" to targetUrl),
                        summary = "Open website: $targetUrl"
                    ),
                    "Opening $targetUrl."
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

            cleaned.startsWith("open ") || cleaned.startsWith("launch ") -> {
                val appQuery = cleaned
                    .removePrefix("open ")
                    .removePrefix("launch ")
                    .trim()
                Triple(
                    "OPEN_APP",
                    StructuredAction(
                        actionId = AllowlistedActionId.OPEN_APP,
                        category = ActionCategory.APP_CONTROL,
                        parameters = mapOf("appName" to appQuery),
                        summary = "Launch installed app: $appQuery"
                    ),
                    "Searching and launching $appQuery."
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

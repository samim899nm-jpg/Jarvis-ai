package com.example.controllers

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.KeyEvent
import com.example.data.local.JarvisDatabase
import com.example.data.local.NoteEntity
import com.example.data.local.UserPreferencesRepository
import com.example.model.AllowlistedActionId
import com.example.model.ContactItem
import com.example.model.ExecutionOutcome
import com.example.model.InstalledAppInfo
import com.example.model.RecentLaunchedApp
import com.example.model.StructuredAction
import com.example.model.VerificationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AndroidDeviceController(
    context: Context,
    private val telemetryProvider: DeviceTelemetryProvider
) {
    private val appContext = context.applicationContext
    private val prefsRepo = UserPreferencesRepository(appContext)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val appController = AppAndMediaController(appContext).apply {
        onAppLaunched = { pkg, name ->
            ioScope.launch { prefsRepo.recordLaunchedApp(pkg, name) }
        }
    }
    private val systemController = SettingsAndCommsController(appContext, telemetryProvider, appController)

    var onOpenNotesScreen: (() -> Unit)? = null

    fun executeAction(action: StructuredAction): ExecutionOutcome {
        val params = action.parameters
        return when (action.actionId) {
            AllowlistedActionId.OPEN_APP -> appController.launchAppByName(params["appName"].orEmpty())
            AllowlistedActionId.OPEN_LAST_APP -> {
                val recent = runCatching { runBlocking(Dispatchers.IO) { prefsRepo.getRecentLaunchedAppsSnapshot() } }
                    .getOrDefault(emptyList())
                appController.launchLastUsedApp(recent)
            }
            AllowlistedActionId.OPEN_ANOTHER_BROWSER -> {
                val recent = runCatching { runBlocking(Dispatchers.IO) { prefsRepo.getRecentLaunchedAppsSnapshot() } }
                    .getOrDefault(emptyList())
                appController.openAnotherBrowser(recent)
            }
            AllowlistedActionId.SEARCH_IN_BROWSER -> {
                val query = params["query"].orEmpty().ifBlank { "latest news" }
                val browser = params["browser"].orEmpty()
                val targetUrl = if (query.startsWith("http://", true) || query.startsWith("https://", true) ||
                    (query.contains(".") && !query.contains(" "))
                ) {
                    query
                } else {
                    "https://www.google.com/search?q=${android.net.Uri.encode(query)}"
                }
                appController.openUrlInBrowser(targetUrl, browser)
            }
            AllowlistedActionId.CREATE_NOTE -> {
                val title = params["title"].orEmpty().ifBlank { "Quick Note" }
                val content = params["content"].orEmpty().ifBlank { title }
                val db = JarvisDatabase.getInstance(appContext)
                ioScope.launch {
                    db.noteDao().upsert(NoteEntity(title = title.take(80), content = content))
                }
                ExecutionOutcome(
                    actionId = AllowlistedActionId.CREATE_NOTE.name,
                    title = "Note Saved",
                    detail = "Saved note: \"$content\".",
                    verificationStatus = VerificationStatus.VERIFIED,
                    verifiedValue = title,
                    spokenResponse = "I saved your note: $content."
                )
            }
            AllowlistedActionId.OPEN_NOTES -> {
                onOpenNotesScreen?.invoke()
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_NOTES.name,
                    title = "Notes Workspace",
                    detail = "Opened your saved notes workspace.",
                    verificationStatus = VerificationStatus.VERIFIED,
                    spokenResponse = "Opening your notes."
                )
            }
            AllowlistedActionId.DISMISS_ALARM -> appController.dismissAlarm()
            AllowlistedActionId.SEARCH_APPS -> appController.searchApps(params["query"].orEmpty())
            AllowlistedActionId.GO_HOME -> appController.goHome()
            AllowlistedActionId.OPEN_RECENTS -> appController.openRecents()
            AllowlistedActionId.OPEN_APP_SETTINGS,
            AllowlistedActionId.SHOW_APP_INFO -> appController.openAppSettings(params["packageName"].orEmpty())

            AllowlistedActionId.OPEN_WIFI_SETTINGS -> systemController.openWifiPanel()
            AllowlistedActionId.OPEN_BLUETOOTH_SETTINGS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_BLUETOOTH_SETTINGS,
                "Bluetooth Settings",
                "Opened Bluetooth settings."
            )
            AllowlistedActionId.OPEN_MOBILE_DATA_SETTINGS -> systemController.openMobileDataPanel()
            AllowlistedActionId.OPEN_AIRPLANE_SETTINGS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_AIRPLANE_MODE_SETTINGS,
                "Airplane Mode Settings",
                "Opened Airplane Mode settings."
            )
            AllowlistedActionId.SET_BRIGHTNESS -> systemController.setBrightnessPercent(
                params["percent"]?.toIntOrNull() ?: 50
            )
            AllowlistedActionId.ADJUST_BRIGHTNESS -> {
                val now = telemetryProvider.readTelemetry().brightnessPercent
                val step = if (params["direction"] == "down") -20 else 20
                systemController.setBrightnessPercent((now + step).coerceIn(5, 100))
            }
            AllowlistedActionId.SET_SCREEN_TIMEOUT -> systemController.setScreenTimeout(
                params["timeoutMs"]?.toIntOrNull() ?: 30_000
            )
            AllowlistedActionId.OPEN_SCREEN_TIMEOUT_SETTINGS,
            AllowlistedActionId.OPEN_DISPLAY_SETTINGS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_DISPLAY_SETTINGS,
                "Display Settings",
                "Opened Display settings."
            )
            AllowlistedActionId.OPEN_SOUND_SETTINGS -> systemController.openSoundPanel()
            AllowlistedActionId.SET_VOLUME -> systemController.setStreamVolume(
                params["stream"]?.toIntOrNull() ?: AudioManager.STREAM_MUSIC,
                params["value"]?.toIntOrNull() ?: 5
            )
            AllowlistedActionId.ADJUST_VOLUME -> systemController.adjustMediaVolume(
                params["direction"] ?: "up"
            )
            AllowlistedActionId.OPEN_BATTERY_SAVER_SETTINGS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_BATTERY_SAVER_SETTINGS,
                "Battery Saver Settings",
                "Opened Battery Saver settings."
            )
            AllowlistedActionId.OPEN_LOCATION_SETTINGS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_LOCATION_SOURCE_SETTINGS,
                "Location Settings",
                "Opened Location settings."
            )
            AllowlistedActionId.OPEN_HOTSPOT_SETTINGS -> systemController.openHotspotSettings()
            AllowlistedActionId.SET_DND -> systemController.setDoNotDisturb(params["mode"] != "off")
            AllowlistedActionId.TOGGLE_FLASHLIGHT -> {
                val next = when (params["state"]) {
                    "on" -> true
                    "off" -> false
                    else -> !telemetryProvider.torchState.value
                }
                systemController.setFlashlight(next)
            }
            AllowlistedActionId.SET_ROTATION -> systemController.setAutoRotation(
                params["enabled"]?.toBooleanStrictOrNull() ?: true
            )

            AllowlistedActionId.CALL_CONTACT -> systemController.callTarget(params["target"].orEmpty())
            AllowlistedActionId.OPEN_CONTACTS -> systemController.openContacts()
            AllowlistedActionId.PREPARE_SMS -> systemController.prepareSmsComposer(
                params["phone"].orEmpty(),
                params["body"].orEmpty()
            )
            AllowlistedActionId.SEND_SMS -> systemController.sendSmsDirectly(
                params["phone"].orEmpty(),
                params["body"].orEmpty()
            )
            AllowlistedActionId.OPEN_WHATSAPP -> systemController.openWhatsApp()
            AllowlistedActionId.SHARE_TEXT -> systemController.shareText(
                params["text"].orEmpty().ifBlank { "Shared from Assistant" }
            )
            AllowlistedActionId.READ_NOTIFICATIONS -> systemController.readNotificationsOutcome()
            AllowlistedActionId.OPEN_NOTIFICATION_ACCESS -> systemController.openSettingsActivity(
                action.actionId.name,
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                "Notification Access",
                "Opened Notification Access settings."
            )

            AllowlistedActionId.MEDIA_PLAY_PAUSE -> appController.dispatchMediaKey(
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play/Pause"
            )
            AllowlistedActionId.MEDIA_NEXT -> appController.dispatchMediaKey(
                KeyEvent.KEYCODE_MEDIA_NEXT, "Next Track"
            )
            AllowlistedActionId.MEDIA_PREVIOUS -> appController.dispatchMediaKey(
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous Track"
            )
            AllowlistedActionId.OPEN_YOUTUBE -> appController.openYouTube()
            AllowlistedActionId.SEARCH_YOUTUBE -> appController.searchYouTube(params["query"].orEmpty())
            AllowlistedActionId.OPEN_WEBSITE -> appController.openWebsite(params["url"].orEmpty())
            AllowlistedActionId.WEB_SEARCH -> appController.searchWeb(params["query"].orEmpty())
            AllowlistedActionId.GET_BATTERY_STATUS -> buildBatteryOutcome()
            AllowlistedActionId.SET_ALARM -> appController.setAlarm(
                params["hour"]?.toIntOrNull() ?: 7,
                params["minute"]?.toIntOrNull() ?: 0,
                params["label"] ?: "Assistant Alarm"
            )
            AllowlistedActionId.OPEN_CAMERA -> appController.openCamera()
            AllowlistedActionId.DEVICE_STATUS_REPORT -> buildStatusReportOutcome()

            AllowlistedActionId.OPEN_SYSTEM_SETTINGS -> {
                val targetAction = params["settingsAction"].orEmpty().ifBlank { Settings.ACTION_SETTINGS }
                val title = params["title"].orEmpty().ifBlank { "System Settings" }
                if (targetAction == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                    val pkg = params["packageName"].orEmpty().ifBlank { "com.android.settings" }
                    appController.openAppSettings(pkg)
                } else {
                    systemController.openSettingsActivity(
                        actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS.name,
                        settingsAction = targetAction,
                        title = title,
                        detail = "Opened $title."
                    )
                }
            }
            AllowlistedActionId.OPEN_GALLERY -> appController.openGallery()
            AllowlistedActionId.OPEN_MAPS -> appController.openMaps(params["query"].orEmpty())
            AllowlistedActionId.OPEN_PLAY_STORE -> appController.openPlayStore(params["query"].orEmpty())
            AllowlistedActionId.OPEN_FILES -> appController.openFiles(
                downloadsOnly = params["downloads"]?.toBooleanStrictOrNull() ?: false
            )
            AllowlistedActionId.OPEN_CLOCK -> appController.openClock(
                timers = params["timers"]?.toBooleanStrictOrNull() ?: false
            )
            AllowlistedActionId.OPEN_CALCULATOR -> appController.openCalculator()
            AllowlistedActionId.OPEN_CALENDAR -> appController.openCalendar()
            AllowlistedActionId.OPEN_EMAIL -> appController.openEmail()
        }
    }

    private fun buildBatteryOutcome(): ExecutionOutcome {
        val t = telemetryProvider.readTelemetry()
        val state = if (t.isCharging) "charging" else "discharging"
        return ExecutionOutcome(
            actionId = AllowlistedActionId.GET_BATTERY_STATUS.name,
            title = "Battery Telemetry",
            detail = "Battery level: ${t.batteryPercent}% ($state, ${t.batteryTempC}°C).",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = "${t.batteryPercent}%",
            spokenResponse = "Battery is at ${t.batteryPercent} percent and $state."
        )
    }

    private fun buildStatusReportOutcome(): ExecutionOutcome {
        val t = telemetryProvider.readTelemetry()
        val summary = "Battery ${t.batteryPercent}% | Net ${t.networkType} | Bright ${t.brightnessPercent}% | Vol ${t.mediaVolume}/${t.mediaMaxVolume}"
        return ExecutionOutcome(
            actionId = AllowlistedActionId.DEVICE_STATUS_REPORT.name,
            title = "Telemetry Report",
            detail = summary,
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = "Synced",
            spokenResponse = "Battery ${t.batteryPercent} percent, network ${t.networkType}, brightness ${t.brightnessPercent} percent."
        )
    }

    fun loadInstalledApps(includeDisabledKnown: Boolean = false): List<InstalledAppInfo> =
        appController.loadInstalledApps(includeDisabledKnown)
    fun discoverBrowsers(): List<InstalledAppInfo> = appController.discoverBrowsers()
    fun resolveAppTarget(rawQuery: String): AppAndMediaController.ResolvedAppTarget? =
        appController.resolveAppTarget(rawQuery)
    fun resolveAppWithCandidates(rawQuery: String): AppCandidateResolution =
        appController.resolveAppWithCandidates(rawQuery)
    fun openUrlInBrowser(url: String, browserQueryOrPackage: String? = null) =
        appController.openUrlInBrowser(url, browserQueryOrPackage)
    fun launchPackage(packageName: String, displayName: String? = null) =
        appController.launchPackage(packageName, displayName)
    fun launchLastUsedApp(recentApps: List<RecentLaunchedApp>) =
        appController.launchLastUsedApp(recentApps)
    fun openAppSettings(packageName: String) = appController.openAppSettings(packageName)
    fun openOwnAppInfo() = appController.openOwnAppInfo()
    fun performAccessibilityAction(kind: String) = appController.performAccessibilityAction(kind)
    fun setAutoBrightness(enabled: Boolean) = systemController.setAutoBrightness(enabled)
    fun setBrightnessPercent(percent: Int) = systemController.setBrightnessPercent(percent)
    fun setScreenTimeout(timeoutMs: Int) = systemController.setScreenTimeout(timeoutMs)
    fun setAutoRotation(enabled: Boolean) = systemController.setAutoRotation(enabled)
    fun setStreamVolume(streamType: Int, value: Int) = systemController.setStreamVolume(streamType, value)
    fun setDoNotDisturb(enable: Boolean) = systemController.setDoNotDisturb(enable)
    fun setFlashlight(enable: Boolean) = systemController.setFlashlight(enable)
    fun openSystemSettingsAction(action: String) = systemController.openSystemSettingsAction(action)
    fun loadContacts(query: String = ""): List<ContactItem> = systemController.loadContacts(query)
    fun findMatchingContacts(query: String): List<ContactItem> = systemController.findMatchingContacts(query)
    fun callTarget(target: String) = systemController.callTarget(target)
    fun prepareSmsComposer(phone: String, body: String) = systemController.prepareSmsComposer(phone, body)
    fun sendSmsDirectly(phone: String, body: String) = systemController.sendSmsDirectly(phone, body)
    fun shareText(text: String) = systemController.shareText(text)
}

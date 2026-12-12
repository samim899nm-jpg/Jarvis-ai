package com.example.controllers

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.model.AllowlistedActionId
import com.example.model.ExecutionOutcome
import com.example.model.InstalledAppInfo
import com.example.model.VerificationStatus
import com.example.services.JarvisAccessibilityService

class AppAndMediaController(
    private val context: Context
) {

    fun loadInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        return resolveInfos
            .distinctBy { it.activityInfo.packageName }
            .mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                val appInfo = info.activityInfo.applicationInfo
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val pkgInfo = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(pkg, 0)
                    }
                }.getOrNull()

                val vName = pkgInfo?.versionName ?: "1.0"
                val vCode = if (pkgInfo != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
                    else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
                } else 0L
                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val iconBmp = runCatching { drawableToBitmap(info.loadIcon(pm)) }.getOrNull()

                InstalledAppInfo(
                    appName = label,
                    packageName = pkg,
                    versionName = vName,
                    versionCode = vCode,
                    targetSdk = appInfo.targetSdkVersion,
                    isSystemApp = isSystem,
                    iconBitmap = iconBmp
                )
            }
            .sortedBy { it.appName.lowercase() }
    }

    fun launchPackage(packageName: String, displayName: String? = null): ExecutionOutcome {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                context.startActivity(intent)
                val name = displayName ?: packageName
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "Launched $name",
                    detail = "Started $name ($packageName).",
                    verificationStatus = VerificationStatus.VERIFIED,
                    verifiedValue = packageName,
                    spokenResponse = "Opening $name."
                )
            }.getOrElse { e ->
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "Launch Failed",
                    detail = e.localizedMessage ?: "Unable to launch $packageName.",
                    verificationStatus = VerificationStatus.FAILED,
                    spokenResponse = "I couldn't launch that application."
                )
            }
        } else {
            ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_APP.name,
                title = "App Not Launchable",
                detail = "No launcher activity found for $packageName.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "That app is not installed or cannot be launched."
            )
        }
    }

    fun launchAppByName(nameQuery: String): ExecutionOutcome {
        val apps = loadInstalledApps()
        val exact = apps.firstOrNull { it.appName.equals(nameQuery, ignoreCase = true) }
        val partial = exact ?: apps.firstOrNull { it.appName.contains(nameQuery, ignoreCase = true) }
        return if (partial != null) {
            launchPackage(partial.packageName, partial.appName)
        } else {
            ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_APP.name,
                title = "Application Not Found",
                detail = "No installed launcher app matched \"$nameQuery\".",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "I couldn't find an installed app named $nameQuery."
            )
        }
    }

    fun searchApps(query: String): ExecutionOutcome {
        val matches = loadInstalledApps().filter {
            query.isBlank() || it.appName.contains(query, ignoreCase = true)
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SEARCH_APPS.name,
            title = "Installed App Search",
            detail = if (matches.isEmpty()) {
                "No installed launcher apps matched \"$query\"."
            } else {
                "Found ${matches.size} app(s): ${matches.take(5).joinToString { it.appName }}."
            },
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = "${matches.size} match(es)",
            spokenResponse = if (matches.isEmpty()) {
                "I couldn't find an installed app matching $query."
            } else {
                "Found ${matches.size} matching apps, including ${matches.first().appName}."
            }
        )
    }

    fun openAppSettings(packageName: String): ExecutionOutcome {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_APP_SETTINGS.name,
            intent = intent,
            title = "App Settings",
            detail = "Opened system details page for $packageName.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening application settings."
        )
    }

    fun openOwnAppInfo(): ExecutionOutcome {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.SHOW_APP_INFO.name,
            intent = intent,
            title = "JARVIS App Info",
            detail = "Tap the 3-dot menu (top-right) and choose 'Allow restricted settings', then enable Accessibility.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Jarvis App Info. Tap the top right menu to allow restricted settings."
        )
    }

    fun goHome(): ExecutionOutcome {
        if (JarvisAccessibilityService.isEnabled(context) && JarvisAccessibilityService.performHome()) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.GO_HOME.name,
                title = "Returned Home",
                detail = "Executed GLOBAL_ACTION_HOME via Jarvis Accessibility Helper.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "Home",
                spokenResponse = "Returning to the home screen."
            )
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.GO_HOME.name,
            intent = homeIntent,
            title = "Home Screen",
            detail = "Navigated to home launcher via standard Android Home intent.",
            status = VerificationStatus.VERIFIED,
            spoken = "Returning to the home screen."
        )
    }

    fun openRecents(): ExecutionOutcome {
        if (JarvisAccessibilityService.isEnabled(context) && JarvisAccessibilityService.performRecents()) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_RECENTS.name,
                title = "Recent Apps",
                detail = "Opened Recent Apps overview via Accessibility Helper.",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = "Recents",
                spokenResponse = "Opening recent apps."
            )
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.OPEN_RECENTS.name,
            title = "Accessibility Required for Recents",
            detail = "Android restricts Recent Apps access unless the Jarvis Accessibility Helper is enabled by the user.",
            verificationStatus = VerificationStatus.RESTRICTED_BY_OS,
            spokenResponse = "Opening recent apps requires enabling the Jarvis Accessibility Helper in settings.",
            fallbackSettingsAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
        )
    }

    fun performAccessibilityAction(kind: String): ExecutionOutcome {
        if (!JarvisAccessibilityService.isEnabled(context)) {
            return ExecutionOutcome(
                actionId = "ACCESSIBILITY_$kind",
                title = "Accessibility Helper Disabled",
                detail = "Enable Jarvis Device Control Helper in Accessibility Settings to execute $kind.",
                verificationStatus = VerificationStatus.NEEDS_PERMISSION,
                spokenResponse = "Please enable the Jarvis Accessibility Helper in System Settings first.",
                fallbackSettingsAction = Settings.ACTION_ACCESSIBILITY_SETTINGS
            )
        }
        val ok = when (kind) {
            "HOME" -> JarvisAccessibilityService.performHome()
            "RECENTS" -> JarvisAccessibilityService.performRecents()
            "BACK" -> JarvisAccessibilityService.performBack()
            "NOTIFICATIONS" -> JarvisAccessibilityService.performNotifications()
            "QUICK_SETTINGS" -> JarvisAccessibilityService.performQuickSettings()
            else -> false
        }
        return ExecutionOutcome(
            actionId = "ACCESSIBILITY_$kind",
            title = if (ok) "Accessibility Action: $kind" else "Action Failed",
            detail = if (ok) "Executed user-approved global action $kind." else "Accessibility service could not complete $kind.",
            verificationStatus = if (ok) VerificationStatus.VERIFIED else VerificationStatus.FAILED,
            verifiedValue = if (ok) kind else null,
            spokenResponse = if (ok) "Executed $kind." else "Unable to execute $kind."
        )
    }

    fun dispatchMediaKey(keyCode: Int, label: String): ExecutionOutcome {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ExecutionOutcome(
                actionId = "MEDIA_$label",
                title = "Audio Unavailable",
                detail = "AudioManager is unavailable.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "Media controls are unavailable."
            )
        val eventTime = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime + 20, KeyEvent.ACTION_UP, keyCode, 0))
        return ExecutionOutcome(
            actionId = "MEDIA_$label",
            title = "Media: $label",
            detail = "Dispatched media session key event ($label) to active player.",
            verificationStatus = VerificationStatus.VERIFIED,
            verifiedValue = label,
            spokenResponse = "$label command sent."
        )
    }

    fun openYouTube(): ExecutionOutcome {
        val launchIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_YOUTUBE.name,
                intent = launchIntent,
                title = "YouTube Launched",
                detail = "Opened YouTube app.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening YouTube."
            )
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_YOUTUBE.name,
            intent = webIntent,
            title = "YouTube Web",
            detail = "YouTube app not installed; opened YouTube in browser.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening YouTube in your browser."
        )
    }

    fun searchYouTube(query: String): ExecutionOutcome {
        val cleanQuery = query.ifBlank { "technology" }
        val ytSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", cleanQuery)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchedApp = runCatching {
            context.startActivity(ytSearchIntent)
            true
        }.getOrDefault(false)
        if (launchedApp) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.SEARCH_YOUTUBE.name,
                title = "YouTube Search",
                detail = "Searched YouTube for \"$cleanQuery\".",
                verificationStatus = VerificationStatus.VERIFIED,
                verifiedValue = cleanQuery,
                spokenResponse = "Searching YouTube for $cleanQuery."
            )
        }
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(cleanQuery)}")
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

        return startSafeActivity(
            actionId = AllowlistedActionId.SEARCH_YOUTUBE.name,
            intent = webIntent,
            title = "YouTube Search",
            detail = "Opened YouTube search results for \"$cleanQuery\".",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Searching YouTube for $cleanQuery."
        )
    }

    fun openWebsite(rawUrl: String): ExecutionOutcome {
        val clean = rawUrl.trim()
        val resolved = when {
            clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
            clean.contains(".") && !clean.contains(" ") -> "https://$clean"
            else -> "https://www.google.com/search?q=${Uri.encode(clean)}"
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(resolved)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_WEBSITE.name,
            intent = webIntent,
            title = "Website Opened",
            detail = "Opened $resolved in browser.",
            status = VerificationStatus.VERIFIED,
            spoken = "Opening $clean."
        )
    }

    fun searchWeb(query: String): ExecutionOutcome {
        val cleanQuery = query.trim().ifBlank { "latest technology" }
        val url = "https://www.google.com/search?q=${Uri.encode(cleanQuery)}"
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.WEB_SEARCH.name,
            intent = webIntent,
            title = "Web Search",
            detail = "Searched the web for \"$cleanQuery\".",
            status = VerificationStatus.VERIFIED,
            spoken = "Searching the web for $cleanQuery."
        )
    }

    fun setAlarm(hour: Int, minute: Int, label: String): ExecutionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val formatted = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return startSafeActivity(
            actionId = AllowlistedActionId.SET_ALARM.name,
            intent = intent,
            title = "Alarm Configured ($formatted)",
            detail = "Dispatched Clock alarm intent for $formatted ($label).",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Setting alarm for $formatted."
        )
    }

    fun openCamera(): ExecutionOutcome {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_CAMERA.name,
            intent = intent,
            title = "Camera Launched",
            detail = "Opened device camera via system camera intent.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening camera."
        )
    }

    fun startSafeActivity(
        actionId: String,
        intent: Intent,
        title: String,
        detail: String,
        status: VerificationStatus,
        spoken: String
    ): ExecutionOutcome {
        return runCatching {
            context.startActivity(intent)
            ExecutionOutcome(
                actionId = actionId,
                title = title,
                detail = detail,
                verificationStatus = status,
                verifiedValue = title,
                spokenResponse = spoken
            )
        }.getOrElse { e ->
            ExecutionOutcome(
                actionId = actionId,
                title = "$title Unavailable",
                detail = e.localizedMessage ?: "No compatible Android handler found.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "No system handler is available for that action."
            )
        }
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val size = 64
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}

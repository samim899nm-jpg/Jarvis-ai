package com.example.controllers

import android.app.DownloadManager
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
import com.example.model.RecentLaunchedApp
import com.example.model.VerificationStatus
import com.example.services.JarvisAccessibilityService

sealed class AppCandidateResolution {
    data class SingleMatch(val app: InstalledAppInfo, val launchIntent: Intent) : AppCandidateResolution()
    data class AmbiguousMatches(val query: String, val candidates: List<InstalledAppInfo>) : AppCandidateResolution()
    data class DisabledApp(val app: InstalledAppInfo) : AppCandidateResolution()
    data class NotFound(val query: String) : AppCandidateResolution()
}

class AppAndMediaController(
    private val context: Context
) {

    var onAppLaunched: ((packageName: String, appName: String) -> Unit)? = null

    fun loadInstalledApps(includeDisabledKnown: Boolean = false): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val flags = if (includeDisabledKnown) PackageManager.MATCH_DISABLED_COMPONENTS else 0
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, flags)
        }

        val browserPackages = discoverBrowserPackages()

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
                val enabledState = runCatching { pm.getApplicationEnabledSetting(pkg) }
                    .getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                val isEnabled = appInfo.enabled &&
                    enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
                    enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                val iconBmp = runCatching { drawableToBitmap(info.loadIcon(pm)) }.getOrNull()
                val isBrowser = browserPackages.contains(pkg)
                val categoryLabel = when {
                    isBrowser -> "Browser"
                    pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("messaging") || pkg.contains("orca") -> "Messaging"
                    pkg.contains("youtube") || pkg.contains("spotify") || pkg.contains("music") || pkg.contains("photos") || pkg.contains("gallery") -> "Media"
                    isSystem -> "System"
                    else -> "App"
                }

                InstalledAppInfo(
                    appName = label,
                    packageName = pkg,
                    versionName = vName,
                    versionCode = vCode,
                    targetSdk = appInfo.targetSdkVersion,
                    isSystemApp = isSystem,
                    iconBitmap = iconBmp,
                    launchActivityName = info.activityInfo.name.orEmpty(),
                    isEnabled = isEnabled,
                    isBrowser = isBrowser,
                    categoryLabel = categoryLabel
                )
            }
            .sortedBy { it.appName.lowercase() }
    }

    fun discoverBrowserPackages(): Set<String> {
        val pm = context.packageManager
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(webIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(webIntent, PackageManager.MATCH_ALL)
        }
        return resolved.map { it.activityInfo.packageName }.toSet()
    }

    fun discoverBrowsers(): List<InstalledAppInfo> {
        val browserPkgs = discoverBrowserPackages()
        return loadInstalledApps().filter { it.isBrowser || browserPkgs.contains(it.packageName) }
    }

    fun getDefaultBrowserPackage(): String? {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        val pkg = res?.activityInfo?.packageName ?: return null
        return if (pkg == "android" || pkg.contains("resolver")) null else pkg
    }

    fun resolveBrowserByName(query: String): InstalledAppInfo? {
        val norm = normalizeAppQuery(query)
        val browsers = discoverBrowsers()
        if (browsers.isEmpty()) return null
        return browsers.firstOrNull { it.appName.equals(norm, ignoreCase = true) }
            ?: browsers.firstOrNull { it.appName.lowercase().contains(norm) || it.packageName.lowercase().contains(norm) }
            ?: when {
                norm.contains("chrome") -> browsers.firstOrNull { it.packageName.contains("chrome") }
                norm.contains("firefox") -> browsers.firstOrNull { it.packageName.contains("firefox") }
                norm.contains("brave") -> browsers.firstOrNull { it.packageName.contains("brave") }
                norm.contains("edge") -> browsers.firstOrNull { it.packageName.contains("emmx") || it.appName.contains("Edge", true) }
                norm.contains("opera") -> browsers.firstOrNull { it.packageName.contains("opera") }
                norm.contains("samsung") -> browsers.firstOrNull { it.packageName.contains("sbrowser") }
                else -> null
            }
    }

    fun launchPackage(packageName: String, displayName: String? = null): ExecutionOutcome {
        val pm = context.packageManager
        val pkgAppInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
        }.getOrNull()

        if (pkgAppInfo != null && !pkgAppInfo.enabled) {
            val label = displayName ?: pm.getApplicationLabel(pkgAppInfo).toString()
            return ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_APP.name,
                title = "$label Is Disabled",
                detail = "$label ($packageName) is currently disabled in Android Settings.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "$label is installed but disabled in Android Settings.",
                fallbackSettingsAction = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            )
        }

        val intent = pm.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val name = displayName ?: pkgAppInfo?.let { pm.getApplicationLabel(it).toString() } ?: packageName
            val outcome = startSafeActivity(
                actionId = AllowlistedActionId.OPEN_APP.name,
                intent = intent,
                title = "Launched $name",
                detail = "Started $name ($packageName).",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening $name."
            )
            if (outcome.verificationStatus == VerificationStatus.VERIFIED) {
                onAppLaunched?.invoke(packageName, name)
            }
            outcome
        } else {
            ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_APP.name,
                title = "App Not Launchable",
                detail = "No launcher activity found for $packageName.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "That application is not installed or has no launchable screen."
            )
        }
    }

    data class ResolvedAppTarget(
        val appName: String,
        val packageName: String,
        val launchIntent: Intent
    )

    fun resolveAppWithCandidates(rawQuery: String): AppCandidateResolution {
        val cleaned = normalizeAppQuery(rawQuery)
        if (cleaned.isBlank()) return AppCandidateResolution.NotFound(rawQuery)

        val apps = loadInstalledApps(includeDisabledKnown = true)
        val enabledApps = apps.filter { it.isEnabled }
        val disabledMatches = apps.filter { !it.isEnabled && (it.appName.equals(cleaned, true) || it.appName.contains(cleaned, true)) }

        // 1. Exact case-insensitive match
        val exact = enabledApps.filter { it.appName.equals(cleaned, ignoreCase = true) }
        if (exact.size == 1) {
            val intent = context.packageManager.getLaunchIntentForPackage(exact.first().packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return AppCandidateResolution.SingleMatch(exact.first(), intent)
            }
        } else if (exact.size > 1) {
            return AppCandidateResolution.AmbiguousMatches(rawQuery, exact)
        }

        // 2. Prefix or token match across all visible installed apps
        val tokens = cleaned.split(' ').filter { it.length >= 2 }
        val candidates = enabledApps.filter { info ->
            val labelLower = info.appName.lowercase()
            labelLower.startsWith(cleaned) ||
                labelLower.contains(cleaned) ||
                (tokens.isNotEmpty() && tokens.all { tok -> labelLower.contains(tok) })
        }

        if (candidates.size == 1) {
            val match = candidates.first()
            val intent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return AppCandidateResolution.SingleMatch(match, intent)
            }
        } else if (candidates.size > 1) {
            // If there's an exact single prefix/alias priority or multiple real alternatives, ask user if truly ambiguous
            val startsWithMatches = candidates.filter { it.appName.lowercase().startsWith(cleaned) }
            if (startsWithMatches.size == 1 && cleaned.length >= 4) {
                val match = startsWithMatches.first()
                val intent = context.packageManager.getLaunchIntentForPackage(match.packageName)
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    return AppCandidateResolution.SingleMatch(match, intent)
                }
            }
            return AppCandidateResolution.AmbiguousMatches(rawQuery, candidates.take(8))
        }

        // 3. Alias table lookup (including multilingual synonyms normalized above)
        for (alias in APP_ALIAS_TABLE) {
            if (alias.keywords.any { kw -> cleaned == kw || cleaned.contains(kw) }) {
                val matchingInstalled = enabledApps.filter { app ->
                    alias.packages.contains(app.packageName) ||
                        alias.labelHints.any { hint -> app.appName.lowercase().contains(hint) }
                }
                if (matchingInstalled.size > 1 && alias.packages.size > 1) {
                    // Check if user specifically named one package or if multiple browsers/galleries exist
                    val exactPkgHit = matchingInstalled.firstOrNull { app ->
                        app.appName.equals(cleaned, true)
                    }
                    if (exactPkgHit != null) {
                        val intent = context.packageManager.getLaunchIntentForPackage(exactPkgHit.packageName)
                        if (intent != null) {
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            return AppCandidateResolution.SingleMatch(exactPkgHit, intent)
                        }
                    }
                    if (cleaned == "browser" || cleaned == "internet" || cleaned == "gallery" || cleaned == "camera") {
                        return AppCandidateResolution.AmbiguousMatches(rawQuery, matchingInstalled.take(8))
                    }
                }
                for (pkg in alias.packages) {
                    val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        val info = enabledApps.firstOrNull { it.packageName == pkg }
                            ?: InstalledAppInfo(
                                appName = alias.displayName,
                                packageName = pkg,
                                versionName = "1.0",
                                versionCode = 0L,
                                targetSdk = 0,
                                isSystemApp = false,
                                iconBitmap = null
                            )
                        return AppCandidateResolution.SingleMatch(info, intent)
                    }
                }
                if (matchingInstalled.isNotEmpty()) {
                    val pick = matchingInstalled.first()
                    val intent = context.packageManager.getLaunchIntentForPackage(pick.packageName)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        return AppCandidateResolution.SingleMatch(pick, intent)
                    }
                }
            }
        }

        // 4. Package substring fallback
        val pkgMatch = enabledApps.filter { it.packageName.lowercase().contains(cleaned.replace(" ", "")) }
        if (pkgMatch.size == 1) {
            val intent = context.packageManager.getLaunchIntentForPackage(pkgMatch.first().packageName)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return AppCandidateResolution.SingleMatch(pkgMatch.first(), intent)
            }
        } else if (pkgMatch.size > 1) {
            return AppCandidateResolution.AmbiguousMatches(rawQuery, pkgMatch.take(8))
        }

        // 5. Disabled app notice
        if (disabledMatches.isNotEmpty()) {
            return AppCandidateResolution.DisabledApp(disabledMatches.first())
        }

        return AppCandidateResolution.NotFound(rawQuery)
    }

    fun resolveAppTarget(rawQuery: String): ResolvedAppTarget? {
        return when (val res = resolveAppWithCandidates(rawQuery)) {
            is AppCandidateResolution.SingleMatch -> ResolvedAppTarget(
                appName = res.app.appName,
                packageName = res.app.packageName,
                launchIntent = res.launchIntent
            )
            is AppCandidateResolution.AmbiguousMatches -> {
                val first = res.candidates.firstOrNull() ?: return null
                val intent = context.packageManager.getLaunchIntentForPackage(first.packageName) ?: return null
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ResolvedAppTarget(first.appName, first.packageName, intent)
            }
            else -> null
        }
    }

    fun launchAppByName(nameQuery: String): ExecutionOutcome {
        val cleaned = normalizeAppQuery(nameQuery)
        when (cleaned) {
            "settings", "phone settings", "system settings" -> {
                val intent = Intent(Settings.ACTION_SETTINGS).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                return startSafeActivity(
                    actionId = AllowlistedActionId.OPEN_SYSTEM_SETTINGS.name,
                    intent = intent,
                    title = "Settings",
                    detail = "Opened Android System Settings.",
                    status = VerificationStatus.OPENED_SYSTEM_PANEL,
                    spoken = "Opening Settings."
                )
            }
            "camera", "selfie" -> return openCamera()
            "gallery", "photos", "photo gallery", "album" -> return openGallery()
            "maps", "google maps", "map", "navigation" -> return openMaps("")
            "play store", "google play", "playstore", "app store" -> return openPlayStore("")
            "files", "file manager", "my files" -> return openFiles(downloadsOnly = false)
            "downloads", "download" -> return openFiles(downloadsOnly = true)
            "clock", "timer", "timers", "stopwatch", "alarms" -> return openClock(timers = cleaned.contains("timer"))
            "calculator", "calc" -> return openCalculator()
            "calendar", "events", "schedule" -> return openCalendar()
            "gmail", "email", "mail" -> return openEmail()
            "phone", "dialer", "keypad" -> return openDialer()
            "youtube", "yt" -> return openYouTube()
        }

        return when (val resolution = resolveAppWithCandidates(nameQuery)) {
            is AppCandidateResolution.SingleMatch -> {
                val outcome = startSafeActivity(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    intent = resolution.launchIntent,
                    title = "Launched ${resolution.app.appName}",
                    detail = "Started ${resolution.app.appName} (${resolution.app.packageName}).",
                    status = VerificationStatus.VERIFIED,
                    spoken = "Opening ${resolution.app.appName}."
                )
                if (outcome.verificationStatus == VerificationStatus.VERIFIED) {
                    onAppLaunched?.invoke(resolution.app.packageName, resolution.app.appName)
                }
                outcome
            }
            is AppCandidateResolution.AmbiguousMatches -> {
                val first = resolution.candidates.first()
                // Still return confirmation-needed outcome so UI can present the disambiguation picker
                val names = resolution.candidates.joinToString(", ") { it.appName }
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "Select Application",
                    detail = "Multiple installed apps matched \"${nameQuery.trim()}\": $names. Choose which one to open.",
                    verificationStatus = VerificationStatus.CONFIRMATION_REQUIRED,
                    verifiedValue = resolution.candidates.joinToString("|") { it.packageName },
                    spokenResponse = "Multiple apps matched ${first.appName}. Please choose which application to open."
                )
            }
            is AppCandidateResolution.DisabledApp -> {
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "${resolution.app.appName} Is Disabled",
                    detail = "${resolution.app.appName} (${resolution.app.packageName}) is disabled on this device.",
                    verificationStatus = VerificationStatus.FAILED,
                    spokenResponse = "${resolution.app.appName} is disabled and cannot be launched.",
                    fallbackSettingsAction = Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                )
            }
            is AppCandidateResolution.NotFound -> {
                ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_APP.name,
                    title = "Application Not Found",
                    detail = "No installed app matched \"${nameQuery.trim()}\". You can install or search it on Play Store.",
                    verificationStatus = VerificationStatus.FAILED,
                    spokenResponse = "I couldn't find an installed app named ${nameQuery.trim()}."
                )
            }
        }
    }

    fun launchLastUsedApp(recentApps: List<RecentLaunchedApp>): ExecutionOutcome {
        val last = recentApps.firstOrNull { it.packageName != context.packageName }
            ?: return ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_LAST_APP.name,
                title = "No Recent App History",
                detail = "Launch an app through JARVIS first so it can remember your recent external application.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "I don't have a previously launched app recorded yet."
            )
        return launchPackage(last.packageName, last.appName)
    }

    fun openAnotherBrowser(recentApps: List<RecentLaunchedApp>): ExecutionOutcome {
        val browsers = discoverBrowsers().filter { it.isEnabled }
        if (browsers.isEmpty()) {
            return ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_ANOTHER_BROWSER.name,
                title = "No Browser Found",
                detail = "No launchable web browser was discovered on this device.",
                verificationStatus = VerificationStatus.FAILED,
                spokenResponse = "I couldn't find another browser installed on this device."
            )
        }
        val defaultPkg = getDefaultBrowserPackage()
        val recentBrowserPkg = recentApps.firstOrNull { r -> browsers.any { it.packageName == r.packageName } }?.packageName
        val excludePkg = recentBrowserPkg ?: defaultPkg
        val alternatives = browsers.filterNot { it.packageName == excludePkg }
        val target = alternatives.firstOrNull() ?: browsers.first()
        return if (alternatives.size > 1) {
            ExecutionOutcome(
                actionId = AllowlistedActionId.OPEN_ANOTHER_BROWSER.name,
                title = "Choose Another Browser",
                detail = "Available browsers: ${alternatives.joinToString(", ") { it.appName }}.",
                verificationStatus = VerificationStatus.CONFIRMATION_REQUIRED,
                verifiedValue = alternatives.joinToString("|") { it.packageName },
                spokenResponse = "Which browser would you like to open? ${alternatives.joinToString(", ") { it.appName }}."
            )
        } else {
            launchPackage(target.packageName, target.appName)
        }
    }

    fun openUrlInBrowser(url: String, browserQueryOrPackage: String? = null): ExecutionOutcome {
        val resolvedUrl = when {
            url.startsWith("http://", true) || url.startsWith("https://", true) -> url
            url.contains(".") && !url.contains(" ") -> "https://$url"
            else -> "https://www.google.com/search?q=${Uri.encode(url)}"
        }
        val targetBrowser = browserQueryOrPackage?.takeIf { it.isNotBlank() }?.let { q ->
            discoverBrowsers().firstOrNull { it.packageName.equals(q, true) } ?: resolveBrowserByName(q)
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (targetBrowser != null) {
                setPackage(targetBrowser.packageName)
            }
        }
        val browserName = targetBrowser?.appName ?: "browser"
        val outcome = startSafeActivity(
            actionId = AllowlistedActionId.OPEN_WEBSITE.name,
            intent = intent,
            title = "Opened in $browserName",
            detail = "Opened $resolvedUrl in $browserName.",
            status = VerificationStatus.VERIFIED,
            spoken = "Opening link in $browserName."
        )
        if (outcome.verificationStatus == VerificationStatus.VERIFIED && targetBrowser != null) {
            onAppLaunched?.invoke(targetBrowser.packageName, targetBrowser.appName)
        }
        return outcome
    }

    internal fun normalizeAppQuery(raw: String): String {
        var text = raw.trim().lowercase()
        // Translate common Bengali & Hindi script app names into canonical searchable terms
        MULTILINGUAL_APP_PHONETICS.forEach { (nativeWord, latin) ->
            if (text.contains(nativeWord)) {
                text = text.replace(nativeWord, latin)
            }
        }
        return text
            .replace(Regex("^(the|my|amar|amr|please|kindly|ekto|ektu|mera|meri)\\s+"), "")
            .replace(Regex("\\s+(app|application|ta|ti|bhai|please|kholo|kor|koro)$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun searchApps(query: String): ExecutionOutcome {
        val norm = normalizeAppQuery(query)
        val matches = loadInstalledApps().filter {
            norm.isBlank() || it.appName.contains(norm, ignoreCase = true) ||
                it.packageName.contains(norm, ignoreCase = true)
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.SEARCH_APPS.name,
            title = "Installed App Search",
            detail = if (matches.isEmpty()) {
                "No installed launcher apps matched \"$query\"."
            } else {
                "Found ${matches.size} app(s): ${matches.take(6).joinToString { it.appName }}."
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
            val outcome = startSafeActivity(
                actionId = AllowlistedActionId.OPEN_YOUTUBE.name,
                intent = launchIntent,
                title = "YouTube Launched",
                detail = "Opened YouTube app.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening YouTube."
            )
            if (outcome.verificationStatus == VerificationStatus.VERIFIED) {
                onAppLaunched?.invoke("com.google.android.youtube", "YouTube")
            }
            return outcome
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
            onAppLaunched?.invoke("com.google.android.youtube", "YouTube")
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

    fun openWebsite(rawUrl: String): ExecutionOutcome = openUrlInBrowser(rawUrl, null)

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

    fun dismissAlarm(): ExecutionOutcome {
        val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.DISMISS_ALARM.name,
                intent = intent,
                title = "Dismiss Alarm",
                detail = "Dispatched alarm dismissal to Clock app.",
                status = VerificationStatus.OPENED_SYSTEM_PANEL,
                spoken = "Opening Clock to dismiss your alarm."
            )
        }
        return openClock(timers = false)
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

    fun openGallery(): ExecutionOutcome {
        val photosPkgs = listOf(
            "com.google.android.apps.photos",
            "com.sec.android.gallery3d",
            "com.miui.gallery",
            "com.coloros.gallery3d",
            "com.oneplus.gallery"
        )
        for (pkg in photosPkgs) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val out = startSafeActivity(
                    actionId = AllowlistedActionId.OPEN_GALLERY.name,
                    intent = launch,
                    title = "Gallery / Photos",
                    detail = "Opened Gallery ($pkg).",
                    status = VerificationStatus.VERIFIED,
                    spoken = "Opening photos."
                )
                if (out.verificationStatus == VerificationStatus.VERIFIED) {
                    onAppLaunched?.invoke(pkg, "Gallery")
                }
                return out
            }
        }
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (catIntent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_GALLERY.name,
                intent = catIntent,
                title = "Gallery",
                detail = "Opened device Gallery app.",
                status = VerificationStatus.OPENED_SYSTEM_PANEL,
                spoken = "Opening gallery."
            )
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            type = "image/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_GALLERY.name,
            intent = viewIntent,
            title = "Gallery",
            detail = "Opened Android photo viewer.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening gallery."
        )
    }

    fun openMaps(query: String): ExecutionOutcome {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            val geoIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("geo:0,0?q=${Uri.encode(clean)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val mapOk = runCatching {
                context.startActivity(geoIntent)
                true
            }.getOrDefault(false)
            if (mapOk) {
                return ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_MAPS.name,
                    title = "Maps Search",
                    detail = "Opened Maps for \"$clean\".",
                    verificationStatus = VerificationStatus.VERIFIED,
                    verifiedValue = clean,
                    spokenResponse = "Showing $clean on Maps."
                )
            }
            return openWebsite("https://maps.google.com/?q=${Uri.encode(clean)}")
        }
        val mapsLaunch = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.maps")
        if (mapsLaunch != null) {
            mapsLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val out = startSafeActivity(
                actionId = AllowlistedActionId.OPEN_MAPS.name,
                intent = mapsLaunch,
                title = "Google Maps",
                detail = "Opened Google Maps.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Google Maps."
            )
            if (out.verificationStatus == VerificationStatus.VERIFIED) {
                onAppLaunched?.invoke("com.google.android.apps.maps", "Maps")
            }
            return out
        }
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MAPS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (catIntent.resolveActivity(context.packageManager) != null) {
            startSafeActivity(
                actionId = AllowlistedActionId.OPEN_MAPS.name,
                intent = catIntent,
                title = "Maps",
                detail = "Opened Maps app.",
                status = VerificationStatus.OPENED_SYSTEM_PANEL,
                spoken = "Opening Maps."
            )
        } else {
            openWebsite("https://maps.google.com")
        }
    }

    fun openPlayStore(query: String): ExecutionOutcome {
        val clean = query.trim()
        if (clean.isNotBlank()) {
            val marketIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://search?q=${Uri.encode(clean)}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching {
                context.startActivity(marketIntent)
                true
            }.getOrDefault(false)
            if (ok) {
                onAppLaunched?.invoke("com.android.vending", "Play Store")
                return ExecutionOutcome(
                    actionId = AllowlistedActionId.OPEN_PLAY_STORE.name,
                    title = "Play Store Search",
                    detail = "Searched Play Store for \"$clean\".",
                    verificationStatus = VerificationStatus.VERIFIED,
                    verifiedValue = clean,
                    spokenResponse = "Searching Play Store for $clean."
                )
            }
            return openWebsite("https://play.google.com/store/search?q=${Uri.encode(clean)}&c=apps")
        }
        val playLaunch = context.packageManager.getLaunchIntentForPackage("com.android.vending")
        if (playLaunch != null) {
            playLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val out = startSafeActivity(
                actionId = AllowlistedActionId.OPEN_PLAY_STORE.name,
                intent = playLaunch,
                title = "Google Play Store",
                detail = "Opened Google Play Store.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Play Store."
            )
            if (out.verificationStatus == VerificationStatus.VERIFIED) {
                onAppLaunched?.invoke("com.android.vending", "Play Store")
            }
            return out
        }
        return openWebsite("https://play.google.com/store")
    }

    fun openFiles(downloadsOnly: Boolean = false): ExecutionOutcome {
        if (downloadsOnly) {
            val dlIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (dlIntent.resolveActivity(context.packageManager) != null) {
                return startSafeActivity(
                    actionId = AllowlistedActionId.OPEN_FILES.name,
                    intent = dlIntent,
                    title = "Downloads",
                    detail = "Opened Android Downloads.",
                    status = VerificationStatus.OPENED_SYSTEM_PANEL,
                    spoken = "Opening Downloads."
                )
            }
        }
        val filePkgs = listOf(
            "com.google.android.apps.nbu.files",
            "com.sec.android.app.myfiles",
            "com.mi.android.globalFileexplorer",
            "com.android.documentsui",
            "com.google.android.documentsui"
        )
        for (pkg in filePkgs) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val out = startSafeActivity(
                    actionId = AllowlistedActionId.OPEN_FILES.name,
                    intent = launch,
                    title = "File Manager",
                    detail = "Opened Files app ($pkg).",
                    status = VerificationStatus.VERIFIED,
                    spoken = "Opening File Manager."
                )
                if (out.verificationStatus == VerificationStatus.VERIFIED) {
                    onAppLaunched?.invoke(pkg, "Files")
                }
                return out
            }
        }
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (catIntent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_FILES.name,
                intent = catIntent,
                title = "Files",
                detail = "Opened system Files app.",
                status = VerificationStatus.OPENED_SYSTEM_PANEL,
                spoken = "Opening Files."
            )
        }
        val docIntent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_FILES.name,
            intent = docIntent,
            title = "Files Picker",
            detail = "Opened Android document browser.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Files."
        )
    }

    fun openClock(timers: Boolean = false): ExecutionOutcome {
        val action = if (timers && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            AlarmClock.ACTION_SHOW_TIMERS
        } else {
            AlarmClock.ACTION_SHOW_ALARMS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (intent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CLOCK.name,
                intent = intent,
                title = if (timers) "Clock Timers" else "Clock & Alarms",
                detail = "Opened Android Clock app.",
                status = VerificationStatus.OPENED_SYSTEM_PANEL,
                spoken = "Opening Clock."
            )
        }
        val clockPkg = listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock")
            .firstNotNullOfOrNull { pkg -> context.packageManager.getLaunchIntentForPackage(pkg) }
        if (clockPkg != null) {
            clockPkg.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CLOCK.name,
                intent = clockPkg,
                title = "Clock",
                detail = "Opened Clock app.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Clock."
            )
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.OPEN_CLOCK.name,
            title = "Clock Unavailable",
            detail = "No Clock app handler found on device.",
            verificationStatus = VerificationStatus.FAILED,
            spokenResponse = "No Clock app found on this device."
        )
    }

    fun openCalculator(): ExecutionOutcome {
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (catIntent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CALCULATOR.name,
                intent = catIntent,
                title = "Calculator",
                detail = "Opened Calculator.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Calculator."
            )
        }
        val resolved = resolveAppTarget("calculator")
        if (resolved != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CALCULATOR.name,
                intent = resolved.launchIntent,
                title = resolved.appName,
                detail = "Opened ${resolved.appName}.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Calculator."
            )
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.OPEN_CALCULATOR.name,
            title = "Calculator Unavailable",
            detail = "No Calculator app found on this device.",
            verificationStatus = VerificationStatus.FAILED,
            spokenResponse = "Calculator app was not found on this device."
        )
    }

    fun openCalendar(): ExecutionOutcome {
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (catIntent.resolveActivity(context.packageManager) != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CALENDAR.name,
                intent = catIntent,
                title = "Calendar",
                detail = "Opened Calendar.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Calendar."
            )
        }
        val resolved = resolveAppTarget("calendar")
        if (resolved != null) {
            return startSafeActivity(
                actionId = AllowlistedActionId.OPEN_CALENDAR.name,
                intent = resolved.launchIntent,
                title = resolved.appName,
                detail = "Opened ${resolved.appName}.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Calendar."
            )
        }
        return ExecutionOutcome(
            actionId = AllowlistedActionId.OPEN_CALENDAR.name,
            title = "Calendar Unavailable",
            detail = "No Calendar app found on this device.",
            verificationStatus = VerificationStatus.FAILED,
            spokenResponse = "Calendar app was not found on this device."
        )
    }

    fun openEmail(): ExecutionOutcome {
        val gmail = context.packageManager.getLaunchIntentForPackage("com.google.android.gm")
        if (gmail != null) {
            gmail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val out = startSafeActivity(
                actionId = AllowlistedActionId.OPEN_EMAIL.name,
                intent = gmail,
                title = "Gmail",
                detail = "Opened Gmail.",
                status = VerificationStatus.VERIFIED,
                spoken = "Opening Gmail."
            )
            if (out.verificationStatus == VerificationStatus.VERIFIED) {
                onAppLaunched?.invoke("com.google.android.gm", "Gmail")
            }
            return out
        }
        val catIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_EMAIL.name,
            intent = catIntent,
            title = "Email",
            detail = "Opened Email app.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Email."
        )
    }

    fun openDialer(): ExecutionOutcome {
        val intent = Intent(Intent.ACTION_DIAL).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return startSafeActivity(
            actionId = AllowlistedActionId.OPEN_APP.name,
            intent = intent,
            title = "Phone Dialer",
            detail = "Opened Phone Dialer.",
            status = VerificationStatus.OPENED_SYSTEM_PANEL,
            spoken = "Opening Phone Dialer."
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
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
            // Fallback try Accessibility service context if direct start was blocked
            val a11yOk = if (JarvisAccessibilityService.isEnabled(context)) {
                JarvisAccessibilityService.startActivityFromAccessibility(intent)
            } else {
                false
            }
            if (a11yOk) {
                ExecutionOutcome(
                    actionId = actionId,
                    title = title,
                    detail = detail,
                    verificationStatus = status,
                    verifiedValue = title,
                    spokenResponse = spoken
                )
            } else {
                ExecutionOutcome(
                    actionId = actionId,
                    title = "$title Unavailable",
                    detail = e.localizedMessage ?: "No compatible Android handler or background launch permission.",
                    verificationStatus = VerificationStatus.FAILED,
                    spokenResponse = "Android could not open $title right now."
                )
            }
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

    private data class AppAliasEntry(
        val displayName: String,
        val keywords: List<String>,
        val packages: List<String>,
        val labelHints: List<String> = emptyList(),
        val category: String? = null
    )

    companion object {
        private val MULTILINGUAL_APP_PHONETICS = listOf(
            "হোয়াটসঅ্যাপ" to "whatsapp",
            "হোয়াটসঅ্যাপ" to "whatsapp",
            "হোয়াটসএপ" to "whatsapp",
            "ইউটিউব" to "youtube",
            "ক্রোম" to "chrome",
            "গুগল ক্রোম" to "chrome",
            "ফেসবুক" to "facebook",
            "মেসেঞ্জার" to "messenger",
            "ইনস্টাগ্রাম" to "instagram",
            "টেলিগ্রাম" to "telegram",
            "সেটিংস" to "settings",
            "প্লে স্টোর" to "play store",
            "ফাইল ম্যানেজার" to "file manager",
            "ফাইল" to "files",
            "গ্যালারি" to "gallery",
            "ক্যামেরা" to "camera",
            "ম্যাপস" to "maps",
            "জিমেইল" to "gmail",
            "ক্যালকুলেটর" to "calculator",
            "ক্যালেন্ডার" to "calendar",
            "স্পটিফাই" to "spotify",
            "নেটফ্লিক্স" to "netflix",
            "বিকাশ" to "bkash",
            "নগদ" to "nagad",
            "ব্রাউজার" to "browser",
            "ইন্টারনেট" to "chrome",
            "यूट्यूब" to "youtube",
            "क्रोम" to "chrome",
            "व्हाट्सएप" to "whatsapp",
            "सेटिंग्स" to "settings",
            "कैमरा" to "camera",
            "प्ले स्टोर" to "play store",
            "गैलरी" to "gallery",
            "फ़ाइल" to "files",
            "जीमेल" to "gmail",
            "ब्राउज़र" to "browser"
        )

        private val APP_ALIAS_TABLE = listOf(
            AppAliasEntry(
                displayName = "WhatsApp",
                keywords = listOf("whatsapp", "whats app", "wp", "wa"),
                packages = listOf("com.whatsapp", "com.whatsapp.w4b"),
                labelHints = listOf("whatsapp")
            ),
            AppAliasEntry(
                displayName = "Facebook",
                keywords = listOf("facebook", "fb", "facebook lite"),
                packages = listOf("com.facebook.katana", "com.facebook.lite"),
                labelHints = listOf("facebook")
            ),
            AppAliasEntry(
                displayName = "Messenger",
                keywords = listOf("messenger", "fb messenger"),
                packages = listOf("com.facebook.orca", "com.facebook.mlite"),
                labelHints = listOf("messenger")
            ),
            AppAliasEntry(
                displayName = "Instagram",
                keywords = listOf("instagram", "insta", "ig"),
                packages = listOf("com.instagram.android", "com.instagram.lite"),
                labelHints = listOf("instagram")
            ),
            AppAliasEntry(
                displayName = "Telegram",
                keywords = listOf("telegram", "tg"),
                packages = listOf("org.telegram.messenger", "org.telegram.messenger.web"),
                labelHints = listOf("telegram")
            ),
            AppAliasEntry(
                displayName = "TikTok",
                keywords = listOf("tiktok", "tik tok"),
                packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
                labelHints = listOf("tiktok")
            ),
            AppAliasEntry(
                displayName = "X / Twitter",
                keywords = listOf("twitter", "x app"),
                packages = listOf("com.twitter.android"),
                labelHints = listOf("twitter", "x")
            ),
            AppAliasEntry(
                displayName = "Snapchat",
                keywords = listOf("snapchat", "snap"),
                packages = listOf("com.snapchat.android"),
                labelHints = listOf("snapchat")
            ),
            AppAliasEntry(
                displayName = "YouTube",
                keywords = listOf("youtube", "yt"),
                packages = listOf("com.google.android.youtube"),
                labelHints = listOf("youtube")
            ),
            AppAliasEntry(
                displayName = "YouTube Music",
                keywords = listOf("youtube music", "yt music"),
                packages = listOf("com.google.android.apps.youtube.music"),
                labelHints = listOf("yt music", "youtube music")
            ),
            AppAliasEntry(
                displayName = "Spotify",
                keywords = listOf("spotify", "music"),
                packages = listOf("com.spotify.music", "com.spotify.lite"),
                labelHints = listOf("spotify", "music"),
                category = Intent.CATEGORY_APP_MUSIC
            ),
            AppAliasEntry(
                displayName = "Chrome",
                keywords = listOf("chrome", "browser", "google chrome", "internet", "firefox", "brave", "opera"),
                packages = listOf("com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.brave.browser", "com.opera.browser", "com.microsoft.emmx"),
                labelHints = listOf("chrome", "browser", "internet", "firefox", "brave", "edge"),
                category = Intent.CATEGORY_APP_BROWSER
            ),
            AppAliasEntry(
                displayName = "Gmail",
                keywords = listOf("gmail", "email", "mail"),
                packages = listOf("com.google.android.gm"),
                labelHints = listOf("gmail", "mail"),
                category = Intent.CATEGORY_APP_EMAIL
            ),
            AppAliasEntry(
                displayName = "Google Maps",
                keywords = listOf("maps", "google maps", "map", "navigation"),
                packages = listOf("com.google.android.apps.maps"),
                labelHints = listOf("maps"),
                category = Intent.CATEGORY_APP_MAPS
            ),
            AppAliasEntry(
                displayName = "Google Play Store",
                keywords = listOf("play store", "google play", "playstore", "store"),
                packages = listOf("com.android.vending"),
                labelHints = listOf("play store")
            ),
            AppAliasEntry(
                displayName = "Photos / Gallery",
                keywords = listOf("gallery", "photos", "google photos", "photo", "pictures"),
                packages = listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery"),
                labelHints = listOf("photos", "gallery"),
                category = Intent.CATEGORY_APP_GALLERY
            ),
            AppAliasEntry(
                displayName = "Files",
                keywords = listOf("files", "file manager", "my files", "explorer"),
                packages = listOf("com.google.android.apps.nbu.files", "com.sec.android.app.myfiles", "com.mi.android.globalFileexplorer", "com.android.documentsui"),
                labelHints = listOf("files", "my files", "file manager"),
                category = Intent.CATEGORY_APP_FILES
            ),
            AppAliasEntry(
                displayName = "Messages",
                keywords = listOf("messages", "sms", "text", "messaging"),
                packages = listOf("com.google.android.apps.messaging", "com.samsung.android.messaging"),
                labelHints = listOf("messages", "messaging"),
                category = Intent.CATEGORY_APP_MESSAGING
            ),
            AppAliasEntry(
                displayName = "Calculator",
                keywords = listOf("calculator", "calc"),
                packages = listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.miui.calculator"),
                labelHints = listOf("calculator"),
                category = Intent.CATEGORY_APP_CALCULATOR
            ),
            AppAliasEntry(
                displayName = "Calendar",
                keywords = listOf("calendar"),
                packages = listOf("com.google.android.calendar", "com.samsung.android.calendar"),
                labelHints = listOf("calendar"),
                category = Intent.CATEGORY_APP_CALENDAR
            ),
            AppAliasEntry(
                displayName = "Clock",
                keywords = listOf("clock", "timer", "stopwatch"),
                packages = listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock"),
                labelHints = listOf("clock")
            ),
            AppAliasEntry(
                displayName = "Google",
                keywords = listOf("google", "google app"),
                packages = listOf("com.google.android.googlequicksearchbox"),
                labelHints = listOf("google")
            ),
            AppAliasEntry(
                displayName = "Discord",
                keywords = listOf("discord"),
                packages = listOf("com.discord"),
                labelHints = listOf("discord")
            ),
            AppAliasEntry(
                displayName = "Netflix",
                keywords = listOf("netflix"),
                packages = listOf("com.netflix.mediaclient"),
                labelHints = listOf("netflix")
            ),
            AppAliasEntry(
                displayName = "Zoom",
                keywords = listOf("zoom"),
                packages = listOf("us.zoom.videomeetings"),
                labelHints = listOf("zoom")
            ),
            AppAliasEntry(
                displayName = "Bkash",
                keywords = listOf("bkash", "b kash"),
                packages = listOf("com.bKash.customerapp"),
                labelHints = listOf("bkash")
            ),
            AppAliasEntry(
                displayName = "Nagad",
                keywords = listOf("nagad", "nogod"),
                packages = listOf("com.konasl.nagad"),
                labelHints = listOf("nagad")
            )
        )
    }
}

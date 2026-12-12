package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ParticleEngineCanvas
import com.example.ui.components.ParticlePreset
import com.example.ui.components.ParticleQualityTier
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AvatarStudioScreen
import com.example.ui.screens.BrowserAssistantScreen
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.DeviceControlScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PermissionOnboardingScreen
import com.example.ui.screens.SettingsPrivacyScreen
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.screens.UsageScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.VoiceCallOverlay
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalJarvisTheme
import com.example.viewmodel.JarvisViewModel

private data class PrimaryTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryTabs = listOf(
    PrimaryTab("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    PrimaryTab("chat", "Chat", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    PrimaryTab("usage", "Usage", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    PrimaryTab("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisApp(
    viewModel: JarvisViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val theme = LocalJarvisTheme.current
    val isDark = LocalIsDarkTheme.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val fgVoiceState by viewModel.fgVoiceServiceState.collectAsStateWithLifecycle()
    val overlayState by viewModel.overlayState.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val usageSessions by viewModel.usageSessions.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val notifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()
    val codingProjects by viewModel.codingController.projects.collectAsStateWithLifecycle()
    val selectedProjectId by viewModel.codingController.selectedProjectId.collectAsStateWithLifecycle()
    val projectFiles by viewModel.codingController.projectFiles.collectAsStateWithLifecycle()
    val selectedFileId by viewModel.codingController.selectedFileId.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemSnapshot()
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemSnapshot()
        if (granted) viewModel.startVoiceListening()
    }

    val callAudioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemSnapshot()
        if (granted) viewModel.setVoiceCallActive(true)
    }

    val genericPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemSnapshot()
        if (granted) viewModel.loadContacts()
    }

    val handleToggleVoice = {
        if (voiceState.isListening) {
            viewModel.stopVoiceListening()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) viewModel.startVoiceListening()
            else audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleStartVoiceCall = {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) viewModel.setVoiceCallActive(true)
        else callAudioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    LaunchedEffect(uiState.lastOutcome) {
        val outcome = uiState.lastOutcome ?: return@LaunchedEffect
        snackbarHostState.showSnackbar("${outcome.title}: ${outcome.detail}")
    }

    fun navigateToRoute(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "home"
    val isPrimaryTab = primaryTabs.any { it.route == currentRoute }

    val subRouteTitle = when (currentRoute) {
        "coding" -> "Coding Studio"
        "device" -> "Device Control"
        "vision" -> "Vision & OCR"
        "browser" -> "Web Assistant"
        "voice" -> "Female Voice & Mic"
        "avatar" -> "Robot AI Avatar"
        "themes" -> "Themes & Particles"
        "permissions" -> "Permission Center"
        "history" -> "Saved Chat History"
        else -> "Jarvis AI"
    }

    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val effectiveParticleQuality = if (userPrefs.liteModeEnabled) {
        ParticleQualityTier.LOW
    } else {
        userPrefs.particleQuality
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgTop)
    ) {
        ParticleEngineCanvas(
            preset = ParticlePreset.fromId(userPrefs.particlePresetId),
            theme = theme,
            enabled = userPrefs.particleEnabled && isDark,
            quality = effectiveParticleQuality,
            densityScale = userPrefs.particleDensity,
            speedScale = userPrefs.particleSpeed,
            audioLevel = maxOf(voiceState.liveLipSyncLevel, voiceState.rmsLevel),
            modifier = Modifier.fillMaxSize()
        )

        if (!userPrefs.onboardingCompleted) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    PermissionOnboardingScreen(
                        telemetry = uiState.telemetry,
                        isFirstLaunchOnboarding = true,
                        onRefreshTelemetry = viewModel::refreshSystemSnapshot,
                        onOpenSettingsAction = viewModel::openSystemSettings,
                        onOpenAppInfoForRestrictedSettings = viewModel::openAppInfoForRestrictedSettings,
                        onContinueToApp = { viewModel.setOnboardingCompleted(true) }
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        if (!isPrimaryTab) {
                            TopAppBar(
                                title = {
                                    Text(
                                        text = subRouteTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                navigationIcon = {
                                    IconButton(
                                        onClick = { navigateToRoute("home") },
                                        modifier = Modifier.testTag("subroute_back_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back to Home",
                                            tint = theme.primaryNeon
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = theme.bgTop.copy(alpha = 0.85f),
                                    titleContentColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (isWide) {
                                NavigationRail(
                                    containerColor = theme.bgTop.copy(alpha = 0.90f),
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                        primaryTabs.forEach { tab ->
                                            val selected = currentRoute == tab.route
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { navigateToRoute(tab.route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label,
                                                        tint = if (selected) theme.primaryNeon else Color.Unspecified
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                                            )
                                        }
                                        val extraTools = listOf(
                                            Triple("coding", "Coding", Icons.Filled.Code),
                                            Triple("device", "Device", Icons.Filled.Tune),
                                            Triple("vision", "Vision", Icons.Filled.Visibility),
                                            Triple("browser", "Browser", Icons.Filled.Language),
                                            Triple("avatar", "Avatar", Icons.Filled.Face),
                                            Triple("voice", "Voice", Icons.Filled.Mic),
                                            Triple("themes", "Themes", Icons.Filled.Palette),
                                            Triple("history", "History", Icons.Filled.History),
                                            Triple("permissions", "Perms", Icons.Filled.Security)
                                        )
                                        extraTools.forEach { (route, label, icon) ->
                                            val selected = currentRoute == route
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { navigateToRoute(route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = icon,
                                                        contentDescription = label,
                                                        tint = if (selected) theme.primaryNeon else Color.Unspecified
                                                    )
                                                },
                                                label = { Text(label) }
                                            )
                                        }
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                NavHost(
                                    navController = navController,
                                    startDestination = "home"
                                ) {
                                    composable("home") {
                                        HomeDashboardScreen(
                                            commandInput = uiState.commandInput,
                                            telemetry = uiState.telemetry,
                                            voiceState = voiceState,
                                            avatarState = aiState.avatarState,
                                            avatarConfig = userPrefs.avatarConfig,
                                            geminiHealthMessage = aiState.geminiHealthMessage,
                                            isTestingGemini = aiState.isTestingGemini,
                                            overlayRunning = overlayState.isRunning,
                                            savedKeyCount = userPrefs.geminiApiKeys.size,
                                            liteModeEnabled = userPrefs.liteModeEnabled,
                                            onCommandChanged = viewModel::updateCommandInput,
                                            onSubmitCommand = { viewModel.handleUnifiedUserInput(it) },
                                            onToggleVoice = handleToggleVoice,
                                            onToggleFloatingOverlay = viewModel::toggleFloatingOverlay,
                                            onToggleDarkMode = { viewModel.setDarkTheme(!userPrefs.isDarkTheme) },
                                            onOpenSubjectChat = { subj, lang ->
                                                viewModel.startSubjectChatSession(subj, lang)
                                                navigateToRoute("chat")
                                            },
                                            onStartVoiceCall = handleStartVoiceCall,
                                            onVerifyGemini = viewModel::verifyGeminiConnection,
                                            onOpenAppInfo = viewModel::openAppInfoForRestrictedSettings,
                                            onNavigateRoute = { navigateToRoute(it) },
                                            onAvatarTapped = viewModel::greetOnAvatarTap
                                        )
                                    }

                                    composable("chat") {
                                        AiChatScreen(
                                            messages = chatMessages,
                                            activeSessionId = aiState.activeSessionId,
                                            activeSubject = aiState.activeSubject,
                                            streamingText = aiState.streamingChatText,
                                            isStreaming = aiState.isStreamingChat,
                                            lastChatError = aiState.lastChatError,
                                            isAppCheckOrAuthError = aiState.isAppCheckOrAuthError,
                                            speedMode = userPrefs.speedMode,
                                            voiceResponsesEnabled = userPrefs.voiceResponsesEnabled,
                                            language = userPrefs.language,
                                            avatarState = aiState.avatarState,
                                            avatarConfig = userPrefs.avatarConfig,
                                            voiceState = voiceState,
                                            isImeVisible = isImeVisible,
                                            onBackHome = { navigateToRoute("home") },
                                            onOpenHistory = { navigateToRoute("history") },
                                            onOpenApiKeysSettings = { navigateToRoute("settings") },
                                            onStartVoiceCall = handleStartVoiceCall,
                                            onCycleSpeedMode = viewModel::cycleSpeedMode,
                                            onToggleVoiceResponses = {
                                                viewModel.setVoiceResponsesEnabled(!userPrefs.voiceResponsesEnabled)
                                            },
                                            onSelectLanguage = viewModel::setLanguage,
                                            onSendMessage = { txt, bmp ->
                                                viewModel.handleUnifiedUserInput(
                                                    rawText = txt,
                                                    imageBitmap = bmp
                                                )
                                            },
                                            onSpeakMessage = viewModel::speakCleanText,
                                            onRegenerateLast = viewModel::regenerateLastResponse,
                                            onToggleVoiceMic = handleToggleVoice
                                        )
                                    }

                                    composable("usage") {
                                        UsageScreen(
                                            appSessionStartMs = aiState.appSessionStartMs,
                                            totalRequests = userPrefs.totalRequests,
                                            sessions = usageSessions,
                                            onClearUsage = viewModel::clearUsageHistory
                                        )
                                    }

                                    composable("settings") {
                                        SettingsPrivacyScreen(
                                            prefs = userPrefs,
                                            telemetry = uiState.telemetry,
                                            geminiHealthMessage = aiState.geminiHealthMessage,
                                            isTestingGemini = aiState.isTestingGemini,
                                            isTestingKeys = aiState.isTestingKeys,
                                            keyTestResults = aiState.keyTestResults,
                                            chatMessageCount = chatMessages.size,
                                            actionLogCount = recentLogs.size,
                                            buildMemoryExportJson = viewModel::buildMemoryExportJson,
                                            onToggleDarkMode = viewModel::setDarkTheme,
                                            onToggleLiteMode = viewModel::setLiteModeEnabled,
                                            onUpdateUserName = viewModel::setUserName,
                                            onSelectSpeedMode = viewModel::setSpeedMode,
                                            onUpdateMasterPrompt = viewModel::setMasterPrompt,
                                            onVerifyGemini = viewModel::verifyGeminiConnection,
                                            onAddApiKey = viewModel::addGeminiApiKey,
                                            onRemoveApiKey = viewModel::removeGeminiApiKey,
                                            onSelectActiveApiKey = viewModel::selectActiveApiKey,
                                            onTestAllKeys = viewModel::testAllGeminiKeys,
                                            onSetProviderMode = viewModel::setAiProviderMode,
                                            onToggleVoiceResponses = viewModel::setVoiceResponsesEnabled,
                                            onToggleConfirmSensitive = viewModel::setConfirmSensitiveActions,
                                            onToggleSaveHistory = viewModel::setSaveChatHistory,
                                            onToggleStrictPrivacy = viewModel::setStrictPrivacyMode,
                                            onOpenPermissionCenter = { navigateToRoute("permissions") },
                                            onOpenSystemSettings = viewModel::openSystemSettings,
                                            onOpenAppInfoForRestrictedSettings = viewModel::openAppInfoForRestrictedSettings,
                                            onNavigateRoute = { navigateToRoute(it) },
                                            onClearChatMemory = viewModel::clearChatMemory,
                                            onClearActionLogs = viewModel::clearActionLogs,
                                            onResetAllSettings = viewModel::resetAllPreferences
                                        )
                                    }

                                    composable("vision") {
                                        BackHandler { navigateToRoute("home") }
                                        VisionScreen(
                                            visionAnswer = aiState.visionAnswer,
                                            isAnalyzing = aiState.isAnalyzingVision,
                                            activeModelLabel = viewModel.activeModelDisplayLabel(),
                                            onAnalyzeImage = viewModel::analyzeVisionInput
                                        )
                                    }

                                    composable("voice") {
                                        BackHandler { navigateToRoute("home") }
                                        VoiceAssistantScreen(
                                            voiceState = voiceState,
                                            fgServiceState = fgVoiceState,
                                            overlayRunning = overlayState.isRunning,
                                            onToggleListening = handleToggleVoice,
                                            onContinuousModeChanged = viewModel::setContinuousVoiceMode,
                                            onUpdateVoiceSettings = viewModel::updateVoiceSettings,
                                            onPreviewVoice = viewModel::previewVoice,
                                            onPauseOrStopSpeech = viewModel::pauseOrStopSpeech,
                                            onReplaySpeech = viewModel::replaySpeech,
                                            onRefreshVoices = viewModel::refreshVoices,
                                            onStartForegroundService = viewModel::startForegroundVoiceService,
                                            onStopForegroundService = viewModel::stopForegroundVoiceService,
                                            onToggleFloatingOverlay = viewModel::toggleFloatingOverlay,
                                            onSubmitTranscript = { viewModel.handleUnifiedUserInput(it) }
                                        )
                                    }

                                    composable("avatar") {
                                        BackHandler { navigateToRoute("home") }
                                        AvatarStudioScreen(
                                            avatarState = aiState.avatarState,
                                            lipSyncLevel = voiceState.liveLipSyncLevel,
                                            config = userPrefs.avatarConfig,
                                            personality = userPrefs.personality,
                                            onUpdateConfig = viewModel::updateAvatarAppearance,
                                            onSelectPersonality = viewModel::setPersonality,
                                            onPreviewAvatarState = viewModel::previewAvatarState,
                                            onTestGreetingSpeak = viewModel::greetOnAvatarTap
                                        )
                                    }

                                    composable("coding") {
                                        BackHandler { navigateToRoute("home") }
                                        CodingStudioScreen(
                                            projects = codingProjects,
                                            selectedProjectId = selectedProjectId,
                                            projectFiles = projectFiles,
                                            selectedFileId = selectedFileId,
                                            aiCodingResponse = aiState.codingAiResponse,
                                            isAiCodingBusy = aiState.isCodingAiBusy,
                                            onSelectProject = viewModel.codingController::selectProject,
                                            onCreateProject = viewModel.codingController::createProject,
                                            onSelectFile = viewModel.codingController::selectFile,
                                            onCreateFile = viewModel.codingController::createFile,
                                            onUpdateFileContent = viewModel.codingController::updateFileContent,
                                            onUndoFile = viewModel.codingController::undoFile,
                                            onDeleteFile = viewModel.codingController::deleteFile,
                                            onRunAiCodingTask = viewModel::runAiCodingTask
                                        )
                                    }

                                    composable("device") {
                                        BackHandler { navigateToRoute("home") }
                                        DeviceControlScreen(
                                            state = uiState,
                                            notifications = notifications,
                                            recentLogs = recentLogs,
                                            onExecuteAction = { viewModel.executeManualAction(it) },
                                            onSetBrightness = viewModel::setBrightnessPercent,
                                            onSetAutoBrightness = viewModel::setAutoBrightness,
                                            onSetScreenTimeout = viewModel::setScreenTimeout,
                                            onSetAutoRotation = viewModel::setAutoRotation,
                                            onSetVolume = viewModel::setStreamVolume,
                                            onToggleFlashlight = viewModel::toggleFlashlight,
                                            onToggleDnd = viewModel::requestToggleDnd,
                                            onOpenSystemSettings = viewModel::openSystemSettings,
                                            onOpenAppInfoForRestrictedSettings = viewModel::openAppInfoForRestrictedSettings,
                                            onAppQueryChanged = viewModel::updateAppSearchQuery,
                                            onLaunchApp = viewModel::launchApp,
                                            onOpenAppSettings = viewModel::openAppSettings,
                                            onReloadApps = viewModel::loadInstalledApps,
                                            onRequestPermission = { perm -> genericPermLauncher.launch(perm) },
                                            onContactQueryChanged = viewModel::updateContactSearchQuery,
                                            onRequestCall = viewModel::requestCall,
                                            onPrepareSms = viewModel::prepareSms,
                                            onRequestDirectSms = viewModel::requestDirectSms,
                                            onShareText = viewModel::shareText,
                                            onClearActionLogs = viewModel::clearActionLogs
                                        )
                                    }

                                    composable("browser") {
                                        BackHandler { navigateToRoute("home") }
                                        BrowserAssistantScreen(
                                            aiPageSummary = aiState.browserSummary,
                                            isAnalyzingPage = aiState.isAnalyzingBrowser,
                                            onSummarizePage = viewModel::summarizeBrowserPage
                                        )
                                    }

                                    composable("themes") {
                                        BackHandler { navigateToRoute("home") }
                                        ThemeStudioScreen(
                                            prefs = userPrefs,
                                            onSelectTheme = viewModel::selectTheme,
                                            onSetScheduleMode = viewModel::setThemeScheduleMode,
                                            onSaveCustomTheme = viewModel::saveCustomTheme,
                                            onUpdateParticleSettings = viewModel::updateParticleSettings
                                        )
                                    }

                                    composable("history") {
                                        BackHandler { navigateToRoute("chat") }
                                        HistoryScreen(
                                            messages = chatMessages,
                                            onOpenSession = { sid, subj ->
                                                viewModel.reopenSavedSession(sid, subj)
                                                navigateToRoute("chat")
                                            },
                                            onClearAll = viewModel::clearChatMemory
                                        )
                                    }

                                    composable("permissions") {
                                        BackHandler { navigateToRoute("home") }
                                        PermissionOnboardingScreen(
                                            telemetry = uiState.telemetry,
                                            isFirstLaunchOnboarding = false,
                                            onRefreshTelemetry = viewModel::refreshSystemSnapshot,
                                            onOpenSettingsAction = viewModel::openSystemSettings,
                                            onOpenAppInfoForRestrictedSettings = viewModel::openAppInfoForRestrictedSettings,
                                            onContinueToApp = { navigateToRoute("home") }
                                        )
                                    }
                                }
                            }
                        }

                        // Floating Neon Pill Bottom Bar only on primary tabs & when soft keyboard is closed
                        if (!isWide && isPrimaryTab && !isImeVisible) {
                            FloatingPillBottomNav(
                                currentRoute = currentRoute,
                                onSelectTab = { route -> navigateToRoute(route) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (aiState.isVoiceCallActive) {
        VoiceCallOverlay(
            avatarState = aiState.avatarState,
            avatarConfig = userPrefs.avatarConfig,
            voiceState = voiceState,
            language = userPrefs.language,
            isThinking = aiState.isStreamingChat,
            onSelectLanguage = viewModel::setLanguage,
            onToggleMic = handleToggleVoice,
            onStopAiSpeech = viewModel::pauseOrStopSpeech,
            onEndCall = { viewModel.setVoiceCallActive(false) }
        )
    }

    uiState.pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingAction,
            title = { Text(pending.promptTitle) },
            text = { Text(pending.promptDetail) },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmPendingAction,
                    modifier = Modifier.testTag("confirm_sensitive_action_button")
                ) {
                    Text("Confirm & Execute")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissPendingAction,
                    modifier = Modifier.testTag("cancel_sensitive_action_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun FloatingPillBottomNav(
    currentRoute: String,
    onSelectTab: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = LocalJarvisTheme.current
    val isDark = LocalIsDarkTheme.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(62.dp),
        shape = RoundedCornerShape(30.dp),
        color = if (isDark) Color(0xFF0A0E0C).copy(alpha = 0.94f) else Color.White.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, theme.primaryNeon.copy(alpha = 0.35f)),
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            primaryTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            if (selected) theme.primaryNeon.copy(alpha = 0.16f) else Color.Transparent
                        )
                        .clickable { onSelectTab(tab.route) }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                        .testTag("nav_tab_${tab.route}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (selected) theme.primaryNeon else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    if (selected) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = theme.primaryNeon,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

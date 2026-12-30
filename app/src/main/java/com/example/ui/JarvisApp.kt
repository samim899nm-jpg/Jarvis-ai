package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.model.CommandSource
import com.example.model.JarvisToolId
import com.example.ui.screens.ApiKeyOnboardingScreen
import com.example.ui.screens.CapabilitiesScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CodingWorkspaceScreen
import com.example.ui.screens.DeviceAssistantScreen
import com.example.ui.screens.GlobalSearchSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.PermissionOnboardingScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.ToolsCenterScreen
import com.example.ui.screens.VisionWorkspaceScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.WebWorkspaceScreen
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisViewModel

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_HISTORY = "history"
const val ROUTE_VOICE = "voice"
const val ROUTE_TOOLS = "tools"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_PERMISSIONS = "permissions"
const val ROUTE_CAPABILITIES = "capabilities"
const val ROUTE_MODELS = "models"
const val ROUTE_CODE = "code"
const val ROUTE_VISION = "vision"
const val ROUTE_WEB = "web"
const val ROUTE_DEVICE = "device"

private data class TopNavItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String
)

private val TOP_NAV_ITEMS = listOf(
    TopNavItem(ROUTE_HOME, R.string.nav_home, Icons.Rounded.Home, "nav_home"),
    TopNavItem(ROUTE_CHAT, R.string.nav_chat, Icons.Rounded.ChatBubbleOutline, "nav_chat"),
    TopNavItem(ROUTE_VOICE, R.string.nav_voice, Icons.Rounded.Mic, "nav_voice"),
    TopNavItem(ROUTE_TOOLS, R.string.nav_tools, Icons.Rounded.GridView, "nav_tools"),
    TopNavItem(ROUTE_SETTINGS, R.string.nav_settings, Icons.Rounded.Settings, "nav_settings")
)

private val TOP_LEVEL_ROUTES = setOf(
    ROUTE_HOME, ROUTE_CHAT, ROUTE_HISTORY, ROUTE_VOICE, ROUTE_TOOLS, ROUTE_SETTINGS
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisApp(viewModel: JarvisViewModel) {
    val palette = LocalJarvisPalette.current
    val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val liveAudioLevel by viewModel.liveAudioLevel.collectAsStateWithLifecycle()
    val modelState by viewModel.modelManager.state.collectAsStateWithLifecycle()
    val chatState by viewModel.chatController.state.collectAsStateWithLifecycle()
    val chatDraft by viewModel.chatDraft.collectAsStateWithLifecycle()
    val openChatSignal by viewModel.openChatSignal.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val sessions by viewModel.chatController.sessions.collectAsStateWithLifecycle()
    val activeMessages by viewModel.chatController.activeMessages.collectAsStateWithLifecycle()
    val projectFiles by viewModel.codingController.projectFiles.collectAsStateWithLifecycle()
    val selectedFileId by viewModel.codingController.selectedFileId.collectAsStateWithLifecycle()
    val notifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val overlayState by viewModel.overlayState.collectAsStateWithLifecycle()
    val permissionOnboardingDone by viewModel.permissionOnboardingCompleted.collectAsStateWithLifecycle()
    val fileAccessAcknowledged by viewModel.fileAccessAcknowledged.collectAsStateWithLifecycle()
    val chatMicState by viewModel.chatMicState.collectAsStateWithLifecycle()
    val automationRunning by viewModel.automationRunning.collectAsStateWithLifecycle()
    val needsAccessibilityBanner by viewModel.needsAccessibilitySetupBanner.collectAsStateWithLifecycle()
    val fgVoiceServiceState by viewModel.fgVoiceServiceState.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val proactiveGreeting by viewModel.proactiveGreeting.collectAsStateWithLifecycle()

    val hasConfiguredApiKey = modelState.hasKey

    // Step 1: One-time first-run Permission Onboarding (never repeats once Continue is tapped)
    if (!permissionOnboardingDone) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgBase)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            PermissionOnboardingScreen(
                fileAccessAcknowledged = fileAccessAcknowledged,
                onAcknowledgeFileAccess = { viewModel.acknowledgeFileAccess() },
                onContinue = {
                    viewModel.completePermissionOnboarding()
                    viewModel.setOnboardingCompleted(true)
                }
            )
        }
        return
    }

    // Step 2: One-time API Key Onboarding only when no key is stored
    if (!hasConfiguredApiKey) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bgBase)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
        ) {
            ApiKeyOnboardingScreen(
                modelState = modelState,
                onSaveGeminiKey = { key -> viewModel.modelManager.saveAndValidateGeminiKey(key) },
                onRetryConnection = { viewModel.modelManager.retryConnection() }
            )
        }
        return
    }

    // Step 3: Main App launches directly into Chat (and remembers this for all subsequent starts)
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_CHAT
    var showGlobalSearch by remember { mutableStateOf(false) }

    fun navigateTopLevel(route: String) {
        if (currentRoute == route) return
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Open target conversation automatically when tapping a background reply or reminder notification
    LaunchedEffect(openChatSignal) {
        if (openChatSignal > 0L) {
            navigateTopLevel(ROUTE_CHAT)
        }
    }

    fun openToolRoute(tool: JarvisToolId) {
        when (tool) {
            JarvisToolId.CODE_ASSISTANT -> navController.navigate(ROUTE_CODE)
            JarvisToolId.IMAGE_UNDERSTANDING -> navController.navigate(ROUTE_VISION)
            JarvisToolId.WEB_BROWSER -> navController.navigate(ROUTE_WEB)
            else -> {
                viewModel.startToolChat(tool)
                navigateTopLevel(ROUTE_CHAT)
            }
        }
    }

    val isTopLevel = currentRoute in TOP_LEVEL_ROUTES
    val imeOpen = WindowInsets.isImeVisible

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgBase)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = palette.bgBase,
            bottomBar = {
                if (!useRail && isTopLevel && !imeOpen) {
                    NavigationBar(
                        containerColor = palette.surface,
                        tonalElevation = 0.dp
                    ) {
                        TOP_NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    indicatorColor = palette.accent.copy(alpha = 0.14f),
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useRail && isTopLevel) {
                    NavigationRail(
                        containerColor = palette.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.weight(0.2f))
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "JARVIS",
                            tint = palette.accent,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        TOP_NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.accent,
                                    selectedTextColor = palette.accent,
                                    indicatorColor = palette.accent.copy(alpha = 0.14f),
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_CHAT,
                        enterTransition = { fadeIn(animationSpec = tween(110)) },
                        exitTransition = { fadeOut(animationSpec = tween(85)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(110)) },
                        popExitTransition = { fadeOut(animationSpec = tween(85)) },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(ROUTE_CHAT) {
                            ChatScreen(
                                prefs = prefs,
                                chatState = chatState,
                                messages = activeMessages,
                                sessions = sessions,
                                orbState = orbState,
                                audioLevel = liveAudioLevel,
                                draftText = chatDraft,
                                chatMicState = chatMicState,
                                isKeyRejectedInChat = modelState.lastKeyRejectedInChat,
                                automationRunning = automationRunning,
                                needsAccessibilitySetupBanner = needsAccessibilityBanner,
                                onDraftChanged = { viewModel.updateChatDraft(it) },
                                onSend = { prompt, bmp, attachLabel, attachText ->
                                    viewModel.handleUnifiedUserInput(
                                        rawText = prompt,
                                        source = CommandSource.TEXT,
                                        imageBitmap = bmp,
                                        attachmentLabel = attachLabel,
                                        attachmentTextContext = attachText
                                    )
                                },
                                onStopGeneration = { viewModel.chatController.stopGeneration() },
                                onRetry = { viewModel.chatController.retryLastFailedMessage() },
                                onDismissError = { viewModel.chatController.dismissErrorBanner() },
                                onRegenerate = { viewModel.chatController.regenerateLastResponse() },
                                onEditAndResend = { msg, edited ->
                                    viewModel.chatController.editAndResendUserMessage(msg, edited)
                                },
                                onDeleteMessage = { msg -> viewModel.chatController.deleteMessage(msg.id) },
                                onSpeak = { txt -> viewModel.speakCleanText(txt) },
                                onShare = { txt -> viewModel.shareText(txt) },
                                onToggleChatMic = { viewModel.toggleChatMic() },
                                onClearChatMicError = { viewModel.clearChatMicError() },
                                onToggleAutoSpeech = { viewModel.setAutoVoiceSpeechEnabled(it) },
                                onTogglePhoneticMode = { viewModel.setPhoneticBanglaModeEnabled(it) },
                                onStopAutomation = { viewModel.stopOnScreenAutomation() },
                                onOpenAccessibilitySettings = { viewModel.openExactPermissionSettings("accessibility") },
                                onDismissAccessibilityBanner = { viewModel.dismissAccessibilitySetupBanner() },
                                onStartVoice = { navigateTopLevel(ROUTE_VOICE) },
                                onNewChat = {
                                    viewModel.chatController.createNewSession(JarvisToolId.GENERAL_ASSISTANT)
                                },
                                onSelectSession = { s -> viewModel.chatController.selectSession(s) },
                                onRenameSession = { id, title -> viewModel.chatController.renameSession(id, title) },
                                onTogglePinSession = { s -> viewModel.chatController.togglePinSession(s) },
                                onDeleteSession = { id -> viewModel.chatController.deleteSession(id) },
                                onOpenKeySetup = { navController.navigate(ROUTE_MODELS) },
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                proactiveGreeting = proactiveGreeting,
                                rememberedCount = memories.size,
                                onRefreshGreeting = { viewModel.refreshProactiveGreeting() }
                            )
                        }

                        composable(ROUTE_HISTORY) {
                            HistoryScreen(
                                sessions = sessions,
                                activeSessionId = chatState.activeSessionId,
                                onOpenSession = { session ->
                                    viewModel.chatController.selectSession(session)
                                    navigateTopLevel(ROUTE_CHAT)
                                },
                                onNewChat = {
                                    viewModel.chatController.createNewSession(JarvisToolId.GENERAL_ASSISTANT)
                                    navigateTopLevel(ROUTE_CHAT)
                                },
                                onRenameSession = { id, title -> viewModel.chatController.renameSession(id, title) },
                                onTogglePinSession = { s -> viewModel.chatController.togglePinSession(s) },
                                onDeleteSession = { id -> viewModel.chatController.deleteSession(id) }
                            )
                        }

                        composable(ROUTE_VOICE) {
                            val lastAssistantReply = activeMessages
                                .lastOrNull { it.role == "assistant" }
                                ?.content
                                .orEmpty()
                            VoiceAssistantScreen(
                                prefs = prefs,
                                orbState = orbState,
                                audioLevel = liveAudioLevel,
                                voiceState = voiceState,
                                streamingReply = chatState.streamingText,
                                lastReply = lastAssistantReply,
                                isAiGenerating = chatState.isStreaming || chatState.isConnecting,
                                networkConnected = deviceState.telemetry.networkConnected,
                                onStartListening = { viewModel.startVoiceListening() },
                                onStopListening = { viewModel.stopVoiceListening() },
                                onToggleMute = { viewModel.toggleVoiceMute() },
                                onPauseSpeech = { viewModel.pauseSpeech() },
                                onResumeSpeech = { viewModel.resumeSpeech() },
                                onStopSpeech = { viewModel.stopSpeech() },
                                onReplaySpeech = { viewModel.replaySpeech() },
                                onToggleContinuous = { viewModel.setContinuousVoiceMode(it) },
                                onStopGeneration = { viewModel.chatController.stopGeneration() },
                                onSendTextCommand = { txt ->
                                    viewModel.handleUnifiedUserInput(txt, CommandSource.VOICE)
                                },
                                onOpenVoiceSettings = { navigateTopLevel(ROUTE_SETTINGS) },
                                onInstallTtsData = { viewModel.openInstallTtsVoiceData() },
                                onEndSession = { navigateTopLevel(ROUTE_CHAT) },
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                onOpenModelManager = { navController.navigate(ROUTE_MODELS) },
                                onToggleAutoSpeech = { viewModel.setAutoVoiceSpeechEnabled(it) },
                                onTogglePhoneticMode = { viewModel.setPhoneticBanglaModeEnabled(it) }
                            )
                        }

                        composable(ROUTE_TOOLS) {
                            ToolsCenterScreen(
                                onOpenToolChat = { tool -> openToolRoute(tool) },
                                onOpenCodeWorkspace = { navController.navigate(ROUTE_CODE) },
                                onOpenVisionWorkspace = { navController.navigate(ROUTE_VISION) },
                                onOpenWebWorkspace = { navController.navigate(ROUTE_WEB) },
                                onOpenDeviceAssistant = { navController.navigate(ROUTE_DEVICE) },
                                onToggleFloatingOrb = { viewModel.toggleFloatingOverlay() },
                                isFloatingActive = overlayState.isRunning,
                                floatingStatus = overlayState.lastStatus
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsCenterScreen(
                                prefs = prefs,
                                voiceState = voiceState,
                                modelState = modelState,
                                reminders = reminders,
                                isFloatingActive = overlayState.isRunning,
                                accessibilityEnabled = deviceState.telemetry.accessibilityEnabled,
                                onSaveGeminiKey = { viewModel.modelManager.saveAndValidateGeminiKey(it) },
                                onRetryGeminiConnection = { viewModel.modelManager.retryConnection() },
                                onRemoveKeyAndClearAll = { viewModel.removeKeyAndClearAll() },
                                onScheduleReminder = { title, msg, mins -> viewModel.scheduleReminder(title, msg, mins) },
                                onDeleteReminder = { viewModel.deleteReminder(it) },
                                onSetUserName = { viewModel.setUserName(it) },
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                onSetAccentPreset = { viewModel.setAccentPreset(it) },
                                onSetAnimationQuality = { viewModel.setAnimationQuality(it) },
                                onSetLiteMode = { viewModel.setLiteModeEnabled(it) },
                                onSetCompactChat = { viewModel.setCompactChatMode(it) },
                                onSetPersonality = { viewModel.setPersonality(it) },
                                onSetVoiceResponses = { viewModel.setVoiceResponsesEnabled(it) },
                                onSetAiNaturalVoice = { enabled, persona -> viewModel.setAiNaturalVoice(enabled, persona) },
                                onUpdateVoice = { lang, name, pitch, speed, vol, url ->
                                    viewModel.updateVoiceSettings(lang, name, pitch, speed, vol, url)
                                },
                                onPreviewVoice = { viewModel.previewVoice() },
                                onRefreshVoices = { viewModel.refreshVoices() },
                                onInstallVoiceData = { viewModel.openInstallTtsVoiceData() },
                                onOpenTtsSettings = { viewModel.openTtsEngineSettings() },
                                onOpenDeviceAssistant = { navController.navigate(ROUTE_DEVICE) },
                                onToggleFloatingOrb = { viewModel.toggleFloatingOverlay() },
                                onSetConfirmActions = { viewModel.setConfirmSensitiveActions(it) },
                                onSetSaveHistory = { viewModel.setSaveChatHistory(it) },
                                onSetStrictPrivacy = { viewModel.setStrictPrivacyMode(it) },
                                onExportMemory = { viewModel.shareText(viewModel.buildMemoryExportJson()) },
                                onClearChats = { viewModel.chatController.clearAllChats() },
                                onClearActionLogs = { viewModel.clearActionLogs() },
                                onResetAll = { viewModel.resetAllPreferences() },
                                fgVoiceServiceState = fgVoiceServiceState,
                                onSetAlwaysListen = { viewModel.setAlwaysListenEnabled(it) },
                                onOpenBatteryOptimization = { viewModel.openBatteryOptimizationExemption() },
                                onSetActionConfirmationRules = { msgs, calls, purchases, del, perms, share ->
                                    viewModel.setActionConfirmationRules(msgs, calls, purchases, del, perms, share)
                                },
                                onOpenPermissions = { navController.navigate(ROUTE_PERMISSIONS) },
                                onOpenCapabilities = { navController.navigate(ROUTE_CAPABILITIES) },
                                memories = memories,
                                onAddMemory = { viewModel.addMemory(it) },
                                onDeleteMemory = { viewModel.deleteMemory(it) },
                                onClearMemories = { viewModel.clearMemories() }
                            )
                        }

                        composable(ROUTE_HOME) {
                            HomeScreen(
                                prefs = prefs,
                                orbState = orbState,
                                audioLevel = liveAudioLevel,
                                telemetry = deviceState.telemetry,
                                modelState = modelState,
                                recentSessions = sessions,
                                recentActions = recentLogs,
                                isFloatingOrbActive = overlayState.isRunning,
                                onOrbClick = {
                                    viewModel.greetOnOrbTap()
                                    navigateTopLevel(ROUTE_VOICE)
                                },
                                onOpenVoice = { navigateTopLevel(ROUTE_VOICE) },
                                onNewChat = {
                                    viewModel.chatController.createNewSession(JarvisToolId.GENERAL_ASSISTANT)
                                    navigateTopLevel(ROUTE_CHAT)
                                },
                                onOpenSession = { session ->
                                    viewModel.chatController.selectSession(session)
                                    navigateTopLevel(ROUTE_CHAT)
                                },
                                onOpenTool = { tool -> openToolRoute(tool) },
                                onOpenDeviceAssistant = { navController.navigate(ROUTE_DEVICE) },
                                onOpenModelManager = { navController.navigate(ROUTE_MODELS) },
                                onToggleFloatingOrb = { viewModel.toggleFloatingOverlay() },
                                onOpenSearch = { showGlobalSearch = true },
                                onOpenSettings = { navigateTopLevel(ROUTE_SETTINGS) },
                                onOpenHistory = { navigateTopLevel(ROUTE_HISTORY) }
                            )
                        }

                        composable(ROUTE_PERMISSIONS) {
                            PermissionsScreen(
                                permissions = deviceState.permissions,
                                onRefresh = { viewModel.refreshSystemSnapshot() },
                                onOpenExactSettings = { id -> viewModel.openExactPermissionSettings(id) },
                                onAcknowledgeFileAccess = { viewModel.acknowledgeFileAccess() },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_CAPABILITIES) {
                            CapabilitiesScreen(
                                telemetry = deviceState.telemetry,
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                alwaysListenEnabled = prefs.alwaysListenEnabled,
                                fileAccessAcknowledged = fileAccessAcknowledged,
                                onRefresh = { viewModel.refreshSystemSnapshot() },
                                onOpenExactSettings = { id -> viewModel.openExactPermissionSettings(id) },
                                onOpenPermissions = { navController.navigate(ROUTE_PERMISSIONS) },
                                onOpenModelSetup = { navController.navigate(ROUTE_MODELS) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_MODELS) {
                            ModelManagerScreen(
                                prefs = prefs,
                                modelState = modelState,
                                onQuickSaveGeminiKey = { viewModel.modelManager.saveAndValidateGeminiKey(it) },
                                onRetryConnection = { viewModel.modelManager.retryConnection() },
                                onRemoveKeyAndClearAll = { viewModel.removeKeyAndClearAll() },
                                onSetSpeedMode = { viewModel.setSpeedMode(it) },
                                onSetTemperatureAndTokens = { t, max -> viewModel.setTemperatureAndMaxTokens(t, max) },
                                onSetMasterPrompt = { viewModel.setMasterPrompt(it) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_CODE) {
                            CodingWorkspaceScreen(
                                codingController = viewModel.codingController,
                                aiResponse = chatState.codingAiResponse,
                                isAiBusy = chatState.isCodingBusy,
                                files = projectFiles,
                                selectedFileId = selectedFileId,
                                onRunAiTask = { taskLabel, code, lang, prompt ->
                                    viewModel.chatController.runAiCodingTask(taskLabel, code, lang, prompt)
                                },
                                onShareCode = { viewModel.shareText(it) },
                                onBack = { navController.popBackStack() },
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                onOpenModelManager = { navController.navigate(ROUTE_MODELS) }
                            )
                        }

                        composable(ROUTE_VISION) {
                            VisionWorkspaceScreen(
                                visionAnswer = chatState.visionAnswer,
                                isAnalyzing = chatState.isAnalyzingVision,
                                onAnalyzeImage = { prompt, base64Jpeg ->
                                    viewModel.chatController.analyzeVisionInput(prompt, base64Jpeg)
                                },
                                onSpeakAnswer = { viewModel.speakCleanText(it) },
                                onBack = { navController.popBackStack() },
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                onOpenModelManager = { navController.navigate(ROUTE_MODELS) }
                            )
                        }

                        composable(ROUTE_WEB) {
                            WebWorkspaceScreen(
                                browserSummary = chatState.browserSummary,
                                isAnalyzing = chatState.isAnalyzingBrowser,
                                onSummarizePage = { url, text, instruction ->
                                    viewModel.chatController.summarizeBrowserPage(url, text, instruction)
                                },
                                onBack = { navController.popBackStack() },
                                hasConfiguredApiKey = hasConfiguredApiKey,
                                onOpenModelManager = { navController.navigate(ROUTE_MODELS) }
                            )
                        }

                        composable(ROUTE_DEVICE) {
                            LaunchedEffect(Unit) {
                                if (deviceState.installedApps.isEmpty() && !deviceState.isLoadingApps) {
                                    viewModel.loadInstalledApps()
                                }
                                if (deviceState.contacts.isEmpty()) {
                                    viewModel.loadContacts()
                                }
                            }
                            DeviceAssistantScreen(
                                deviceState = deviceState,
                                notifications = notifications,
                                isFloatingOverlayRunning = overlayState.isRunning,
                                onRefresh = {
                                    viewModel.refreshSystemSnapshot()
                                    viewModel.loadInstalledApps()
                                    viewModel.loadContacts()
                                },
                                onToggleFlashlight = { viewModel.toggleFlashlight(it) },
                                onSetBrightness = { viewModel.setBrightnessPercent(it) },
                                onSetAutoBrightness = { viewModel.setAutoBrightness(it) },
                                onSetAutoRotate = { viewModel.setAutoRotation(it) },
                                onSetVolume = { stream, value -> viewModel.setStreamVolume(stream, value) },
                                onRequestDnd = { viewModel.requestToggleDnd(it) },
                                onToggleFloatingOverlay = { viewModel.toggleFloatingOverlay() },
                                onOpenSystemSettings = { viewModel.openSystemSettings(it) },
                                onOpenAppInfoRestricted = { viewModel.openAppInfoForRestrictedSettings() },
                                onSearchApps = { viewModel.updateAppSearchQuery(it) },
                                onLaunchApp = { viewModel.launchApp(it) },
                                onSearchContacts = { viewModel.updateContactSearchQuery(it) },
                                onCallContact = { viewModel.requestCall(it) },
                                onSmsContact = { phone, body -> viewModel.prepareSms(phone, body) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGlobalSearch) {
        LaunchedEffect(Unit) {
            if (deviceState.installedApps.isEmpty() && !deviceState.isLoadingApps) {
                viewModel.loadInstalledApps()
            }
        }
        GlobalSearchSheet(
            sessions = sessions,
            installedApps = deviceState.installedApps,
            onDismiss = { showGlobalSearch = false },
            onSelectSession = { s ->
                viewModel.chatController.selectSession(s)
                navigateTopLevel(ROUTE_CHAT)
            },
            onSelectTool = { tool -> openToolRoute(tool) },
            onLaunchApp = { app -> viewModel.launchApp(app) },
            onOpenSettings = { navigateTopLevel(ROUTE_SETTINGS) },
            onOpenModelManager = { navController.navigate(ROUTE_MODELS) }
        )
    }

    deviceState.pendingConfirmation?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingAction() },
            containerColor = palette.surface,
            title = { Text(pending.promptTitle, color = palette.textPrimary) },
            text = { Text(pending.promptDetail, color = palette.textSecondary) },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmPendingAction() },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent)
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingAction() }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }
}

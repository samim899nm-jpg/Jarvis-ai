package com.example.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.components.HoloParticleBackground
import com.example.ui.components.V3SurfaceCard
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AiCallingScreen
import com.example.ui.screens.AiOrbScreen
import com.example.ui.screens.ApiKeyOnboardingScreen
import com.example.ui.screens.CapabilitiesScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CodingWorkspaceScreen
import com.example.ui.screens.ContactsCallingScreen
import com.example.ui.screens.DeviceAssistantScreen
import com.example.ui.screens.FilesDocumentsScreen
import com.example.ui.screens.FloatingAssistantScreen
import com.example.ui.screens.GlobalSearchSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.NotesScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PermissionOnboardingScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsCenterScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.ToolsCenterScreen
import com.example.ui.screens.VisionWorkspaceScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.WebWorkspaceScreen
import com.example.ui.theme.LocalJarvisPalette
import com.example.viewmodel.JarvisViewModel

const val ROUTE_SPLASH = "splash"
const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat"
const val ROUTE_HISTORY = "history"
const val ROUTE_VOICE = "voice"
const val ROUTE_AI_CALL = "ai_call"
const val ROUTE_AI_ORB = "ai_orb"
const val ROUTE_FLOATING_ASSISTANT = "floating_assistant"
const val ROUTE_DEVICE = "device"
const val ROUTE_MODELS = "models"
const val ROUTE_VOICE_STUDIO = "voice_studio"
const val ROUTE_WEB = "web"
const val ROUTE_TOOLS = "tools"
const val ROUTE_CONTACTS = "contacts"
const val ROUTE_FILES = "files"
const val ROUTE_NOTIFICATIONS = "notifications"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_PERMISSIONS = "permissions"
const val ROUTE_ABOUT = "about"
const val ROUTE_NOTES = "notes"
const val ROUTE_CAPABILITIES = "capabilities"
const val ROUTE_CODE = "code"
const val ROUTE_VISION = "vision"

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
    val context = LocalContext.current
    val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val callState by viewModel.callState.collectAsStateWithLifecycle()
    val speakerphoneOn by viewModel.callSpeakerphoneOn.collectAsStateWithLifecycle()
    val orbState by viewModel.orbState.collectAsStateWithLifecycle()
    val liveAudioLevel by viewModel.liveAudioLevel.collectAsStateWithLifecycle()
    val modelState by viewModel.modelManager.state.collectAsStateWithLifecycle()
    val chatState by viewModel.chatController.state.collectAsStateWithLifecycle()
    val chatDraft by viewModel.chatDraft.collectAsStateWithLifecycle()
    val openChatSignal by viewModel.openChatSignal.collectAsStateWithLifecycle()
    val openNotesSignal by viewModel.openNotesSignal.collectAsStateWithLifecycle()
    val pendingDeepLinkRoute by viewModel.pendingDeepLinkRoute.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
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
    val webSearchState by viewModel.webSearchState.collectAsStateWithLifecycle()
    val availableBrowsers by viewModel.availableBrowsers.collectAsStateWithLifecycle()
    val appDisambiguation by viewModel.appDisambiguation.collectAsStateWithLifecycle()
    val contactDisambiguation by viewModel.contactDisambiguation.collectAsStateWithLifecycle()

    val hasConfiguredApiKey = modelState.hasKey
    val animatorScale = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }
    var splashDismissed by rememberSaveable { mutableStateOf(false) }
    val showSplash = !splashDismissed &&
        prefs.splashEnabled &&
        animatorScale > 0f &&
        pendingDeepLinkRoute == null

    if (showSplash) {
        HoloParticleBackground(quality = prefs.animationQuality) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                SplashScreen(
                    quality = prefs.animationQuality,
                    onFinished = { splashDismissed = true }
                )
            }
        }
        return
    }

    // Step 1: One-time first-run Permission Onboarding (never repeats once Continue is tapped)
    if (!permissionOnboardingDone) {
        HoloParticleBackground(quality = prefs.animationQuality) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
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
        }
        return
    }

    // Step 2: One-time API Key Onboarding only when no key is stored
    if (!hasConfiguredApiKey) {
        HoloParticleBackground(quality = prefs.animationQuality) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
            ) {
                ApiKeyOnboardingScreen(
                    modelState = modelState,
                    onSaveGeminiKey = { key -> viewModel.modelManager.saveAndValidateGeminiKey(key) },
                    onRetryConnection = { viewModel.modelManager.retryConnection() }
                )
            }
        }
        return
    }

    // Step 3: Main App with Holographic Cosmos Shell + All 19 Screens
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

    LaunchedEffect(openChatSignal) {
        if (openChatSignal > 0L) {
            navigateTopLevel(ROUTE_CHAT)
        }
    }

    LaunchedEffect(openNotesSignal) {
        if (openNotesSignal > 0L) {
            navController.navigate(ROUTE_NOTES)
        }
    }

    LaunchedEffect(pendingDeepLinkRoute) {
        val route = pendingDeepLinkRoute
        if (!route.isNullOrBlank()) {
            when (route) {
                ROUTE_HOME, ROUTE_CHAT, ROUTE_VOICE, ROUTE_TOOLS, ROUTE_SETTINGS, ROUTE_HISTORY -> navigateTopLevel(route)
                ROUTE_AI_CALL -> {
                    navController.navigate(ROUTE_AI_CALL)
                    viewModel.startAiCall()
                }
                else -> navController.navigate(route)
            }
            viewModel.consumeDeepLinkRoute()
        }
    }

    fun openToolRoute(tool: JarvisToolId) {
        when (tool) {
            JarvisToolId.CODE_ASSISTANT -> navController.navigate(ROUTE_CODE)
            JarvisToolId.IMAGE_UNDERSTANDING -> navController.navigate(ROUTE_VISION)
            JarvisToolId.WEB_BROWSER -> navController.navigate(ROUTE_WEB)
            JarvisToolId.NOTES_MANAGER -> navController.navigate(ROUTE_NOTES)
            else -> {
                viewModel.startToolChat(tool)
                navigateTopLevel(ROUTE_CHAT)
            }
        }
    }

    val isTopLevel = currentRoute in TOP_LEVEL_ROUTES
    val imeOpen = WindowInsets.isImeVisible

    HoloParticleBackground(quality = prefs.animationQuality) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    if (!useRail && isTopLevel && !imeOpen) {
                        NavigationBar(
                            containerColor = palette.surface.copy(alpha = 0.92f),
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
                                        indicatorColor = palette.accent.copy(alpha = 0.16f),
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
                            containerColor = palette.surface.copy(alpha = 0.92f),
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
                                        indicatorColor = palette.accent.copy(alpha = 0.16f),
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
                            composable(ROUTE_SPLASH) {
                                SplashScreen(
                                    quality = prefs.animationQuality,
                                    onFinished = { navigateTopLevel(ROUTE_HOME) }
                                )
                            }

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
                                    onRefreshGreeting = { viewModel.refreshProactiveGreeting() },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onOpenFiles = { navController.navigate(ROUTE_FILES) }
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
                                    onTogglePhoneticMode = { viewModel.setPhoneticBanglaModeEnabled(it) },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onOpenVoiceStudio = { navController.navigate(ROUTE_VOICE_STUDIO) }
                                )
                            }

                            composable(ROUTE_AI_CALL) {
                                AiCallingScreen(
                                    prefs = prefs,
                                    callState = callState,
                                    orbState = orbState,
                                    audioLevel = liveAudioLevel,
                                    speakerphoneOn = speakerphoneOn,
                                    onStartCall = { viewModel.startAiCall() },
                                    onEndCall = { viewModel.endAiCall() },
                                    onToggleMute = { viewModel.toggleAiCallMute() },
                                    onToggleSpeakerphone = { viewModel.toggleAiCallSpeakerphone() },
                                    onTriggerListen = { viewModel.triggerAiCallListen() },
                                    onSubmitManualTurn = { viewModel.submitAiCallManualTurn(it) },
                                    onOpenVoiceStudio = { navController.navigate(ROUTE_VOICE_STUDIO) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_AI_ORB) {
                                AiOrbScreen(
                                    prefs = prefs,
                                    liveOrbState = orbState,
                                    liveAudioLevel = liveAudioLevel,
                                    onSetQuality = { viewModel.setAnimationQuality(it) },
                                    onOpenVoice = { navigateTopLevel(ROUTE_VOICE) },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onOpenFloatingAssistant = { navController.navigate(ROUTE_FLOATING_ASSISTANT) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_FLOATING_ASSISTANT) {
                                FloatingAssistantScreen(
                                    prefs = prefs,
                                    overlayState = overlayState,
                                    hasOverlayPermission = Settings.canDrawOverlays(context),
                                    accessibilityEnabled = deviceState.telemetry.accessibilityEnabled,
                                    onToggleOverlay = { viewModel.toggleFloatingOverlay() },
                                    onOpenOverlayPermission = { viewModel.openExactPermissionSettings("overlay") },
                                    onOpenAccessibilitySettings = { viewModel.openExactPermissionSettings("accessibility") },
                                    onOpenAppInfoRestricted = { viewModel.openAppInfoForRestrictedSettings() },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_VOICE_STUDIO) {
                                VoiceStudioScreen(
                                    prefs = prefs,
                                    voiceState = voiceState,
                                    onSetVoiceGender = { viewModel.setVoiceGender(it) },
                                    onSetAiNaturalVoice = { en, persona -> viewModel.setAiNaturalVoice(en, persona) },
                                    onUpdateVoice = { l, v, p, s, vol, url ->
                                        viewModel.updateVoiceSettings(l, v, p, s, vol, url)
                                    },
                                    onPreviewVoice = { viewModel.previewVoice() },
                                    onStopSpeech = { viewModel.stopSpeech() },
                                    onRefreshVoices = { viewModel.refreshVoices() },
                                    onInstallVoiceData = { viewModel.openInstallTtsVoiceData() },
                                    onOpenTtsSettings = { viewModel.openTtsEngineSettings() },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onBack = { navController.popBackStack() }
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
                                    floatingStatus = overlayState.lastStatus,
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onOpenAiOrb = { navController.navigate(ROUTE_AI_ORB) },
                                    onOpenVoiceStudio = { navController.navigate(ROUTE_VOICE_STUDIO) },
                                    onOpenFloatingAssistant = { navController.navigate(ROUTE_FLOATING_ASSISTANT) },
                                    onOpenFiles = { navController.navigate(ROUTE_FILES) },
                                    onOpenContacts = { navController.navigate(ROUTE_CONTACTS) },
                                    onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                                    onOpenNotes = { navController.navigate(ROUTE_NOTES) },
                                    onOpenAbout = { navController.navigate(ROUTE_ABOUT) }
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
                                    onClearMemories = { viewModel.clearMemories() },
                                    onOpenVoiceStudio = { navController.navigate(ROUTE_VOICE_STUDIO) },
                                    onSetVoiceGender = { viewModel.setVoiceGender(it) },
                                    onSetSplashEnabled = { viewModel.setSplashEnabled(it) },
                                    onOpenFloatingAssistant = { navController.navigate(ROUTE_FLOATING_ASSISTANT) },
                                    onOpenAbout = { navController.navigate(ROUTE_ABOUT) }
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
                                    onOpenHistory = { navigateTopLevel(ROUTE_HISTORY) },
                                    recentLaunchedApps = prefs.recentLaunchedApps,
                                    onLaunchRecentApp = { recent ->
                                        viewModel.handleUnifiedUserInput("Open ${recent.appName}", CommandSource.MANUAL)
                                    },
                                    onOpenAiCall = { navController.navigate(ROUTE_AI_CALL) },
                                    onOpenAiOrb = { navController.navigate(ROUTE_AI_ORB) },
                                    onOpenWebSearch = { navController.navigate(ROUTE_WEB) },
                                    onOpenFiles = { navController.navigate(ROUTE_FILES) },
                                    onOpenContacts = { navController.navigate(ROUTE_CONTACTS) },
                                    onOpenNotifications = { navController.navigate(ROUTE_NOTIFICATIONS) },
                                    onOpenVoiceStudio = { navController.navigate(ROUTE_VOICE_STUDIO) },
                                    onOpenNotes = { navController.navigate(ROUTE_NOTES) },
                                    onOpenAbout = { navController.navigate(ROUTE_ABOUT) },
                                    onOpenFloatingAssistant = { navController.navigate(ROUTE_FLOATING_ASSISTANT) }
                                )
                            }

                            composable(ROUTE_CONTACTS) {
                                LaunchedEffect(Unit) {
                                    if (deviceState.contacts.isEmpty()) viewModel.loadContacts()
                                }
                                ContactsCallingScreen(
                                    contacts = deviceState.contacts,
                                    searchQuery = deviceState.contactSearchQuery,
                                    onSearchQueryChange = { viewModel.updateContactSearchQuery(it) },
                                    onRefreshContacts = { viewModel.loadContacts() },
                                    onCallTarget = { viewModel.requestCall(it) },
                                    onPrepareSms = { phone, body -> viewModel.prepareSms(phone, body) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_FILES) {
                                FilesDocumentsScreen(
                                    onAnalyzeInChat = { prompt, bmp, label, extractedText ->
                                        viewModel.handleUnifiedUserInput(
                                            rawText = prompt,
                                            source = CommandSource.TEXT,
                                            imageBitmap = bmp,
                                            attachmentLabel = label,
                                            attachmentTextContext = extractedText
                                        )
                                        navigateTopLevel(ROUTE_CHAT)
                                    },
                                    onShareText = { viewModel.shareText(it) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_NOTIFICATIONS) {
                                NotificationsScreen(
                                    notifications = notifications,
                                    listenerEnabled = deviceState.telemetry.notificationListenerEnabled,
                                    onOpenListenerSettings = { viewModel.openExactPermissionSettings("notification_listener") },
                                    onRefresh = { viewModel.refreshSystemSnapshot() },
                                    onReadAloud = { viewModel.speakCleanText(it) },
                                    onAskAi = { notif ->
                                        viewModel.handleUnifiedUserInput(
                                            rawText = "Summarize and suggest how to reply to this notification from ${notif.appLabel}: ${notif.title} — ${notif.text}",
                                            source = CommandSource.TEXT
                                        )
                                        navigateTopLevel(ROUTE_CHAT)
                                    },
                                    onDismissOne = { viewModel.dismissCapturedNotification(it) },
                                    onClearAll = { viewModel.clearCapturedNotifications() },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_NOTES) {
                                NotesScreen(
                                    notes = notes,
                                    onSaveNote = { title, content, id, pinned -> viewModel.saveNote(title, content, id, pinned) },
                                    onTogglePin = { id, pinned -> viewModel.toggleNotePinned(id, pinned) },
                                    onToggleDone = { id, done -> viewModel.toggleNoteDone(id, done) },
                                    onDeleteNote = { viewModel.deleteNote(it) },
                                    onShareNote = { viewModel.shareText(it) },
                                    onBack = { navController.popBackStack() }
                                )
                            }

                            composable(ROUTE_ABOUT) {
                                AboutScreen(
                                    modelState = modelState,
                                    installedAppsCount = deviceState.installedApps.size,
                                    onOpenPermissions = { navController.navigate(ROUTE_PERMISSIONS) },
                                    onOpenModelManager = { navController.navigate(ROUTE_MODELS) },
                                    onBack = { navController.popBackStack() }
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
                                LaunchedEffect(Unit) {
                                    if (availableBrowsers.isEmpty()) viewModel.loadBrowsers()
                                }
                                WebWorkspaceScreen(
                                    browserSummary = chatState.browserSummary,
                                    isAnalyzing = chatState.isAnalyzingBrowser,
                                    onSummarizePage = { url, text, instruction ->
                                        viewModel.chatController.summarizeBrowserPage(url, text, instruction)
                                    },
                                    onBack = { navController.popBackStack() },
                                    hasConfiguredApiKey = hasConfiguredApiKey,
                                    onOpenModelManager = { navController.navigate(ROUTE_MODELS) },
                                    webSearchState = webSearchState,
                                    availableBrowsers = availableBrowsers,
                                    onRunWebSearch = { viewModel.performWebSearch(it) },
                                    onOpenInExternalBrowser = { url, pkg -> viewModel.openUrlInExternalBrowser(url, pkg) }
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
                                    if (availableBrowsers.isEmpty()) {
                                        viewModel.loadBrowsers()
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
                                        viewModel.loadBrowsers()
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
                                    onBack = { navController.popBackStack() },
                                    recentLaunchedApps = prefs.recentLaunchedApps,
                                    onLaunchRecentApp = { recent ->
                                        viewModel.handleUnifiedUserInput("Open ${recent.appName}", CommandSource.MANUAL)
                                    },
                                    availableBrowsers = availableBrowsers,
                                    onOpenNotificationsScreen = { navController.navigate(ROUTE_NOTIFICATIONS) },
                                    onOpenContactsScreen = { navController.navigate(ROUTE_CONTACTS) }
                                )
                            }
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

    // Multiple-match app disambiguation picker
    appDisambiguation?.let { disamb ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissAppDisambiguation() },
            containerColor = palette.surface,
            title = { Text("Choose App to Open", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(disamb.reason, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(disamb.candidates, key = { it.packageName }) { app ->
                            V3SurfaceCard(
                                onClick = { viewModel.resolveAppDisambiguation(app) },
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (app.iconBitmap != null) {
                                        Image(
                                            bitmap = app.iconBitmap.asImageBitmap(),
                                            contentDescription = app.appName,
                                            modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Icon(Icons.Rounded.Apps, contentDescription = null, tint = palette.accentCyan)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(app.appName, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = palette.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissAppDisambiguation() }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
        )
    }

    // Multiple-match contact disambiguation picker
    contactDisambiguation?.let { disamb ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissContactDisambiguation() },
            containerColor = palette.surface,
            title = { Text("Choose Contact", color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Multiple contacts match \"${disamb.query}\":", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(disamb.candidates, key = { "${it.id}_${it.phoneNumber}" }) { contact ->
                            V3SurfaceCard(
                                onClick = {
                                    viewModel.resolveContactDisambiguation(
                                        contact = contact,
                                        isSms = disamb.mode == "sms",
                                        bodyText = disamb.bodyText
                                    )
                                },
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (disamb.mode == "sms") Icons.Rounded.Person else Icons.Rounded.Call,
                                        contentDescription = null,
                                        tint = palette.accentCyan
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(contact.name, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(contact.phoneNumber, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissContactDisambiguation() }) {
                    Text("Cancel", color = palette.textSecondary)
                }
            }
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

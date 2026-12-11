package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Chat
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AiModelManagerScreen
import com.example.ui.screens.AvatarStudioScreen
import com.example.ui.screens.BrowserAssistantScreen
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.DeviceControlScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.PermissionOnboardingScreen
import com.example.ui.screens.SettingsPrivacyScreen
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.LocalJarvisTheme
import com.example.viewmodel.JarvisViewModel
import kotlinx.coroutines.launch

private data class JarvisSection(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val inPrimaryBottomBar: Boolean = false
)

private val jarvisSections = listOf(
    JarvisSection("home", "Home", Icons.Filled.Home, Icons.Outlined.Home, inPrimaryBottomBar = true),
    JarvisSection("chat", "AI Chat", Icons.Filled.Chat, Icons.Outlined.Chat, inPrimaryBottomBar = true),
    JarvisSection("vision", "Vision", Icons.Filled.Visibility, Icons.Outlined.Visibility, inPrimaryBottomBar = true),
    JarvisSection("voice", "Voice", Icons.Filled.Mic, Icons.Outlined.Mic, inPrimaryBottomBar = false),
    JarvisSection("avatar", "Female Avatar", Icons.Filled.Face, Icons.Outlined.Face, inPrimaryBottomBar = false),
    JarvisSection("coding", "Coding Studio", Icons.Filled.Code, Icons.Outlined.Code, inPrimaryBottomBar = true),
    JarvisSection("device", "Device Control", Icons.Filled.Tune, Icons.Outlined.Tune, inPrimaryBottomBar = true),
    JarvisSection("browser", "Browser", Icons.Filled.Language, Icons.Outlined.Language, inPrimaryBottomBar = false),
    JarvisSection("models", "AI Models", Icons.Filled.Memory, Icons.Outlined.Memory, inPrimaryBottomBar = false),
    JarvisSection("themes", "Theme Studio", Icons.Filled.Palette, Icons.Outlined.Palette, inPrimaryBottomBar = false),
    JarvisSection("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, inPrimaryBottomBar = false)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JarvisApp(
    viewModel: JarvisViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val theme = LocalJarvisTheme.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val fgVoiceState by viewModel.fgVoiceServiceState.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val keySummary by viewModel.apiKeySummary.collectAsStateWithLifecycle()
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
    val currentSectionTitle = when (currentRoute) {
        "permissions" -> "Permission Setup Center"
        else -> jarvisSections.firstOrNull { it.route == currentRoute }?.label ?: "JARVIS AI"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Real-time Animated Particle Engine + Theme Gradient Layer
        ParticleEngineCanvas(
            preset = ParticlePreset.fromId(userPrefs.particlePresetId),
            theme = theme,
            enabled = userPrefs.particleEnabled,
            quality = userPrefs.particleQuality,
            densityScale = userPrefs.particleDensity,
            speedScale = userPrefs.particleSpeed,
            audioLevel = maxOf(voiceState.liveLipSyncLevel, voiceState.rmsLevel),
            modifier = Modifier.fillMaxSize()
        )

        // First-launch Automatic Permission Setup Center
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
                        onContinueToApp = { viewModel.setOnboardingCompleted(true) }
                    )
                }
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = theme.bgBottom.copy(alpha = 0.96f)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 12.dp)
                        ) {
                            Text(
                                text = "JARVIS AI v2.0 ULTIMATE",
                                style = MaterialTheme.typography.titleMedium,
                                color = theme.primaryNeon,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                            )
                            HorizontalDivider(color = theme.primaryNeon.copy(alpha = 0.25f))
                            jarvisSections.forEach { sec ->
                                val selected = currentRoute == sec.route
                                NavigationDrawerItem(
                                    label = { Text(sec.label) },
                                    selected = selected,
                                    onClick = {
                                        scope.launch { drawerState.close() }
                                        navigateToRoute(sec.route)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) sec.selectedIcon else sec.unselectedIcon,
                                            contentDescription = sec.label
                                        )
                                    },
                                    colors = NavigationDrawerItemDefaults.colors(
                                        selectedContainerColor = theme.primaryNeon.copy(alpha = 0.16f),
                                        selectedIconColor = theme.primaryNeon,
                                        selectedTextColor = theme.primaryNeon,
                                        unselectedContainerColor = Color.Transparent
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                            }
                            HorizontalDivider(
                                color = theme.primaryNeon.copy(alpha = 0.25f),
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                            NavigationDrawerItem(
                                label = { Text("Permission Center") },
                                selected = currentRoute == "permissions",
                                onClick = {
                                    scope.launch { drawerState.close() }
                                    navigateToRoute("permissions")
                                },
                                icon = { Icon(Icons.Filled.Security, contentDescription = "Permission Center") },
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = theme.primaryNeon.copy(alpha = 0.16f),
                                    unselectedContainerColor = Color.Transparent
                                ),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWide = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                title = {
                                    Row {
                                        Text(
                                            text = currentSectionTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                },
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("nav_drawer_btn")
                                    ) {
                                        Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu", tint = theme.primaryNeon)
                                    }
                                },
                                actions = {
                                    IconButton(
                                        onClick = { navigateToRoute("permissions") },
                                        modifier = Modifier.testTag("topbar_permissions_btn")
                                    ) {
                                        Icon(Icons.Filled.Security, contentDescription = "Permission Center", tint = theme.primaryNeon)
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = theme.bgTop.copy(alpha = 0.72f),
                                    titleContentColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        },
                        bottomBar = {
                            if (!isWide) {
                                NavigationBar(containerColor = theme.bgTop.copy(alpha = 0.88f)) {
                                    jarvisSections.filter { it.inPrimaryBottomBar }.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateToRoute(tab.route) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label, maxLines = 1) },
                                            modifier = Modifier.testTag("nav_tab_${tab.route}")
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
                        ) {
                            if (isWide) {
                                NavigationRail(
                                    containerColor = theme.bgTop.copy(alpha = 0.86f),
                                    modifier = Modifier.fillMaxHeight()
                                ) {
                                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                        jarvisSections.forEach { tab ->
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
                                            coreState = aiState.coreState,
                                            avatarConfig = userPrefs.avatarConfig,
                                            activeThemeId = userPrefs.themeId,
                                            activeAiLabel = viewModel.activeModelDisplayLabel(),
                                            recentMessages = chatMessages,
                                            onCommandChanged = viewModel::updateCommandInput,
                                            onSubmitCommand = { viewModel.handleUnifiedUserInput(it) },
                                            onToggleVoice = handleToggleVoice,
                                            onSelectThemeQuick = { id ->
                                                val t = com.example.ui.theme.JarvisThemeCatalog.findById(id)
                                                viewModel.selectTheme(id, t.defaultParticlePresetId)
                                            },
                                            onNavigateRoute = { navigateToRoute(it) },
                                            onAvatarTapped = viewModel::greetOnAvatarTap
                                        )
                                    }

                                    composable("chat") {
                                        AiChatScreen(
                                            messages = chatMessages,
                                            streamingText = aiState.streamingChatText,
                                            isStreaming = aiState.isStreamingChat,
                                            personality = userPrefs.personality,
                                            language = userPrefs.language,
                                            activeModelLabel = viewModel.activeModelDisplayLabel(),
                                            voiceState = voiceState,
                                            onSelectPersonality = viewModel::setPersonality,
                                            onSelectLanguage = viewModel::setLanguage,
                                            onSendMessage = viewModel::sendChatMessage,
                                            onToggleVoice = handleToggleVoice,
                                            onClearConversation = viewModel::clearChatMemory
                                        )
                                    }

                                    composable("vision") {
                                        VisionScreen(
                                            visionAnswer = aiState.visionAnswer,
                                            isAnalyzing = aiState.isAnalyzingVision,
                                            activeModelLabel = viewModel.activeModelDisplayLabel(),
                                            onAnalyzeImage = viewModel::analyzeVisionInput
                                        )
                                    }

                                    composable("voice") {
                                        VoiceAssistantScreen(
                                            voiceState = voiceState,
                                            fgServiceState = fgVoiceState,
                                            onToggleListening = handleToggleVoice,
                                            onContinuousModeChanged = viewModel::setContinuousVoiceMode,
                                            onUpdateVoiceSettings = viewModel::updateVoiceSettings,
                                            onPreviewVoice = viewModel::previewVoice,
                                            onPauseOrStopSpeech = viewModel::pauseOrStopSpeech,
                                            onReplaySpeech = viewModel::replaySpeech,
                                            onRefreshVoices = viewModel::refreshVoices,
                                            onStartForegroundService = viewModel::startForegroundVoiceService,
                                            onStopForegroundService = viewModel::stopForegroundVoiceService,
                                            onSubmitTranscript = { viewModel.handleUnifiedUserInput(it) }
                                        )
                                    }

                                    composable("avatar") {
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
                                        BrowserAssistantScreen(
                                            aiPageSummary = aiState.browserSummary,
                                            isAnalyzingPage = aiState.isAnalyzingBrowser,
                                            onSummarizePage = viewModel::summarizeBrowserPage
                                        )
                                    }

                                    composable("models") {
                                        AiModelManagerScreen(
                                            prefs = userPrefs,
                                            keySummary = keySummary,
                                            geminiTestResult = aiState.geminiTestResult,
                                            openRouterTestResult = aiState.openRouterTestResult,
                                            isTestingKey = aiState.isTestingKey,
                                            lastLatencyMs = aiState.lastLatencyMs,
                                            onSaveGeminiKey = viewModel::saveGeminiKey,
                                            onSaveOpenRouterKey = viewModel::saveOpenRouterKey,
                                            onTestGeminiKey = viewModel::testGeminiKey,
                                            onTestOpenRouterKey = viewModel::testOpenRouterKey,
                                            onUpdateAiConfig = viewModel::updateAiConfig
                                        )
                                    }

                                    composable("themes") {
                                        ThemeStudioScreen(
                                            prefs = userPrefs,
                                            onSelectTheme = viewModel::selectTheme,
                                            onSetScheduleMode = viewModel::setThemeScheduleMode,
                                            onSaveCustomTheme = viewModel::saveCustomTheme,
                                            onUpdateParticleSettings = viewModel::updateParticleSettings
                                        )
                                    }

                                    composable("settings") {
                                        SettingsPrivacyScreen(
                                            prefs = userPrefs,
                                            telemetry = uiState.telemetry,
                                            keySummary = keySummary,
                                            chatMessageCount = chatMessages.size,
                                            actionLogCount = recentLogs.size,
                                            buildMemoryExportJson = viewModel::buildMemoryExportJson,
                                            onToggleVoiceResponses = viewModel::setVoiceResponsesEnabled,
                                            onToggleConfirmSensitive = viewModel::setConfirmSensitiveActions,
                                            onToggleSaveHistory = viewModel::setSaveChatHistory,
                                            onToggleStrictPrivacy = viewModel::setStrictPrivacyMode,
                                            onOpenPermissionCenter = { navigateToRoute("permissions") },
                                            onOpenSystemSettings = viewModel::openSystemSettings,
                                            onNavigateRoute = { navigateToRoute(it) },
                                            onClearChatMemory = viewModel::clearChatMemory,
                                            onClearActionLogs = viewModel::clearActionLogs,
                                            onWipeApiKeys = viewModel::wipeApiKeys,
                                            onResetAllSettings = viewModel::resetAllPreferences
                                        )
                                    }

                                    composable("permissions") {
                                        PermissionOnboardingScreen(
                                            telemetry = uiState.telemetry,
                                            isFirstLaunchOnboarding = false,
                                            onRefreshTelemetry = viewModel::refreshSystemSnapshot,
                                            onOpenSettingsAction = viewModel::openSystemSettings,
                                            onContinueToApp = { navigateToRoute("home") }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirmation Gate for sensitive device actions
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

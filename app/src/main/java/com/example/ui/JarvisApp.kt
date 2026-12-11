package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.components.hudGridBackground
import com.example.ui.screens.AppsAndCommsScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.HudDashboardScreen
import com.example.ui.screens.SystemServicesScreen
import com.example.ui.theme.HudCyan
import com.example.ui.theme.HudDeepSlate
import com.example.viewmodel.JarvisViewModel

private const val ROUTE_HUD = "hud"
private const val ROUTE_CONTROLS = "controls"
private const val ROUTE_APPS_COMMS = "apps_comms"
private const val ROUTE_SYSTEM = "system"

private data class JarvisTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val jarvisTabs = listOf(
    JarvisTab(ROUTE_HUD, R.string.nav_hud, Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    JarvisTab(ROUTE_CONTROLS, R.string.nav_controls, Icons.Filled.Tune, Icons.Outlined.Tune),
    JarvisTab(ROUTE_APPS_COMMS, R.string.nav_apps, Icons.Filled.Apps, Icons.Outlined.Apps),
    JarvisTab(ROUTE_SYSTEM, R.string.nav_system, Icons.Filled.Security, Icons.Outlined.Security)
)

@Composable
fun JarvisApp(
    viewModel: JarvisViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()
    val notifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()

    // Refresh permissions & telemetry whenever user returns from System Settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshSystemSnapshot()
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemSnapshot()
        if (granted) {
            viewModel.startVoiceListening()
        }
    }

    val genericPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshSystemSnapshot()
        if (granted) {
            viewModel.loadContacts()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_HUD

    val handleToggleVoice = {
        if (speechState.isListening) {
            viewModel.stopVoiceListening()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                viewModel.startVoiceListening()
            } else {
                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(uiState.lastOutcome) {
        val outcome = uiState.lastOutcome ?: return@LaunchedEffect
        snackbarHostState.showSnackbar("${outcome.title}: ${outcome.detail}")
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .hudGridBackground()
    ) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(containerColor = HudDeepSlate.copy(alpha = 0.96f)) {
                        jarvisTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val label = stringResource(id = tab.labelRes)
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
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
                        containerColor = HudDeepSlate.copy(alpha = 0.96f),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        jarvisTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            val label = stringResource(id = tab.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                        tint = if (selected) HudCyan else Color.Unspecified
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HUD
                    ) {
                        composable(ROUTE_HUD) {
                            HudDashboardScreen(
                                state = uiState,
                                speechState = speechState,
                                recentLogs = recentLogs,
                                onCommandInputChanged = viewModel::updateCommandInput,
                                onSubmitCommand = { viewModel.submitCommand(it) },
                                onToggleVoice = handleToggleVoice,
                                onRefreshTelemetry = viewModel::refreshSystemSnapshot,
                                onOpenFallbackSettings = viewModel::openSystemSettings,
                                onClearLogs = viewModel::clearActionLogs,
                                onNavigateToControls = {
                                    navController.navigate(ROUTE_CONTROLS) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }

                        composable(ROUTE_CONTROLS) {
                            ControlsScreen(
                                telemetry = uiState.telemetry,
                                onExecuteAction = { viewModel.executeManualAction(it) },
                                onSetBrightness = viewModel::setBrightnessPercent,
                                onSetAutoBrightness = viewModel::setAutoBrightness,
                                onSetScreenTimeout = viewModel::setScreenTimeout,
                                onSetAutoRotation = viewModel::setAutoRotation,
                                onSetVolume = viewModel::setStreamVolume,
                                onToggleFlashlight = viewModel::toggleFlashlight,
                                onToggleDnd = viewModel::requestToggleDnd,
                                onOpenSystemSettings = viewModel::openSystemSettings
                            )
                        }

                        composable(ROUTE_APPS_COMMS) {
                            AppsAndCommsScreen(
                                state = uiState,
                                notifications = notifications,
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
                                onExecuteAction = { viewModel.executeManualAction(it) },
                                onOpenSystemSettings = viewModel::openSystemSettings
                            )
                        }

                        composable(ROUTE_SYSTEM) {
                            SystemServicesScreen(
                                state = uiState,
                                userPrefs = userPrefs,
                                onRequestRuntimePermission = { perm -> genericPermLauncher.launch(perm) },
                                onOpenSystemSettings = viewModel::openSystemSettings,
                                onPerformAccessibilityAction = viewModel::performAccessibilityGlobalAction,
                                onToggleVoiceResponses = viewModel::setVoiceResponsesEnabled,
                                onToggleConfirmSensitive = viewModel::setConfirmSensitiveActions
                            )
                        }
                    }
                }
            }
        }
    }

    // Confirmation Gate for sensitive device actions (calls, SMS, DND)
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

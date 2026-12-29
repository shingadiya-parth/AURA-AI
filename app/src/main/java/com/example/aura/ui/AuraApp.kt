package com.example.aura.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.composables.icons.lucide.R as LucideR
import com.example.aura.ui.screens.ActiveTaskMonitorScreen
import com.example.aura.ui.screens.AiChatScreen
import com.example.aura.ui.screens.AiSettingsScreen
import com.example.aura.ui.screens.ConnectedAppsScreen
import com.example.aura.ui.screens.HomeDashboardScreen
import com.example.aura.ui.screens.OnboardingScreen
import com.example.aura.ui.screens.PermissionsScreen
import com.example.aura.ui.screens.PrivacySecurityScreen
import com.example.aura.ui.screens.SplashScreen
import com.example.aura.ui.screens.TaskHistoryScreen
import com.example.aura.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.AuraThemeTokens

private data class NavTab(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int
)

private val primaryTabs = listOf(
    NavTab(AuraRoutes.HOME, "Home", LucideR.drawable.lucide_ic_house),
    NavTab(AuraRoutes.HISTORY, "Activity", LucideR.drawable.lucide_ic_activity),
    NavTab(AuraRoutes.APPS, "Apps", LucideR.drawable.lucide_ic_layout_grid),
    NavTab(AuraRoutes.SETTINGS, "Settings", LucideR.drawable.lucide_ic_settings)
)

@Composable
fun AuraApp(
    viewModel: AuraViewModel,
    initialRoute: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val aura = AuraThemeTokens.colors
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AuraRoutes.SPLASH
    val showPrimaryNav = currentRoute in AuraRoutes.bottomNavRoutes

    val snackbarHostState = remember { SnackbarHostState() }
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val pendingUiRoute by viewModel.pendingUiRoute.collectAsStateWithLifecycle()

    val activeTask by viewModel.activeTask.collectAsStateWithLifecycle()
    val monitoredTask by viewModel.monitoredTask.collectAsStateWithLifecycle()
    val monitoredSteps by viewModel.monitoredSteps.collectAsStateWithLifecycle()
    val monitoredLogs by viewModel.monitoredLogs.collectAsStateWithLifecycle()
    val allTasks by viewModel.allTasks.collectAsStateWithLifecycle()
    val notes by viewModel.researchNotes.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val apps by viewModel.connectedApps.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val chatAiState by viewModel.chatAiState.collectAsStateWithLifecycle()
    val screenAnalysisState by viewModel.screenAnalysisState.collectAsStateWithLifecycle()
    val securityEvents by viewModel.securityEvents.collectAsStateWithLifecycle()
    val isFloatingRunning by viewModel.isFloatingRunning.collectAsStateWithLifecycle()
    val isWakeListening by viewModel.isWakeListening.collectAsStateWithLifecycle()
    val wakeStatusText by viewModel.wakeStatusText.collectAsStateWithLifecycle()
    val isAccessibilityConnected by viewModel.isAccessibilityConnected.collectAsStateWithLifecycle()
    val isScreenCaptureActive by viewModel.isScreenCaptureActive.collectAsStateWithLifecycle()
    val isListening by viewModel.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val voiceOrbState by viewModel.voiceOrbState.collectAsStateWithLifecycle()
    val voiceSubtitle by viewModel.voiceSubtitle.collectAsStateWithLifecycle()
    val detectedLanguageLabel by viewModel.detectedLanguageLabel.collectAsStateWithLifecycle()
    val voiceEchoError by viewModel.voiceEchoError.collectAsStateWithLifecycle()
    val indianVoiceStatus by viewModel.indianVoiceStatus.collectAsStateWithLifecycle()
    val hasEncryptedApiKey by viewModel.hasEncryptedApiKey.collectAsStateWithLifecycle()
    val maskedApiKey by viewModel.maskedApiKey.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()

    LaunchedEffect(bannerMessage) {
        bannerMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(initialRoute) {
        val target = initialRoute?.takeIf { it in AuraRoutes.allRoutes }
        if (target != null) {
            if (target in AuraRoutes.bottomNavRoutes) {
                navController.navigate(target) {
                    popUpTo(AuraRoutes.HOME) { saveState = true }
                    restoreState = true
                    launchSingleTop = true
                }
            } else if (target == AuraRoutes.SPLASH || target == AuraRoutes.ONBOARDING) {
                navController.navigate(target) {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            } else if (navController.currentDestination?.route != target) {
                navController.navigate(target) {
                    popUpTo(AuraRoutes.HOME) { saveState = false }
                    launchSingleTop = true
                }
            }
            onDeepLinkConsumed()
        } else if (!initialRoute.isNullOrBlank()) {
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(pendingUiRoute) {
        val target = viewModel.consumePendingRoute()
        if (!target.isNullOrBlank()) {
            navController.navigate(target) { launchSingleTop = true }
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            if (route in AuraRoutes.bottomNavRoutes) {
                popUpTo(AuraRoutes.HOME) { saveState = true }
                restoreState = true
            }
            launchSingleTop = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(aura.background)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = aura.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showPrimaryNav && !useRail) {
                    AuraBottomDock(
                        currentRoute = currentRoute,
                        onSelect = ::navigateTopLevel
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showPrimaryNav && useRail) {
                    NavigationRail(containerColor = aura.card) {
                        primaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(tab.route) },
                                modifier = Modifier.testTag("rail_${tab.route}"),
                                icon = {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = aura.accentEnd,
                                    selectedTextColor = aura.accentEnd,
                                    indicatorColor = aura.accentStart.copy(alpha = 0.2f),
                                    unselectedIconColor = aura.textSecondary,
                                    unselectedTextColor = aura.textSecondary
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = when {
                            initialRoute in AuraRoutes.bottomNavRoutes -> initialRoute!!
                            initialRoute != null && initialRoute in AuraRoutes.allRoutes &&
                                initialRoute != AuraRoutes.SPLASH && initialRoute != AuraRoutes.ONBOARDING -> AuraRoutes.HOME
                            else -> AuraRoutes.SPLASH
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        enterTransition = { fadeIn(tween(240)) + slideInHorizontally { it / 16 } },
                        exitTransition = { fadeOut(tween(180)) + slideOutHorizontally { -it / 16 } },
                        popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally { -it / 16 } },
                        popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally { it / 16 } }
                    ) {
                        composable(AuraRoutes.SPLASH) {
                            SplashScreen(
                                onFinished = {
                                    val dest = if (settings.onboardingCompleted) AuraRoutes.HOME else AuraRoutes.ONBOARDING
                                    navController.navigate(dest) {
                                        popUpTo(AuraRoutes.SPLASH) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.ONBOARDING) {
                            OnboardingScreen(
                                permissions = permissions,
                                permissionManager = viewModel.container.permissionManager,
                                onRefreshPermissions = viewModel::refreshPermissions,
                                onComplete = {
                                    viewModel.setOnboardingCompleted(true)
                                    navController.navigate(AuraRoutes.HOME) {
                                        popUpTo(AuraRoutes.ONBOARDING) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.HOME) {
                            HomeDashboardScreen(
                                ownerName = settings.ownerName,
                                activeReplyLanguage = settings.activeReplyLanguage,
                                activeTask = activeTask,
                                latestTask = allTasks.firstOrNull(),
                                permissions = permissions,
                                isFloatingRunning = isFloatingRunning,
                                isWakeListening = isWakeListening,
                                isVoiceListening = isListening,
                                isVoiceSpeaking = isSpeaking,
                                voiceOrbState = voiceOrbState,
                                detectedLanguageLabel = detectedLanguageLabel,
                                rmsLevel = rmsLevel,
                                liveTranscript = voiceSubtitle.ifBlank { partialTranscript },
                                isAccessibilityConnected = isAccessibilityConnected,
                                onOrbTap = { viewModel.startVoiceEchoSession(useGeminiAudio = false) },
                                onGeminiAudioTap = { viewModel.startVoiceEchoSession(useGeminiAudio = true) },
                                onStopVoice = viewModel::stopAuraImmediately,
                                onToggleWakeWord = viewModel::toggleWakeWordService,
                                onToggleFloating = viewModel::toggleFloatingAssistant,
                                onSubmitCommand = { cmd ->
                                    viewModel.startAutonomousTask(cmd) {
                                        navController.navigate(AuraRoutes.MONITOR) { launchSingleTop = true }
                                    }
                                },
                                onNavigate = { route ->
                                    if (route in AuraRoutes.bottomNavRoutes) navigateTopLevel(route)
                                    else navController.navigate(route) { launchSingleTop = true }
                                },
                                onOpenTask = { id ->
                                    viewModel.selectTask(id)
                                    navController.navigate(AuraRoutes.MONITOR) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(AuraRoutes.HISTORY) {
                            TaskHistoryScreen(
                                tasks = allTasks,
                                notes = notes,
                                securityEvents = securityEvents,
                                onOpenTask = { id ->
                                    viewModel.selectTask(id)
                                    navController.navigate(AuraRoutes.MONITOR) { launchSingleTop = true }
                                },
                                onDeleteTask = viewModel::deleteTask,
                                onDeleteNote = viewModel::deleteNote,
                                onClearAll = viewModel::clearAllHistory,
                                onClearSecurityEvents = viewModel::clearSecurityEvents
                            )
                        }

                        composable(AuraRoutes.APPS) {
                            ConnectedAppsScreen(
                                apps = apps,
                                customBlockedPackages = settings.customBlockedPackages,
                                allowedAgentPackages = settings.allowedAgentPackages,
                                onToggleAppAllowed = viewModel::setAppAllowed,
                                onLaunchApp = viewModel::launchConnectedApp,
                                onRefresh = viewModel::refreshConnectedApps
                            )
                        }

                        composable(AuraRoutes.SETTINGS) {
                            AiSettingsScreen(
                                settings = settings,
                                isWakeListening = isWakeListening,
                                wakeStatusText = wakeStatusText,
                                indianVoiceStatus = indianVoiceStatus,
                                hasEncryptedApiKey = hasEncryptedApiKey,
                                maskedApiKey = maskedApiKey,
                                onRefreshVoices = viewModel::refreshIndianVoices,
                                onTestVoice = viewModel::testIndianVoice,
                                onSaveApiKey = viewModel::saveEncryptedApiKey,
                                onClearApiKey = viewModel::clearEncryptedApiKey,
                                onSetOwnerName = viewModel::setOwnerName,
                                onSetGujaratiReply = viewModel::setGujaratiReplyEnabled,
                                onSetHindiReply = viewModel::setHindiReplyEnabled,
                                onSetDarkTheme = viewModel::setDarkThemeEnabled,
                                onSetAccentId = viewModel::setAccentId,
                                onToggleWakeWord = viewModel::toggleWakeWordService,
                                onSetWakeSensitivity = viewModel::setWakeWordSensitivity,
                                onSetMaxDuration = viewModel::setMaxSessionMinutes,
                                onSetAutoSpeak = viewModel::setAutoSpeak,
                                onSetRequireMsgConfirm = viewModel::setRequireMessageConfirmation,
                                onSetVerifyEveryStep = viewModel::setVerifyAfterEveryStep,
                                onScheduleTask = viewModel::scheduleDeferredTask,
                                onClearHistory = viewModel::clearAllHistory,
                                onOpenPermissions = { navController.navigate(AuraRoutes.PERMISSIONS) { launchSingleTop = true } },
                                onOpenSecurity = { navController.navigate(AuraRoutes.SECURITY) { launchSingleTop = true } },
                                onReplayOnboarding = {
                                    viewModel.setOnboardingCompleted(false)
                                    navController.navigate(AuraRoutes.ONBOARDING) { launchSingleTop = true }
                                }
                            )
                        }

                        composable(AuraRoutes.CHAT) {
                            AiChatScreen(
                                messages = chatMessages,
                                chatAiState = chatAiState,
                                screenAnalysisState = screenAnalysisState,
                                onSendMessage = { viewModel.sendChatMessage(it) },
                                onRunAsTask = { instruction ->
                                    viewModel.startAutonomousTask(instruction) {
                                        navController.navigate(AuraRoutes.MONITOR) { launchSingleTop = true }
                                    }
                                },
                                onInspectScreen = { viewModel.inspectCurrentScreen() },
                                onClearChat = viewModel::clearChatHistory
                            )
                        }

                        composable(AuraRoutes.VOICE) {
                            VoiceAssistantScreen(
                                isListening = isListening,
                                isSpeaking = isSpeaking,
                                orbState = voiceOrbState,
                                detectedLanguageLabel = detectedLanguageLabel,
                                rmsLevel = rmsLevel,
                                transcript = voiceSubtitle.ifBlank { partialTranscript },
                                voiceError = voiceEchoError ?: voiceError,
                                onStartListening = { viewModel.startVoiceEchoSession(useGeminiAudio = false) },
                                onStartGeminiAudio = { viewModel.startVoiceEchoSession(useGeminiAudio = true) },
                                onStopImmediately = viewModel::stopAuraImmediately
                            )
                        }

                        composable(AuraRoutes.MONITOR) {
                            ActiveTaskMonitorScreen(
                                task = monitoredTask,
                                steps = monitoredSteps,
                                logs = monitoredLogs,
                                onPause = viewModel::pauseTask,
                                onResume = viewModel::resumeTask,
                                onRetry = viewModel::retryTask,
                                onEmergencyStop = viewModel::emergencyStopTask,
                                onApproveStep = viewModel::approveWaitingStep,
                                onStartQuickTask = { navigateTopLevel(AuraRoutes.HOME) }
                            )
                        }

                        composable(AuraRoutes.PERMISSIONS) {
                            PermissionsScreen(
                                permissions = permissions,
                                permissionManager = viewModel.container.permissionManager,
                                isScreenCaptureActive = isScreenCaptureActive,
                                onRefresh = viewModel::refreshPermissions,
                                onScreenCaptureGranted = viewModel::startScreenCapture,
                                onStopScreenCapture = viewModel::stopScreenCapture,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AuraRoutes.SECURITY) {
                            PrivacySecurityScreen(
                                permanentBlockedPackages = viewModel.container.securityManager.permanentBlockedPackages,
                                customBlockedPackages = settings.customBlockedPackages,
                                securityEvents = securityEvents,
                                onAddCustomPackage = viewModel::addCustomBlockedPackage,
                                onRemoveCustomPackage = viewModel::removeCustomBlockedPackage,
                                onTestFinancialBlock = viewModel::testFinancialBlock,
                                onClearEvents = viewModel::clearSecurityEvents,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuraBottomDock(
    currentRoute: String,
    onSelect: (String) -> Unit
) {
    val aura = AuraThemeTokens.colors
    val haptics = LocalHapticFeedback.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(30.dp),
            color = aura.glass,
            border = BorderStroke(1.dp, aura.subtleBorderGradient),
            shadowElevation = if (aura.isDark) 10.dp else 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                primaryTabs.forEach { tab ->
                    val selected = currentRoute == tab.route
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                if (selected) aura.primaryGradient
                                else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                            )
                    ) {
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(tab.route)
                            },
                            modifier = Modifier.testTag("nav_${tab.route}"),
                            color = Color.Transparent,
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = if (selected) 15.dp else 13.dp,
                                    vertical = 11.dp
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = tab.label,
                                    tint = if (selected) Color.White else aura.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                if (selected) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                        maxLines = 1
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

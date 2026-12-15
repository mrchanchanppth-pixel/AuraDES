package com.aurades.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.MainNavigationPolicy
import com.aurades.app.data.MainTab
import com.aurades.app.data.PermissionGateLogic
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.ui.components.IosFloatingTabSwitcher
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import com.aurades.app.ui.screens.AppSettingsScreen
import com.aurades.app.ui.screens.AudioDiagnosticsScreen
import com.aurades.app.ui.screens.AuraSplashScreen
import com.aurades.app.ui.screens.BalanceAndCleanerScreen
import com.aurades.app.ui.screens.BrowserScreen
import com.aurades.app.ui.screens.ConnectedScreen
import com.aurades.app.ui.screens.CorePermissionChecker
import com.aurades.app.ui.screens.FocusSoundsScreen
import com.aurades.app.ui.screens.ForceUpdateDialog
import com.aurades.app.ui.screens.LanguageScreen
import com.aurades.app.ui.screens.MicrophoneBoostScreen
import com.aurades.app.ui.screens.OnboardingScreen
import com.aurades.app.ui.screens.SafeVolumeScreen
import com.aurades.app.ui.screens.ScanningScreen
import com.aurades.app.ui.screens.SleepTimerScreen
import com.aurades.app.ui.screens.SubBassScreen
import com.aurades.app.ui.screens.SurroundWidthScreen
import com.aurades.app.ui.screens.VocalClarityScreen
import com.aurades.app.ui.theme.AuraPodTheme
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.viewmodel.AuraPodViewModel

object AuraRoutes {
    const val ONBOARDING = "onboarding"
    const val SCANNING = "scanning"
    const val CONNECTED = "connected"
    const val SETTINGS_PATTERN = "settings/{source}"
    const val SETTINGS_FROM_HOME = "settings/home"
    const val SETTINGS_FROM_DEVICE = "settings/device"
    const val LANGUAGE = "settings_language"
    const val AUDIO_DIAGNOSTICS = "settings_audio_diagnostics"
    const val TUNING_SUB_BASS = "tuning_sub_bass"
    const val TUNING_SURROUND = "tuning_surround"
    const val TUNING_VOCAL = "tuning_vocal"
    const val TUNING_MIC_BOOST = "tuning_mic_boost"
    const val UTILITY_SAFE_VOLUME = "utility_safe_volume"
    const val UTILITY_SLEEP_TIMER = "utility_sleep_timer"
    const val UTILITY_FOCUS_SOUNDS = "utility_focus_sounds"
    const val UTILITY_BALANCE_CLEANER = "utility_balance_cleaner"
}

@Composable
fun AuraPodApp(viewModel: AuraPodViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val browserClearCacheToken by viewModel.browserClearCacheToken.collectAsStateWithLifecycle()
    val strings = stringsForLanguage(uiState.language)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var askedNotificationPermission by remember { mutableStateOf(false) }
    var splashAnimationDone by remember { mutableStateOf(false) }
    var coreBtGranted by remember { mutableStateOf(CorePermissionChecker.hasBluetoothPermissions(context)) }
    var coreNotifGranted by remember { mutableStateOf(CorePermissionChecker.hasNotificationPermission(context)) }
    var coreBatteryUnrestricted by remember { mutableStateOf(CorePermissionChecker.isBatteryUnrestricted(context)) }

    // Back-navigation loop guard & floating AuraPod | Browser switcher state
    var userNavigatedBack by remember { mutableStateOf(false) }
    var selectedMainTab by remember { mutableStateOf(MainTab.AURAPOD) }
    var browserEverOpened by remember { mutableStateOf(false) }
    var isBrowserFullscreen by remember { mutableStateOf(false) }

    fun refreshCoreOsGrants() {
        coreBtGranted = CorePermissionChecker.hasBluetoothPermissions(context)
        coreNotifGranted = CorePermissionChecker.hasNotificationPermission(context)
        coreBatteryUnrestricted = CorePermissionChecker.isBatteryUnrestricted(context)
    }

    // Live OS-verified permission check on every app resume (auto-locks if revoked in Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshCoreOsGrants()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshCoreOsGrants()
        viewModel.onRuntimePermissionsUpdated()
    }

    // On-demand RECORD_AUDIO permission requested strictly when user toggles Sidetone ON
    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setSidetoneEnabled(granted)
    }

    fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !askedNotificationPermission &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            askedNotificationPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val needsPermissionGate = PermissionGateLogic.shouldShowPermissionGate(
        onboardingCompleted = uiState.onboardingCompleted,
        bluetoothGranted = coreBtGranted,
        notificationsGranted = coreNotifGranted,
        batteryUnrestricted = coreBatteryUnrestricted
    )

    AuraPodTheme(accentColorOption = uiState.accentColor) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IosColors.PureBlack)
            ) {
                if (uiState.isLoaded) {
                    var wasBluetoothConnected by remember { mutableStateOf(uiState.isRealBluetoothConnected) }
                    val navController = rememberNavController()
                    val currentBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentRoute = currentBackStackEntry?.destination?.route
                    val startDestination = when {
                        needsPermissionGate -> AuraRoutes.ONBOARDING
                        uiState.isRealBluetoothConnected -> AuraRoutes.CONNECTED
                        else -> AuraRoutes.SCANNING
                    }

                    // Strict OS Permission Gate + Loop-Free Bluetooth Connection Gate
                    LaunchedEffect(
                        currentRoute,
                        needsPermissionGate,
                        uiState.isRealBluetoothConnected,
                        userNavigatedBack
                    ) {
                        val updatedNavBack = MainNavigationPolicy.nextUserNavigatedBackFlag(
                            wasConnected = wasBluetoothConnected,
                            isConnectedNow = uiState.isRealBluetoothConnected,
                            currentFlag = userNavigatedBack
                        )
                        wasBluetoothConnected = uiState.isRealBluetoothConnected
                        if (updatedNavBack != userNavigatedBack) {
                            userNavigatedBack = updatedNavBack
                        }

                        if (currentRoute == null) return@LaunchedEffect

                        if (needsPermissionGate) {
                            selectedMainTab = MainTab.AURAPOD
                            isBrowserFullscreen = false
                            if (currentRoute != AuraRoutes.ONBOARDING) {
                                navController.navigate(AuraRoutes.ONBOARDING) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                            return@LaunchedEffect
                        }

                        if (MainNavigationPolicy.shouldAutoOpenConnected(
                                isBluetoothConnected = uiState.isRealBluetoothConnected,
                                userNavigatedBack = updatedNavBack,
                                currentRoute = currentRoute,
                                scanningRoute = AuraRoutes.SCANNING
                            )
                        ) {
                            navController.navigate(AuraRoutes.CONNECTED) {
                                popUpTo(AuraRoutes.SCANNING) { inclusive = true }
                                launchSingleTop = true
                            }
                        } else if (MainNavigationPolicy.shouldForceReturnToScanningOnDisconnect(
                                isBluetoothConnected = uiState.isRealBluetoothConnected,
                                currentRoute = currentRoute,
                                connectedRoute = AuraRoutes.CONNECTED
                            )
                        ) {
                            navController.navigate(AuraRoutes.SCANNING) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }

                    val iosPushSpec = spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 380f
                    )

                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = {
                            slideInHorizontally(animationSpec = iosPushSpec) { fullWidth -> fullWidth }
                        },
                        exitTransition = {
                            slideOutHorizontally(animationSpec = iosPushSpec) { fullWidth -> -(fullWidth * 0.28f).toInt() } +
                                fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow), targetAlpha = 0.72f)
                        },
                        popEnterTransition = {
                            slideInHorizontally(animationSpec = iosPushSpec) { fullWidth -> -(fullWidth * 0.28f).toInt() } +
                                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow), initialAlpha = 0.72f)
                        },
                        popExitTransition = {
                            slideOutHorizontally(animationSpec = iosPushSpec) { fullWidth -> fullWidth }
                        }
                    ) {
                        composable(AuraRoutes.ONBOARDING) {
                            OnboardingScreen(
                                onPermissionsUpdated = {
                                    refreshCoreOsGrants()
                                    viewModel.onRuntimePermissionsUpdated()
                                },
                                onContinue = {
                                    refreshCoreOsGrants()
                                    if (!CorePermissionChecker.areAllCorePermissionsGranted(context)) {
                                        return@OnboardingScreen
                                    }
                                    viewModel.markBatteryOptimizationPrompted()
                                    viewModel.completeOnboarding {
                                        val nextRoute = if (uiState.isRealBluetoothConnected) {
                                            AuraRoutes.CONNECTED
                                        } else {
                                            AuraRoutes.SCANNING
                                        }
                                        navController.navigate(nextRoute) {
                                            popUpTo(AuraRoutes.ONBOARDING) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.SCANNING) {
                            BackHandler(enabled = selectedMainTab == MainTab.AURAPOD) {
                                context.findHostActivity()?.moveTaskToBack(true)
                            }
                            ScanningScreen(
                                uiState = uiState,
                                onOpenSettings = {
                                    navController.navigate(AuraRoutes.SETTINGS_FROM_HOME) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSoundControls = {
                                    if (uiState.isRealBluetoothConnected) {
                                        userNavigatedBack = false
                                        navController.navigate(AuraRoutes.CONNECTED) {
                                            popUpTo(AuraRoutes.SCANNING) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onOpenBluetoothSettings = viewModel::openBluetoothSettings,
                                onForgetDevice = {
                                    userNavigatedBack = false
                                    viewModel.forgetDevice {
                                        // State update immediately transitions Device Overview to scanning radar
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.CONNECTED) {
                            val navigateBackToOverview: () -> Unit = {
                                userNavigatedBack = true
                                navController.navigate(AuraRoutes.SCANNING) {
                                    popUpTo(AuraRoutes.CONNECTED) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                            BackHandler(enabled = selectedMainTab == MainTab.AURAPOD) {
                                navigateBackToOverview()
                            }
                            ConnectedScreen(
                                uiState = uiState,
                                onBackToDevices = navigateBackToOverview,
                                onOpenSettings = {
                                    navController.navigate(AuraRoutes.SETTINGS_FROM_DEVICE) {
                                        launchSingleTop = true
                                    }
                                },
                                onSelectSoundMode = viewModel::selectSoundMode,
                                onOpenSubBass = {
                                    navController.navigate(AuraRoutes.TUNING_SUB_BASS) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSurround = {
                                    navController.navigate(AuraRoutes.TUNING_SURROUND) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenVocal = {
                                    navController.navigate(AuraRoutes.TUNING_VOCAL) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenMicBoost = {
                                    navController.navigate(AuraRoutes.TUNING_MIC_BOOST) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSafeVolume = {
                                    navController.navigate(AuraRoutes.UTILITY_SAFE_VOLUME) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenSleepTimer = {
                                    navController.navigate(AuraRoutes.UTILITY_SLEEP_TIMER) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenFocusSounds = {
                                    navController.navigate(AuraRoutes.UTILITY_FOCUS_SOUNDS) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenBalanceCleaner = {
                                    navController.navigate(AuraRoutes.UTILITY_BALANCE_CLEANER) {
                                        launchSingleTop = true
                                    }
                                },
                                onRenameDevice = viewModel::renameDevice,
                                onToggleAutoConnect = viewModel::setAutoConnect,
                                onForgetDevice = {
                                    userNavigatedBack = false
                                    viewModel.forgetDevice {
                                        navController.navigate(AuraRoutes.SCANNING) {
                                            popUpTo(0) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                            )
                        }

                        // Sound & Mic Tuning Full-Screen Sub-Pages
                        composable(AuraRoutes.TUNING_SUB_BASS) {
                            SubBassScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectPreset = viewModel::selectSubBassPreset,
                                onValueChange = viewModel::setSubBass
                            )
                        }

                        composable(AuraRoutes.TUNING_SURROUND) {
                            SurroundWidthScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectPreset = viewModel::selectSurroundPreset,
                                onValueChange = viewModel::setSurroundWidth
                            )
                        }

                        composable(AuraRoutes.TUNING_VOCAL) {
                            VocalClarityScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectPreset = viewModel::selectVocalPreset,
                                onValueChange = viewModel::setVocalClarity
                            )
                        }

                        composable(AuraRoutes.TUNING_MIC_BOOST) {
                            DisposableEffect(Unit) {
                                onDispose { viewModel.stopSidetoneAndRestoreBluetooth() }
                            }
                            MicrophoneBoostScreen(
                                uiState = uiState,
                                onBack = {
                                    viewModel.stopSidetoneAndRestoreBluetooth()
                                    navController.popBackStack()
                                },
                                onSelectMicMode = viewModel::setMicBoostMode,
                                onSelectSmartMicMode = viewModel::setSmartMicMode,
                                onToggleSidetone = { enabled ->
                                    if (enabled) {
                                        val hasRecordAudio = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasRecordAudio) {
                                            viewModel.setSidetoneEnabled(true)
                                        } else {
                                            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    } else {
                                        viewModel.setSidetoneEnabled(false)
                                    }
                                },
                                onMicGainChange = viewModel::setMicGain
                            )
                        }

                        // Utilities & Care Full-Screen Sub-Pages
                        composable(AuraRoutes.UTILITY_SAFE_VOLUME) {
                            SafeVolumeScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onToggleEnabled = viewModel::setSafeVolumeEnabled,
                                onLimitChange = viewModel::setSafeVolumeLimit
                            )
                        }

                        composable(AuraRoutes.UTILITY_SLEEP_TIMER) {
                            SleepTimerScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectPreset = { preset ->
                                    if (preset != SleepTimerPreset.OFF) {
                                        requestNotificationPermissionIfNeeded()
                                    }
                                    viewModel.selectSleepTimer(preset)
                                },
                                onTogglePause = viewModel::toggleSleepTimerPause,
                                onCancelTimer = viewModel::cancelSleepTimer
                            )
                        }

                        composable(AuraRoutes.UTILITY_FOCUS_SOUNDS) {
                            val customAudioPickerLauncher = rememberLauncherForActivityResult(
                                contract = ActivityResultContracts.OpenDocument()
                            ) { uri ->
                                if (uri != null) {
                                    try {
                                        context.contentResolver.takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION
                                        )
                                    } catch (_: SecurityException) {
                                        // Some document providers only grant temporary read access
                                    } catch (_: Exception) {
                                        // Ignore
                                    }
                                    val displayName = resolveDocumentDisplayName(context, uri)
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.importCustomFocusTrack(displayName, uri.toString())
                                }
                            }

                            FocusSoundsScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectSound = { option ->
                                    if (option != FocusSoundOption.OFF) {
                                        requestNotificationPermissionIfNeeded()
                                    }
                                    viewModel.selectFocusSound(option)
                                },
                                onSelectCustomTrack = { trackId ->
                                    requestNotificationPermissionIfNeeded()
                                    viewModel.selectCustomFocusTrack(trackId)
                                },
                                onUploadCustomAudio = {
                                    try {
                                        customAudioPickerLauncher.launch(arrayOf("audio/*"))
                                    } catch (_: Exception) {
                                        // Ignore if no document picker available
                                    }
                                },
                                onDeleteCustomTrack = viewModel::deleteCustomFocusTrack,
                                onTogglePlayPause = {
                                    if (!uiState.focusSoundPlaying && uiState.hasActiveFocusAudio) {
                                        requestNotificationPermissionIfNeeded()
                                    }
                                    viewModel.toggleFocusSoundPreview()
                                },
                                onVolumeChange = viewModel::setFocusSoundVolume
                            )
                        }

                        composable(AuraRoutes.UTILITY_BALANCE_CLEANER) {
                            DisposableEffect(Unit) {
                                onDispose { viewModel.stopSpeakerCleanerIfRunning() }
                            }
                            BalanceAndCleanerScreen(
                                uiState = uiState,
                                onBack = {
                                    viewModel.stopSpeakerCleanerIfRunning()
                                    navController.popBackStack()
                                },
                                onBalanceChange = viewModel::setAudioBalance,
                                onResetBalance = viewModel::resetAudioBalance,
                                onToggleSpeakerCleaner = viewModel::toggleSpeakerCleaner
                            )
                        }

                        composable(
                            route = AuraRoutes.SETTINGS_PATTERN,
                            arguments = listOf(
                                navArgument("source") {
                                    type = NavType.StringType
                                    defaultValue = "home"
                                }
                            )
                        ) { backStackEntry ->
                            val source = backStackEntry.arguments?.getString("source") ?: "home"
                            val backLabel = if (source == "device") {
                                uiState.deviceName
                            } else {
                                strings.appBrandTitle
                            }

                            AppSettingsScreen(
                                uiState = uiState,
                                backLabel = backLabel,
                                isBatteryUnrestricted = coreBatteryUnrestricted,
                                onBack = { navController.popBackStack() },
                                onSelectAccentColor = viewModel::setAccentColor,
                                onOpenLanguage = {
                                    navController.navigate(AuraRoutes.LANGUAGE) {
                                        launchSingleTop = true
                                    }
                                },
                                onToggleAutoConnect = viewModel::setAutoConnect,
                                onToggleUniversalBluetooth = viewModel::setUniversalBluetoothEnabled,
                                onToggleBrowserBackgroundAudio = viewModel::setBrowserBackgroundAudio,
                                onToggleBrowserDesktopDefault = viewModel::setBrowserDesktopDefault,
                                onClearBrowserCacheAndCookies = viewModel::clearBrowserCacheAndCookies,
                                onOpenBatteryUnrestrictedGuard = {
                                    requestIgnoreBatteryOptimizationsSafely(context)
                                },
                                onToggleForceAacHd = viewModel::setForceAacHd,
                                onToggleBackgroundService = { enabled ->
                                    if (enabled) {
                                        requestNotificationPermissionIfNeeded()
                                        val powerManager =
                                            context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                                        val alreadyIgnoring =
                                            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
                                        if (!alreadyIgnoring) {
                                            requestIgnoreBatteryOptimizationsSafely(context)
                                        }
                                    }
                                    viewModel.setBackgroundService(enabled)
                                },
                                onOpenAudioDiagnostics = {
                                    navController.navigate(AuraRoutes.AUDIO_DIAGNOSTICS) {
                                        launchSingleTop = true
                                    }
                                },
                                onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) },
                                onOpenHiddenUpdatePreview = viewModel::openForceUpdatePreview,
                                onResetOnboarding = {
                                    userNavigatedBack = false
                                    selectedMainTab = MainTab.AURAPOD
                                    isBrowserFullscreen = false
                                    viewModel.resetOnboarding {
                                        navController.navigate(AuraRoutes.ONBOARDING) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.LANGUAGE) {
                            LanguageScreen(
                                selectedLanguage = uiState.language,
                                onSelectLanguage = viewModel::setLanguage,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(AuraRoutes.AUDIO_DIAGNOSTICS) {
                            val diagnosticsSnapshot by viewModel.diagnosticsSnapshot.collectAsStateWithLifecycle()
                            val diagnosticsLogs by viewModel.diagnosticsLogs.collectAsStateWithLifecycle()
                            AudioDiagnosticsScreen(
                                snapshot = diagnosticsSnapshot,
                                logs = diagnosticsLogs,
                                onBack = { navController.popBackStack() },
                                onRefresh = viewModel::refreshDiagnostics
                            )
                        }
                    }

                    val isOnMainTabRoute = currentRoute == AuraRoutes.SCANNING ||
                        currentRoute == AuraRoutes.CONNECTED
                    val isBrowserVisible = browserEverOpened &&
                        selectedMainTab == MainTab.BROWSER &&
                        !needsPermissionGate &&
                        isOnMainTabRoute
                    val showFloatingTabSwitcher = !needsPermissionGate &&
                        isOnMainTabRoute &&
                        !isBrowserFullscreen

                    // Persistent lazily-mounted In-App Browser keeping background audio alive across tab switches
                    if (browserEverOpened && !needsPermissionGate) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset(x = if (isBrowserVisible) 0.dp else 10000.dp)
                                .graphicsLayer { alpha = if (isBrowserVisible) 1f else 0f }
                        ) {
                            BrowserScreen(
                                uiState = uiState,
                                isVisibleTab = isBrowserVisible,
                                clearCacheSignal = browserClearCacheToken,
                                onSwitchToAuraPod = { selectedMainTab = MainTab.AURAPOD },
                                onAddBookmark = viewModel::addBrowserBookmark,
                                onRemoveBookmark = viewModel::removeBrowserBookmark,
                                onRecordHistory = viewModel::recordBrowserHistory,
                                onRemoveHistoryEntry = viewModel::removeBrowserHistoryEntry,
                                onClearHistory = viewModel::clearBrowserHistory,
                                onToggleDeveloperMode = viewModel::setBrowserDeveloperMode,
                                onFullscreenChanged = { isBrowserFullscreen = it }
                            )
                        }
                    }

                    // Floating bottom iOS frosted-glass switcher (AuraPod | Browser)
                    AnimatedVisibility(
                        visible = showFloatingTabSwitcher,
                        enter = fadeIn(animationSpec = tween(180)),
                        exit = fadeOut(animationSpec = tween(140)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp)
                    ) {
                        IosFloatingTabSwitcher(
                            selectedTab = selectedMainTab,
                            auraPodLabel = strings.appBrandTitle,
                            browserLabel = strings.browser.tabBrowserLabel,
                            onSelectTab = { tab ->
                                if (tab == MainTab.BROWSER) {
                                    browserEverOpened = true
                                }
                                selectedMainTab = tab
                            }
                        )
                    }
                }

                // Hardened GitHub Releases OTA Update Modal Overlay (shown cleanly after splash)
                if (splashAnimationDone) {
                    ForceUpdateDialog(
                        state = uiState.updateDialogState,
                        onUpdateNow = viewModel::startUpdateDownload,
                        onInstallOrGrantPermission = viewModel::requestInstallPermissionAndInstall,
                        onExitPreview = viewModel::dismissPreviewUpdate
                    )
                }

                // Sleek ~1s Apple-style cold-start splash overlay (cross-fades cleanly into live NavHost)
                AnimatedVisibility(
                    visible = !splashAnimationDone || !uiState.isLoaded,
                    exit = fadeOut(
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    )
                ) {
                    AuraSplashScreen(
                        onSplashFinished = { splashAnimationDone = true }
                    )
                }
            }
        }
    }
}

@SuppressLint("BatteryLife")
private fun requestIgnoreBatteryOptimizationsSafely(context: Context) {
    try {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(directIntent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            // Ignore on restricted OEM builds
        }
    }
}

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String {
    val queried = try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    } catch (_: Exception) {
        null
    }
    val raw = queried?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "Custom Audio"
    return raw.substringBeforeLast('.', raw).ifBlank { raw }
}

private tailrec fun Context.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

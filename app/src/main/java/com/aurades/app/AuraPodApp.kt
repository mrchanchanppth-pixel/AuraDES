package com.aurades.app

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import com.aurades.app.ui.screens.AppSettingsScreen
import com.aurades.app.ui.screens.ConnectedScreen
import com.aurades.app.ui.screens.ForceUpdateDialog
import com.aurades.app.ui.screens.LanguageScreen
import com.aurades.app.ui.screens.MicrophoneBoostScreen
import com.aurades.app.ui.screens.OnboardingScreen
import com.aurades.app.ui.screens.ScanningScreen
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
    const val TUNING_SUB_BASS = "tuning_sub_bass"
    const val TUNING_SURROUND = "tuning_surround"
    const val TUNING_VOCAL = "tuning_vocal"
    const val TUNING_MIC_BOOST = "tuning_mic_boost"
}

@Composable
fun AuraPodApp(viewModel: AuraPodViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = stringsForLanguage(uiState.language)

    AuraPodTheme(accentColorOption = uiState.accentColor) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IosColors.PureBlack)
            ) {
                if (uiState.isLoaded) {
                    val navController = rememberNavController()
                    val startDestination = if (uiState.onboardingCompleted) {
                        AuraRoutes.SCANNING
                    } else {
                        AuraRoutes.ONBOARDING
                    }

                    // Authentic Apple iOS push/pop spring transition physics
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
                                uiState = uiState,
                                onToggleNearby = viewModel::setPermNearbyDevices,
                                onToggleAudio = viewModel::setPermAudioProcessing,
                                onToggleAnalyzer = viewModel::setPermLiveSoundAnalyzer,
                                onContinue = {
                                    viewModel.completeOnboarding {
                                        navController.navigate(AuraRoutes.SCANNING) {
                                            popUpTo(AuraRoutes.ONBOARDING) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.SCANNING) {
                            ScanningScreen(
                                uiState = uiState,
                                onConnectClick = {
                                    viewModel.connectToPairedDevice {
                                        navController.navigate(AuraRoutes.CONNECTED) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onPreviewDemoClick = {
                                    viewModel.openDemoMode {
                                        navController.navigate(AuraRoutes.CONNECTED) {
                                            launchSingleTop = true
                                        }
                                    }
                                },
                                onOpenSettings = {
                                    navController.navigate(AuraRoutes.SETTINGS_FROM_HOME) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.CONNECTED) {
                            ConnectedScreen(
                                uiState = uiState,
                                onBackToDevices = { navController.popBackStack() },
                                onOpenSettings = {
                                    navController.navigate(AuraRoutes.SETTINGS_FROM_DEVICE) {
                                        launchSingleTop = true
                                    }
                                },
                                onSelectSoundMode = viewModel::selectSoundMode,
                                onToggleAiAutoTune = viewModel::setAiAutoTune,
                                onCycleAiGenre = viewModel::cycleActiveAiGenre,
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
                                onRenameDevice = viewModel::renameDevice,
                                onToggleAutoConnect = viewModel::setAutoConnect,
                                onForgetDevice = {
                                    viewModel.forgetDevice {
                                        navController.popBackStack(
                                            route = AuraRoutes.SCANNING,
                                            inclusive = false
                                        )
                                    }
                                }
                            )
                        }

                        // Dedicated Full-Screen Tuning Sub-Pages (Zero Bottom Sheets)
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
                            MicrophoneBoostScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectMicMode = viewModel::setMicBoostMode,
                                onToggleSidetone = viewModel::setSidetoneEnabled,
                                onMicGainChange = viewModel::setMicGain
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
                                onBack = { navController.popBackStack() },
                                onSelectAccentColor = viewModel::setAccentColor,
                                onOpenLanguage = {
                                    navController.navigate(AuraRoutes.LANGUAGE) {
                                        launchSingleTop = true
                                    }
                                },
                                onToggleForceAacHd = viewModel::setForceAacHd,
                                onToggleBackgroundService = viewModel::setBackgroundService,
                                onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) },
                                onOpenHiddenUpdatePreview = viewModel::openForceUpdatePreview,
                                onResetOnboarding = {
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
                    }
                }

                // GitHub OTA Force Update Overlay
                ForceUpdateDialog(
                    state = uiState.updateDialogState,
                    onUpdateNow = viewModel::startUpdateDownload,
                    onInstallOrGrantPermission = viewModel::requestInstallPermissionAndInstall,
                    onExitPreview = viewModel::dismissPreviewUpdate
                )
            }
        }
    }
}

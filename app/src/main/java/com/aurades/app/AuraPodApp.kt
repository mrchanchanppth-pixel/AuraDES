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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.i18n.stringsForLanguage
import com.aurades.app.ui.screens.AppSettingsScreen
import com.aurades.app.ui.screens.ConnectedScreen
import com.aurades.app.ui.screens.ForceUpdateDialog
import com.aurades.app.ui.screens.OnboardingScreen
import com.aurades.app.ui.screens.ScanningScreen
import com.aurades.app.ui.theme.AuraPodTheme
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.viewmodel.AuraPodViewModel

object AuraRoutes {
    const val ONBOARDING = "onboarding"
    const val SCANNING = "scanning"
    const val CONNECTED = "connected"
    const val SETTINGS = "settings"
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

                    val springSlideSpec = spring<IntOffset>(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )

                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = {
                            slideInHorizontally(animationSpec = springSlideSpec) { it / 3 } +
                                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                        },
                        exitTransition = {
                            slideOutHorizontally(animationSpec = springSlideSpec) { -it / 4 } +
                                fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                        },
                        popEnterTransition = {
                            slideInHorizontally(animationSpec = springSlideSpec) { -it / 4 } +
                                fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                        },
                        popExitTransition = {
                            slideOutHorizontally(animationSpec = springSlideSpec) { it / 3 } +
                                fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium))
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
                                    navController.navigate(AuraRoutes.SETTINGS) {
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(AuraRoutes.CONNECTED) {
                            ConnectedScreen(
                                uiState = uiState,
                                onBackToDevices = {
                                    navController.popBackStack()
                                },
                                onOpenSettings = {
                                    navController.navigate(AuraRoutes.SETTINGS) {
                                        launchSingleTop = true
                                    }
                                },
                                onSelectSoundMode = viewModel::selectSoundMode,
                                onToggleAiAutoTune = viewModel::setAiAutoTune,
                                onCycleAiGenre = viewModel::cycleActiveAiGenre,
                                onApplyPreset = viewModel::applyAudioPreset,
                                onSubBassChange = viewModel::setSubBass,
                                onSurroundChange = viewModel::setSurroundWidth,
                                onVocalChange = viewModel::setVocalClarity,
                                onMicBoostModeChange = viewModel::setMicBoostMode,
                                onSidetoneChange = viewModel::setSidetoneEnabled,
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

                        composable(AuraRoutes.SETTINGS) {
                            AppSettingsScreen(
                                uiState = uiState,
                                onBack = { navController.popBackStack() },
                                onSelectAccentColor = viewModel::setAccentColor,
                                onSelectLanguage = viewModel::setLanguage,
                                onToggleForceAacHd = viewModel::setForceAacHd,
                                onToggleBackgroundService = viewModel::setBackgroundService,
                                onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) },
                                onPreviewForceUpdate = viewModel::openForceUpdatePreview,
                                onResetOnboarding = {
                                    viewModel.resetOnboarding {
                                        navController.navigate(AuraRoutes.ONBOARDING) {
                                            popUpTo(0) { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // Part 2: Blocking GitHub OTA Force Update Modal Overlay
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

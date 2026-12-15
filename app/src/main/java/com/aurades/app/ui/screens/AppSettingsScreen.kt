package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.BuildConfig
import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.ManualCheckStatus
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.delay

@Composable
fun AppSettingsScreen(
    uiState: AuraPodUiState,
    backLabel: String,
    isBatteryUnrestricted: Boolean,
    onBack: () -> Unit,
    onSelectAccentColor: (AccentColorOption) -> Unit,
    onOpenLanguage: () -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onToggleUniversalBluetooth: (Boolean) -> Unit,
    onToggleBrowserBackgroundAudio: (Boolean) -> Unit,
    onToggleBrowserDesktopDefault: (Boolean) -> Unit,
    onClearBrowserCacheAndCookies: () -> Unit,
    onOpenBatteryUnrestrictedGuard: () -> Unit,
    onToggleForceAacHd: (Boolean) -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onOpenAudioDiagnostics: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenHiddenUpdatePreview: () -> Unit,
    onResetOnboarding: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    // Hidden 5-tap developer gesture on footer to preview the Force Update modal
    var footerTapCount by remember { mutableIntStateOf(0) }
    var showClearBrowserConfirm by remember { mutableStateOf(false) }
    var browserDataClearedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(browserDataClearedFeedback) {
        if (browserDataClearedFeedback) {
            delay(2800L)
            browserDataClearedFeedback = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.16f, glowIntensity = 0.72f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        IosNavigationBar(
            title = strings.appSettingsTitle,
            backLabel = backLabel,
            onBack = onBack,
            showBottomDivider = true
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(modifier = Modifier.height(22.dp))

            // 1. APPEARANCE & THEME
            IosSectionHeader(text = strings.appearanceThemeHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                // Clean non-clickable OLED Dark theme row (no misleading chevron)
                IosSettingsRow(
                    title = strings.appThemeLabel,
                    valueText = strings.oledDarkValue
                )

                IosHairlineDivider(startIndent = 16.dp)

                // Evenly aligned Accent Color circular swatches with crisp Apple selection ring
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = strings.accentColorLabel,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentColorOption.entries.forEach { option ->
                            AccentColorSwatch(
                                option = option,
                                isSelected = uiState.accentColor == option,
                                onClick = { onSelectAccentColor(option) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 2. LANGUAGE (pushes dedicated LanguageScreen sub-page)
            IosSectionHeader(text = strings.languageHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.languageLabel,
                    valueText = if (uiState.language == AppLanguage.ENGLISH) {
                        strings.languageEnglish
                    } else {
                        strings.languageKhmerShort
                    },
                    showChevron = true,
                    onClick = onOpenLanguage
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. DEVICE CONNECTIVITY
            IosSectionHeader(text = strings.browser.deviceConnectivityHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.automaticConnectionLabel,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.autoConnect,
                            onCheckedChange = onToggleAutoConnect,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleAutoConnect(!uiState.autoConnect) }
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosSettingsRow(
                    title = strings.browser.universalBluetoothLabel,
                    subtitle = strings.browser.universalBluetoothSubtitle,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.universalBluetoothEnabled,
                            onCheckedChange = onToggleUniversalBluetooth,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleUniversalBluetooth(!uiState.universalBluetoothEnabled) }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 4. IN-APP BROWSER
            IosSectionHeader(text = strings.browser.inAppBrowserHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.browser.browserBgAudioLabel,
                    subtitle = strings.browser.browserBgAudioSubtitle,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.browserBackgroundAudio,
                            onCheckedChange = onToggleBrowserBackgroundAudio,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleBrowserBackgroundAudio(!uiState.browserBackgroundAudio) }
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosSettingsRow(
                    title = strings.browser.browserDesktopDefaultLabel,
                    subtitle = strings.browser.browserDesktopDefaultSubtitle,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.browserDesktopDefault,
                            onCheckedChange = onToggleBrowserDesktopDefault,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleBrowserDesktopDefault(!uiState.browserDesktopDefault) }
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosSettingsRow(
                    title = strings.browser.clearBrowserDataLabel,
                    valueText = if (browserDataClearedFeedback) strings.browser.browserDataClearedStatus else null,
                    titleColor = if (browserDataClearedFeedback) IosColors.IosGreen else Color.White,
                    onClick = { showClearBrowserConfirm = true }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 5. BATTERY & BACKGROUND SERVICE
            IosSectionHeader(text = strings.browser.batteryAndServiceHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.browser.batteryUnrestrictedGuardLabel,
                    trailingContent = {
                        Text(
                            text = if (isBatteryUnrestricted) {
                                strings.browser.batteryUnrestrictedAllowedValue
                            } else {
                                strings.browser.batteryUnrestrictedConfigureValue
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (isBatteryUnrestricted) IosColors.IosGreen else palette.accent
                        )
                    },
                    onClick = onOpenBatteryUnrestrictedGuard
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosSettingsRow(
                    title = strings.backgroundServiceLabel,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.backgroundService,
                            onCheckedChange = onToggleBackgroundService,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleBackgroundService(!uiState.backgroundService) }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 6. AUDIO ENGINE & SYSTEM
            IosSectionHeader(text = strings.browser.audioEngineAndSystemHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.forceAacHdLabel,
                    trailingContent = {
                        IosToggleSwitch(
                            checked = uiState.forceAacHd,
                            onCheckedChange = onToggleForceAacHd,
                            checkedTrackColor = IosColors.IosGreen
                        )
                    },
                    onClick = { onToggleForceAacHd(!uiState.forceAacHd) }
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosSettingsRow(
                    title = strings.audioDiagnosticsLabel,
                    showChevron = true,
                    onClick = onOpenAudioDiagnostics
                )

                IosHairlineDivider(startIndent = 16.dp)

                Column(modifier = Modifier.fillMaxWidth()) {
                    IosSettingsRow(
                        title = strings.checkForUpdatesLabel,
                        valueText = "v${BuildConfig.VERSION_NAME}",
                        onClick = onCheckForUpdates
                    )

                    // Smooth inline Apple-style progress bar & check status feedback
                    AnimatedVisibility(
                        visible = uiState.manualCheckStatus != ManualCheckStatus.IDLE,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                        ) {
                            when (uiState.manualCheckStatus) {
                                ManualCheckStatus.CHECKING -> {
                                    val animatedProgress by animateFloatAsState(
                                        targetValue = uiState.manualCheckProgress,
                                        animationSpec = tween(durationMillis = 120),
                                        label = "updateCheckInlineProgress"
                                    )
                                    Text(
                                        text = strings.checkingUpdatesStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.accent
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape),
                                        color = palette.accent,
                                        trackColor = IosColors.Divider,
                                        strokeCap = StrokeCap.Round
                                    )
                                }

                                ManualCheckStatus.UP_TO_DATE -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = IosColors.IosGreen,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = strings.upToDateStatusTemplate.format(
                                                BuildConfig.VERSION_NAME
                                            ),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = IosColors.IosGreen
                                        )
                                    }
                                }

                                ManualCheckStatus.OFFLINE_ERROR -> {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudOff,
                                            contentDescription = null,
                                            tint = IosColors.IosOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = strings.offlineErrorStatus,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Medium
                                            ),
                                            color = IosColors.IosOrange
                                        )
                                    }
                                }

                                ManualCheckStatus.IDLE -> Unit
                            }
                        }
                    }
                }

                IosHairlineDivider(startIndent = 16.dp)

                // Clean Run Setup Wizard action row (no misleading chevron)
                IosSettingsRow(
                    title = strings.resetOnboardingLabel,
                    titleColor = IosColors.DestructiveRed,
                    onClick = onResetOnboarding
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Footer with hidden 5-tap developer gesture for Force Update modal testing
            Text(
                text = strings.settingsFooterTemplate.format(BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = IosColors.TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        footerTapCount += 1
                        if (footerTapCount >= 5) {
                            footerTapCount = 0
                            onOpenHiddenUpdatePreview()
                        }
                    }
                    .padding(vertical = 6.dp)
                    .padding(bottom = 28.dp)
            )
        }
        }
    }

    if (showClearBrowserConfirm) {
        AlertDialog(
            onDismissRequest = { showClearBrowserConfirm = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.browser.clearBrowserDataConfirmTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = strings.browser.clearBrowserDataConfirmMessage)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearBrowserConfirm = false
                        onClearBrowserCacheAndCookies()
                        browserDataClearedFeedback = true
                    }
                ) {
                    Text(
                        text = strings.browser.clearBrowserDataAction,
                        color = IosColors.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearBrowserConfirm = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

/**
 * Crisp Apple-style circular color swatch with outer accent selection ring and dark gap ring.
 */
@Composable
private fun AccentColorSwatch(
    option: AccentColorOption,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.08f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "swatchScale"
    )

    Box(
        modifier = Modifier
            .size(38.dp)
            .scale(scale)
            .clip(CircleShape)
            .then(
                if (isSelected) {
                    Modifier.border(2.2.dp, option.color, CircleShape)
                } else {
                    Modifier.border(1.dp, Color.Transparent, CircleShape)
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(option.color)
        )
    }
}

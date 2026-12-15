package com.aurades.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SettingsVoice
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SpatialAudioOff
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.components.DualEarbudStageHero
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosBatteryIndicator
import com.aurades.app.ui.components.IosFrostedSoundModeSlider
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

@Composable
fun ConnectedScreen(
    uiState: AuraPodUiState,
    onBackToDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectSoundMode: (SoundMode) -> Unit,
    onOpenSubBass: () -> Unit,
    onOpenSurround: () -> Unit,
    onOpenVocal: () -> Unit,
    onOpenMicBoost: () -> Unit,
    onOpenSafeVolume: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenFocusSounds: () -> Unit,
    onOpenBalanceCleaner: () -> Unit,
    onRenameDevice: (String) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onForgetDevice: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    var showRenameDialog by remember { mutableStateOf(false) }
    var showForgetDialog by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        // Subtle monochrome ambient studio glow behind the 3D earbuds & frosted glass cards
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.22f, glowIntensity = 1.0f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // Native iOS Push Top Bar: "< AuraPod" | "Aura fit D02" | Gear Icon
        IosNavigationBar(
            title = uiState.deviceName,
            backLabel = strings.appBrandTitle,
            onBack = onBackToDevices,
            showBottomDivider = false,
            trailingAction = {
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.appSettingsTitle,
                        tint = Color(0xFFB0B0B8),
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(2.dp))

            // Live Interactive Dual-Earbud 3D Hero Stage reacting to active SoundMode
            DualEarbudStageHero(
                soundMode = uiState.soundMode
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Single ultra-clean connection & battery status line (no duplicate title or mode pill)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(IosColors.IosGreen)
                )
                Spacer(modifier = Modifier.width(7.dp))
                val battery = uiState.batteryLevel
                if (battery != null && battery in 0..100) {
                    Text(
                        text = strings.connectedBatteryTemplate.format(battery),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = Color(0xFFD1D1D6)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IosBatteryIndicator(levelPercent = battery)
                } else {
                    Text(
                        text = strings.connectedStatusOnly,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = Color(0xFFD1D1D6)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Pill-Shaped Milky Frosted-Glass 4-Tab Sound Mode Selector
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundModeHeader)

                IosFrostedSoundModeSlider(
                    modes = SoundMode.entries,
                    selectedMode = uiState.soundMode,
                    labelProvider = { strings.soundModeLabel(it) },
                    onModeSelected = onSelectSoundMode
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card 1: SOUND & TUNING (zero AI banners, zero footer text)
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundAndTuningHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    // Sub-Bass (Chest Thump)
                    IosSettingsRow(
                        title = strings.subBassTitle,
                        valueText = strings.subBassValueLabel(uiState.subBass),
                        showChevron = !uiState.isManualSoundLocked,
                        enabled = !uiState.isManualSoundLocked,
                        isLockedByAi = uiState.isManualSoundLocked,
                        animateValueChanges = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Speaker,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenSubBass
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // 3D Surround Width
                    IosSettingsRow(
                        title = strings.surroundWidthTitle,
                        valueText = strings.surroundValueLabel(uiState.surroundWidth),
                        showChevron = !uiState.isManualSoundLocked,
                        enabled = !uiState.isManualSoundLocked,
                        isLockedByAi = uiState.isManualSoundLocked,
                        animateValueChanges = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.SpatialAudioOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenSurround
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // Vocal Clarity
                    IosSettingsRow(
                        title = strings.vocalClarityTitle,
                        valueText = strings.vocalValueLabel(uiState.vocalClarity),
                        showChevron = !uiState.isManualSoundLocked,
                        enabled = !uiState.isManualSoundLocked,
                        isLockedByAi = uiState.isManualSoundLocked,
                        animateValueChanges = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenVocal
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // Microphone Boost (always unlocked)
                    IosSettingsRow(
                        title = strings.micBoostTitle,
                        valueText = strings.micModeLabel(uiState.micBoostMode),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.SettingsVoice,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenMicBoost
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card 2: UTILITIES & CARE (4 clean push-navigation sub-pages)
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.utilitiesAndCareHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    // 1. Safe Volume Limiter
                    IosSettingsRow(
                        title = strings.safeVolumeTitle,
                        valueText = strings.safeVolumeRowValue(
                            enabled = uiState.safeVolumeEnabled,
                            limitPercent = uiState.safeVolumeLimit
                        ),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Hearing,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenSafeVolume
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // 2. Sleep Timer
                    IosSettingsRow(
                        title = strings.sleepTimerTitle,
                        valueText = strings.sleepTimerRowValue(
                            preset = uiState.sleepTimerPreset,
                            remainingSeconds = uiState.sleepTimerRemainingSeconds
                        ),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenSleepTimer
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // 3. Background Focus Sounds
                    IosSettingsRow(
                        title = strings.focusSoundsTitle,
                        valueText = uiState.activeCustomFocusTrack?.displayName
                            ?: strings.focusSoundLabel(uiState.focusSound),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Spa,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenFocusSounds
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // 4. Audio Balance & Speaker Cleaner
                    IosSettingsRow(
                        title = strings.balanceCleanerTitle,
                        valueText = strings.balanceRowValue(
                            balance = uiState.audioBalance,
                            isCleaning = uiState.isSpeakerCleaning
                        ),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = onOpenBalanceCleaner
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card 3: DEVICE DETAILS
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.deviceDetailsHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    IosSettingsRow(
                        title = strings.deviceNameLabel,
                        valueText = uiState.deviceName,
                        showChevron = true,
                        onClick = { showRenameDialog = true }
                    )

                    IosHairlineDivider(startIndent = 16.dp)

                    IosSettingsRow(
                        title = strings.audioCodecLabel,
                        valueText = uiState.detectedAudioCodec ?: if (uiState.forceAacHd) {
                            strings.codecAacHighQuality
                        } else {
                            strings.codecSbcStandard
                        }
                    )

                    IosHairlineDivider(startIndent = 16.dp)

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
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Red Action Card: Forget This Device
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.forgetThisDevice,
                    titleColor = IosColors.DestructiveRed,
                    onClick = { showForgetDialog = true }
                )
            }

            // Bottom clearance above floating AuraPod | Browser switcher
            Spacer(modifier = Modifier.height(104.dp))
        }
        }
    }

    // --- Clean iOS Rename Device AlertDialog ---
    if (showRenameDialog) {
        var draftName by remember(uiState.deviceName) { mutableStateOf(uiState.deviceName) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.renameDeviceTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 28) draftName = it },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = strings.renameDevicePlaceholder,
                            color = palette.textSecondary
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = IosColors.Divider,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = palette.accent,
                        focusedContainerColor = IosColors.PureBlack,
                        unfocusedContainerColor = IosColors.PureBlack
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameDevice(draftName)
                        showRenameDialog = false
                    }
                ) {
                    Text(
                        text = strings.save,
                        color = palette.accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }

    // --- Forget Device Confirmation AlertDialog ---
    if (showForgetDialog) {
        AlertDialog(
            onDismissRequest = { showForgetDialog = false },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = strings.forgetConfirmTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = strings.forgetConfirmMessage)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForgetDialog = false
                        onForgetDevice()
                    }
                ) {
                    Text(
                        text = strings.forgetAction,
                        color = IosColors.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgetDialog = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

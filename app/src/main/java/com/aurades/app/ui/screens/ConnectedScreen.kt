package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SettingsVoice
import androidx.compose.material.icons.rounded.SpatialAudioOff
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.components.ConnectedGlossyEarbudHero
import com.aurades.app.ui.components.IosBatteryIndicator
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionFooter
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosSlidingSegmentedControl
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
    onCycleAiGenre: () -> Unit,
    onOpenSubBass: () -> Unit,
    onOpenSurround: () -> Unit,
    onOpenVocal: () -> Unit,
    onOpenMicBoost: () -> Unit,
    onRenameDevice: (String) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onForgetDevice: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    var showRenameDialog by remember { mutableStateOf(false) }
    var showForgetDialog by remember { mutableStateOf(false) }

    val isAiAdaptive = uiState.soundMode == SoundMode.AI_ADAPTIVE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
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
            Spacer(modifier = Modifier.height(6.dp))

            // Hero Floating Glossy Black Wireless Earbud
            ConnectedGlossyEarbudHero(
                accentColor = palette.accent,
                size = 148.dp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = uiState.deviceName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Clean "Connected • 60% Battery" + native green battery icon (zero brackets)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = strings.connectedBatteryTemplate.format(uiState.batteryLevel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                IosBatteryIndicator(levelPercent = uiState.batteryLevel)
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Strictly Mutually Exclusive 3-Tab Sound Mode Selector
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundModeHeader)

                val modes = SoundMode.entries
                IosSlidingSegmentedControl(
                    options = modes.map { strings.soundModeLabel(it) },
                    selectedIndex = modes.indexOf(uiState.soundMode).coerceAtLeast(0),
                    onOptionSelected = { index -> onSelectSoundMode(modes[index]) }
                )
            }

            // Sleek Apple-Style AI Adaptive Active Banner (no redundant ON/OFF toggle) —
            // shown ONLY when AI Adaptive is selected; hidden in Natural / 3D Spatial
            AnimatedVisibility(
                visible = isAiAdaptive,
                enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                    expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                    shrinkVertically(spring(stiffness = Spring.StiffnessMedium))
            ) {
                AiAdaptiveStatusBanner(
                    bannerText = strings.aiAdaptiveBannerText,
                    genreLabel = uiState.activeAiGenre.label,
                    simulateGenreTemplate = strings.simulateGenreTemplate,
                    accentColor = palette.accent,
                    onSimulateNextGenre = onCycleAiGenre,
                    modifier = Modifier.padding(top = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card: SOUND & TUNING (minimalist labels, zero percentage brackets,
            // manual sound rows locked/dimmed while smoothly animating in AI Adaptive mode)
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundAndTuningHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    // Row 1: Sub-Bass (Chest Thump) -> pushes SubBassScreen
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

                    // Row 2: 3D Surround Width -> pushes SurroundWidthScreen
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

                    // Row 3: Vocal Clarity -> pushes VocalClarityScreen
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

                    // Row 4: Microphone Boost -> always unlocked, pushes MicrophoneBoostScreen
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

                AnimatedVisibility(
                    visible = uiState.isManualSoundLocked,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    IosSectionFooter(text = strings.aiManagedFooter)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card: DEVICE DETAILS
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
                        valueText = if (uiState.forceAacHd) {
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

            Spacer(modifier = Modifier.height(30.dp))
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

/**
 * Sleek Apple-style active status banner for AI Adaptive mode (no redundant toggle switch),
 * paired with an interactive Simulate Genre pill to preview locked row animations.
 */
@Composable
private fun AiAdaptiveStatusBanner(
    bannerText: String,
    genreLabel: String,
    simulateGenreTemplate: String,
    accentColor: Color,
    onSimulateNextGenre: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "aiLivePulse")
    val dotScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aiDotScale"
    )
    val haloAlpha by pulseTransition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "aiHaloAlpha"
    )

    val pillInteraction = remember { MutableInteractionSource() }
    val isPillPressed by pillInteraction.collectIsPressedAsState()
    val pillScale by animateFloatAsState(
        targetValue = if (isPillPressed) 0.97f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "simulatePillScale"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = IosColors.CardSurface,
        border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.30f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.11f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Active status banner row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pulsing live green status dot
                Box(
                    modifier = Modifier.size(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .scale(dotScale)
                            .clip(CircleShape)
                            .background(IosColors.IosGreen.copy(alpha = haloAlpha))
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(IosColors.IosGreen)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Interactive "Simulate Genre: Phonk / VannDa (Tap to test)" pill
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(pillScale)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = pillInteraction,
                        indication = null,
                        onClick = onSimulateNextGenre
                    ),
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.15f),
                border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.42f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(modifier = Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = genreLabel,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) { h -> h / 2 } + fadeIn()) togetherWith
                                    (slideOutVertically(
                                        animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                    ) { h -> -h / 2 } + fadeOut())
                            },
                            label = "simulateGenrePillText"
                        ) { activeGenre ->
                            Text(
                                text = simulateGenreTemplate.format(activeGenre),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = accentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Icon(
                        imageVector = Icons.Rounded.Autorenew,
                        contentDescription = null,
                        tint = accentColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

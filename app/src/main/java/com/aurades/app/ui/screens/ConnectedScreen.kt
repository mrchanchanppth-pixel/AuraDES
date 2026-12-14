package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AudioPreset
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.components.ConnectedGlossyEarbudHero
import com.aurades.app.ui.components.IosBackButton
import com.aurades.app.ui.components.IosBatteryIndicator
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosModalSheet
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosSlider
import com.aurades.app.ui.components.IosSlidingSegmentedControl
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlin.math.roundToInt

private enum class ActiveTuningSheet {
    SUB_BASS,
    SURROUND,
    VOCAL,
    MIC_BOOST
}

@Composable
fun ConnectedScreen(
    uiState: AuraPodUiState,
    onBackToDevices: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectSoundMode: (SoundMode) -> Unit,
    onToggleAiAutoTune: (Boolean) -> Unit,
    onCycleAiGenre: () -> Unit,
    onApplyPreset: (AudioPreset) -> Unit,
    onSubBassChange: (Int) -> Unit,
    onSurroundChange: (Int) -> Unit,
    onVocalChange: (Int) -> Unit,
    onMicBoostModeChange: (MicBoostMode) -> Unit,
    onSidetoneChange: (Boolean) -> Unit,
    onRenameDevice: (String) -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onForgetDevice: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    var activeSheet by remember { mutableStateOf<ActiveTuningSheet?>(null) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showForgetDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Apple iOS style Top Navigation Bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            IosBackButton(
                label = strings.devices,
                onClick = onBackToDevices,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            Text(
                text = uiState.deviceName,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 92.dp)
            )

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = strings.appSettingsTitle,
                    tint = Color(0xFFB0B0B8),
                    modifier = Modifier.size(23.dp)
                )
            }
        }

        // Scrollable AirPods-Style Settings Content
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
                size = 152.dp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = uiState.deviceName,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White
            )

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = strings.connectedBatteryTemplate.format(uiState.batteryLevel),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                IosBatteryIndicator(levelPercent = uiState.batteryLevel)
            }

            Spacer(modifier = Modifier.height(22.dp))

            // 3-Tab Sliding Segmented Control ("SOUND MODE")
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundModeHeader)

                val modes = SoundMode.entries
                IosSlidingSegmentedControl(
                    options = modes.map { strings.soundModeLabel(it) },
                    selectedIndex = modes.indexOf(uiState.soundMode).coerceAtLeast(0),
                    onOptionSelected = { index -> onSelectSoundMode(modes[index]) }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card 1: SOUND & TUNING
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.soundAndTuningHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    // Row 1: AI Auto-Tune + live simulated genre badge
                    Column(modifier = Modifier.fillMaxWidth()) {
                        IosSettingsRow(
                            title = strings.aiAutoTuneTitle,
                            subtitle = strings.aiAutoTuneSubtitle,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            trailingContent = {
                                IosToggleSwitch(
                                    checked = uiState.aiAutoTune,
                                    onCheckedChange = onToggleAiAutoTune,
                                    checkedTrackColor = IosColors.IosGreen
                                )
                            },
                            onClick = { onToggleAiAutoTune(!uiState.aiAutoTune) }
                        )

                        AnimatedVisibility(
                            visible = uiState.aiAutoTune,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 56.dp, end = 16.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = palette.accent.copy(alpha = 0.16f),
                                    border = BorderStroke(
                                        0.8.dp,
                                        palette.accent.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = onCycleAiGenre)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = 12.dp,
                                            vertical = 6.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        AnimatedContent(
                                            targetState = uiState.activeAiGenre.label,
                                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                                            label = "aiGenreBadge"
                                        ) { genreLabel ->
                                            Text(
                                                text = "${strings.aiActivePrefix} $genreLabel",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = palette.accent
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "• ${strings.aiTapToCycleHint}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 11.sp
                                            ),
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    IosHairlineDivider(startIndent = 56.dp)

                    // Row 2: Sub-Bass (Chest Thump)
                    IosSettingsRow(
                        title = strings.subBassTitle,
                        valueText = strings.formatSubBassValue(uiState.subBass),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Speaker,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = { activeSheet = ActiveTuningSheet.SUB_BASS }
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // Row 3: 3D Surround Width
                    IosSettingsRow(
                        title = strings.surroundWidthTitle,
                        valueText = strings.formatSurroundValue(uiState.surroundWidth),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.SpatialAudioOff,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = { activeSheet = ActiveTuningSheet.SURROUND }
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // Row 4: Vocal Clarity
                    IosSettingsRow(
                        title = strings.vocalClarityTitle,
                        valueText = strings.formatVocalValue(uiState.vocalClarity),
                        showChevron = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        },
                        onClick = { activeSheet = ActiveTuningSheet.VOCAL }
                    )

                    IosHairlineDivider(startIndent = 56.dp)

                    // Row 5: Microphone Boost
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
                        onClick = { activeSheet = ActiveTuningSheet.MIC_BOOST }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Grouped Card 2: DEVICE DETAILS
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
                            "SBC Standard"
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

            // Separate Red Action Card: Forget This Device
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

    // --- Modal Bottom Sheets ---

    when (activeSheet) {
        ActiveTuningSheet.SUB_BASS -> {
            IosModalSheet(onDismissRequest = { activeSheet = null }) {
                Text(
                    text = strings.subBassTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.formatSubBassValue(uiState.subBass),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    ),
                    color = palette.accent
                )
                Spacer(modifier = Modifier.height(14.dp))
                IosSlider(
                    value = uiState.subBass.toFloat(),
                    onValueChange = { onSubBassChange(it.roundToInt()) }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("0%", color = palette.textSecondary, fontSize = 12.sp)
                    Text("50%", color = palette.textSecondary, fontSize = 12.sp)
                    Text("100%", color = palette.textSecondary, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = strings.quickPresetsHeader,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioPreset.entries.forEach { preset ->
                        val selected = uiState.selectedPreset == preset
                        Surface(
                            shape = CircleShape,
                            color = if (selected) palette.accent else IosColors.CardSurfaceElevated,
                            border = BorderStroke(
                                0.8.dp,
                                if (selected) palette.accent else IosColors.Divider
                            ),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onApplyPreset(preset) }
                        ) {
                            Text(
                                text = strings.presetLabel(preset),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                IosPillButton(
                    text = strings.done,
                    onClick = { activeSheet = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        ActiveTuningSheet.SURROUND -> {
            SliderTuningSheet(
                title = strings.surroundWidthTitle,
                formattedValue = strings.formatSurroundValue(uiState.surroundWidth),
                sliderValue = uiState.surroundWidth,
                onSliderChange = onSurroundChange,
                onDismiss = { activeSheet = null }
            )
        }

        ActiveTuningSheet.VOCAL -> {
            SliderTuningSheet(
                title = strings.vocalClarityTitle,
                formattedValue = strings.formatVocalValue(uiState.vocalClarity),
                sliderValue = uiState.vocalClarity,
                onSliderChange = onVocalChange,
                onDismiss = { activeSheet = null }
            )
        }

        ActiveTuningSheet.MIC_BOOST -> {
            IosModalSheet(onDismissRequest = { activeSheet = null }) {
                Text(
                    text = strings.micBoostTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IosColors.CardSurfaceElevated,
                    border = BorderStroke(0.6.dp, IosColors.Divider)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        MicBoostMode.entries.forEachIndexed { index, mode ->
                            val selected = uiState.micBoostMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onMicBoostModeChange(mode) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.micModeLabel(mode),
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (selected) palette.accent else Color.White
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = strings.micModeDescription(mode),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = palette.textSecondary
                                    )
                                }
                                if (selected) {
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (index < MicBoostMode.entries.lastIndex) {
                                IosHairlineDivider(startIndent = 16.dp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = IosColors.CardSurfaceElevated,
                    border = BorderStroke(0.6.dp, IosColors.Divider)
                ) {
                    IosSettingsRow(
                        title = strings.sidetoneTitle,
                        subtitle = strings.sidetoneSubtitle,
                        trailingContent = {
                            IosToggleSwitch(
                                checked = uiState.sidetoneEnabled,
                                onCheckedChange = onSidetoneChange,
                                checkedTrackColor = IosColors.IosGreen
                            )
                        },
                        onClick = { onSidetoneChange(!uiState.sidetoneEnabled) }
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
                IosPillButton(
                    text = strings.done,
                    onClick = { activeSheet = null },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        null -> Unit
    }

    // --- Rename Device Dialog ---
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

    // --- Forget Device Confirmation Dialog ---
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

@Composable
private fun SliderTuningSheet(
    title: String,
    formattedValue: String,
    sliderValue: Int,
    onSliderChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    IosModalSheet(onDismissRequest = onDismiss) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = formattedValue,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp
            ),
            color = palette.accent
        )
        Spacer(modifier = Modifier.height(16.dp))
        IosSlider(
            value = sliderValue.toFloat(),
            onValueChange = { onSliderChange(it.roundToInt()) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0%", color = palette.textSecondary, fontSize = 12.sp)
            Text("50%", color = palette.textSecondary, fontSize = 12.sp)
            Text("100%", color = palette.textSecondary, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(24.dp))
        IosPillButton(
            text = strings.done,
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = 14.dp)
        )
    }
}

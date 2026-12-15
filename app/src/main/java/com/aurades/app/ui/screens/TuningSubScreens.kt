package com.aurades.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.ActiveVoiceInputRoute
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.MicBoostMode
import com.aurades.app.data.SmartMicRoutingMode
import com.aurades.app.data.SubBassPreset
import com.aurades.app.data.SurroundPreset
import com.aurades.app.data.VocalPreset
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosCheckmarkOptionRow
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionFooter
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosSlider
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlin.math.roundToInt

/**
 * Full-screen iOS push sub-page for Sub-Bass (Chest Thump).
 */
@Composable
fun SubBassScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectPreset: (SubBassPreset) -> Unit,
    onValueChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val activePreset = uiState.activeSubBassPreset

    TuningSubPageScaffold(
        title = strings.subBassShortTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        IosSectionHeader(text = strings.smartPresetsHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            SubBassPreset.entries.forEachIndexed { index, preset ->
                IosCheckmarkOptionRow(
                    title = strings.subBassPresetLabel(preset),
                    subtitle = strings.subBassPresetDesc(preset),
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(preset) }
                )
                if (index < SubBassPreset.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        CustomFineTuningCard(
            header = strings.customFineTuningHeader,
            label = strings.intensityLabel,
            percent = uiState.subBass,
            onPercentChange = onValueChange,
            footerDescription = strings.subBassFooterDesc
        )
    }
}

/**
 * Full-screen iOS push sub-page for 3D Surround Width.
 */
@Composable
fun SurroundWidthScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectPreset: (SurroundPreset) -> Unit,
    onValueChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val activePreset = uiState.activeSurroundPreset

    TuningSubPageScaffold(
        title = strings.surroundShortTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        IosSectionHeader(text = strings.smartPresetsHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            SurroundPreset.entries.forEachIndexed { index, preset ->
                IosCheckmarkOptionRow(
                    title = strings.surroundPresetLabel(preset),
                    subtitle = strings.surroundPresetDesc(preset),
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(preset) }
                )
                if (index < SurroundPreset.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        CustomFineTuningCard(
            header = strings.customFineTuningHeader,
            label = strings.intensityLabel,
            percent = uiState.surroundWidth,
            onPercentChange = onValueChange,
            footerDescription = strings.surroundFooterDesc
        )
    }
}

/**
 * Full-screen iOS push sub-page for Vocal Clarity.
 */
@Composable
fun VocalClarityScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectPreset: (VocalPreset) -> Unit,
    onValueChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val activePreset = uiState.activeVocalPreset

    TuningSubPageScaffold(
        title = strings.vocalClarityTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        IosSectionHeader(text = strings.smartPresetsHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            VocalPreset.entries.forEachIndexed { index, preset ->
                IosCheckmarkOptionRow(
                    title = strings.vocalPresetLabel(preset),
                    subtitle = strings.vocalPresetDesc(preset),
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(preset) }
                )
                if (index < VocalPreset.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        CustomFineTuningCard(
            header = strings.customFineTuningHeader,
            label = strings.intensityLabel,
            percent = uiState.vocalClarity,
            onPercentChange = onValueChange,
            footerDescription = strings.vocalFooterDesc
        )
    }
}

/**
 * Full-screen iOS push sub-page for Microphone Boost (Normal, Clear Voice, Outdoor ENC),
 * Sidetone monitoring toggle, and Custom Fine-Tuning microphone gain slider.
 */
@Composable
fun MicrophoneBoostScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectMicMode: (MicBoostMode) -> Unit,
    onSelectSmartMicMode: (SmartMicRoutingMode) -> Unit,
    onToggleSidetone: (Boolean) -> Unit,
    onMicGainChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    val smartStatus = uiState.smartMicStatus
    val isPhoneRoute = smartStatus.activeRoute == ActiveVoiceInputRoute.PHONE_MIC

    TuningSubPageScaffold(
        title = strings.micBoostTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        // Smart Distance Auto-Switch Mic (Discord / Messenger / Telegram / Gaming Calls)
        IosSectionHeader(text = strings.smartMicHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            // Live translucent frosted status pill showing active voice input route
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isPhoneRoute) IosColors.IosGreen else palette.accent)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.smartMicLiveStatusLabel(smartStatus),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color.White
                    )
                    val rssi = smartStatus.lastRssiDbm
                    if (smartStatus.mode == SmartMicRoutingMode.AUTO_DISTANCE && smartStatus.rssiAvailable && rssi != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${rssi} dBm",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = palette.textSecondary
                        )
                    }
                }
            }

            IosHairlineDivider(startIndent = 16.dp)

            SmartMicRoutingMode.entries.forEachIndexed { index, routingMode ->
                IosCheckmarkOptionRow(
                    title = strings.smartMicModeLabel(routingMode),
                    subtitle = strings.smartMicModeDesc(routingMode),
                    selected = uiState.smartMicMode == routingMode,
                    onClick = { onSelectSmartMicMode(routingMode) }
                )
                if (index < SmartMicRoutingMode.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }
        IosSectionFooter(text = strings.smartMicFooterDesc)

        Spacer(modifier = Modifier.height(24.dp))

        IosSectionHeader(text = strings.smartPresetsHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            MicBoostMode.entries.forEachIndexed { index, mode ->
                IosCheckmarkOptionRow(
                    title = strings.micModeLabel(mode),
                    subtitle = strings.micModeDescription(mode),
                    selected = uiState.micBoostMode == mode,
                    onClick = { onSelectMicMode(mode) }
                )
                if (index < MicBoostMode.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        IosSectionHeader(text = strings.sidetoneHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            IosSettingsRow(
                title = strings.sidetoneTitle,
                subtitle = strings.sidetoneSubtitle,
                trailingContent = {
                    IosToggleSwitch(
                        checked = uiState.sidetoneEnabled,
                        onCheckedChange = onToggleSidetone,
                        checkedTrackColor = IosColors.IosGreen
                    )
                },
                onClick = { onToggleSidetone(!uiState.sidetoneEnabled) }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        CustomFineTuningCard(
            header = strings.customFineTuningHeader,
            label = strings.micGainLabel,
            percent = uiState.micGain,
            onPercentChange = onMicGainChange,
            footerDescription = strings.micFooterDesc
        )
    }
}

@Composable
private fun TuningSubPageScaffold(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.16f, glowIntensity = 0.78f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            IosNavigationBar(
                title = title,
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
                content()
                Spacer(modifier = Modifier.height(34.dp))
            }
        }
    }
}

@Composable
private fun CustomFineTuningCard(
    header: String,
    label: String,
    percent: Int,
    onPercentChange: (Int) -> Unit,
    footerDescription: String
) {
    val palette = LocalAuraPalette.current

    IosSectionHeader(text = header)
    IosGroupedCard(cornerRadius = 16.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.5.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    ),
                    color = palette.accent
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            IosSlider(
                value = percent.toFloat(),
                onValueChange = { onPercentChange(it.roundToInt()) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "0%",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Text(
                    text = "50%",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                Text(
                    text = "100%",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
    }

    IosSectionFooter(text = footerDescription)
}

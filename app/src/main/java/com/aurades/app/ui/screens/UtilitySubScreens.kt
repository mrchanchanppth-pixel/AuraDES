package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.FocusSoundOption
import com.aurades.app.data.SleepTimerPreset
import com.aurades.app.data.UtilityHelpers
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosCheckmarkOptionRow
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionFooter
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosSlider
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

// =========================================================================
// 1. Safe Volume Limiter Sub-Page (ON/OFF toggle + 70% - 100% slider)
// =========================================================================

@Composable
fun SafeVolumeScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onLimitChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    val sliderAlpha by animateFloatAsState(
        targetValue = if (uiState.safeVolumeEnabled) 1f else 0.45f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "safeVolumeAlpha"
    )
    val isSafeLevel = uiState.safeVolumeLimit <= 85
    val badgeColor = if (isSafeLevel) IosColors.IosGreen else IosColors.IosOrange

    UtilitySubPageScaffold(
        title = strings.safeVolumeTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        IosGroupedCard(cornerRadius = 16.dp) {
            IosSettingsRow(
                title = strings.safeVolumeToggleTitle,
                subtitle = strings.safeVolumeToggleSubtitle,
                trailingContent = {
                    IosToggleSwitch(
                        checked = uiState.safeVolumeEnabled,
                        onCheckedChange = onToggleEnabled,
                        checkedTrackColor = IosColors.IosGreen
                    )
                },
                onClick = { onToggleEnabled(!uiState.safeVolumeEnabled) }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        IosSectionHeader(text = strings.safeVolumeLimitHeader)
        IosGroupedCard(
            cornerRadius = 16.dp,
            modifier = Modifier.alpha(sliderAlpha)
        ) {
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
                        text = strings.safeVolumeLimitLabel,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.5.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "${uiState.safeVolumeLimit}%",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        ),
                        color = if (uiState.safeVolumeEnabled) palette.accent else palette.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                IosSlider(
                    value = uiState.safeVolumeLimit.toFloat(),
                    onValueChange = {
                        if (uiState.safeVolumeEnabled) {
                            onLimitChange(it.roundToInt())
                        }
                    },
                    valueRange = UtilityHelpers.SAFE_VOLUME_MIN.toFloat()..UtilityHelpers.SAFE_VOLUME_MAX.toFloat()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("70%", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text("85%", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text("100%", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }

                if (uiState.safeVolumeEnabled) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(
                        shape = CircleShape,
                        color = badgeColor.copy(alpha = 0.14f),
                        border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = if (isSafeLevel) strings.safeVolumeBadgeSafe else strings.safeVolumeBadgeHigh,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            ),
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        IosSectionFooter(text = strings.safeVolumeFooterDesc)
    }
}

// =========================================================================
// 2. Sleep Timer Sub-Page (Checkmark presets + Live Circular Countdown UI)
// =========================================================================

@Composable
fun SleepTimerScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectPreset: (SleepTimerPreset) -> Unit,
    onTogglePause: () -> Unit,
    onCancelTimer: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    UtilitySubPageScaffold(
        title = strings.sleepTimerTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        // Animated Live Countdown Card
        AnimatedVisibility(
            visible = uiState.isSleepTimerActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            val totalSecs = uiState.sleepTimerPreset.totalSeconds.coerceAtLeast(1)
            val progress by animateFloatAsState(
                targetValue = (uiState.sleepTimerRemainingSeconds.toFloat() / totalSecs.toFloat())
                    .coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 350),
                label = "sleepCountdownRing"
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                IosGroupedCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier.size(168.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val strokePx = 9.dp.toPx()
                                val inset = strokePx / 2f
                                val arcSize = Size(size.width - strokePx, size.height - strokePx)

                                drawArc(
                                    color = IosColors.Divider,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = if (uiState.sleepTimerPaused) IosColors.IosOrange else palette.accent,
                                    startAngle = -90f,
                                    sweepAngle = 360f * progress,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = UtilityHelpers.formatCountdown(uiState.sleepTimerRemainingSeconds),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = 34.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = strings.sleepTimerPresetLabel(uiState.sleepTimerPreset),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = if (uiState.sleepTimerPaused) {
                                strings.sleepTimerPausedSubtitle
                            } else {
                                strings.sleepTimerActiveSubtitle
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IosPillButton(
                                text = if (uiState.sleepTimerPaused) {
                                    strings.sleepTimerResumeButton
                                } else {
                                    strings.sleepTimerPauseButton
                                },
                                onClick = onTogglePause,
                                containerColor = palette.accent,
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier.weight(1f)
                            )

                            IosPillButton(
                                text = strings.sleepTimerCancelButton,
                                onClick = onCancelTimer,
                                containerColor = IosColors.CardSurfaceElevated,
                                contentColor = IosColors.DestructiveRed,
                                borderColor = IosColors.Divider,
                                contentPadding = PaddingValues(vertical = 12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Apple-style Checkmark Preset List
        IosSectionHeader(text = strings.sleepTimerDurationHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            SleepTimerPreset.entries.forEachIndexed { index, preset ->
                IosCheckmarkOptionRow(
                    title = strings.sleepTimerPresetLabel(preset),
                    selected = uiState.sleepTimerPreset == preset,
                    onClick = { onSelectPreset(preset) }
                )
                if (index < SleepTimerPreset.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        IosSectionFooter(text = strings.sleepTimerFooterDesc)
    }
}

// =========================================================================
// 3. Background Focus Sounds Sub-Page (Offline ambient sound previews)
// =========================================================================

@Composable
fun FocusSoundsScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectSound: (FocusSoundOption) -> Unit,
    onSelectCustomTrack: (String) -> Unit,
    onUploadCustomAudio: () -> Unit,
    onDeleteCustomTrack: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onVolumeChange: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    val activeCustomTrack = uiState.activeCustomFocusTrack
    val activeTitle = activeCustomTrack?.displayName ?: strings.focusSoundLabel(uiState.focusSound)

    UtilitySubPageScaffold(
        title = strings.focusSoundsShortTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        // Ambient & Custom Track Preview Visualizer Card
        AnimatedVisibility(
            visible = uiState.hasActiveFocusAudio,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.focusSoundPreviewHeader)
                IosGroupedCard(cornerRadius = 16.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AmbientBarsVisualizer(
                                isPlaying = uiState.focusSoundPlaying,
                                accentColor = palette.accent,
                                modifier = Modifier.size(width = 48.dp, height = 34.dp)
                            )

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    text = if (uiState.focusSoundPlaying) {
                                        strings.focusSoundPlayingStatus
                                    } else {
                                        strings.focusSoundPausedStatus
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.focusSoundPlaying) palette.accent else palette.textSecondary
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = palette.accent,
                                modifier = Modifier.size(40.dp)
                            ) {
                                IconButton(onClick = onTogglePlayPause) {
                                    Icon(
                                        imageVector = if (uiState.focusSoundPlaying) {
                                            Icons.Rounded.Pause
                                        } else {
                                            Icons.Rounded.PlayArrow
                                        },
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        IosHairlineDivider(startIndent = 0.dp)
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.focusSoundVolumeLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                            Text(
                                text = "${uiState.focusSoundVolume}%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = palette.accent
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        IosSlider(
                            value = uiState.focusSoundVolume.toFloat(),
                            onValueChange = { onVolumeChange(it.roundToInt()) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Apple-style Natural Built-In Ambient Sound Selection List
        IosSectionHeader(text = strings.focusSoundsAmbientHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            FocusSoundOption.entries.forEachIndexed { index, option ->
                val isBuiltInSelected = activeCustomTrack == null && uiState.focusSound == option
                IosCheckmarkOptionRow(
                    title = strings.focusSoundLabel(option),
                    subtitle = strings.focusSoundDesc(option),
                    selected = isBuiltInSelected,
                    onClick = { onSelectSound(option) }
                )
                if (index < FocusSoundOption.entries.lastIndex) {
                    IosHairlineDivider(startIndent = 16.dp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // MY UPLOADED SOUNDS Section (+ Upload Custom Audio + Imported Tracks with Delete)
        IosSectionHeader(text = strings.focusSoundUploadedHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            uiState.customFocusTracks.forEachIndexed { index, track ->
                val isTrackSelected = uiState.activeCustomFocusTrackId == track.id
                IosSettingsRow(
                    title = track.displayName,
                    titleColor = if (isTrackSelected) palette.accent else Color.White,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = if (isTrackSelected) palette.accent else palette.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (isTrackSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            IconButton(
                                onClick = { onDeleteCustomTrack(track.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = IosColors.DestructiveRed,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    },
                    onClick = { onSelectCustomTrack(track.id) }
                )
                IosHairlineDivider(startIndent = 16.dp)
            }

            IosSettingsRow(
                title = strings.focusSoundUploadButton,
                titleColor = palette.accent,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AddCircleOutline,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(21.dp)
                    )
                },
                onClick = onUploadCustomAudio
            )
        }

        IosSectionFooter(text = strings.focusSoundFooterDesc)
    }
}

@Composable
private fun AmbientBarsVisualizer(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ambientBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambientBarPhase"
    )

    Canvas(modifier = modifier) {
        val barCount = 5
        val spacing = 4.dp.toPx()
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        val weights = listOf(0.55f, 0.90f, 0.72f, 1.0f, 0.62f)

        for (i in 0 until barCount) {
            val amplitude = if (isPlaying) {
                0.35f + 0.65f * ((sin(phase + i * 1.15f) + 1f) / 2f) * weights[i]
            } else {
                0.22f
            }
            val barHeight = (size.height * amplitude).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + spacing)
            val y = (size.height - barHeight) / 2f
            drawRoundRect(
                color = if (isPlaying) accentColor else IosColors.TextTertiary,
                topLeft = Offset(x, y),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

// =========================================================================
// 4. Audio Balance & Speaker Cleaner Sub-Page (L-R slider + Frequency Wave)
// =========================================================================

@Composable
fun BalanceAndCleanerScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onBalanceChange: (Int) -> Unit,
    onResetBalance: () -> Unit,
    onToggleSpeakerCleaner: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    UtilitySubPageScaffold(
        title = strings.balanceCleanerShortTitle,
        backLabel = uiState.deviceName,
        onBack = onBack
    ) {
        // Left / Right Stereo Audio Balance Card
        IosSectionHeader(text = strings.balanceHeader)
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
                        text = strings.balanceChannelLabel,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.5.sp
                        ),
                        color = Color.White
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = strings.balanceDetailedLabel(uiState.audioBalance),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.accent
                        )
                        if (uiState.audioBalance != 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            TextButton(
                                onClick = onResetBalance,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = strings.resetLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                IosSlider(
                    value = uiState.audioBalance.toFloat(),
                    onValueChange = { onBalanceChange(it.roundToInt()) },
                    valueRange = -50f..50f
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "L",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (uiState.audioBalance < 0) palette.accent else palette.textSecondary
                    )
                    Text(
                        text = strings.balanceCenter,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.audioBalance == 0) Color.White else palette.textSecondary
                    )
                    Text(
                        text = "R",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (uiState.audioBalance > 0) palette.accent else palette.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Speaker Cleaner Card with Pulsing Acoustic Frequency Wave Animation
        IosSectionHeader(text = strings.speakerCleanerHeader)
        IosGroupedCard(cornerRadius = 16.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (uiState.speakerCleanCompleted) {
                            Icons.Rounded.CheckCircle
                        } else {
                            Icons.Rounded.WaterDrop
                        },
                        contentDescription = null,
                        tint = if (uiState.speakerCleanCompleted) IosColors.IosGreen else palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.speakerCleanerTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Custom pulsing multi-layered frequency wave Canvas
                AcousticFrequencyWaveVisualizer(
                    isCleaning = uiState.isSpeakerCleaning,
                    accentColor = palette.accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = when {
                        uiState.isSpeakerCleaning -> strings.speakerCleanerRunningTemplate.format(
                            uiState.speakerCleanSecondsLeft
                        )
                        uiState.speakerCleanCompleted -> strings.speakerCleanerDoneDesc
                        else -> strings.speakerCleanerReadyDesc
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        uiState.isSpeakerCleaning -> palette.accent
                        uiState.speakerCleanCompleted -> IosColors.IosGreen
                        else -> palette.textSecondary
                    },
                    textAlign = TextAlign.Center
                )

                AnimatedVisibility(visible = uiState.isSpeakerCleaning) {
                    val elapsed = (UtilityHelpers.SPEAKER_CLEAN_DURATION_SEC - uiState.speakerCleanSecondsLeft)
                        .coerceIn(0, UtilityHelpers.SPEAKER_CLEAN_DURATION_SEC)
                    val cleanProgress by animateFloatAsState(
                        targetValue = elapsed.toFloat() / UtilityHelpers.SPEAKER_CLEAN_DURATION_SEC.toFloat(),
                        animationSpec = tween(durationMillis = 300),
                        label = "speakerCleanProgress"
                    )
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { cleanProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = palette.accent,
                            trackColor = IosColors.Divider,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                IosPillButton(
                    text = if (uiState.isSpeakerCleaning) {
                        strings.speakerCleanerStopButton
                    } else {
                        strings.speakerCleanerStartButton
                    },
                    onClick = onToggleSpeakerCleaner,
                    containerColor = if (uiState.isSpeakerCleaning) {
                        IosColors.DestructiveRed
                    } else {
                        palette.accent
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 14.dp)
                )
            }
        }

        IosSectionFooter(text = strings.balanceCleanerFooterDesc)
    }
}

@Composable
private fun AcousticFrequencyWaveVisualizer(
    isCleaning: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "acousticWave")
    val waveShift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "waveShift"
    )
    val pulseAmp by transition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wavePulse"
    )
    val activeFactor by animateFloatAsState(
        targetValue = if (isCleaning) 1f else 0.12f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "waveActiveFactor"
    )

    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val maxAmp = (size.height * 0.38f) * activeFactor * (if (isCleaning) pulseAmp else 1f)

        // Subtle center ambient glow while cleaning
        if (isCleaning) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.22f * pulseAmp),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, midY),
                    radius = size.width * 0.45f
                )
            )
        }

        // 3 layered acoustic sine harmonics
        val layers = listOf(
            Triple(1.0f, 3.0f, 1.0f),
            Triple(0.65f, 4.5f, 0.50f),
            Triple(0.40f, 2.0f, 0.28f)
        )

        layers.forEachIndexed { idx, (ampMul, freqMul, alpha) ->
            val path = Path()
            val step = 6f
            var x = 0f
            while (x <= size.width) {
                val normX = x / size.width
                // Taper edges smoothly to zero using a Hann window envelope
                val envelope = sin(normX * PI).toFloat()
                val angle = (normX * freqMul * 2f * PI).toFloat() - waveShift * (1f + idx * 0.35f)
                val y = midY + sin(angle) * maxAmp * ampMul * envelope
                if (x == 0f) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
                x += step
            }
            drawPath(
                path = path,
                color = accentColor.copy(alpha = if (isCleaning) alpha else alpha * 0.55f),
                style = Stroke(
                    width = if (idx == 0) 2.6.dp.toPx() else 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            )
        }
    }
}

@Composable
private fun UtilitySubPageScaffold(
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

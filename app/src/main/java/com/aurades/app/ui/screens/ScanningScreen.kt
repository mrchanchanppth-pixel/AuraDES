package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.ui.components.ConnectedCaseOpenOrbitHero
import com.aurades.app.ui.components.Interactive3DChargingCaseStage
import com.aurades.app.ui.components.IosBatteryIndicator
import com.aurades.app.ui.components.IosFrostedPillButton
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

/**
 * Borderless Home / Device Overview & Bluetooth Connection Screen:
 * - Disconnected: interactive 3D levitating wireless charging case with earbuds visibly resting
 *   inside/hovering above it against pure OLED black (zero MAC/IP addresses, zero bypass).
 * - Connected: borderless pure-OLED showcase (no `CONNECTED DEVICE` label, no card outline)
 *   featuring the choreographed case-opening -> floating cyan/violet 3D earbud orbit animation
 *   and a sleek borderless frosted-pill `Open Sound Controls` CTA floating cleanly below.
 */
@Composable
fun ScanningScreen(
    uiState: AuraPodUiState,
    onOpenSettings: () -> Unit,
    onOpenSoundControls: () -> Unit = {},
    onOpenBluetoothSettings: () -> Unit = {},
    onForgetDevice: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    var showForgetConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: "AuraPod" left + Gear icon right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.appBrandTitle,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )

                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = strings.appSettingsTitle,
                        tint = Color(0xFFB0B0B8),
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            AnimatedContent(
                targetState = uiState.isRealBluetoothConnected,
                transitionSpec = {
                    (fadeIn(tween(340, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(340, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(220, easing = FastOutSlowInEasing))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "deviceOverviewConnectionState"
            ) { isConnected ->
                if (isConnected) {
                    // Borderless Connected Device Overview floating freely on pure OLED black
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))

                        // Choreographed Case Opening -> Interactive Cyan/Violet Floating 3D Orbit
                        ConnectedCaseOpenOrbitHero(stageHeight = 248.dp)

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = uiState.deviceName,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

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
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                    color = Color(0xFFD1D1D6)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                IosBatteryIndicator(levelPercent = battery)
                            } else {
                                Text(
                                    text = strings.connectedStatusOnly,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                    color = Color(0xFFD1D1D6)
                                )
                            }
                        }

                        val codecText = uiState.detectedAudioCodec
                        if (!codecText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = codecText,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(26.dp))

                        // Sleek, borderless frosted-pill CTA floating cleanly over OLED black
                        IosFrostedPillButton(
                            text = strings.overviewSettings.openSoundControlsButton,
                            onClick = onOpenSoundControls,
                            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 15.dp)
                        )

                        Spacer(modifier = Modifier.height(34.dp))

                        IosGroupedCard(cornerRadius = 16.dp) {
                            IosSettingsRow(
                                title = strings.overviewSettings.scanAndSwitchBluetoothLabel,
                                showChevron = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Bluetooth,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(21.dp)
                                    )
                                },
                                onClick = onOpenBluetoothSettings
                            )

                            IosHairlineDivider(startIndent = 56.dp)

                            IosSettingsRow(
                                title = strings.forgetThisDevice,
                                titleColor = IosColors.DestructiveRed,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.LinkOff,
                                        contentDescription = null,
                                        tint = IosColors.DestructiveRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = { showForgetConfirm = true }
                            )
                        }

                        Spacer(modifier = Modifier.height(32.dp))
                    }
                } else {
                    // Clean Disconnected 3D Interactive Charging Case & Bluetooth Scanning Stage
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Interactive3DChargingCaseStage(
                            accentColor = palette.accent,
                            isConnecting = uiState.isConnecting,
                            stageSize = 264.dp
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = strings.noHeadphonesConnected,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = strings.openCaseSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )

                        Spacer(modifier = Modifier.height(22.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = if (uiState.isConnecting) palette.accent else palette.textSecondary,
                                trackColor = IosColors.Divider,
                                strokeWidth = 1.6.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            AnimatedContent(
                                targetState = uiState.isConnecting,
                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                label = "scanningStatusLabel"
                            ) { connecting ->
                                Text(
                                    text = if (connecting) strings.connecting else strings.scanningForDevices,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                    color = if (connecting) palette.accent else palette.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(36.dp))
                    }
                }
            }
        }
    }

    if (showForgetConfirm) {
        AlertDialog(
            onDismissRequest = { showForgetConfirm = false },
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
                        showForgetConfirm = false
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
                TextButton(onClick = { showForgetConfirm = false }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import com.aurades.app.ui.components.DualEarbudSplashEmblem
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosBatteryIndicator
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.ScanningRadarEarbud
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

/**
 * Device Overview & Bluetooth Connection Screen:
 * - Disconnected: clean Apple iOS OLED radar & scanning indicator (zero MAC/IP addresses, zero bypass).
 * - Connected (reached via `< AuraPod` or Android Back without redirect loops): frosted-glass
 *   connected device overview showing real name, live battery %, active codec, `Open Sound Controls`,
 *   Bluetooth settings, and Disconnect / Forget action.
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
        IosAmbientGlassBackdrop(
            glowCenterYFraction = if (uiState.isRealBluetoothConnected) 0.24f else 0.34f,
            glowIntensity = if (uiState.isRealBluetoothConnected) 0.95f else 0.65f
        )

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

            if (uiState.isRealBluetoothConnected) {
                // Connected Device Overview (reached cleanly via `< AuraPod` or System Back)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(14.dp))

                    IosSectionHeader(
                        text = strings.browser.connectedDeviceOverviewHeader,
                        modifier = Modifier.align(Alignment.Start)
                    )

                    IosGroupedCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            DualEarbudSplashEmblem(width = 148.dp, height = 104.dp)

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = uiState.deviceName,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(6.dp))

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

                            val codecText = uiState.detectedAudioCodec
                            if (!codecText.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = codecText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            IosPillButton(
                                text = strings.browser.openSoundControlsButton,
                                onClick = onOpenSoundControls,
                                containerColor = palette.accent,
                                contentColor = Color.White,
                                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 13.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    IosGroupedCard(cornerRadius = 16.dp) {
                        IosSettingsRow(
                            title = strings.browser.scanAndSwitchBluetoothLabel,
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

                    // Bottom breathing room above floating AuraPod | Browser pill switcher
                    Spacer(modifier = Modifier.height(104.dp))
                }
            } else {
                // Clean Disconnected Radar & Scanning Gate
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    ScanningRadarEarbud(
                        accentColor = palette.accent,
                        size = 232.dp
                    )

                    Spacer(modifier = Modifier.height(18.dp))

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

                    Spacer(modifier = Modifier.height(20.dp))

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

                    // Bottom clearance above floating AuraPod | Browser switcher
                    Spacer(modifier = Modifier.height(92.dp))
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

package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.ScanningRadarEarbud
import com.aurades.app.ui.components.TwinEarbudsSmallIcon
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

@Composable
fun ScanningScreen(
    uiState: AuraPodUiState,
    onConnectClick: () -> Unit,
    onPreviewDemoClick: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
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

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Smooth dual-ripple radar around dimmed earbud silhouette
            ScanningRadarEarbud(
                accentColor = palette.accent,
                size = 232.dp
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
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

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

            Spacer(modifier = Modifier.height(32.dp))

            // PAIRED DEVICES card
            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.pairedDevicesHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TwinEarbudsSmallIcon(
                            tint = Color(0xFFD1D1D6),
                            size = 28.dp
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.deviceName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${strings.lastPairedPrefix} ${uiState.deviceMac}",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        IosPillButton(
                            text = strings.connect,
                            onClick = onConnectClick,
                            containerColor = palette.accent,
                            isLoading = uiState.isConnecting,
                            minWidth = 96.dp,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Subtle secondary pill button for offline UI testing
        IosPillButton(
            text = strings.previewDemoMode,
            onClick = onPreviewDemoClick,
            containerColor = Color(0xFF141416),
            contentColor = Color(0xFFE5E5EA),
            borderColor = IosColors.Divider,
            enabled = !uiState.isConnecting,
            contentPadding = PaddingValues(horizontal = 26.dp, vertical = 12.dp),
            modifier = Modifier.padding(bottom = 24.dp)
        )
    }
}

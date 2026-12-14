package com.aurades.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.components.OnboardingEarbudHero
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

@Composable
fun OnboardingScreen(
    uiState: AuraPodUiState,
    onToggleNearby: (Boolean) -> Unit,
    onToggleAudio: (Boolean) -> Unit,
    onToggleAnalyzer: (Boolean) -> Unit,
    onContinue: () -> Unit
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
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            OnboardingEarbudHero(
                accentColor = palette.accent,
                size = 188.dp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = strings.welcomeTitle,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 29.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.welcomeSubtitle,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(modifier = Modifier.height(30.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IosSectionHeader(
                    text = strings.permissionsSectionHint,
                    modifier = Modifier.padding(bottom = 0.dp)
                )

                PermissionCard(
                    icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
                    iconTint = palette.accent,
                    title = strings.permNearbyTitle,
                    subtitle = strings.permNearbySubtitle,
                    checked = uiState.permNearbyDevices,
                    onCheckedChange = onToggleNearby
                )

                PermissionCard(
                    icon = Icons.Rounded.Equalizer,
                    iconTint = palette.accent,
                    title = strings.permAudioTitle,
                    subtitle = strings.permAudioSubtitle,
                    checked = uiState.permAudioProcessing,
                    onCheckedChange = onToggleAudio
                )

                PermissionCard(
                    icon = Icons.Rounded.GraphicEq,
                    iconTint = palette.accent,
                    title = strings.permAnalyzerTitle,
                    subtitle = strings.permAnalyzerSubtitle,
                    checked = uiState.permLiveSoundAnalyzer,
                    onCheckedChange = onToggleAnalyzer
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        IosPillButton(
            text = strings.allowAndContinue,
            onClick = onContinue,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            containerColor = palette.accent
        )
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    IosGroupedCard(cornerRadius = 16.dp) {
        IosSettingsRow(
            title = title,
            subtitle = subtitle,
            leadingIcon = {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconTint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            },
            trailingContent = {
                IosToggleSwitch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    checkedTrackColor = IosColors.IosGreen
                )
            },
            onClick = { onCheckedChange(!checked) }
        )
    }
}

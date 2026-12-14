package com.aurades.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.BuildConfig
import com.aurades.app.data.AccentColorOption
import com.aurades.app.data.AppLanguage
import com.aurades.app.data.AuraPodUiState
import com.aurades.app.data.ManualCheckStatus
import com.aurades.app.ui.components.IosBackButton
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.IosSettingsRow
import com.aurades.app.ui.components.IosSlidingSegmentedControl
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

@Composable
fun AppSettingsScreen(
    uiState: AuraPodUiState,
    onBack: () -> Unit,
    onSelectAccentColor: (AccentColorOption) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleForceAacHd: (Boolean) -> Unit,
    onToggleBackgroundService: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onPreviewForceUpdate: () -> Unit,
    onResetOnboarding: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar: "< Back" + centered "App Settings" + hairline divider (matches mockup 1797236646521.jpg)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            IosBackButton(
                label = strings.back,
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            Text(
                text = strings.appSettingsTitle,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                ),
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        HorizontalDivider(
            thickness = 0.6.dp,
            color = IosColors.Divider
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
                IosSettingsRow(
                    title = strings.appThemeLabel,
                    valueText = strings.oledDarkValue,
                    showChevron = true
                )

                IosHairlineDivider(startIndent = 16.dp)

                // Accent Color 5 glowing circles with checkmark
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.accentColorLabel,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = Color.White
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AccentColorOption.entries.forEach { option ->
                            AccentColorCircle(
                                option = option,
                                isSelected = uiState.accentColor == option,
                                onClick = { onSelectAccentColor(option) }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 2. LANGUAGE
            IosSectionHeader(text = strings.languageHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosSettingsRow(
                    title = strings.languageLabel,
                    valueText = if (uiState.language == AppLanguage.ENGLISH) {
                        "English / ភាសាខ្មែរ"
                    } else {
                        "ភាសាខ្មែរ / English"
                    },
                    showChevron = true,
                    onClick = {
                        val next = if (uiState.language == AppLanguage.ENGLISH) {
                            AppLanguage.KHMER
                        } else {
                            AppLanguage.ENGLISH
                        }
                        onSelectLanguage(next)
                    }
                )

                IosHairlineDivider(startIndent = 16.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    val languages = AppLanguage.entries
                    IosSlidingSegmentedControl(
                        options = listOf(strings.languageEnglish, strings.languageKhmer),
                        selectedIndex = languages.indexOf(uiState.language).coerceAtLeast(0),
                        onOptionSelected = { index -> onSelectLanguage(languages[index]) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // 3. AUDIO ENGINE (matches attached mockup 1797236646521.jpg)
            IosSectionHeader(text = strings.audioEngineHeader)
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

            // 4. SYSTEM & UPDATES
            IosSectionHeader(text = strings.systemAndUpdatesHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                // Check for Updates row showing v1.0.0 + live status feedback
                Column(modifier = Modifier.fillMaxWidth()) {
                    IosSettingsRow(
                        title = strings.checkForUpdatesLabel,
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (uiState.manualCheckStatus == ManualCheckStatus.CHECKING) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = palette.accent,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                    color = palette.textSecondary
                                )
                            }
                        },
                        onClick = onCheckForUpdates
                    )

                    AnimatedVisibility(visible = uiState.manualCheckStatus != ManualCheckStatus.IDLE) {
                        val (statusText, statusColor) = when (uiState.manualCheckStatus) {
                            ManualCheckStatus.CHECKING -> strings.checkingUpdatesStatus to palette.accent
                            ManualCheckStatus.UP_TO_DATE -> strings.upToDateStatus to IosColors.IosGreen
                            ManualCheckStatus.OFFLINE_ERROR -> strings.offlineErrorStatus to IosColors.IosOrange
                            ManualCheckStatus.IDLE -> "" to palette.textSecondary
                        }
                        if (statusText.isNotEmpty()) {
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = statusColor,
                                modifier = Modifier.padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = 12.dp
                                )
                            )
                        }
                    }
                }

                IosHairlineDivider(startIndent = 16.dp)

                // Preview Force Update Modal row
                IosSettingsRow(
                    title = strings.previewForceUpdateLabel,
                    titleColor = palette.accent,
                    showChevron = true,
                    onClick = onPreviewForceUpdate
                )

                IosHairlineDivider(startIndent = 16.dp)

                // Reset Onboarding row
                IosSettingsRow(
                    title = strings.resetOnboardingLabel,
                    titleColor = IosColors.DestructiveRed,
                    showChevron = true,
                    onClick = onResetOnboarding
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Footer matching mockup 1797236646521.jpg
            Text(
                text = strings.settingsFooter,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = IosColors.TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp)
            )
        }
    }
}

@Composable
private fun AccentColorCircle(
    option: AccentColorOption,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "accentCircleScale"
    )

    Box(
        modifier = Modifier
            .size(30.dp)
            .scale(scale)
            .shadow(
                elevation = if (isSelected) 10.dp else 0.dp,
                shape = CircleShape,
                ambientColor = option.color,
                spotColor = option.color
            )
            .clip(CircleShape)
            .background(option.color)
            .then(
                if (isSelected) {
                    Modifier.border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = option.displayNameEn,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

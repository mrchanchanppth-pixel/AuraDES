package com.aurades.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aurades.app.audio.DumpSessionDiscoverer
import com.aurades.app.data.OnboardingWizardLogic
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.delay

/**
 * 4-Step Apple iOS OLED Dark Mode Setup Wizard ("Step 1 of 4" -> "Start Using AuraPod"):
 * - Step 1: Bluetooth & Nearby Devices (Mandatory)
 * - Step 2: Live Connection Notification (Mandatory)
 * - Step 3: Background Stability / Unrestricted Battery
 * - Step 4: Advanced Audio Engine (DUMP / USB Debugging — Optional & Recommended)
 */
@Composable
fun OnboardingScreen(
    onPermissionsUpdated: () -> Unit,
    onContinue: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var btGranted by remember { mutableStateOf(checkBluetoothWizardPermissions(context)) }
    var btRequestedOnce by rememberSaveable { mutableStateOf(false) }

    var notifGranted by remember { mutableStateOf(checkNotificationWizardPermission(context)) }
    var notifRequestedOnce by rememberSaveable { mutableStateOf(false) }

    var batteryUnrestricted by remember { mutableStateOf(checkBatteryUnrestricted(context)) }
    var batterySettingsOpened by rememberSaveable { mutableStateOf(false) }

    var dumpGranted by remember { mutableStateOf(DumpSessionDiscoverer.isDumpPermissionGranted(context)) }
    var guideExpanded by rememberSaveable { mutableStateOf(false) }
    var adbCopied by remember { mutableStateOf(false) }

    val adbCommand = remember(context.packageName) {
        DumpSessionDiscoverer.buildAdbGrantCommand(context.packageName)
    }

    fun refreshAllPermissionStates() {
        btGranted = checkBluetoothWizardPermissions(context)
        notifGranted = checkNotificationWizardPermission(context)
        batteryUnrestricted = checkBatteryUnrestricted(context)
        dumpGranted = DumpSessionDiscoverer.isDumpPermissionGranted(context)
        onPermissionsUpdated()
    }

    // Auto-refresh permissions whenever returning from Android System / Battery / App Info Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAllPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(adbCopied) {
        if (adbCopied) {
            delay(2_200L)
            adbCopied = false
        }
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        btRequestedOnce = true
        refreshAllPermissionStates()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        notifRequestedOnce = true
        refreshAllPermissionStates()
    }

    val batteryConfigured = batteryUnrestricted || batterySettingsOpened
    val canAdvance = OnboardingWizardLogic.canAdvanceStep(
        stepIndex = currentStep,
        bluetoothGranted = btGranted,
        notificationsGranted = notifGranted,
        batteryConfigured = batteryConfigured
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
    ) {
        // Top Wizard Bar: Back (Steps 2-4) + "Step X of 4" + Progress Pills
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
        ) {
            if (currentStep > 0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { currentStep = (currentStep - 1).coerceAtLeast(0) }
                        .padding(vertical = 4.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = strings.back,
                        tint = palette.accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = strings.back,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = palette.accent
                    )
                }
            }

            Text(
                text = strings.wizardStepTemplate.format(currentStep + 1),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                ),
                color = palette.textSecondary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Apple-style 4-Segment Progress Indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (step in 0 until OnboardingWizardLogic.TOTAL_STEPS) {
                val filled = step <= currentStep
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (filled) palette.accent else IosColors.Divider)
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Animated Step Content
        val stepSlideSpec = spring<IntOffset>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 380f
        )

        AnimatedContent(
            targetState = currentStep,
            transitionSpec = {
                val forward = targetState > initialState
                if (forward) {
                    (slideInHorizontally(stepSlideSpec) { it / 2 } + fadeIn()) togetherWith
                        (slideOutHorizontally(stepSlideSpec) { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally(stepSlideSpec) { -it / 2 } + fadeIn()) togetherWith
                        (slideOutHorizontally(stepSlideSpec) { it / 3 } + fadeOut())
                }
            },
            modifier = Modifier.weight(1f),
            label = "onboardingWizardStep"
        ) { step ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (step) {
                    0 -> {
                        WizardStepHero(
                            icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
                            accentColor = if (btGranted) IosColors.IosGreen else palette.accent,
                            badgeText = if (btGranted) strings.wizardGrantedBadge else strings.wizardRequiredBadge,
                            badgeColor = if (btGranted) IosColors.IosGreen else IosColors.IosOrange,
                            title = strings.wizardStep1Title,
                            subtitle = strings.wizardStep1Subtitle
                        )

                        Spacer(modifier = Modifier.height(28.dp))

                        IosGroupedCard(cornerRadius = 16.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WizardStatusRow(
                                    label = "BLUETOOTH_CONNECT & SCAN",
                                    ok = btGranted,
                                    statusText = if (btGranted) strings.wizardGrantedBadge else strings.wizardNotGrantedBadge
                                )

                                if (!btGranted) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    IosPillButton(
                                        text = strings.wizardStep1Action,
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                bluetoothLauncher.launch(
                                                    arrayOf(
                                                        Manifest.permission.BLUETOOTH_CONNECT,
                                                        Manifest.permission.BLUETOOTH_SCAN
                                                    )
                                                )
                                            } else {
                                                refreshAllPermissionStates()
                                            }
                                        },
                                        containerColor = palette.accent,
                                        contentPadding = PaddingValues(vertical = 13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (btRequestedOnce) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        TextButton(onClick = { openAppDetailsSettings(context) }) {
                                            Text(
                                                text = strings.wizardOpenSettingsFallback,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        WizardStepHero(
                            icon = Icons.Rounded.NotificationsActive,
                            accentColor = if (notifGranted) IosColors.IosGreen else palette.accent,
                            badgeText = if (notifGranted) strings.wizardGrantedBadge else strings.wizardRequiredBadge,
                            badgeColor = if (notifGranted) IosColors.IosGreen else IosColors.IosOrange,
                            title = strings.wizardStep2Title,
                            subtitle = strings.wizardStep2Subtitle
                        )

                        Spacer(modifier = Modifier.height(28.dp))

                        IosGroupedCard(cornerRadius = 16.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WizardStatusRow(
                                    label = "POST_NOTIFICATIONS",
                                    ok = notifGranted,
                                    statusText = if (notifGranted) strings.wizardGrantedBadge else strings.wizardNotGrantedBadge
                                )

                                if (!notifGranted) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    IosPillButton(
                                        text = strings.wizardStep2Action,
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                            } else {
                                                refreshAllPermissionStates()
                                            }
                                        },
                                        containerColor = palette.accent,
                                        contentPadding = PaddingValues(vertical = 13.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    if (notifRequestedOnce) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        TextButton(onClick = { openNotificationSettings(context) }) {
                                            Text(
                                                text = strings.wizardOpenSettingsFallback,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        WizardStepHero(
                            icon = Icons.Rounded.BatteryChargingFull,
                            accentColor = if (batteryUnrestricted) IosColors.IosGreen else palette.accent,
                            badgeText = if (batteryUnrestricted) strings.wizardStep3ConfiguredBadge else strings.wizardRequiredBadge,
                            badgeColor = if (batteryUnrestricted) IosColors.IosGreen else palette.accent,
                            title = strings.wizardStep3Title,
                            subtitle = strings.wizardStep3Subtitle
                        )

                        Spacer(modifier = Modifier.height(28.dp))

                        IosGroupedCard(cornerRadius = 16.dp) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                WizardStatusRow(
                                    label = "Battery Mode",
                                    ok = batteryUnrestricted,
                                    statusText = if (batteryUnrestricted) {
                                        strings.wizardStep3ConfiguredBadge
                                    } else {
                                        "Battery Optimized"
                                    }
                                )

                                Spacer(modifier = Modifier.height(16.dp))

                                IosPillButton(
                                    text = strings.wizardStep3Action,
                                    onClick = {
                                        batterySettingsOpened = true
                                        openBatteryOptimizationSettings(context)
                                    },
                                    containerColor = if (batteryUnrestricted) IosColors.CardSurfaceElevated else palette.accent,
                                    contentColor = Color.White,
                                    borderColor = if (batteryUnrestricted) IosColors.Divider else null,
                                    contentPadding = PaddingValues(vertical = 13.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (!batteryUnrestricted) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    TextButton(
                                        onClick = {
                                            batterySettingsOpened = true
                                            openAppDetailsSettings(context)
                                        }
                                    ) {
                                        Text(
                                            text = strings.wizardOpenSettingsFallback,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        WizardStepHero(
                            icon = Icons.Rounded.Terminal,
                            accentColor = if (dumpGranted) IosColors.IosGreen else palette.accent,
                            badgeText = if (dumpGranted) strings.wizardActiveBadge else strings.wizardOptionalBadge,
                            badgeColor = if (dumpGranted) IosColors.IosGreen else palette.accent,
                            title = strings.wizardStep4Title,
                            subtitle = strings.wizardStep4Subtitle
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        IosGroupedCard(cornerRadius = 16.dp) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    WizardStatusRow(
                                        label = "android.permission.DUMP",
                                        ok = dumpGranted,
                                        statusText = if (dumpGranted) strings.wizardActiveBadge else strings.wizardNotGrantedBadge
                                    )

                                    if (!dumpGranted) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            WizardCompactActionButton(
                                                label = if (adbCopied) strings.audioDiagnosticsCopiedLabel else strings.audioDiagnosticsCopyAdbButton,
                                                icon = if (adbCopied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                                backgroundColor = if (adbCopied) IosColors.IosGreen else palette.accent,
                                                onClick = {
                                                    copyWizardText(context, "AuraPod ADB Grant", adbCommand)
                                                    adbCopied = true
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                            WizardCompactActionButton(
                                                label = strings.wizardStep4Recheck,
                                                icon = Icons.Rounded.Refresh,
                                                backgroundColor = IosColors.CardSurfaceElevated,
                                                onClick = { refreshAllPermissionStates() },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                if (!dumpGranted) {
                                    IosHairlineDivider(startIndent = 16.dp)

                                    // Clean expandable Apple-style disclosure guide (NO bottom sheet)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { guideExpanded = !guideExpanded }
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = strings.wizardStep4GuideToggle,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = palette.accent
                                        )
                                        Icon(
                                            imageVector = if (guideExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = null,
                                            tint = palette.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    AnimatedVisibility(
                                        visible = guideExpanded,
                                        enter = fadeIn() + expandVertically(),
                                        exit = fadeOut() + shrinkVertically()
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            GuideStepLine(
                                                number = "1",
                                                text = "Open Settings → About Phone and tap Software Version 7 times to unlock Developer Options."
                                            )
                                            GuideStepLine(
                                                number = "2",
                                                text = "Open Developer Options and turn ON USB Debugging."
                                            )
                                            GuideStepLine(
                                                number = "3",
                                                text = "Connect to your PC and run this ADB command:"
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFF0D0D0F))
                                                    .border(1.dp, IosColors.Divider, RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                            ) {
                                                Text(
                                                    text = adbCommand,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.5.sp,
                                                        lineHeight = 16.sp
                                                    ),
                                                    color = Color(0xFFD1D1D6)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }

        // Bottom Primary Wizard Action ("Next" on Steps 1-3, "Start Using AuraPod" on Step 4)
        val isLastStep = currentStep == OnboardingWizardLogic.TOTAL_STEPS - 1
        IosPillButton(
            text = if (isLastStep) strings.wizardStartButton else strings.wizardNextButton,
            onClick = {
                if (!canAdvance) return@IosPillButton
                if (isLastStep) {
                    onContinue()
                } else {
                    currentStep += 1
                }
            },
            enabled = canAdvance,
            containerColor = if (canAdvance) palette.accent else IosColors.CardSurfaceElevated,
            contentColor = if (canAdvance) Color.White else IosColors.TextTertiary,
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (canAdvance) 1f else 0.6f)
                .padding(bottom = 20.dp)
        )
    }
}

@Composable
private fun WizardStepHero(
    icon: ImageVector,
    accentColor: Color,
    badgeText: String,
    badgeColor: Color,
    title: String,
    subtitle: String
) {
    Spacer(modifier = Modifier.height(8.dp))

    Box(
        modifier = Modifier
            .size(84.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(accentColor.copy(alpha = 0.16f))
            .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(40.dp)
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    Surface(
        shape = CircleShape,
        color = badgeColor.copy(alpha = 0.15f),
        border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.4f))
    ) {
        Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontSize = 25.sp,
            fontWeight = FontWeight.Bold
        ),
        color = Color.White,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.5.sp,
            lineHeight = 20.sp
        ),
        color = IosColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 8.dp)
    )
}

@Composable
private fun WizardStatusRow(
    label: String,
    ok: Boolean,
    statusText: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 13.5.sp
            ),
            color = Color.White
        )
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            ),
            color = if (ok) IosColors.IosGreen else IosColors.IosOrange
        )
    }
}

@Composable
private fun WizardCompactActionButton(
    label: String,
    icon: ImageVector,
    backgroundColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp
            ),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun GuideStepLine(number: String, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp)
                .clip(CircleShape)
                .background(IosColors.Divider),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
            color = IosColors.TextSecondary,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun checkBluetoothWizardPermissions(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    val connect = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT
    ) == PackageManager.PERMISSION_GRANTED
    val scan = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_SCAN
    ) == PackageManager.PERMISSION_GRANTED
    return connect && scan
}

private fun checkNotificationWizardPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}

private fun checkBatteryUnrestricted(context: Context): Boolean {
    return try {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    } catch (_: Exception) {
        false
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            openAppDetailsSettings(context)
        }
    }
}

private fun openNotificationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        openAppDetailsSettings(context)
    }
}

private fun openAppDetailsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore on restricted OEM profiles
    }
}

private fun copyWizardText(context: Context, label: String, text: String) {
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: Exception) {
        // Ignore
    }
}

package com.aurades.app.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aurades.app.data.PermissionGateLogic
import com.aurades.app.data.RequiredPermissionItem
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.components.IosSectionFooter
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.components.OnboardingEarbudHero
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

/**
 * Shared real Android OS permission verifier used by both [OnboardingScreen] and [AuraPodApp].
 */
object CorePermissionChecker {
    fun hasBluetoothPermissions(context: Context): Boolean {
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

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isBatteryUnrestricted(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } catch (_: Exception) {
            false
        }
    }

    fun areAllCorePermissionsGranted(context: Context): Boolean {
        return PermissionGateLogic.allGranted(
            bluetoothGranted = hasBluetoothPermissions(context),
            notificationsGranted = hasNotificationPermission(context),
            batteryUnrestricted = isBatteryUnrestricted(context)
        )
    }
}

/**
 * Single-Screen Strict OS-Verified Apple iOS Permission Gate (no multi-step "Next" wizard).
 *
 * Displays 3 live tappable rows inside one elevated OLED card:
 * 1. Nearby Devices (Bluetooth) — BLUETOOTH_CONNECT & BLUETOOTH_SCAN
 * 2. Live Status Notification — POST_NOTIFICATIONS
 * 3. Unrestricted Background Audio — PowerManager.isIgnoringBatteryOptimizations
 *
 * Strict lock: "Allow & Enable" triggers the next missing native OS dialog sequentially and
 * NEVER enters the app until all 3 real OS grants return true ("Continue to AuraPod").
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

    var btGranted by remember { mutableStateOf(CorePermissionChecker.hasBluetoothPermissions(context)) }
    var notifGranted by remember { mutableStateOf(CorePermissionChecker.hasNotificationPermission(context)) }
    var batteryUnrestricted by remember { mutableStateOf(CorePermissionChecker.isBatteryUnrestricted(context)) }

    var btPromptAttempted by rememberSaveable { mutableStateOf(false) }
    var notifPromptAttempted by rememberSaveable { mutableStateOf(false) }
    var sequentialChainActive by remember { mutableStateOf(false) }

    fun refreshRealOsGrants() {
        btGranted = CorePermissionChecker.hasBluetoothPermissions(context)
        notifGranted = CorePermissionChecker.hasNotificationPermission(context)
        batteryUnrestricted = CorePermissionChecker.isBatteryUnrestricted(context)
        onPermissionsUpdated()
    }

    // Re-verify actual Android OS grants immediately on every ON_RESUME
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshRealOsGrants()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        notifPromptAttempted = true
        refreshRealOsGrants()
        if (sequentialChainActive) {
            if (CorePermissionChecker.hasNotificationPermission(context) &&
                !CorePermissionChecker.isBatteryUnrestricted(context)
            ) {
                sequentialChainActive = false
                openBatteryExemptionPrompt(context)
            } else {
                sequentialChainActive = false
            }
        }
    }

    val bluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        btPromptAttempted = true
        refreshRealOsGrants()
        if (sequentialChainActive) {
            if (CorePermissionChecker.hasBluetoothPermissions(context)) {
                val next = PermissionGateLogic.nextMissingPermission(
                    bluetoothGranted = true,
                    notificationsGranted = CorePermissionChecker.hasNotificationPermission(context),
                    batteryUnrestricted = CorePermissionChecker.isBatteryUnrestricted(context)
                )
                when (next) {
                    RequiredPermissionItem.NOTIFICATIONS -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    RequiredPermissionItem.UNRESTRICTED_BATTERY -> {
                        sequentialChainActive = false
                        openBatteryExemptionPrompt(context)
                    }

                    else -> sequentialChainActive = false
                }
            } else {
                sequentialChainActive = false
            }
        }
    }

    fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            refreshRealOsGrants()
            return
        }
        val activity = context.findActivity()
        val permanentlyDenied = btPromptAttempted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.BLUETOOTH_CONNECT) &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.BLUETOOTH_SCAN)
        if (permanentlyDenied) {
            sequentialChainActive = false
            openAppInfoSettings(context)
        } else {
            bluetoothLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            )
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            refreshRealOsGrants()
            return
        }
        val activity = context.findActivity()
        val permanentlyDenied = notifPromptAttempted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)
        if (permanentlyDenied) {
            sequentialChainActive = false
            openAppNotificationSettings(context)
        } else {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val allGranted = PermissionGateLogic.allGranted(
        bluetoothGranted = btGranted,
        notificationsGranted = notifGranted,
        batteryUnrestricted = batteryUnrestricted
    )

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
            Spacer(modifier = Modifier.height(22.dp))

            OnboardingEarbudHero(
                accentColor = if (allGranted) IosColors.IosGreen else palette.accent,
                size = 176.dp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = strings.welcomeTitle,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 28.sp,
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

            Spacer(modifier = Modifier.height(28.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                IosSectionHeader(text = strings.permGateSectionHeader)

                IosGroupedCard(cornerRadius = 16.dp) {
                    // 1. Nearby Devices (Bluetooth)
                    StrictPermissionRow(
                        icon = Icons.AutoMirrored.Rounded.BluetoothSearching,
                        title = strings.permGateBluetoothTitle,
                        subtitle = strings.permGateBluetoothSubtitle,
                        granted = btGranted,
                        allowedBadge = strings.permGateAllowedBadge,
                        requiredBadge = strings.permGateRequiredBadge,
                        onClick = {
                            if (!btGranted) {
                                sequentialChainActive = false
                                requestBluetoothPermission()
                            }
                        }
                    )

                    IosHairlineDivider(startIndent = 64.dp)

                    // 2. Live Status Notification
                    StrictPermissionRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = strings.permGateNotificationTitle,
                        subtitle = strings.permGateNotificationSubtitle,
                        granted = notifGranted,
                        allowedBadge = strings.permGateAllowedBadge,
                        requiredBadge = strings.permGateRequiredBadge,
                        onClick = {
                            if (!notifGranted) {
                                sequentialChainActive = false
                                requestNotificationPermission()
                            }
                        }
                    )

                    IosHairlineDivider(startIndent = 64.dp)

                    // 3. Unrestricted Background Audio
                    StrictPermissionRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = strings.permGateBatteryTitle,
                        subtitle = strings.permGateBatterySubtitle,
                        granted = batteryUnrestricted,
                        allowedBadge = strings.permGateAllowedBadge,
                        requiredBadge = strings.permGateRequiredBadge,
                        onClick = {
                            if (!batteryUnrestricted) {
                                sequentialChainActive = false
                                openBatteryExemptionPrompt(context)
                            }
                        }
                    )
                }

                IosSectionFooter(text = strings.permGateFooterHint)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        // Strict Lock CTA: triggers next missing native OS dialog sequentially, NEVER bypasses
        IosPillButton(
            text = if (allGranted) strings.permGateContinueButton else strings.permGateAllowEnableButton,
            onClick = {
                refreshRealOsGrants()
                val nextMissing = PermissionGateLogic.nextMissingPermission(
                    bluetoothGranted = CorePermissionChecker.hasBluetoothPermissions(context),
                    notificationsGranted = CorePermissionChecker.hasNotificationPermission(context),
                    batteryUnrestricted = CorePermissionChecker.isBatteryUnrestricted(context)
                )
                when (nextMissing) {
                    RequiredPermissionItem.BLUETOOTH -> {
                        sequentialChainActive = true
                        requestBluetoothPermission()
                    }

                    RequiredPermissionItem.NOTIFICATIONS -> {
                        sequentialChainActive = true
                        requestNotificationPermission()
                    }

                    RequiredPermissionItem.UNRESTRICTED_BATTERY -> {
                        sequentialChainActive = false
                        openBatteryExemptionPrompt(context)
                    }

                    null -> {
                        // Strict final OS verification before unlocking AuraPod Pro
                        if (CorePermissionChecker.areAllCorePermissionsGranted(context)) {
                            onContinue()
                        }
                    }
                }
            },
            containerColor = if (allGranted) IosColors.IosGreen else palette.accent,
            contentColor = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        )
    }
}

@Composable
private fun StrictPermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    allowedBadge: String,
    requiredBadge: String,
    onClick: () -> Unit
) {
    val palette = LocalAuraPalette.current
    val badgeColor = if (granted) IosColors.IosGreen else IosColors.IosOrange
    val iconColor = if (granted) IosColors.IosGreen else palette.accent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !granted, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconColor.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = Color.White
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.5.sp
                ),
                color = IosColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Surface(
            shape = CircleShape,
            color = badgeColor.copy(alpha = 0.15f),
            border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.42f))
        ) {
            Text(
                text = if (granted) allowedBadge else requiredBadge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                ),
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                maxLines = 1
            )
        }
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryExemptionPrompt(context: Context) {
    try {
        val directIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(directIntent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            openAppInfoSettings(context)
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        openAppInfoSettings(context)
    }
}

private fun openAppInfoSettings(context: Context) {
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

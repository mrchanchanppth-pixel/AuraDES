package com.aurades.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.audio.AudioDiagnosticsSnapshot
import com.aurades.app.audio.DiagnosticLogEntry
import com.aurades.app.audio.DiagnosticLogLevel
import com.aurades.app.audio.DiagnosticRingBuffer
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.delay

/**
 * Full-screen Apple iOS OLED Dark Mode Audio Engine Diagnostics & Live Terminal screen.
 * Pushed directly from App Settings with "< App Settings" navigation (no bottom sheets).
 */
@Composable
fun AudioDiagnosticsScreen(
    snapshot: AudioDiagnosticsSnapshot,
    logs: List<DiagnosticLogEntry>,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current
    val context = LocalContext.current

    var adbCopied by remember { mutableStateOf(false) }
    var logsCopied by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    LaunchedEffect(adbCopied) {
        if (adbCopied) {
            delay(2_200L)
            adbCopied = false
        }
    }

    LaunchedEffect(logsCopied) {
        if (logsCopied) {
            delay(2_200L)
            logsCopied = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        IosNavigationBar(
            title = strings.audioDiagnosticsLabel,
            backLabel = strings.appSettingsTitle,
            onBack = onBack,
            showBottomDivider = true
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            IosSectionHeader(text = strings.audioDiagnosticsHealthHeader)

            IosGroupedCard(cornerRadius = 16.dp) {
                // 1. Global Session 0 (DynamicsProcessing)
                DiagnosticHealthRow(
                    title = "Global Session 0 (DynamicsProcessing)",
                    healthy = snapshot.globalSession0.isDynamicsProcessingHealthy,
                    summary = snapshot.globalSession0.summaryText
                )

                IosHairlineDivider(startIndent = 16.dp)

                // 2. DUMP Session Discovery (YouTube / TikTok)
                DiagnosticHealthRow(
                    title = "DUMP Session Discovery (YouTube / TikTok)",
                    healthy = snapshot.dumpDiscovery.granted,
                    summary = snapshot.dumpDiscovery.summaryText,
                    extraContent = if (!snapshot.dumpDiscovery.granted && snapshot.dumpDiscovery.adbCommand.isNotBlank()) {
                        {
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF0D0D0F))
                                    .border(1.dp, IosColors.Divider, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = snapshot.dumpDiscovery.adbCommand,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    ),
                                    color = Color(0xFFD1D1D6)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            DiagnosticActionPill(
                                label = if (adbCopied) strings.audioDiagnosticsCopiedLabel else strings.audioDiagnosticsCopyAdbButton,
                                accentColor = if (adbCopied) IosColors.IosGreen else palette.accent,
                                icon = if (adbCopied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                onClick = {
                                    copyToClipboard(context, "AuraPod ADB Grant", snapshot.dumpDiscovery.adbCommand)
                                    adbCopied = true
                                }
                            )
                        }
                    } else if (snapshot.dumpDiscovery.lastStatus.isNotBlank()) {
                        {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = snapshot.dumpDiscovery.lastStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = IosColors.TextTertiary
                            )
                        }
                    } else {
                        null
                    }
                )

                IosHairlineDivider(startIndent = 16.dp)

                // 3. Active Media Sessions
                val hasHealthySession = snapshot.activeSessions.any { it.healthy }
                DiagnosticHealthRow(
                    title = "Active Media Sessions",
                    healthy = hasHealthySession,
                    summary = if (snapshot.activeSessions.isEmpty()) {
                        "No attached audio sessions"
                    } else {
                        "${snapshot.activeSessions.size} session(s) attached"
                    },
                    extraContent = if (snapshot.activeSessions.isNotEmpty()) {
                        {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                snapshot.activeSessions.forEach { session ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(
                                            imageVector = if (session.healthy) {
                                                Icons.Rounded.CheckCircle
                                            } else {
                                                Icons.Rounded.Cancel
                                            },
                                            contentDescription = null,
                                            tint = if (session.healthy) IosColors.IosGreen else IosColors.DestructiveRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = session.displayLabel(),
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.5.sp
                                            ),
                                            color = Color(0xFFD1D1D6)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        null
                    }
                )

                IosHairlineDivider(startIndent = 16.dp)

                // 4. 3D Virtualizer
                DiagnosticHealthRow(
                    title = "3D Virtualizer",
                    healthy = snapshot.virtualizer.isHealthy,
                    summary = snapshot.virtualizer.summaryText
                )

                IosHairlineDivider(startIndent = 16.dp)

                // 5. Safe Volume Limiter
                DiagnosticHealthRow(
                    title = "Safe Volume Limiter",
                    healthy = snapshot.safeVolume.isHealthy,
                    summary = snapshot.safeVolume.summaryText
                )

                IosHairlineDivider(startIndent = 16.dp)

                // 6. Permissions & Battery
                DiagnosticHealthRow(
                    title = "Permissions & Battery",
                    healthy = snapshot.permissionsAndBattery.allHealthy,
                    summary = snapshot.permissionsAndBattery.formattedSummary(),
                    extraContent = {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PermissionBadge(
                                label = "Bluetooth",
                                ok = snapshot.permissionsAndBattery.bluetoothGranted,
                                modifier = Modifier.weight(1f)
                            )
                            PermissionBadge(
                                label = "Notifications",
                                ok = snapshot.permissionsAndBattery.notificationsGranted,
                                modifier = Modifier.weight(1f)
                            )
                            PermissionBadge(
                                label = "Battery",
                                ok = snapshot.permissionsAndBattery.batteryUnrestricted,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Live Diagnostic Terminal Card (last 50 timestamped events)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.audioDiagnosticsTerminalHeader,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp
                    ),
                    color = IosColors.TextSecondary
                )
                Text(
                    text = "${logs.size} / ${DiagnosticRingBuffer.MAX_ENTRIES} • ${snapshot.refreshedAt}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    ),
                    color = IosColors.TextTertiary
                )
            }

            IosGroupedCard(cornerRadius = 16.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    // Action Row: Refresh + Copy Logs
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DiagnosticActionPill(
                            label = strings.audioDiagnosticsRefreshButton,
                            accentColor = palette.accent,
                            icon = Icons.Rounded.Refresh,
                            onClick = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                        DiagnosticActionPill(
                            label = if (logsCopied) strings.audioDiagnosticsCopiedLabel else strings.audioDiagnosticsCopyLogsButton,
                            accentColor = if (logsCopied) IosColors.IosGreen else IosColors.CardSurfaceElevated,
                            contentColor = Color.White,
                            icon = if (logsCopied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                            onClick = {
                                val report = DiagnosticRingBuffer.formatFullReport(snapshot, logs)
                                copyToClipboard(context, "AuraPod Diagnostics", report)
                                logsCopied = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Monospace Terminal Output Box
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 340.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF0D0D0F))
                            .border(1.dp, IosColors.Divider, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        if (logs.isEmpty()) {
                            Text(
                                text = "Waiting for audio engine events...",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp
                                ),
                                color = IosColors.TextTertiary
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                logs.asReversed().forEach { entry ->
                                    val lineColor = when (entry.level) {
                                        DiagnosticLogLevel.OK -> IosColors.IosGreen
                                        DiagnosticLogLevel.WARN -> IosColors.IosOrange
                                        DiagnosticLogLevel.ERROR -> IosColors.DestructiveRed
                                        DiagnosticLogLevel.INFO -> Color(0xFFD1D1D6)
                                    }
                                    Text(
                                        text = DiagnosticRingBuffer.formatEntry(entry),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        ),
                                        color = lineColor
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(34.dp))
        }
    }
}

@Composable
private fun DiagnosticHealthRow(
    title: String,
    healthy: Boolean,
    summary: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (healthy) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                contentDescription = null,
                tint = if (healthy) IosColors.IosGreen else IosColors.DestructiveRed,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp)
            )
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
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    ),
                    color = if (healthy) IosColors.TextSecondary else Color(0xFFFF8A80)
                )
                if (extraContent != null) {
                    extraContent()
                }
            }
        }
    }
}

@Composable
private fun PermissionBadge(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val tint = if (ok) IosColors.IosGreen else IosColors.DestructiveRed
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0D0D0F))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Text(
            text = if (ok) "✓ $label" else "✕ $label",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
private fun DiagnosticActionPill(
    label: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = Color.White
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    try {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: Exception) {
        // Ignore clipboard edge cases on restricted profiles
    }
}

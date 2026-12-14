package com.aurades.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurades.app.BuildConfig
import com.aurades.app.R
import com.aurades.app.data.UpdateDialogState
import com.aurades.app.ui.components.IosPillButton
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette

@Composable
fun ForceUpdateDialog(
    state: UpdateDialogState,
    onUpdateNow: () -> Unit,
    onInstallOrGrantPermission: () -> Unit,
    onExitPreview: () -> Unit
) {
    if (state is UpdateDialogState.Hidden) return

    val strings = LocalAppStrings.current
    val palette = LocalAuraPalette.current

    val info = when (state) {
        is UpdateDialogState.Prompt -> state.info
        is UpdateDialogState.Downloading -> state.info
        is UpdateDialogState.PermissionRequired -> state.info
        is UpdateDialogState.ReadyToInstall -> state.info
        is UpdateDialogState.Error -> state.info
        UpdateDialogState.Hidden -> return
    }

    val isPreview = when (state) {
        is UpdateDialogState.Prompt -> state.isPreview
        is UpdateDialogState.Downloading -> state.isPreview
        is UpdateDialogState.PermissionRequired -> state.isPreview
        is UpdateDialogState.ReadyToInstall -> state.isPreview
        is UpdateDialogState.Error -> state.isPreview
        UpdateDialogState.Hidden -> false
    }

    // Strictly un-dismissible dialog blocking back press & outside taps
    Dialog(
        onDismissRequest = { /* Intentionally blocked for forced updates */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.84f))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = IosColors.CardSurface,
                border = BorderStroke(0.9.dp, Color(0xFF38383A))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Official AuraPod Pro app icon inside a sleek rounded square
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        shadowElevation = 8.dp
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_background),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = strings.appFullName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.34f)
                            )
                        }
                    }

                    if (isPreview) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = CircleShape,
                            color = palette.accent.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, palette.accent.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = strings.updatePreviewBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                ),
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = strings.updateRequiredTitle,
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp
                        ),
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = strings.updateSubtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Version transition pill: v1.0.0 -> vX.Y.Z
                    Surface(
                        shape = CircleShape,
                        color = IosColors.PureBlack,
                        border = BorderStroke(0.7.dp, IosColors.Divider)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary
                            )
                            Text(
                                text = "  →  ",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textTertiary
                            )
                            Text(
                                text = "v${info.latestVersionName}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = IosColors.IosGreen
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Release notes card
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF141416),
                        border = BorderStroke(0.6.dp, IosColors.Divider)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 150.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                text = strings.whatsNewHeader,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = palette.textSecondary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val cleanReleaseNotes = remember(info.releaseNotes) {
                                sanitizeReleaseNotes(info.releaseNotes)
                            }
                            Text(
                                text = cleanReleaseNotes,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp
                                ),
                                color = Color(0xFFE5E5EA)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Dynamic Action / Progress Area
                    when (state) {
                        is UpdateDialogState.Prompt -> {
                            IosPillButton(
                                text = strings.updateNowButton,
                                onClick = onUpdateNow,
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = palette.accent,
                                contentPadding = PaddingValues(vertical = 15.dp)
                            )
                        }

                        is UpdateDialogState.Downloading -> {
                            val isDeterminate = state.progressPercent >= 0
                            val animatedProgress by animateFloatAsState(
                                targetValue = if (isDeterminate) {
                                    (state.progressPercent / 100f).coerceIn(0f, 1f)
                                } else {
                                    0f
                                },
                                animationSpec = tween(durationMillis = 120),
                                label = "downloadProgress"
                            )

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = strings.downloadingLabel,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = if (isDeterminate) "${state.progressPercent}%" else "...",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = palette.accent
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                if (isDeterminate) {
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape),
                                        color = palette.accent,
                                        trackColor = IosColors.Divider,
                                        strokeCap = StrokeCap.Round
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape),
                                        color = palette.accent,
                                        trackColor = IosColors.Divider,
                                        strokeCap = StrokeCap.Round
                                    )
                                }

                                if (state.totalBytes > 0L) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "${formatMb(state.downloadedBytes)} / ${formatMb(state.totalBytes)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                        color = palette.textSecondary,
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        }

                        is UpdateDialogState.PermissionRequired -> {
                            Text(
                                text = strings.installPermissionHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = IosColors.IosOrange,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            IosPillButton(
                                text = strings.grantInstallPermissionButton,
                                onClick = onInstallOrGrantPermission,
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = palette.accent,
                                contentPadding = PaddingValues(vertical = 15.dp)
                            )
                        }

                        is UpdateDialogState.ReadyToInstall -> {
                            if (state.isPreview) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = IosColors.IosGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "100%",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = IosColors.IosGreen
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.previewCompletedHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                IosPillButton(
                                    text = strings.installUpdateButton,
                                    onClick = onInstallOrGrantPermission,
                                    modifier = Modifier.fillMaxWidth(),
                                    containerColor = IosColors.IosGreen,
                                    contentPadding = PaddingValues(vertical = 15.dp)
                                )
                            }
                        }

                        is UpdateDialogState.Error -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = IosColors.DestructiveRed,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            IosPillButton(
                                text = strings.retryDownloadButton,
                                onClick = onUpdateNow,
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = palette.accent,
                                contentPadding = PaddingValues(vertical = 15.dp)
                            )
                        }

                        UpdateDialogState.Hidden -> Unit
                    }

                    // Preview-only safe exit so user can test Force Update UI without force-closing
                    if (isPreview) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onExitPreview) {
                            Text(
                                text = strings.exitPreviewButton,
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

private val SHA256_HEX_REGEX = Regex("""\b[0-9a-fA-F]{32,64}\b""")
private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)\]\(([^)]+)\)""")
private val MARKDOWN_HEADER_REGEX = Regex("""^\s{0,3}#{1,6}\s*""")
private val BULLET_PREFIX_REGEX = Regex("""^\s*[-*+•]\s+""")
private val RELEASE_TITLE_HEADER_REGEX = Regex(
    """^(?:[-*+•]\s*)?(?:AuraPod\s*Pro(?:\s+v?\d+(?:\.\d+)*)?|Build\s+Metadata|What'?s\s+New)\s*:?$""",
    RegexOption.IGNORE_CASE
)
private val METADATA_LINE_REGEX = Regex(
    """^\s*(?:[-*+•]\s*)?(?:build\s+metadata\b|sha-?256\b|commit\s*(?::|[0-9a-f]{7,40}\b)|version\s*:|versioncode\b|hardening\s*:).*$""",
    RegexOption.IGNORE_CASE
)

internal fun sanitizeReleaseNotes(rawNotes: String): String {
    val cleanedLines = rawNotes
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .lineSequence()
        .map { line ->
            MARKDOWN_LINK_REGEX.replace(line, "$1")
                .replace(MARKDOWN_HEADER_REGEX, "")
                .replace("**", "")
                .replace("__", "")
                .replace("`", "")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
        }
        .filter { line ->
            if (line.isBlank()) return@filter false
            if (RELEASE_TITLE_HEADER_REGEX.matches(line)) return@filter false
            if (METADATA_LINE_REGEX.matches(line)) return@filter false
            if (line.contains("sha-256", ignoreCase = true) ||
                line.contains("sha256", ignoreCase = true) ||
                line.contains("versionCode", ignoreCase = true)
            ) {
                return@filter false
            }
            if (SHA256_HEX_REGEX.containsMatchIn(line)) return@filter false
            true
        }
        .map { line ->
            if (BULLET_PREFIX_REGEX.containsMatchIn(line)) {
                "• " + line.replaceFirst(BULLET_PREFIX_REGEX, "").trim()
            } else {
                "• $line"
            }
        }
        .filter { it != "•" && it.isNotBlank() }
        .distinct()
        .toList()

    return if (cleanedLines.isEmpty()) {
        "• Bug fixes, UI polish, and audio performance improvements"
    } else {
        cleanedLines.joinToString(separator = "\n")
    }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(java.util.Locale.US, "%.1f MB", mb)
}

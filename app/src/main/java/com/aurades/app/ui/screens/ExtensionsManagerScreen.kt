package com.aurades.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.browser.GeckoBrowserManager
import com.aurades.app.browser.InstalledExtensionInfo
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosBackButton
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosToggleSwitch
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kiwi Browser-style full-screen iOS OLED Dark Extensions Manager for Mozilla GeckoView:
 * - Header bar with `Extensions` title + `Developer mode` toggle (enables remote debugging & Load unpacked).
 * - Action toolbar: `+ (from .xpi / .zip)`, `Load unpacked` (Developer mode), and `Update`.
 * - Installed Extension Cards queried live via `webExtensionController.list()`, always showcasing
 *   uBlock Origin with Enable/Disable toggle, `Options` (opens full dashboard in browser), and `Remove`.
 */
@Composable
fun ExtensionsManagerScreen(
    developerModeEnabled: Boolean,
    onToggleDeveloperMode: (Boolean) -> Unit,
    onOpenExtensionOptionsUrl: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current
    val browserStrings = strings.browser
    val palette = LocalAuraPalette.current

    var extensions by remember { mutableStateOf<List<InstalledExtensionInfo>>(emptyList()) }
    var isLoadingList by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var pendingRemoveTarget by remember { mutableStateOf<InstalledExtensionInfo?>(null) }

    fun refreshExtensions() {
        isLoadingList = true
        GeckoBrowserManager.listUserExtensions(context) { list ->
            extensions = list
            isLoadingList = false
        }
    }

    LaunchedEffect(Unit) {
        refreshExtensions()
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2800L)
            statusBanner = null
        }
    }

    val xpiZipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isBusy = true
            scope.launch(Dispatchers.IO) {
                GeckoBrowserManager.installXpiOrZipFromUri(context, uri) { success, name ->
                    isBusy = false
                    statusBanner = if (success) {
                        browserStrings.extensionsInstalledTemplate.format(
                            name?.takeIf { it.isNotBlank() } ?: "Extension"
                        )
                    } else {
                        browserStrings.extensionsInstallFailedLabel
                    }
                    refreshExtensions()
                }
            }
        }
    }

    val unpackedFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            isBusy = true
            scope.launch(Dispatchers.IO) {
                GeckoBrowserManager.installUnpackedFromTreeUri(context, treeUri) { success, name ->
                    isBusy = false
                    statusBanner = if (success) {
                        browserStrings.extensionsInstalledTemplate.format(
                            name?.takeIf { it.isNotBlank() } ?: "Extension"
                        )
                    } else {
                        browserStrings.extensionsUnpackedFailedLabel
                    }
                    refreshExtensions()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
    ) {
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.14f, glowIntensity = 0.65f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Header Bar: "< Browser" | "Extensions" | "Developer mode" Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosBackButton(
                    label = browserStrings.tabBrowserLabel,
                    onClick = onBack
                )

                Text(
                    text = browserStrings.extensionsTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Text(
                        text = browserStrings.extensionsDevModeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (developerModeEnabled) palette.accent else palette.textSecondary,
                        maxLines = 1
                    )
                    IosToggleSwitch(
                        checked = developerModeEnabled,
                        onCheckedChange = onToggleDeveloperMode,
                        checkedTrackColor = IosColors.IosGreen
                    )
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = IosColors.Divider)

            // Action Toolbar: "+ (from .xpi / .zip)", "Load unpacked" (Developer mode), "Update"
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExtensionToolbarChip(
                    label = browserStrings.extensionsAddXpiZipButton,
                    icon = Icons.Rounded.Add,
                    accentColor = palette.accent,
                    enabled = !isBusy,
                    onClick = {
                        try {
                            xpiZipPickerLauncher.launch(
                                arrayOf(
                                    "application/x-xpinstall",
                                    "application/zip",
                                    "application/octet-stream",
                                    "*/*"
                                )
                            )
                        } catch (_: Exception) {
                            statusBanner = browserStrings.extensionsInstallFailedLabel
                        }
                    }
                )

                if (developerModeEnabled) {
                    ExtensionToolbarChip(
                        label = browserStrings.extensionsLoadUnpackedButton,
                        icon = Icons.Rounded.FolderOpen,
                        accentColor = IosColors.IosGreen,
                        enabled = !isBusy,
                        onClick = {
                            try {
                                unpackedFolderLauncher.launch(null)
                            } catch (_: Exception) {
                                statusBanner = browserStrings.extensionsUnpackedFailedLabel
                            }
                        }
                    )
                }

                ExtensionToolbarChip(
                    label = browserStrings.extensionsUpdateButton,
                    icon = Icons.Rounded.Refresh,
                    accentColor = Color(0xFFD1D1D6),
                    enabled = !isBusy,
                    onClick = {
                        isBusy = true
                        statusBanner = browserStrings.extensionsUpdatingStatus
                        GeckoBrowserManager.updateAllExtensions(context) { checked, updated ->
                            isBusy = false
                            statusBanner = browserStrings.extensionsUpdatedTemplate.format(checked, updated)
                            refreshExtensions()
                        }
                    }
                )
            }

            // Inline status banner (install / update / remove feedback)
            AnimatedVisibility(
                visible = statusBanner != null || isBusy,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1C1C1E))
                        .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = palette.accent,
                            strokeWidth = 2.dp
                        )
                    }
                    Text(
                        text = statusBanner ?: browserStrings.extensionsUpdatingStatus,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Installed Extension Cards List
            when {
                isLoadingList -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = palette.accent,
                            strokeWidth = 2.4.dp,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                extensions.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = browserStrings.extensionsEmptyLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item { Spacer(modifier = Modifier.height(2.dp)) }

                        items(extensions, key = { it.id }) { ext ->
                            ExtensionCard(
                                info = ext,
                                accentColor = palette.accent,
                                activeBadge = browserStrings.extensionsActiveBadge,
                                disabledBadge = browserStrings.extensionsDisabledBadge,
                                optionsLabel = browserStrings.extensionsOptionsButton,
                                removeLabel = browserStrings.extensionsRemoveButton,
                                onToggleEnabled = { newEnabled ->
                                    GeckoBrowserManager.setExtensionEnabled(context, ext.id, newEnabled) {
                                        refreshExtensions()
                                    }
                                },
                                onOpenOptions = { url -> onOpenExtensionOptionsUrl(url) },
                                onRequestRemove = { pendingRemoveTarget = ext }
                            )
                        }

                        item { Spacer(modifier = Modifier.height(84.dp)) }
                    }
                }
            }
        }
    }

    val targetToRemove = pendingRemoveTarget
    if (targetToRemove != null) {
        AlertDialog(
            onDismissRequest = { pendingRemoveTarget = null },
            containerColor = IosColors.CardSurface,
            titleContentColor = Color.White,
            textContentColor = palette.textSecondary,
            shape = RoundedCornerShape(20.dp),
            title = {
                Text(
                    text = browserStrings.extensionsRemoveConfirmTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(text = "${targetToRemove.name}: ${browserStrings.extensionsRemoveConfirmMessage}")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoveTarget = null
                        GeckoBrowserManager.uninstallExtension(context, targetToRemove.id) { removed ->
                            if (removed) {
                                statusBanner = browserStrings.extensionsRemovedLabel
                            }
                            refreshExtensions()
                        }
                    }
                ) {
                    Text(
                        text = browserStrings.extensionsRemoveButton,
                        color = IosColors.DestructiveRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveTarget = null }) {
                    Text(text = strings.cancel, color = palette.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun ExtensionToolbarChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(Color(0xFF1C1C1E).copy(alpha = if (enabled) 0.92f else 0.45f))
            .border(0.9.dp, Color.White.copy(alpha = 0.16f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun ExtensionCard(
    info: InstalledExtensionInfo,
    accentColor: Color,
    activeBadge: String,
    disabledBadge: String,
    optionsLabel: String,
    removeLabel: String,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenOptions: (String) -> Unit,
    onRequestRemove: () -> Unit
) {
    val palette = LocalAuraPalette.current

    IosGroupedCard(cornerRadius = 18.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Extension Icon (real bitmap from WebExtension.MetaData or shield/extension fallback)
                val iconBmp = info.iconBitmap
                if (iconBmp != null) {
                    Image(
                        bitmap = iconBmp.asImageBitmap(),
                        contentDescription = info.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (info.isUBlockOrigin) Color(0xFF7D1A1A) else accentColor.copy(alpha = 0.18f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (info.isUBlockOrigin) Icons.Rounded.Shield else Icons.Rounded.Extension,
                            contentDescription = null,
                            tint = if (info.isUBlockOrigin) Color(0xFFFF453A) else accentColor,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = info.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (info.enabled) IosColors.IosGreen.copy(alpha = 0.18f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (info.enabled) activeBadge else disabledBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = if (info.enabled) IosColors.IosGreen else palette.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "v${info.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                IosToggleSwitch(
                    checked = info.enabled,
                    onCheckedChange = onToggleEnabled,
                    checkedTrackColor = IosColors.IosGreen
                )
            }

            if (info.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = info.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = Color(0xFFAEAEB2),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val optionsUrl = info.optionsPageUrl
            if (optionsUrl != null || info.canRemove) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (optionsUrl != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(accentColor.copy(alpha = 0.16f))
                                .clickable { onOpenOptions(optionsUrl) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = optionsLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = accentColor
                            )
                        }
                    }

                    if (info.canRemove) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(IosColors.DestructiveRed.copy(alpha = 0.14f))
                                .clickable(onClick = onRequestRemove)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = IosColors.DestructiveRed,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = removeLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = IosColors.DestructiveRed
                            )
                        }
                    }
                }
            }
        }
    }
}

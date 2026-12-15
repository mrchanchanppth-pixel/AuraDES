package com.aurades.app.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.R
import com.aurades.app.browser.WebsiteFavicon
import com.aurades.app.data.BrowserBookmark
import com.aurades.app.ui.components.IosAmbientGlassBackdrop
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.LocalAuraPalette

private const val QUICK_URL_YOUTUBE_MOBILE = "https://m.youtube.com"
private const val QUICK_URL_YOUTUBE_DESKTOP = "https://www.youtube.com"
private const val QUICK_URL_TIKTOK = "https://www.tiktok.com"
private const val QUICK_URL_MOVIES = "https://www.justwatch.com"
private const val QUICK_URL_GOOGLE = "https://www.google.com"

/**
 * Isolated iOS Frosted-Glass Browser Home Hub with crisp official brand logos
 * (YouTube, TikTok, Movies, Google) and auto-fetched real website favicons on Bookmarks.
 */
@Composable
fun BrowserHomeHub(
    urlInput: String,
    isDesktopMode: Boolean,
    bookmarks: List<BrowserBookmark>,
    onUrlInputChange: (String) -> Unit,
    onSubmitUrl: (String) -> Unit,
    onOpenBookmark: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onShowAddBookmarkDialog: () -> Unit
) {
    val browserStrings = LocalAppStrings.current.browser
    val palette = LocalAuraPalette.current

    Box(modifier = Modifier.fillMaxSize()) {
        IosAmbientGlassBackdrop(glowCenterYFraction = 0.22f, glowIntensity = 0.70f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            BrowserFrostedSearchBar(
                value = urlInput,
                placeholder = browserStrings.browserSearchPlaceholder,
                onValueChange = onUrlInputChange,
                onSubmit = { onSubmitUrl(urlInput) },
                onClear = { onUrlInputChange("") }
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 2x2 Quick Launch Tiles with crisp official vector logos
            val youtubeUrl = if (isDesktopMode) QUICK_URL_YOUTUBE_DESKTOP else QUICK_URL_YOUTUBE_MOBILE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandQuickLaunchTile(
                    title = browserStrings.browserQuickYouTube,
                    logoRes = R.drawable.ic_brand_youtube,
                    onClick = { onSubmitUrl(youtubeUrl) },
                    modifier = Modifier.weight(1f)
                )
                BrandQuickLaunchTile(
                    title = browserStrings.browserQuickTikTok,
                    logoRes = R.drawable.ic_brand_tiktok,
                    onClick = { onSubmitUrl(QUICK_URL_TIKTOK) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BrandQuickLaunchTile(
                    title = browserStrings.browserQuickMovies,
                    logoRes = R.drawable.ic_brand_movies,
                    onClick = { onSubmitUrl(QUICK_URL_MOVIES) },
                    modifier = Modifier.weight(1f)
                )
                BrandQuickLaunchTile(
                    title = browserStrings.browserQuickGoogle,
                    logoRes = R.drawable.ic_brand_google,
                    onClick = { onSubmitUrl(QUICK_URL_GOOGLE) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Editable Bookmarks / Favorites row with Add Site (+)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IosSectionHeader(
                    text = browserStrings.browserBookmarksHeader,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable(onClick = onShowAddBookmarkDialog)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = browserStrings.browserAddSiteButton,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = browserStrings.browserAddSiteButton,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        ),
                        color = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (bookmarks.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF2C2C2E).copy(alpha = 0.42f),
                                    Color(0xFF161618).copy(alpha = 0.58f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.18f),
                                    Color.White.copy(alpha = 0.04f)
                                )
                            ),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(onClick = onShowAddBookmarkDialog)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(palette.accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = browserStrings.browserAddSiteButton,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 15.sp
                        ),
                        color = Color(0xFFD1D1D6)
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    bookmarks.forEach { bookmark ->
                        FaviconBookmarkChip(
                            bookmark = bookmark,
                            accentColor = palette.accent,
                            onOpen = { onOpenBookmark(bookmark.url) },
                            onRemove = { onRemoveBookmark(bookmark.id) }
                        )
                    }
                }
            }

            // Clearance above floating AuraPod | Browser switcher
            Spacer(modifier = Modifier.height(104.dp))
        }
    }
}

@Composable
fun BrowserFrostedSearchBar(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit
) {
    val palette = LocalAuraPalette.current
    val shape = RoundedCornerShape(22.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.56f),
                        Color(0xFF18181B).copy(alpha = 0.72f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = Color(0xFFA1A1AA),
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                    color = Color(0xFF8E8E93),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal
                ),
                cursorBrush = SolidColor(palette.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { onSubmit() },
                    onGo = { onSubmit() },
                    onDone = { onSubmit() }
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color(0xFF8E8E93),
                modifier = Modifier
                    .size(18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClear
                    )
            )
        }
    }
}

@Composable
private fun BrandQuickLaunchTile(
    title: String,
    @DrawableRes logoRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .height(108.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.48f),
                        Color(0xFF161618).copy(alpha = 0.64f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.Start
    ) {
        Image(
            painter = painterResource(id = logoRes),
            contentDescription = title,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
        )

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FaviconBookmarkChip(
    bookmark: BrowserBookmark,
    accentColor: Color,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2C2C2E).copy(alpha = 0.48f),
                        Color(0xFF161618).copy(alpha = 0.64f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.05f)
                    )
                ),
                shape = shape
            )
            .clickable(onClick = onOpen)
            .padding(start = 10.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WebsiteFavicon(
            url = bookmark.url,
            title = bookmark.title,
            accentColor = accentColor,
            size = 22.dp,
            cornerRadius = 6.dp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = bookmark.title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = null,
                tint = Color(0xFFAEAEB2),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

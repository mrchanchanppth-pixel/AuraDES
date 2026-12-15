package com.aurades.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.aurades.app.data.AccentColorOption

object IosColors {
    val PureBlack = Color(0xFF000000)
    val CardSurface = Color(0xFF1C1C1E)
    val CardSurfaceElevated = Color(0xFF242426)
    val GlassCardTop = Color(0xFF2C2C2E)
    val GlassCardBottom = Color(0xFF161618)
    val GlassBorderTop = Color.White.copy(alpha = 0.18f)
    val GlassBorderBottom = Color.White.copy(alpha = 0.04f)
    val GlassDivider = Color.White.copy(alpha = 0.09f)
    val AmbientBackdropGlow = Color(0xFF9EA6B8)
    val SegmentedThumb = Color(0xFF3A3A3C)
    val Divider = Color(0xFF2C2C2E)
    val SubtleBorder = Color(0xFF2C2C2E)
    val SwitchOffTrack = Color(0xFF39393D)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFF8E8E93)
    val TextTertiary = Color(0xFF636366)

    val IosBlue = Color(0xFF0A84FF)
    val IosGreen = Color(0xFF30D158)
    val IosOrange = Color(0xFFFF9F0A)
    val IosPurple = Color(0xFFBF5AF2)
    val IosCrimson = Color(0xFFFF375F)
    val DestructiveRed = Color(0xFFFF453A)
}

@Immutable
data class AuraPalette(
    val background: Color = IosColors.PureBlack,
    val card: Color = IosColors.CardSurface,
    val cardElevated: Color = IosColors.CardSurfaceElevated,
    val divider: Color = IosColors.Divider,
    val textPrimary: Color = IosColors.TextPrimary,
    val textSecondary: Color = IosColors.TextSecondary,
    val textTertiary: Color = IosColors.TextTertiary,
    val accent: Color = IosColors.IosBlue,
    val iosGreen: Color = IosColors.IosGreen,
    val destructiveRed: Color = IosColors.DestructiveRed
)

val LocalAuraPalette = staticCompositionLocalOf { AuraPalette() }

@Composable
fun AuraPodTheme(
    accentColorOption: AccentColorOption = AccentColorOption.IOS_BLUE,
    content: @Composable () -> Unit
) {
    val animatedAccent by animateColorAsState(
        targetValue = accentColorOption.color,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "accentColorTransition"
    )

    val palette = AuraPalette(accent = animatedAccent)

    val colorScheme = darkColorScheme(
        primary = animatedAccent,
        onPrimary = Color.White,
        secondary = IosColors.IosGreen,
        onSecondary = Color.White,
        background = IosColors.PureBlack,
        onBackground = IosColors.TextPrimary,
        surface = IosColors.CardSurface,
        onSurface = IosColors.TextPrimary,
        surfaceVariant = IosColors.CardSurfaceElevated,
        onSurfaceVariant = IosColors.TextSecondary,
        outline = IosColors.Divider,
        error = IosColors.DestructiveRed,
        onError = Color.White
    )

    CompositionLocalProvider(LocalAuraPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AuraTypography,
            content = content
        )
    }
}

package com.aurades.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * Khmer-safe typography configuration: generous line heights and includeFontPadding = true
 * prevent vertical clipping of Khmer upper vowels and stacked subscripts (coeng).
 */
@Suppress("DEPRECATION")
private val KhmerSafePlatformStyle = PlatformTextStyle(includeFontPadding = true)

private val KhmerSafeLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

val AuraTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 29.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.4).sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.25).sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.2).sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 27.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 25.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 24.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 19.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 23.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 21.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.5.sp,
        platformStyle = KhmerSafePlatformStyle,
        lineHeightStyle = KhmerSafeLineHeightStyle
    )
)

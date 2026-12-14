package com.aurades.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aurades.app.ui.theme.IosColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Screen 1 Hero: Minimalist glowing wireless earbud flanked by smooth animated soundwave bars.
 */
@Composable
fun OnboardingEarbudHero(
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 180.dp
) {
    val transition = rememberInfiniteTransition(label = "onboardingHero")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        // Ambient radial accent glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.32f),
                    accentColor.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = this.size.minDimension * 0.48f * glowPulse
            ),
            radius = this.size.minDimension * 0.48f * glowPulse,
            center = Offset(cx, cy)
        )

        // Subtle outer halo ring
        drawCircle(
            color = accentColor.copy(alpha = 0.28f),
            radius = this.size.minDimension * 0.34f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Symmetrical animated soundwave bars on left & right
        val barOffsets = listOf(0.28f, 0.34f, 0.40f, 0.45f)
        val baseHeights = listOf(0.24f, 0.38f, 0.28f, 0.16f)
        barOffsets.forEachIndexed { idx, xFrac ->
            val wave = 0.65f + 0.35f * sin(wavePhase + idx * 0.9f)
            val barH = this.size.height * baseHeights[idx] * wave
            val barW = 3.2.dp.toPx()
            val alpha = (0.95f - idx * 0.18f).coerceIn(0.25f, 1f)

            // Left bar
            drawRoundRect(
                color = accentColor.copy(alpha = alpha),
                topLeft = Offset(cx - this.size.width * xFrac - barW / 2f, cy - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
            // Right bar
            drawRoundRect(
                color = accentColor.copy(alpha = alpha),
                topLeft = Offset(cx + this.size.width * xFrac - barW / 2f, cy - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }

        // Crisp glossy wireless earbud centered
        drawGlossyEarbud(
            center = Offset(cx, cy + 4.dp.toPx()),
            scale = this.size.minDimension / 165.dp.toPx(),
            accentTint = accentColor,
            isDimmed = false
        )
    }
}

/**
 * Screen 2 Centerpiece: Pulsing 3-ring radar around a dimmed wireless earbud silhouette
 * (faithfully styled after mockup 1797236635692.jpg).
 */
@Composable
fun ScanningRadarEarbud(
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 230.dp
) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarPulse"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "radarBreathe"
    )

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxRadius = this.size.minDimension * 0.47f

        // Soft background accent aura
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.22f),
                    accentColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = maxRadius * breathe
            ),
            radius = maxRadius * breathe,
            center = Offset(cx, cy)
        )

        // 3 persistent concentric glowing rings (matching mockup visual)
        val staticFractions = listOf(0.56f, 0.77f, 0.97f)
        val staticAlphas = listOf(0.62f, 0.36f, 0.20f)
        staticFractions.forEachIndexed { idx, frac ->
            val r = maxRadius * frac
            // Soft outer halo stroke
            drawCircle(
                color = accentColor.copy(alpha = staticAlphas[idx] * 0.35f),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 6.dp.toPx())
            )
            // Crisp ring line
            drawCircle(
                color = accentColor.copy(alpha = staticAlphas[idx]),
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }

        // Two phase-staggered expanding radar ripples for seamless scanning feel
        val waveFractions = listOf(pulseProgress, (pulseProgress + 0.5f) % 1f)
        waveFractions.forEach { phase ->
            val expandingRadius = maxRadius * (0.28f + 0.72f * phase)
            val expandingAlpha = ((1f - phase) * (1f - phase)) * 0.55f
            drawCircle(
                color = accentColor.copy(alpha = expandingAlpha),
                radius = expandingRadius,
                center = Offset(cx, cy),
                style = Stroke(width = 1.8.dp.toPx())
            )
        }

        // Dimmed matte dark earbud silhouette in center
        drawGlossyEarbud(
            center = Offset(cx, cy + 2.dp.toPx()),
            scale = this.size.minDimension / 215.dp.toPx(),
            accentTint = accentColor,
            isDimmed = true
        )
    }
}

/**
 * Screen 3 Hero: Floating glossy black wireless earbud with soft ambient glow & gentle levitation
 * (faithfully styled after mockup 1797236641839.jpg).
 */
@Composable
fun ConnectedGlossyEarbudHero(
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp
) {
    val transition = rememberInfiniteTransition(label = "floatingEarbud")
    val floatY by transition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "floatY"
    )
    val glowAlpha by transition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.32f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowAlpha"
    )

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f

        // Soft ambient studio white + subtle accent rim glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = glowAlpha),
                    accentColor.copy(alpha = glowAlpha * 0.35f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = this.size.minDimension * 0.50f
            ),
            radius = this.size.minDimension * 0.50f,
            center = Offset(cx, cy)
        )

        translate(top = floatY.dp.toPx()) {
            drawGlossyEarbud(
                center = Offset(cx, cy + 2.dp.toPx()),
                scale = this.size.minDimension / 128.dp.toPx(),
                accentTint = accentColor,
                isDimmed = false
            )
        }
    }
}

/**
 * Shared high-craft vector earbud renderer supporting dimmed matte silhouette & glossy metallic finish.
 */
private fun DrawScope.drawGlossyEarbud(
    center: Offset,
    scale: Float,
    accentTint: Color,
    isDimmed: Boolean
) {
    val s = scale * density
    val cx = center.x
    val cy = center.y

    // 1. Silicone ear tip (angled upper-left for connected hero / upper-right for silhouette)
    val tipCenter = if (isDimmed) {
        Offset(cx + 15f * s, cy - 11f * s)
    } else {
        Offset(cx - 17f * s, cy - 12f * s)
    }

    drawOval(
        brush = Brush.radialGradient(
            colors = if (isDimmed) {
                listOf(Color(0xFF2C2C2E), Color(0xFF18181A))
            } else {
                listOf(Color(0xFF48484A), Color(0xFF1A1A1C))
            },
            center = tipCenter,
            radius = 16f * s
        ),
        topLeft = Offset(tipCenter.x - 13f * s, tipCenter.y - 12f * s),
        size = Size(26f * s, 24f * s)
    )

    // Ear tip rim
    drawOval(
        color = if (isDimmed) Color(0xFF3A3A3C) else Color(0xFF636366),
        topLeft = Offset(tipCenter.x - 13f * s, tipCenter.y - 12f * s),
        size = Size(26f * s, 24f * s),
        style = Stroke(width = 1f * s)
    )

    // 2. Main contoured housing head
    val headCenter = if (isDimmed) Offset(cx - 2f * s, cy - 13f * s) else Offset(cx + 2f * s, cy - 14f * s)
    val headRadius = 21f * s

    drawCircle(
        brush = Brush.radialGradient(
            colors = if (isDimmed) {
                listOf(Color(0xFF333336), Color(0xFF1C1C1E), Color(0xFF121214))
            } else {
                listOf(Color(0xFF6E6E73), Color(0xFF242426), Color(0xFF0A0A0C))
            },
            center = Offset(headCenter.x - 4f * s, headCenter.y - 7f * s),
            radius = headRadius * 1.35f
        ),
        radius = headRadius,
        center = headCenter
    )

    // Outer specular highlight arc on top of earbud head
    if (!isDimmed) {
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.85f),
                    Color.White.copy(alpha = 0.15f),
                    Color.Transparent
                ),
                start = Offset(headCenter.x - headRadius, headCenter.y - headRadius),
                end = Offset(headCenter.x + headRadius, headCenter.y + headRadius)
            ),
            startAngle = 205f,
            sweepAngle = 125f,
            useCenter = false,
            topLeft = Offset(headCenter.x - headRadius + 1.2f * s, headCenter.y - headRadius + 1.2f * s),
            size = Size((headRadius - 1.2f * s) * 2f, (headRadius - 1.2f * s) * 2f),
            style = Stroke(width = 2.2f * s, cap = StrokeCap.Round)
        )
    } else {
        drawCircle(
            color = Color(0xFF48484A).copy(alpha = 0.55f),
            radius = headRadius,
            center = headCenter,
            style = Stroke(width = 1.2f * s)
        )
    }

    // 3. Stem (angled slightly for connected glossy hero, straight for radar silhouette)
    val stemPath = Path().apply {
        if (isDimmed) {
            val sx = cx - 9f * s
            val sy = cy - 10f * s
            val sw = 15f * s
            val sh = 46f * s
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = sx,
                    top = sy,
                    right = sx + sw,
                    bottom = sy + sh,
                    cornerRadius = CornerRadius(sw / 2f, sw / 2f)
                )
            )
        } else {
            moveTo(cx + 2f * s, cy - 11f * s)
            lineTo(cx + 16f * s, cy - 7f * s)
            lineTo(cx + 4f * s, cy + 36f * s)
            cubicTo(
                cx + 1f * s, cy + 42f * s,
                cx - 9f * s, cy + 40f * s,
                cx - 9f * s, cy + 32f * s
            )
            close()
        }
    }

    drawPath(
        path = stemPath,
        brush = Brush.linearGradient(
            colors = if (isDimmed) {
                listOf(Color(0xFF2E2E30), Color(0xFF1A1A1C))
            } else {
                listOf(Color(0xFF525256), Color(0xFF1A1A1D), Color(0xFF0E0E10))
            },
            start = Offset(cx - 10f * s, cy - 10f * s),
            end = Offset(cx + 16f * s, cy + 40f * s)
        )
    )

    drawPath(
        path = stemPath,
        color = if (isDimmed) Color(0xFF48484A).copy(alpha = 0.6f) else Color.White.copy(alpha = 0.28f),
        style = Stroke(width = 1.1f * s)
    )

    // 4. Glossy vertical sensor / touch strip highlight along the stem
    if (isDimmed) {
        drawRoundRect(
            color = Color(0xFF5A5A5E),
            topLeft = Offset(cx - 3.2f * s, cy - 2f * s),
            size = Size(3.2f * s, 12f * s),
            cornerRadius = CornerRadius(2f * s, 2f * s)
        )
    } else {
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.85f),
                    accentTint.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.45f)
                ),
                start = Offset(cx + 8f * s, cy - 2f * s),
                end = Offset(cx - 2f * s, cy + 31f * s)
            ),
            start = Offset(cx + 8f * s, cy - 2f * s),
            end = Offset(cx - 2f * s, cy + 31f * s),
            strokeWidth = 2.4f * s,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Minimalist twin earbuds glyph for the "PAIRED DEVICES" row (matches 1797236635692.jpg).
 */
@Composable
fun TwinEarbudsSmallIcon(
    tint: Color = Color(0xFFD1D1D6),
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Left bud
        drawCircle(
            color = tint,
            radius = w * 0.16f,
            center = Offset(w * 0.30f, h * 0.34f)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.25f, h * 0.34f),
            size = Size(w * 0.14f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
        )
        // Left dark ear sensor dot
        drawCircle(
            color = IosColors.CardSurface,
            radius = w * 0.05f,
            center = Offset(w * 0.26f, h * 0.34f)
        )

        // Right bud
        drawCircle(
            color = tint,
            radius = w * 0.16f,
            center = Offset(w * 0.70f, h * 0.34f)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.61f, h * 0.34f),
            size = Size(w * 0.14f, h * 0.46f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
        )
        drawCircle(
            color = IosColors.CardSurface,
            radius = w * 0.05f,
            center = Offset(w * 0.74f, h * 0.34f)
        )
    }
}

/**
 * Crisp iOS battery indicator filled in iOS Green (matches 1797236641839.jpg).
 */
@Composable
fun IosBatteryIndicator(
    levelPercent: Int,
    modifier: Modifier = Modifier
) {
    val clamped = levelPercent.coerceIn(0, 100) / 100f
    val fillColor = when {
        levelPercent <= 20 -> IosColors.DestructiveRed
        else -> IosColors.IosGreen
    }

    Canvas(modifier = modifier.size(width = 24.dp, height = 12.dp)) {
        val bodyWidth = size.width - 3.dp.toPx()
        val bodyHeight = size.height
        val stroke = 1.2.dp.toPx()

        // Outer shell
        drawRoundRect(
            color = Color(0xFF8E8E93),
            topLeft = Offset(stroke / 2f, stroke / 2f),
            size = Size(bodyWidth - stroke, bodyHeight - stroke),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
            style = Stroke(width = stroke)
        )

        // Battery terminal cap
        drawRoundRect(
            color = Color(0xFF8E8E93),
            topLeft = Offset(bodyWidth + 1.dp.toPx(), bodyHeight * 0.28f),
            size = Size(2.dp.toPx(), bodyHeight * 0.44f),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
        )

        // Inner green fill
        val innerPadding = 2.dp.toPx()
        val maxFillWidth = (bodyWidth - innerPadding * 2f).coerceAtLeast(0f)
        drawRoundRect(
            color = fillColor,
            topLeft = Offset(innerPadding, innerPadding),
            size = Size(maxFillWidth * clamped, (bodyHeight - innerPadding * 2f).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
        )
    }
}

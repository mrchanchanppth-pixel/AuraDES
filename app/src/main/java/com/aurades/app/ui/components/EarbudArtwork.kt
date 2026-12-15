package com.aurades.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.theme.IosColors
import kotlin.math.PI
import kotlin.math.cos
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

/**
 * Pure, unit-testable 3D motion & pulse specification for [DualEarbudStageHero] per [SoundMode].
 */
@Immutable
data class EarbudStageMotionSpec(
    val baseScale: Float,
    val rotationYDeg: Float,
    val separationDp: Float,
    val pulseMinScale: Float,
    val pulseMaxScale: Float
) {
    companion object {
        fun forMode(mode: SoundMode): EarbudStageMotionSpec = when (mode) {
            SoundMode.NATURAL -> EarbudStageMotionSpec(
                baseScale = 1.04f,
                rotationYDeg = 0f,
                separationDp = 0f,
                pulseMinScale = 1.04f,
                pulseMaxScale = 1.04f
            )

            SoundMode.SPATIAL_3D -> EarbudStageMotionSpec(
                baseScale = 1.00f,
                rotationYDeg = 12f,
                separationDp = 9f,
                pulseMinScale = 1.00f,
                pulseMaxScale = 1.00f
            )

            SoundMode.AI_ADAPTIVE -> EarbudStageMotionSpec(
                baseScale = 1.00f,
                rotationYDeg = 4f,
                separationDp = 3f,
                pulseMinScale = 0.99f,
                pulseMaxScale = 1.02f
            )

            SoundMode.SUB_BASS_3D -> EarbudStageMotionSpec(
                baseScale = 1.00f,
                rotationYDeg = 7f,
                separationDp = 6f,
                pulseMinScale = 0.97f,
                pulseMaxScale = 1.05f
            )
        }
    }
}

/**
 * Pure, unit-testable 3D orbital swirl pose solver for the 1.2-second mode-switch animation where
 * Left and Right Monster Aura fit D02 earbuds orbit gracefully around each other in 3D depth space.
 */
@Immutable
data class EarbudOrbitPose(
    val translationXDp: Float,
    val translationYDp: Float,
    val depthScale: Float,
    val rotationXDeg: Float,
    val rotationYDeg: Float,
    val rotationZDeg: Float,
    val alpha: Float,
    val zIndex: Float
) {
    companion object {
        const val ORBIT_DURATION_MS = 1200

        fun compute(
            progress: Float,
            isRight: Boolean,
            restHalfSpanDp: Float = 52f
        ): EarbudOrbitPose {
            val p = progress.coerceIn(0f, 1f)
            val sign = if (isRight) 1f else -1f
            val envelope = sin(PI * p).toFloat()
            val theta = 2.0 * PI * p
            val cosTheta = cos(theta).toFloat()
            val sinTheta = sin(theta).toFloat()

            // Smooth 360-degree 3D elliptical orbital sweep returning cleanly to resting L/R slots
            val xDp = sign * restHalfSpanDp * cosTheta
            val zDepth = -sign * sinTheta // +1 foreground close to camera, -1 far behind
            val yDp = 15f * zDepth * envelope
            val depthScale = 1f + 0.22f * zDepth * envelope
            val rotY = 38f * zDepth * envelope
            val rotX = 16f * zDepth * envelope
            val rotZ = -sign * 14f * sinTheta * envelope
            val alpha = (0.82f + 0.18f * ((zDepth + 1f) * 0.5f) * envelope + (1f - envelope) * 0.18f)
                .coerceIn(0.82f, 1f)
            val zIndex = if (zDepth >= 0f) 2f else 1f

            return EarbudOrbitPose(
                translationXDp = xDp,
                translationYDp = yDp,
                depthScale = depthScale,
                rotationXDeg = rotX,
                rotationYDeg = rotY,
                rotationZDeg = rotZ,
                alpha = alpha,
                zIndex = zIndex
            )
        }
    }
}

/**
 * Screen 3 Hero: Interactive 3D orbiting Monster Aura fit D02 dual-earbud showcase with:
 * - Natural angled resting/floating posture facing inward toward each other
 * - Fluid 1.2-second 3D orbital swirl on SoundMode switch (full graphicsLayer 3D depth + z-sorting)
 * - Continuous gentle levitation & live stereo frequency wave arcs flowing between Left & Right
 */
@Composable
fun DualEarbudStageHero(
    soundMode: SoundMode,
    modifier: Modifier = Modifier,
    stageHeight: Dp = 220.dp
) {
    val density = LocalDensity.current.density
    val spec = EarbudStageMotionSpec.forMode(soundMode)

    // 1.2-second 3D Orbital Swirl triggered whenever user switches SoundMode
    val orbitProgress = remember { Animatable(0f) }
    var lastMode by remember { mutableStateOf(soundMode) }
    LaunchedEffect(soundMode) {
        if (soundMode != lastMode) {
            lastMode = soundMode
            orbitProgress.snapTo(0f)
            orbitProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = EarbudOrbitPose.ORBIT_DURATION_MS,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    // Smooth spring physics between mode postures
    val motionSpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessLow
    )
    val animatedBaseScale by animateFloatAsState(
        targetValue = spec.baseScale,
        animationSpec = motionSpring,
        label = "dualEarbudBaseScale"
    )
    val animatedRotationY by animateFloatAsState(
        targetValue = spec.rotationYDeg,
        animationSpec = motionSpring,
        label = "dualEarbudRotationY"
    )
    val animatedSeparationDp by animateFloatAsState(
        targetValue = spec.separationDp,
        animationSpec = motionSpring,
        label = "dualEarbudSeparation"
    )

    // Cross-fade weights for each mode's acoustic waves
    val waveCrossfadeSpec = tween<Float>(durationMillis = 380, easing = FastOutSlowInEasing)
    val naturalWeight by animateFloatAsState(
        targetValue = if (soundMode == SoundMode.NATURAL) 1f else 0f,
        animationSpec = waveCrossfadeSpec,
        label = "naturalWaveWeight"
    )
    val spatialWeight by animateFloatAsState(
        targetValue = if (soundMode == SoundMode.SPATIAL_3D) 1f else 0f,
        animationSpec = waveCrossfadeSpec,
        label = "spatialWaveWeight"
    )
    val aiWeight by animateFloatAsState(
        targetValue = if (soundMode == SoundMode.AI_ADAPTIVE) 1f else 0f,
        animationSpec = waveCrossfadeSpec,
        label = "aiWaveWeight"
    )
    val subBassWeight by animateFloatAsState(
        targetValue = if (soundMode == SoundMode.SUB_BASS_3D) 1f else 0f,
        animationSpec = waveCrossfadeSpec,
        label = "subBassWaveWeight"
    )

    val infinite = rememberInfiniteTransition(label = "dualEarbudAcousticStage")

    // Continuous smooth harmonic phase for idle levitation & stereo wave travel
    val levitationPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "idleLevitationPhase"
    )

    // Continuous fast traveling stereo wave clock
    val stereoWavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1650, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "stereoWavePhase"
    )

    // Natural: calm breathing ring
    val calmBreath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "naturalBreath"
    )

    // 3D Spatial: continuous outward-expanding 3D rings
    val spatialProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spatialRingProgress"
    )

    // AI Adaptive: smooth fluid equalizer arcs + rhythmic 0.99f..1.02f micro-pulse
    val aiPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aiWavePhase"
    )

    // Sub-Bass 3D: snappy kick-drum attack + deep recoil (0.97f..1.05f) & thick pressure waves
    val bassProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 960, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "subBassCycle"
    )

    val aiMicroDelta = -0.01f + 0.03f * (0.5f + 0.5f * sin(aiPhase))
    val kickEnvelope = if (bassProgress < 0.18f) {
        val t = bassProgress / 0.18f
        t * t * (3f - 2f * t)
    } else {
        val t = (bassProgress - 0.18f) / 0.82f
        val inv = 1f - t
        inv * inv * inv
    }
    val subBassDelta = -0.03f + 0.08f * kickEnvelope
    val liveModeScale = animatedBaseScale + (aiWeight * aiMicroDelta) + (subBassWeight * subBassDelta)

    val currentOrbitProgress = orbitProgress.value
    val orbitEnvelope = sin(PI * currentOrbitProgress).toFloat()
    val restHalfSpanDp = 50f + animatedSeparationDp
    val leftOrbit = EarbudOrbitPose.compute(currentOrbitProgress, isRight = false, restHalfSpanDp = restHalfSpanDp)
    val rightOrbit = EarbudOrbitPose.compute(currentOrbitProgress, isRight = true, restHalfSpanDp = restHalfSpanDp)

    // Gentle opposing-phase zero-gravity levitation & subtle tilt at all times
    val idleFloatLeftDp = 4.2f * sin(levitationPhase)
    val idleFloatRightDp = 4.2f * sin(levitationPhase + 1.05f)
    val idleTiltXLeft = 3.2f * cos(levitationPhase)
    val idleTiltXRight = 3.2f * cos(levitationPhase + 1.05f)
    val idleTiltZLeft = 1.8f * sin(levitationPhase)
    val idleTiltZRight = -1.8f * sin(levitationPhase + 1.05f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Monochrome Studio Halo, Live Stereo Frequency Waves (L <-> R), & Mode Acoustics
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxRadius = minOf(size.width * 0.46f, size.height * 0.49f)

            // Studio monochrome radial backdrop glow (zero neon tinting)
            val baseGlowAlpha = 0.14f +
                naturalWeight * (0.05f * calmBreath) +
                subBassWeight * (0.11f * kickEnvelope) +
                orbitEnvelope * 0.07f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = baseGlowAlpha),
                        Color(0xFFC8C8D2).copy(alpha = baseGlowAlpha * 0.38f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = maxRadius * (1.06f + subBassWeight * 0.12f * kickEnvelope)
                ),
                radius = maxRadius * 1.18f,
                center = Offset(cx, cy)
            )

            // Sleek 3D orbital swirl trail arc visible during the 1.2s mode-switch orbit
            if (orbitEnvelope > 0.01f) {
                val trailRx = (restHalfSpanDp + 16f).dp.toPx()
                val trailRy = 34.dp.toPx()
                drawOval(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.06f * orbitEnvelope),
                            Color.White.copy(alpha = 0.30f * orbitEnvelope),
                            Color.White.copy(alpha = 0.06f * orbitEnvelope)
                        )
                    ),
                    topLeft = Offset(cx - trailRx, cy - trailRy),
                    size = Size(trailRx * 2f, trailRy * 2f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }

            // 1. Natural: calm, slow breathing frosted glow ring
            if (naturalWeight > 0.01f) {
                val r = maxRadius * (0.72f + 0.09f * calmBreath)
                val ringAlpha = (0.12f + 0.11f * calmBreath) * naturalWeight
                drawCircle(
                    color = Color.White.copy(alpha = ringAlpha * 0.35f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 6.dp.toPx())
                )
                drawCircle(
                    color = Color.White.copy(alpha = ringAlpha),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            // 2. 3D Spatial: concentric 3D elliptical & circular frosted silver acoustic rings expanding outward
            if (spatialWeight > 0.01f) {
                val phases = floatArrayOf(
                    spatialProgress,
                    (spatialProgress + 0.333f) % 1f,
                    (spatialProgress + 0.666f) % 1f
                )
                for (phase in phases) {
                    val rx = maxRadius * (0.48f + 0.72f * phase)
                    val ry = maxRadius * (0.36f + 0.56f * phase)
                    val fade = (1f - phase) * (1f - phase)
                    val alpha = (fade * 0.38f * spatialWeight).coerceIn(0f, 0.42f)
                    if (alpha > 0.005f) {
                        drawOval(
                            color = Color.White.copy(alpha = alpha * 0.35f),
                            topLeft = Offset(cx - rx, cy - ry),
                            size = Size(rx * 2f, ry * 2f),
                            style = Stroke(width = 4.dp.toPx())
                        )
                        drawOval(
                            color = Color(0xFFE5E5EA).copy(alpha = alpha),
                            topLeft = Offset(cx - rx, cy - ry),
                            size = Size(rx * 2f, ry * 2f),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                    }
                }
                val orbitRx = maxRadius * 0.98f
                val orbitRy = maxRadius * 0.30f
                drawOval(
                    color = Color.White.copy(alpha = 0.15f * spatialWeight),
                    topLeft = Offset(cx - orbitRx, cy - orbitRy + 12.dp.toPx()),
                    size = Size(orbitRx * 2f, orbitRy * 2f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // 3. AI Adaptive: fluid symmetrical monochrome equalizer wave arcs reacting smoothly
            if (aiWeight > 0.01f) {
                val arcCount = 4
                for (i in 0 until arcCount) {
                    val harmonic = 0.5f + 0.5f * sin(aiPhase + i * 0.95f)
                    val radius = maxRadius * (0.58f + i * 0.14f)
                    val sweep = 36f + 34f * harmonic
                    val alpha = ((0.34f - i * 0.06f) * (0.65f + 0.35f * harmonic) * aiWeight)
                        .coerceIn(0f, 0.38f)
                    val strokeW = (2.1f - i * 0.25f).dp.toPx()

                    drawArc(
                        color = Color.White.copy(alpha = alpha),
                        startAngle = 180f - sweep / 2f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - radius, cy - radius * 0.88f),
                        size = Size(radius * 2f, radius * 1.76f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color.White.copy(alpha = alpha),
                        startAngle = -sweep / 2f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(cx - radius, cy - radius * 0.88f),
                        size = Size(radius * 2f, radius * 1.76f),
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }
            }

            // 4. Sub-Bass 3D: thick, layered monochrome acoustic pressure waves radiating outward
            if (subBassWeight > 0.01f) {
                val waves = floatArrayOf(bassProgress, (bassProgress + 0.5f) % 1f)
                for (wave in waves) {
                    val eased = 1f - (1f - wave) * (1f - wave)
                    val r = maxRadius * (0.40f + 0.74f * eased)
                    val fade = (1f - wave) * (1f - wave)
                    val coreAlpha = (fade * 0.42f * subBassWeight).coerceIn(0f, 0.46f)
                    if (coreAlpha > 0.005f) {
                        drawCircle(
                            color = Color.White.copy(alpha = coreAlpha * 0.28f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = (10f - 4f * wave).dp.toPx())
                        )
                        drawCircle(
                            color = Color(0xFFDCDCE2).copy(alpha = coreAlpha * 0.65f),
                            radius = r,
                            center = Offset(cx, cy),
                            style = Stroke(width = (3.4f - 1.2f * wave).dp.toPx())
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = coreAlpha),
                            radius = r + 1.5.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                }
            }

            // Live Stereo Frequency Wave Arcs flowing dynamically back & forth between Left & Right earbuds
            drawStereoFrequencyWaveBridge(
                center = Offset(cx, cy - 14.dp.toPx()),
                halfSpanPx = (restHalfSpanDp + 6f).dp.toPx(),
                wavePhase = stereoWavePhase,
                naturalWeight = naturalWeight,
                spatialWeight = spatialWeight,
                aiWeight = aiWeight,
                subBassWeight = subBassWeight,
                calmBreath = calmBreath,
                kickEnvelope = kickEnvelope
            )
        }

        // Layer 2: Angled Symmetrical Monster Aura fit D02 Earbuds with full 3D orbital graphicsLayer
        // Resting diagonal inward angle: Left tilts -16 deg, Right tilts +16 deg
        val leftScale = liveModeScale * leftOrbit.depthScale
        val rightScale = liveModeScale * rightOrbit.depthScale

        // Left Earbud
        Canvas(
            modifier = Modifier
                .zIndex(leftOrbit.zIndex)
                .size(width = 96.dp, height = 142.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    scaleX = leftScale
                    scaleY = leftScale
                    translationX = leftOrbit.translationXDp * density
                    translationY = (leftOrbit.translationYDp + idleFloatLeftDp) * density
                    rotationX = leftOrbit.rotationXDeg + idleTiltXLeft
                    rotationY = animatedRotationY + leftOrbit.rotationYDeg
                    rotationZ = -16f + leftOrbit.rotationZDeg + idleTiltZLeft
                    alpha = leftOrbit.alpha
                }
        ) {
            drawStudioEarbud(
                center = Offset(size.width * 0.50f, size.height * 0.49f),
                unitScale = size.height / 140.dp.toPx(),
                isRight = false
            )
        }

        // Right Earbud (true symmetrical mirror)
        Canvas(
            modifier = Modifier
                .zIndex(rightOrbit.zIndex)
                .size(width = 96.dp, height = 142.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    scaleX = rightScale
                    scaleY = rightScale
                    translationX = rightOrbit.translationXDp * density
                    translationY = (rightOrbit.translationYDp + idleFloatRightDp) * density
                    rotationX = rightOrbit.rotationXDeg + idleTiltXRight
                    rotationY = -animatedRotationY + rightOrbit.rotationYDeg
                    rotationZ = 16f + rightOrbit.rotationZDeg + idleTiltZRight
                    alpha = rightOrbit.alpha
                }
        ) {
            drawStudioEarbud(
                center = Offset(size.width * 0.50f, size.height * 0.49f),
                unitScale = size.height / 140.dp.toPx(),
                isRight = true
            )
        }
    }
}

/**
 * Draws live bidirectional Hann-windowed stereo frequency wave ribbons flowing dynamically between
 * the Left and Right earbud acoustic ports, scaling amplitude & complexity with the active SoundMode.
 */
private fun DrawScope.drawStereoFrequencyWaveBridge(
    center: Offset,
    halfSpanPx: Float,
    wavePhase: Float,
    naturalWeight: Float,
    spatialWeight: Float,
    aiWeight: Float,
    subBassWeight: Float,
    calmBreath: Float,
    kickEnvelope: Float
) {
    val startX = center.x - halfSpanPx
    val span = halfSpanPx * 2f
    val steps = 48

    // Mode-blended wave dynamics
    val amplitudePx = (
        naturalWeight * (5.5f + 2.5f * calmBreath) +
            spatialWeight * 11.5f +
            aiWeight * 13.5f +
            subBassWeight * (10.5f + 10.5f * kickEnvelope)
        ).dp.toPx()

    val cycles = naturalWeight * 1.4f +
        spatialWeight * 2.2f +
        aiWeight * 3.0f +
        subBassWeight * 1.6f

    val baseAlpha = (
        naturalWeight * (0.20f + 0.08f * calmBreath) +
            spatialWeight * 0.34f +
            aiWeight * 0.38f +
            subBassWeight * (0.30f + 0.22f * kickEnvelope)
        ).coerceIn(0.14f, 0.54f)

    val strandCount = 3
    val strandBrush = Brush.horizontalGradient(
        colors = listOf(
            Color.Transparent,
            Color.White.copy(alpha = baseAlpha * 0.85f),
            Color.White.copy(alpha = baseAlpha),
            Color.White.copy(alpha = baseAlpha * 0.85f),
            Color.Transparent
        ),
        startX = startX,
        endX = startX + span
    )

    for (strand in 0 until strandCount) {
        val direction = if (strand == 1) -1f else 1f // strand 0 & 2 travel L->R, strand 1 travels R->L
        val strandScale = when (strand) {
            0 -> 1.0f
            1 -> 0.72f * (1f - naturalWeight * 0.55f)
            else -> 0.48f * (1f - naturalWeight * 0.65f)
        }
        val strandFreq = cycles * (1f + strand * 0.38f)
        val phaseShift = strand * 1.45f
        val strokeW = (
            (if (strand == 0) 1.75f else 1.15f) +
                subBassWeight * (if (strand == 0) 1.3f * kickEnvelope else 0.5f)
            ).dp.toPx()

        val path = Path()
        for (i in 0..steps) {
            val u = i.toFloat() / steps.toFloat()
            val x = startX + span * u
            val window = sin(PI * u).toFloat()
            val yWave = sin(u * strandFreq * 2.0 * PI + direction * wavePhase + phaseShift).toFloat()
            val y = center.y + yWave * amplitudePx * strandScale * window
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            brush = strandBrush,
            alpha = if (strand == 0) 1f else 0.68f,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
    }
}

/**
 * Symmetrical angled studio dual-earbud emblem used on the Apple-style animated launch splash screen.
 */
@Composable
fun DualEarbudSplashEmblem(
    modifier: Modifier = Modifier,
    width: Dp = 160.dp,
    height: Dp = 116.dp
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val unitScale = size.height / 128.dp.toPx()

        // Subtle monochrome ambient studio aura behind the emblem
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.14f),
                    Color.White.copy(alpha = 0.04f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = size.minDimension * 0.62f
            ),
            radius = size.minDimension * 0.62f,
            center = Offset(cx, cy)
        )

        val leftCenter = Offset(cx - 34.dp.toPx() * unitScale, cy + 1.dp.toPx())
        rotate(degrees = -15f, pivot = leftCenter) {
            drawStudioEarbud(
                center = leftCenter,
                unitScale = unitScale,
                isRight = false
            )
        }
        val rightCenter = Offset(cx + 34.dp.toPx() * unitScale, cy + 1.dp.toPx())
        rotate(degrees = 15f, pivot = rightCenter) {
            drawStudioEarbud(
                center = rightCenter,
                unitScale = unitScale,
                isRight = true
            )
        }
    }
}

/**
 * High-craft monochrome studio obsidian/platinum wireless earbud vector renderer.
 * Draws the Left earbud natively and mirrors cleanly across the vertical axis when [isRight] is true.
 */
private fun DrawScope.drawStudioEarbud(
    center: Offset,
    unitScale: Float,
    isRight: Boolean
) {
    val drawBody: DrawScope.() -> Unit = {
        val s = unitScale * density
        val cx = center.x
        val cy = center.y

        // 0. Soft floating studio floor reflection beneath stem
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx - 6f * s, cy + 54f * s),
                radius = 18f * s
            ),
            topLeft = Offset(cx - 22f * s, cy + 50f * s),
            size = Size(32f * s, 8f * s)
        )

        // 1. Contoured dark silicone ear tip (angled inward-right on left bud)
        val tipCenter = Offset(cx + 18f * s, cy - 17f * s)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF4C4C52),
                    Color(0xFF222225),
                    Color(0xFF0E0E10)
                ),
                center = Offset(tipCenter.x - 3f * s, tipCenter.y - 4f * s),
                radius = 15f * s
            ),
            topLeft = Offset(tipCenter.x - 11.5f * s, tipCenter.y - 12.5f * s),
            size = Size(23f * s, 25f * s)
        )
        drawOval(
            color = Color.White.copy(alpha = 0.24f),
            topLeft = Offset(tipCenter.x - 11.5f * s, tipCenter.y - 12.5f * s),
            size = Size(23f * s, 25f * s),
            style = Stroke(width = 0.9f * s)
        )
        // Dark acoustic mesh opening inside silicone ear tip
        drawOval(
            color = Color(0xFF08080A),
            topLeft = Offset(tipCenter.x + 1.5f * s, tipCenter.y - 6.5f * s),
            size = Size(7.5f * s, 13f * s)
        )
        drawOval(
            color = Color(0xFF3A3A3F),
            topLeft = Offset(tipCenter.x + 1.5f * s, tipCenter.y - 6.5f * s),
            size = Size(7.5f * s, 13f * s),
            style = Stroke(width = 0.7f * s)
        )

        // 2. Sculpted glossy obsidian housing head
        val headCenter = Offset(cx - 1f * s, cy - 17f * s)
        val headRx = 20.5f * s
        val headRy = 19.5f * s

        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF7A7A82),
                    Color(0xFF2E2E32),
                    Color(0xFF141416),
                    Color(0xFF09090B)
                ),
                center = Offset(headCenter.x - 6f * s, headCenter.y - 7f * s),
                radius = headRx * 1.45f
            ),
            topLeft = Offset(headCenter.x - headRx, headCenter.y - headRy),
            size = Size(headRx * 2f, headRy * 2f)
        )

        // Crisp studio key-light rim arc along top-outer contour
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    Color.White.copy(alpha = 0.20f),
                    Color.Transparent
                ),
                start = Offset(headCenter.x - headRx, headCenter.y - headRy),
                end = Offset(headCenter.x + headRx, headCenter.y + headRy)
            ),
            startAngle = 195f,
            sweepAngle = 128f,
            useCenter = false,
            topLeft = Offset(headCenter.x - headRx + 1.1f * s, headCenter.y - headRy + 1.1f * s),
            size = Size((headRx - 1.1f * s) * 2f, (headRy - 1.1f * s) * 2f),
            style = Stroke(width = 2.0f * s, cap = StrokeCap.Round)
        )

        // Subtle rim definition separating dark housing from pure OLED black
        drawOval(
            color = Color.White.copy(alpha = 0.16f),
            topLeft = Offset(headCenter.x - headRx, headCenter.y - headRy),
            size = Size(headRx * 2f, headRy * 2f),
            style = Stroke(width = 0.85f * s)
        )

        // Optical in-ear sensor pill + dark acoustic vent grille
        drawRoundRect(
            color = Color(0xFF070709),
            topLeft = Offset(headCenter.x + 2.5f * s, headCenter.y - 6.5f * s),
            size = Size(5.5f * s, 9.5f * s),
            cornerRadius = CornerRadius(3f * s, 3f * s)
        )
        drawRoundRect(
            color = Color(0xFF424248),
            topLeft = Offset(headCenter.x + 2.5f * s, headCenter.y - 6.5f * s),
            size = Size(5.5f * s, 9.5f * s),
            cornerRadius = CornerRadius(3f * s, 3f * s),
            style = Stroke(width = 0.7f * s)
        )

        // 3. Sculpted tapered downward stem
        val stemPath = Path().apply {
            moveTo(cx - 14f * s, cy - 8f * s)
            lineTo(cx - 1.5f * s, cy - 11f * s)
            lineTo(cx - 6.5f * s, cy + 37f * s)
            cubicTo(
                cx - 7.5f * s, cy + 43.5f * s,
                cx - 17.5f * s, cy + 43.5f * s,
                cx - 18.5f * s, cy + 36.5f * s
            )
            close()
        }

        drawPath(
            path = stemPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFF5A5A60),
                    Color(0xFF202024),
                    Color(0xFF0E0E10),
                    Color(0xFF2E2E33)
                ),
                start = Offset(cx - 19f * s, cy + 10f * s),
                end = Offset(cx - 1f * s, cy + 16f * s)
            )
        )

        drawPath(
            path = stemPath,
            color = Color.White.copy(alpha = 0.24f),
            style = Stroke(width = 0.9f * s)
        )

        // 4. Vertical platinum specular highlight strip along stem outer edge
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.80f),
                    Color.White.copy(alpha = 0.32f),
                    Color.White.copy(alpha = 0.14f)
                ),
                start = Offset(cx - 13.8f * s, cy - 2f * s),
                end = Offset(cx - 16.0f * s, cy + 32f * s)
            ),
            start = Offset(cx - 13.8f * s, cy - 2f * s),
            end = Offset(cx - 16.0f * s, cy + 32f * s),
            strokeWidth = 2.0f * s,
            cap = StrokeCap.Round
        )

        // Recessed force-sensor / touch strip
        drawRoundRect(
            color = Color(0xFF0B0B0D),
            topLeft = Offset(cx - 11.2f * s, cy + 6f * s),
            size = Size(3.2f * s, 14f * s),
            cornerRadius = CornerRadius(1.6f * s, 1.6f * s)
        )

        // 5. Brushed silver metallic charging tip cap at stem base
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFB4B4BC),
                    Color(0xFF5A5A60),
                    Color(0xFF8E8E96)
                ),
                start = Offset(cx - 18f * s, cy + 37f * s),
                end = Offset(cx - 7f * s, cy + 42f * s)
            ),
            topLeft = Offset(cx - 17.5f * s, cy + 36.5f * s),
            size = Size(10.2f * s, 5.2f * s),
            cornerRadius = CornerRadius(2.6f * s, 2.6f * s)
        )
    }

    if (isRight) {
        scale(scaleX = -1f, scaleY = 1f, pivot = center) {
            drawBody()
        }
    } else {
        drawBody()
    }
}

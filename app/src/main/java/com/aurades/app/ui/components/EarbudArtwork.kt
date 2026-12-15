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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.theme.IosColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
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
 * Pure, unit-testable spring & touch-response math for [Interactive3DChargingCaseStage].
 */
object ChargingCase3DMotionSpec {
    const val TOUCH_SPRING_DAMPING = 0.52f
    const val TOUCH_SPRING_STIFFNESS = 200f
    const val MAX_DRAG_ROT_Y_DEG = 28f
    const val MAX_DRAG_ROT_X_DEG = 20f
    const val BASE_LID_PEEK_DEG = 14f
    const val MAX_LID_PEEK_EXTRA_DEG = 24f

    fun computeDragTilt(dragOffsetX: Float, dragOffsetY: Float, stagePx: Float): Pair<Float, Float> {
        val norm = (stagePx * 0.42f).coerceAtLeast(1f)
        val rotY = ((dragOffsetX / norm) * MAX_DRAG_ROT_Y_DEG).coerceIn(-MAX_DRAG_ROT_Y_DEG, MAX_DRAG_ROT_Y_DEG)
        val rotX = ((-dragOffsetY / norm) * MAX_DRAG_ROT_X_DEG).coerceIn(-MAX_DRAG_ROT_X_DEG, MAX_DRAG_ROT_X_DEG)
        return rotX to rotY
    }

    fun computeLidPeekDeg(dragMagnitudeFraction: Float, tapImpulse: Float): Float {
        val extra = (dragMagnitudeFraction.coerceIn(0f, 1f) * 14f) +
            (tapImpulse.coerceIn(0f, 1f) * MAX_LID_PEEK_EXTRA_DEG)
        return (BASE_LID_PEEK_DEG + extra).coerceIn(BASE_LID_PEEK_DEG, BASE_LID_PEEK_DEG + MAX_LID_PEEK_EXTRA_DEG)
    }

    fun computeShadowScale(floatOffsetDp: Float): Float {
        // Lifting up shrinks floor shadow slightly; dipping down widens it naturally
        return (1f + floatOffsetDp * 0.016f).coerceIn(0.84f, 1.14f)
    }
}

/**
 * Pure, unit-testable choreographed 3D entrance solver for [ConnectedCaseOpenOrbitHero]:
 * - Phase 1 (0.00..0.34): Charging case lid smoothly swings open (8° -> 108°) with cyan/violet interior glow.
 * - Phase 2 (0.20..0.72): Earbuds lift gracefully out of the case wells in a 3D helical arc while case recedes.
 * - Phase 3 (0.68..1.00): Earbuds settle into wide floating orbit framed by a soft cyan/violet ambient aura.
 */
@Immutable
data class CaseOpenCasePose(
    val lidOpenDeg: Float,
    val offsetYDp: Float,
    val scale: Float,
    val alpha: Float,
    val interiorAuraAlpha: Float
)

@Immutable
data class CaseOpenEarbudPose(
    val translationXDp: Float,
    val translationYDp: Float,
    val scale: Float,
    val rotationXDeg: Float,
    val rotationYDeg: Float,
    val rotationZDeg: Float,
    val zIndex: Float
)

object CaseOpenOrbitPose {
    const val ENTRANCE_DURATION_MS = 1450
    const val OVERVIEW_TARGET_HALF_SPAN_DP = 66f

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun computeCaseState(progress: Float): CaseOpenCasePose {
        val p = progress.coerceIn(0f, 1f)
        val lidT = smoothStep(0.02f, 0.34f, p)
        val lidOpenDeg = 8f + 100f * lidT

        val fadeT = smoothStep(0.46f, 0.84f, p)
        val enterScaleT = smoothStep(0.0f, 0.22f, p)
        val scale = (0.92f + 0.08f * enterScaleT) - (0.20f * fadeT)
        val offsetYDp = 30f + 64f * fadeT
        val alpha = (1f - fadeT).coerceIn(0f, 1f)

        val auraRise = smoothStep(0.10f, 0.36f, p)
        val auraFade = 1f - smoothStep(0.62f, 0.94f, p)
        val interiorAuraAlpha = (auraRise * auraFade * 0.85f).coerceIn(0f, 0.85f)

        return CaseOpenCasePose(
            lidOpenDeg = lidOpenDeg,
            offsetYDp = offsetYDp,
            scale = scale,
            alpha = alpha,
            interiorAuraAlpha = interiorAuraAlpha
        )
    }

    fun computeEarbudState(
        progress: Float,
        isRight: Boolean,
        targetHalfSpanDp: Float = OVERVIEW_TARGET_HALF_SPAN_DP
    ): CaseOpenEarbudPose {
        val p = progress.coerceIn(0f, 1f)
        val sign = if (isRight) 1f else -1f

        val liftT = smoothStep(0.18f, 0.68f, p)
        val spreadT = smoothStep(0.24f, 0.84f, p)
        val arcEnvelope = sin(PI * smoothStep(0.20f, 0.94f, p)).toFloat()

        val startXDp = sign * 24f
        val endXDp = sign * targetHalfSpanDp
        val xDp = startXDp + (endXDp - startXDp) * spreadT

        // Lift upward out of case wells (+24dp -> crest -24dp -> calm resting -4dp)
        val startYDp = 24f
        val endYDp = -4f
        val yDp = startYDp + (endYDp - startYDp) * liftT - 26f * arcEnvelope

        val scale = 0.66f + 0.34f * spreadT + 0.06f * arcEnvelope
        val rotY = sign * (38f * arcEnvelope)
        val rotX = 12f * arcEnvelope
        val rotZ = sign * (8f + 8f * spreadT) + (-sign * 10f * arcEnvelope)
        val zIndex = if (liftT > 0.15f) 3f else 2f

        return CaseOpenEarbudPose(
            translationXDp = xDp,
            translationYDp = yDp,
            scale = scale,
            rotationXDeg = rotX,
            rotationYDeg = rotY,
            rotationZDeg = rotZ,
            zIndex = zIndex
        )
    }
}

/**
 * Disconnected / Searching Hero:
 * Sleek interactive 3D wireless earbud charging case with earbuds visibly resting inside / hovering
 * above the open cradle seam, continuous gentle 3D levitation & yaw/tilt breathing, plus playful
 * spring-physics tap/drag interactivity (`dampingRatio = 0.52f, stiffness = 200f`).
 */
@Composable
fun Interactive3DChargingCaseStage(
    accentColor: Color,
    isConnecting: Boolean = false,
    modifier: Modifier = Modifier,
    stageSize: Dp = 264.dp
) {
    val density = LocalDensity.current.density
    val stagePx = stageSize.value * density
    val scope = rememberCoroutineScope()

    val playfulSpring = remember {
        spring<Float>(
            dampingRatio = ChargingCase3DMotionSpec.TOUCH_SPRING_DAMPING,
            stiffness = ChargingCase3DMotionSpec.TOUCH_SPRING_STIFFNESS
        )
    }

    // Interactive spring state for drag tilt, tap bounce, wobble, lid peek, and glow pulse
    val touchRotX = remember { Animatable(0f) }
    val touchRotY = remember { Animatable(0f) }
    val touchRotZ = remember { Animatable(0f) }
    val tapScale = remember { Animatable(1f) }
    val lidPeekImpulse = remember { Animatable(0f) }
    val glowPulseImpulse = remember { Animatable(0f) }
    var activeDragMagnitude by remember { mutableFloatStateOf(0f) }
    var tapDirection by remember { mutableFloatStateOf(1f) }

    val infinite = rememberInfiniteTransition(label = "interactive3dChargingCase")
    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "caseFloatPhase"
    )
    val sonarPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnecting) 1600 else 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "caseSonarPhase"
    )
    val ledBreath by infinite.animateFloat(
        initialValue = 0.42f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isConnecting) 900 else 2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "caseLedBreath"
    )

    val idleFloatDp = 5.5f * sin(floatPhase)
    val idleYawDeg = 8.0f * cos(floatPhase * 0.5f)
    val idlePitchDeg = 4.2f * sin(floatPhase + 0.7f)
    val idleRollDeg = 2.0f * sin(floatPhase * 0.5f + 1.1f)
    val shadowScale = ChargingCase3DMotionSpec.computeShadowScale(idleFloatDp)
    val lidPeekDeg = ChargingCase3DMotionSpec.computeLidPeekDeg(activeDragMagnitude, lidPeekImpulse.value)
    val earbudHoverLiftDp = 3.5f + 2.5f * sin(floatPhase + 0.6f) + (lidPeekImpulse.value * 9f) + (activeDragMagnitude * 5f)
    val glowBoost = glowPulseImpulse.value

    val cyanTint = Color(0xFF38D9FF)
    val combinedRotX = idlePitchDeg + touchRotX.value
    val combinedRotY = idleYawDeg + touchRotY.value
    val combinedRotZ = idleRollDeg + touchRotZ.value

    Box(
        modifier = modifier
            .size(stageSize)
            .pointerInput(stagePx) {
                detectTapGestures(
                    onTap = {
                        tapDirection = -tapDirection
                        scope.launch {
                            launch {
                                tapScale.snapTo(1.09f)
                                tapScale.animateTo(1f, playfulSpring)
                            }
                            launch {
                                touchRotY.snapTo(tapDirection * 18f)
                                touchRotY.animateTo(0f, playfulSpring)
                            }
                            launch {
                                touchRotX.snapTo(-11f)
                                touchRotX.animateTo(0f, playfulSpring)
                            }
                            launch {
                                touchRotZ.snapTo(tapDirection * 7f)
                                touchRotZ.animateTo(0f, playfulSpring)
                            }
                            launch {
                                lidPeekImpulse.snapTo(1f)
                                lidPeekImpulse.animateTo(0f, playfulSpring)
                            }
                            launch {
                                glowPulseImpulse.snapTo(1f)
                                glowPulseImpulse.animateTo(0f, tween(650, easing = FastOutSlowInEasing))
                            }
                        }
                    }
                )
            }
            .pointerInput(stagePx) {
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = {
                        accumX = 0f
                        accumY = 0f
                        scope.launch {
                            tapScale.animateTo(1.04f, spring(dampingRatio = 0.65f, stiffness = 300f))
                            glowPulseImpulse.snapTo(0.65f)
                        }
                    },
                    onDragEnd = {
                        activeDragMagnitude = 0f
                        scope.launch {
                            launch { touchRotX.animateTo(0f, playfulSpring) }
                            launch { touchRotY.animateTo(0f, playfulSpring) }
                            launch { touchRotZ.animateTo(0f, playfulSpring) }
                            launch { tapScale.animateTo(1f, playfulSpring) }
                            launch { glowPulseImpulse.animateTo(0f, tween(520, easing = FastOutSlowInEasing)) }
                        }
                    },
                    onDragCancel = {
                        activeDragMagnitude = 0f
                        scope.launch {
                            launch { touchRotX.animateTo(0f, playfulSpring) }
                            launch { touchRotY.animateTo(0f, playfulSpring) }
                            launch { touchRotZ.animateTo(0f, playfulSpring) }
                            launch { tapScale.animateTo(1f, playfulSpring) }
                            launch { glowPulseImpulse.animateTo(0f, tween(520, easing = FastOutSlowInEasing)) }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        val (rx, ry) = ChargingCase3DMotionSpec.computeDragTilt(accumX, accumY, stagePx)
                        activeDragMagnitude = (hypot(accumX, accumY) / (stagePx * 0.45f)).coerceIn(0f, 1f)
                        scope.launch {
                            touchRotX.snapTo(rx)
                            touchRotY.snapTo(ry)
                            touchRotZ.snapTo((ry * 0.16f).coerceIn(-6f, 6f))
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Soft Bluetooth Sonar Rings, Ambient Aura & Dynamic Floating Floor Shadow
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.50f
            val maxR = size.minDimension * 0.47f

            // Ambient radial glow pulsing gently on touch & search
            val auraAlpha = 0.20f + 0.08f * ledBreath + 0.18f * glowBoost
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyanTint.copy(alpha = auraAlpha * 0.72f),
                        accentColor.copy(alpha = auraAlpha * 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = maxR * (0.96f + 0.12f * glowBoost)
                ),
                radius = maxR * 1.08f,
                center = Offset(cx, cy)
            )

            // Delicate dual expanding Bluetooth search ripples
            val ripples = floatArrayOf(sonarPhase, (sonarPhase + 0.5f) % 1f)
            for (phase in ripples) {
                val r = maxR * (0.42f + 0.56f * phase)
                val alpha = ((1f - phase) * (1f - phase)) * (0.28f + 0.18f * glowBoost)
                if (alpha > 0.008f) {
                    drawCircle(
                        color = accentColor.copy(alpha = alpha),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                }
            }

            // Floating OLED floor reflection shadow underneath the levitating case
            val shadowRx = 52.dp.toPx() * shadowScale
            val shadowRy = 11.dp.toPx() * shadowScale
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyanTint.copy(alpha = 0.12f + 0.10f * glowBoost),
                        Color.White.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = Offset(cx, size.height * 0.84f),
                    radius = shadowRx
                ),
                topLeft = Offset(cx - shadowRx, size.height * 0.84f - shadowRy),
                size = Size(shadowRx * 2f, shadowRy * 2f)
            )
        }

        // Layer 2: 3D Charging Case Assembly (Lower Shell + Nestled Hovering Earbuds + Hinged Lid)
        Box(
            modifier = Modifier
                .size(width = 186.dp, height = 186.dp)
                .graphicsLayer {
                    cameraDistance = 13f * density
                    translationY = idleFloatDp * density
                    rotationX = combinedRotX
                    rotationY = combinedRotY
                    rotationZ = combinedRotZ
                    scaleX = tapScale.value
                    scaleY = tapScale.value
                },
            contentAlignment = Alignment.Center
        ) {
            // 2A. Open Hinged Upper Lid (sits behind buds when tilted open)
            Canvas(
                modifier = Modifier
                    .zIndex(1f)
                    .size(width = 148.dp, height = 132.dp)
                    .graphicsLayer {
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.5f, 0.36f)
                        rotationX = 24f + lidPeekDeg * 1.45f
                        translationY = -(16f + lidPeekDeg * 0.45f) * density
                    }
            ) {
                drawChargingCaseLid(
                    accentGlow = cyanTint,
                    glowIntensity = 0.35f + 0.45f * glowBoost
                )
            }

            // 2B. Left & Right Earbuds Visibly Resting Inside / Gently Hovering Above Case Cradle
            Canvas(
                modifier = Modifier
                    .zIndex(2f)
                    .size(width = 64.dp, height = 94.dp)
                    .graphicsLayer {
                        translationX = -25f * density
                        translationY = -(12f + earbudHoverLiftDp) * density
                        rotationZ = -10f
                        rotationY = 8f
                    }
            ) {
                drawStudioEarbud(
                    center = Offset(size.width * 0.50f, size.height * 0.50f),
                    unitScale = size.height / 140.dp.toPx(),
                    isRight = false
                )
            }

            Canvas(
                modifier = Modifier
                    .zIndex(2f)
                    .size(width = 64.dp, height = 94.dp)
                    .graphicsLayer {
                        translationX = 25f * density
                        translationY = -(12f + earbudHoverLiftDp) * density
                        rotationZ = 10f
                        rotationY = -8f
                    }
            ) {
                drawStudioEarbud(
                    center = Offset(size.width * 0.50f, size.height * 0.50f),
                    unitScale = size.height / 140.dp.toPx(),
                    isRight = true
                )
            }

            // 2C. Sculpted 3D Charging Case Lower Body & Glowing Interior Rim
            Canvas(
                modifier = Modifier
                    .zIndex(3f)
                    .size(width = 152.dp, height = 112.dp)
                    .graphicsLayer {
                        translationY = 26f * density
                    }
            ) {
                drawChargingCaseBase(
                    ledColor = if (isConnecting) cyanTint else accentColor,
                    ledAlpha = (ledBreath + glowBoost * 0.35f).coerceIn(0.35f, 1f),
                    interiorGlowAlpha = 0.28f + 0.35f * glowBoost
                )
            }
        }
    }
}

/**
 * Connected Device Overview Hero:
 * Choreographed 3D entrance animation where the charging case smoothly opens its lid and both
 * earbuds rise out into a graceful floating 3D orbit surrounded by a soft cyan/violet ambient aura.
 * Interactive: tapping or dragging/nudging the floating earbuds triggers a playful 3D spring wobble
 * and orbital spin flourish (`dampingRatio = 0.52f, stiffness = 200f`).
 */
@Composable
fun ConnectedCaseOpenOrbitHero(
    modifier: Modifier = Modifier,
    stageHeight: Dp = 248.dp
) {
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val cyanAura = Color(0xFF00D4FF)
    val violetAura = Color(0xFF8B5CF6)

    val playfulSpring = remember {
        spring<Float>(
            dampingRatio = ChargingCase3DMotionSpec.TOUCH_SPRING_DAMPING,
            stiffness = ChargingCase3DMotionSpec.TOUCH_SPRING_STIFFNESS
        )
    }

    // Choreographed entrance progression: 0f (inside case) -> 1f (floating cyan/violet orbit)
    val entranceProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entranceProgress.snapTo(0f)
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = CaseOpenOrbitPose.ENTRANCE_DURATION_MS,
                easing = FastOutSlowInEasing
            )
        )
    }

    // Playful tap / drag interaction state on connected earbuds
    val nudgeRotX = remember { Animatable(0f) }
    val nudgeRotY = remember { Animatable(0f) }
    val nudgeRotZ = remember { Animatable(0f) }
    val tapSpinAngle = remember { Animatable(0f) }
    val auraBurst = remember { Animatable(0f) }
    var spinDirection by remember { mutableFloatStateOf(1f) }

    val infinite = rememberInfiniteTransition(label = "connectedOverviewOrbit")
    val floatPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connectedFloatPhase"
    )
    val auraShiftPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "connectedAuraShift"
    )

    val p = entranceProgress.value
    val casePose = CaseOpenOrbitPose.computeCaseState(p)
    val leftPose = CaseOpenOrbitPose.computeEarbudState(p, isRight = false)
    val rightPose = CaseOpenOrbitPose.computeEarbudState(p, isRight = true)

    // Gentle continuous levitation fades in smoothly as earbuds finish emerging from case
    val idleWeight = ((p - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val leftIdleFloatDp = 5.0f * sin(floatPhase) * idleWeight
    val rightIdleFloatDp = 5.0f * sin(floatPhase + 1.15f) * idleWeight
    val leftIdleYaw = 9.0f * cos(floatPhase * 0.5f) * idleWeight
    val rightIdleYaw = -9.0f * cos(floatPhase * 0.5f + 0.5f) * idleWeight
    val leftIdlePitch = 4.0f * sin(floatPhase) * idleWeight
    val rightIdlePitch = 4.0f * sin(floatPhase + 1.15f) * idleWeight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        spinDirection = -spinDirection
                        scope.launch {
                            launch {
                                tapSpinAngle.snapTo(0f)
                                tapSpinAngle.animateTo(
                                    targetValue = spinDirection * 360f,
                                    animationSpec = spring(
                                        dampingRatio = 0.62f,
                                        stiffness = 150f
                                    )
                                )
                                tapSpinAngle.snapTo(0f)
                            }
                            launch {
                                nudgeRotZ.snapTo(spinDirection * 15f)
                                nudgeRotZ.animateTo(0f, playfulSpring)
                            }
                            launch {
                                nudgeRotX.snapTo(-12f)
                                nudgeRotX.animateTo(0f, playfulSpring)
                            }
                            launch {
                                auraBurst.snapTo(1f)
                                auraBurst.animateTo(0f, tween(760, easing = FastOutSlowInEasing))
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = {
                        accumX = 0f
                        accumY = 0f
                        scope.launch { auraBurst.snapTo(0.75f) }
                    },
                    onDragEnd = {
                        scope.launch {
                            launch { nudgeRotX.animateTo(0f, playfulSpring) }
                            launch { nudgeRotY.animateTo(0f, playfulSpring) }
                            launch { nudgeRotZ.animateTo(0f, playfulSpring) }
                            launch { auraBurst.animateTo(0f, tween(580, easing = FastOutSlowInEasing)) }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            launch { nudgeRotX.animateTo(0f, playfulSpring) }
                            launch { nudgeRotY.animateTo(0f, playfulSpring) }
                            launch { nudgeRotZ.animateTo(0f, playfulSpring) }
                            launch { auraBurst.animateTo(0f, tween(580, easing = FastOutSlowInEasing)) }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        val (rx, ry) = ChargingCase3DMotionSpec.computeDragTilt(accumX, accumY, 260f * density)
                        scope.launch {
                            nudgeRotX.snapTo(rx * 1.1f)
                            nudgeRotY.snapTo(ry * 1.45f)
                            nudgeRotZ.snapTo((ry * 0.30f).coerceIn(-12f, 12f))
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Layer 1: Soft Cyan / Violet Dual-Tone Ambient Aura & Graceful Orbital Rings
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height * 0.48f
            val baseR = minOf(size.width * 0.44f, size.height * 0.50f)
            val driftX = 18.dp.toPx() * cos(auraShiftPhase)
            val driftY = 8.dp.toPx() * sin(auraShiftPhase)
            val burst = auraBurst.value
            val auraStrength = (0.20f + 0.16f * idleWeight + 0.18f * casePose.interiorAuraAlpha + 0.16f * burst)
                .coerceIn(0f, 0.56f)

            // Cyan lobe (left-upper)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cyanAura.copy(alpha = auraStrength * 0.72f),
                        cyanAura.copy(alpha = auraStrength * 0.22f),
                        Color.Transparent
                    ),
                    center = Offset(cx - 28.dp.toPx() + driftX, cy - 8.dp.toPx() + driftY),
                    radius = baseR * (1.05f + 0.12f * burst)
                ),
                radius = baseR * 1.18f,
                center = Offset(cx - 28.dp.toPx() + driftX, cy - 8.dp.toPx() + driftY)
            )

            // Violet lobe (right-lower)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        violetAura.copy(alpha = auraStrength * 0.74f),
                        violetAura.copy(alpha = auraStrength * 0.24f),
                        Color.Transparent
                    ),
                    center = Offset(cx + 28.dp.toPx() - driftX, cy + 8.dp.toPx() - driftY),
                    radius = baseR * (1.05f + 0.12f * burst)
                ),
                radius = baseR * 1.18f,
                center = Offset(cx + 28.dp.toPx() - driftX, cy + 8.dp.toPx() - driftY)
            )

            // Subtle translucent cyan-to-violet orbital rings once earbuds emerge
            if (idleWeight > 0.02f) {
                val ringRx = baseR * (0.96f + 0.04f * sin(floatPhase))
                val ringRy = baseR * 0.30f
                val ringAlpha = (0.24f + 0.22f * burst) * idleWeight
                drawOval(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            cyanAura.copy(alpha = ringAlpha),
                            Color.White.copy(alpha = ringAlpha * 0.55f),
                            violetAura.copy(alpha = ringAlpha)
                        )
                    ),
                    topLeft = Offset(cx - ringRx, cy - ringRy + 14.dp.toPx()),
                    size = Size(ringRx * 2f, ringRy * 2f),
                    style = Stroke(width = 1.2.dp.toPx())
                )

                // Soft stereo harmonic bridge flowing between floating overview earbuds
                val bridgeHalfSpan = (CaseOpenOrbitPose.OVERVIEW_TARGET_HALF_SPAN_DP - 6f).dp.toPx()
                val startX = cx - bridgeHalfSpan
                val span = bridgeHalfSpan * 2f
                val steps = 36
                val wavePath = Path()
                for (i in 0..steps) {
                    val u = i.toFloat() / steps.toFloat()
                    val x = startX + span * u
                    val win = sin(PI * u).toFloat()
                    val y = (cy - 10.dp.toPx()) +
                        sin(u * 4.0 * PI + floatPhase * 1.6f).toFloat() * (7.dp.toPx() * (1f + 0.45f * burst)) * win
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                drawPath(
                    path = wavePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            cyanAura.copy(alpha = 0.42f * idleWeight),
                            violetAura.copy(alpha = 0.42f * idleWeight),
                            Color.Transparent
                        ),
                        startX = startX,
                        endX = startX + span
                    ),
                    style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        // Layer 2: Choreographed Opening Charging Case (glides open and smoothly fades beneath earbuds)
        if (casePose.alpha > 0.01f) {
            Box(
                modifier = Modifier
                    .zIndex(1f)
                    .size(width = 164.dp, height = 152.dp)
                    .graphicsLayer {
                        cameraDistance = 13f * density
                        translationY = casePose.offsetYDp * density
                        scaleX = casePose.scale
                        scaleY = casePose.scale
                        alpha = casePose.alpha
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .size(width = 138.dp, height = 116.dp)
                        .graphicsLayer {
                            cameraDistance = 14f * density
                            transformOrigin = TransformOrigin(0.5f, 0.36f)
                            rotationX = casePose.lidOpenDeg
                            translationY = -(14f + casePose.lidOpenDeg * 0.22f) * density
                        }
                ) {
                    drawChargingCaseLid(
                        accentGlow = cyanAura,
                        glowIntensity = 0.5f + casePose.interiorAuraAlpha * 0.5f
                    )
                }

                Canvas(
                    modifier = Modifier
                        .size(width = 142.dp, height = 104.dp)
                        .graphicsLayer {
                            translationY = 22f * density
                        }
                ) {
                    drawChargingCaseBase(
                        ledColor = cyanAura,
                        ledAlpha = 0.95f,
                        interiorGlowAlpha = 0.35f + casePose.interiorAuraAlpha * 0.65f
                    )
                }
            }
        }

        // Layer 3: Left & Right Floating Connected Earbuds
        Canvas(
            modifier = Modifier
                .zIndex(leftPose.zIndex)
                .size(width = 92.dp, height = 138.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    translationX = leftPose.translationXDp * density
                    translationY = (leftPose.translationYDp + leftIdleFloatDp) * density
                    scaleX = leftPose.scale
                    scaleY = leftPose.scale
                    rotationX = leftPose.rotationXDeg + leftIdlePitch + nudgeRotX.value
                    rotationY = leftPose.rotationYDeg + leftIdleYaw + nudgeRotY.value + tapSpinAngle.value
                    rotationZ = leftPose.rotationZDeg + nudgeRotZ.value
                }
        ) {
            drawStudioEarbud(
                center = Offset(size.width * 0.50f, size.height * 0.49f),
                unitScale = size.height / 140.dp.toPx(),
                isRight = false
            )
        }

        Canvas(
            modifier = Modifier
                .zIndex(rightPose.zIndex)
                .size(width = 92.dp, height = 138.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    translationX = rightPose.translationXDp * density
                    translationY = (rightPose.translationYDp + rightIdleFloatDp) * density
                    scaleX = rightPose.scale
                    scaleY = rightPose.scale
                    rotationX = rightPose.rotationXDeg + rightIdlePitch + nudgeRotX.value
                    rotationY = rightPose.rotationYDeg + rightIdleYaw + nudgeRotY.value - tapSpinAngle.value
                    rotationZ = rightPose.rotationZDeg - nudgeRotZ.value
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
 * Draws the sculpted 3D dark-obsidian / gunmetal lower pebble shell of the wireless charging case,
 * including interior cradle glow rim, metallic center seam bevel, and breathing status LED.
 */
private fun DrawScope.drawChargingCaseBase(
    ledColor: Color,
    ledAlpha: Float,
    interiorGlowAlpha: Float
) {
    val w = size.width
    val h = size.height
    val corner = 30.dp.toPx()

    // Recessed glowing interior cradle trough visible along top lip
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(
                ledColor.copy(alpha = interiorGlowAlpha * 0.60f),
                Color(0xFF1F2230).copy(alpha = 0.90f),
                Color(0xFF0A0A0E)
            ),
            center = Offset(w * 0.50f, h * 0.16f),
            radius = w * 0.44f
        ),
        topLeft = Offset(w * 0.08f, h * 0.04f),
        size = Size(w * 0.84f, h * 0.28f)
    )

    // Main sculpted lower charging shell
    val bodyPath = Path().apply {
        addRoundRect(
            RoundRect(
                left = w * 0.05f,
                top = h * 0.14f,
                right = w * 0.95f,
                bottom = h * 0.96f,
                topLeftCornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                topRightCornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                bottomLeftCornerRadius = CornerRadius(corner, corner),
                bottomRightCornerRadius = CornerRadius(corner, corner)
            )
        )
    }

    drawPath(
        path = bodyPath,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF42434A),
                Color(0xFF232429),
                Color(0xFF131316),
                Color(0xFF2B2C32)
            ),
            start = Offset(w * 0.08f, h * 0.14f),
            end = Offset(w * 0.92f, h * 0.94f)
        )
    )

    // Soft studio key-light specular reflection on left contour
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.04f),
                Color.Transparent
            ),
            startY = h * 0.18f,
            endY = h * 0.86f
        ),
        topLeft = Offset(w * 0.11f, h * 0.20f),
        size = Size(w * 0.12f, h * 0.62f),
        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
    )

    // Crisp specular edge highlight & seam rim
    drawPath(
        path = bodyPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.34f),
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.16f)
            )
        ),
        style = Stroke(width = 1.15.dp.toPx())
    )

    // Thumb notch along top front seam
    drawRoundRect(
        color = Color(0xFF0A0A0D),
        topLeft = Offset(w * 0.36f, h * 0.14f),
        size = Size(w * 0.28f, 4.5.dp.toPx()),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
    )

    // Breathing status LED dot + micro halo
    val ledCenter = Offset(w * 0.50f, h * 0.44f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                ledColor.copy(alpha = ledAlpha * 0.62f),
                Color.Transparent
            ),
            center = ledCenter,
            radius = 12.dp.toPx()
        ),
        radius = 12.dp.toPx(),
        center = ledCenter
    )
    drawCircle(
        color = ledColor.copy(alpha = ledAlpha),
        radius = 2.6.dp.toPx(),
        center = ledCenter
    )
    drawCircle(
        color = Color.White.copy(alpha = ledAlpha * 0.85f),
        radius = 1.1.dp.toPx(),
        center = ledCenter
    )
}

/**
 * Draws the sculpted 3D hinged upper lid of the wireless charging case with specular obsidian dome.
 */
private fun DrawScope.drawChargingCaseLid(
    accentGlow: Color,
    glowIntensity: Float
) {
    val w = size.width
    val h = size.height
    val topCorner = 28.dp.toPx()

    val lidPath = Path().apply {
        addRoundRect(
            RoundRect(
                left = w * 0.06f,
                top = h * 0.08f,
                right = w * 0.94f,
                bottom = h * 0.56f,
                topLeftCornerRadius = CornerRadius(topCorner, topCorner),
                topRightCornerRadius = CornerRadius(topCorner, topCorner),
                bottomLeftCornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                bottomRightCornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
        )
    }

    drawPath(
        path = lidPath,
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF565760),
                Color(0xFF28292F),
                Color(0xFF141418)
            ),
            start = Offset(w * 0.14f, h * 0.06f),
            end = Offset(w * 0.86f, h * 0.58f)
        )
    )

    // Subtle underside light bounce from cradle interior
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                accentGlow.copy(alpha = 0.24f * glowIntensity),
                Color.Transparent
            )
        ),
        topLeft = Offset(w * 0.14f, h * 0.44f),
        size = Size(w * 0.72f, h * 0.10f),
        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
    )

    // Crisp rim specular border
    drawPath(
        path = lidPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.46f),
                Color.White.copy(alpha = 0.10f)
            )
        ),
        style = Stroke(width = 1.15.dp.toPx())
    )
}

/**
 * Legacy Screen 2 Centerpiece retained only for preview compatibility.
 */
@Composable
fun ScanningRadarEarbud(
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 230.dp
) {
    Interactive3DChargingCaseStage(
        accentColor = accentColor,
        modifier = modifier,
        stageSize = size
    )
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
        const val DEFAULT_REST_HALF_SPAN_DP = 76f

        fun compute(
            progress: Float,
            isRight: Boolean,
            restHalfSpanDp: Float = DEFAULT_REST_HALF_SPAN_DP
        ): EarbudOrbitPose {
            val p = progress.coerceIn(0f, 1f)
            val sign = if (isRight) 1f else -1f
            val envelope = sin(PI * p).toFloat()
            val theta = 2.0 * PI * p
            val cosTheta = cos(theta).toFloat()
            val sinTheta = sin(theta).toFloat()

            // Smooth 360-degree 3D elliptical orbital spin & reorientation returning cleanly to wide L/R slots
            val xDp = sign * restHalfSpanDp * cosTheta
            val zDepth = -sign * sinTheta // +1 foreground close to camera, -1 far behind
            val yDp = 16f * zDepth * envelope
            val depthScale = 1f + 0.24f * zDepth * envelope
            val rotY = 48f * zDepth * envelope
            val rotX = 18f * zDepth * envelope
            val rotZ = -sign * 18f * sinTheta * envelope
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
    val scope = rememberCoroutineScope()
    val playfulSpring = remember {
        spring<Float>(
            dampingRatio = ChargingCase3DMotionSpec.TOUCH_SPRING_DAMPING,
            stiffness = ChargingCase3DMotionSpec.TOUCH_SPRING_STIFFNESS
        )
    }

    // Subtle playful touch/nudge tilt on Sound Controls earbuds without affecting audio playback
    val touchTiltX = remember { Animatable(0f) }
    val touchTiltY = remember { Animatable(0f) }
    var tapFlip by remember { mutableFloatStateOf(1f) }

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
    val restHalfSpanDp = EarbudOrbitPose.DEFAULT_REST_HALF_SPAN_DP + animatedSeparationDp
    val leftOrbit = EarbudOrbitPose.compute(currentOrbitProgress, isRight = false, restHalfSpanDp = restHalfSpanDp)
    val rightOrbit = EarbudOrbitPose.compute(currentOrbitProgress, isRight = true, restHalfSpanDp = restHalfSpanDp)

    // Gentle opposing-phase zero-gravity levitation & subtle tilt at all times
    val idleFloatLeftDp = 4.6f * sin(levitationPhase)
    val idleFloatRightDp = 4.6f * sin(levitationPhase + 1.05f)
    val idleTiltXLeft = 3.4f * cos(levitationPhase)
    val idleTiltXRight = 3.4f * cos(levitationPhase + 1.05f)
    val idleTiltZLeft = 2.0f * sin(levitationPhase)
    val idleTiltZRight = -2.0f * sin(levitationPhase + 1.05f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        tapFlip = -tapFlip
                        scope.launch {
                            launch {
                                touchTiltY.snapTo(tapFlip * 20f)
                                touchTiltY.animateTo(0f, playfulSpring)
                            }
                            launch {
                                touchTiltX.snapTo(-10f)
                                touchTiltX.animateTo(0f, playfulSpring)
                            }
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = {
                        accumX = 0f
                        accumY = 0f
                    },
                    onDragEnd = {
                        scope.launch {
                            launch { touchTiltX.animateTo(0f, playfulSpring) }
                            launch { touchTiltY.animateTo(0f, playfulSpring) }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            launch { touchTiltX.animateTo(0f, playfulSpring) }
                            launch { touchTiltY.animateTo(0f, playfulSpring) }
                        }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accumX += dragAmount.x
                        accumY += dragAmount.y
                        val (rx, ry) = ChargingCase3DMotionSpec.computeDragTilt(accumX, accumY, 260f * density)
                        scope.launch {
                            touchTiltX.snapTo(rx * 0.85f)
                            touchTiltY.snapTo(ry * 0.95f)
                        }
                    }
                )
            },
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

            // Live Stereo Frequency Wave Arcs flowing dynamically back & forth between the widely spaced L & R earbuds
            drawStereoFrequencyWaveBridge(
                center = Offset(cx, cy - 12.dp.toPx()),
                halfSpanPx = (restHalfSpanDp - 14f).dp.toPx(),
                wavePhase = stereoWavePhase,
                naturalWeight = naturalWeight,
                spatialWeight = spatialWeight,
                aiWeight = aiWeight,
                subBassWeight = subBassWeight,
                calmBreath = calmBreath,
                kickEnvelope = kickEnvelope
            )
        }

        // Layer 2: Widely-Spaced Angled Symmetrical Monster Aura fit D02 Earbuds with full 3D orbital graphicsLayer
        // Resting diagonal inward angle: Left tilts -16 deg, Right tilts +16 deg
        val leftScale = liveModeScale * leftOrbit.depthScale
        val rightScale = liveModeScale * rightOrbit.depthScale

        // Left Earbud
        Canvas(
            modifier = Modifier
                .zIndex(leftOrbit.zIndex)
                .size(width = 88.dp, height = 134.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    scaleX = leftScale
                    scaleY = leftScale
                    translationX = leftOrbit.translationXDp * density
                    translationY = (leftOrbit.translationYDp + idleFloatLeftDp) * density
                    rotationX = leftOrbit.rotationXDeg + idleTiltXLeft + touchTiltX.value
                    rotationY = animatedRotationY + leftOrbit.rotationYDeg + touchTiltY.value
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
                .size(width = 88.dp, height = 134.dp)
                .graphicsLayer {
                    cameraDistance = 12f * density
                    scaleX = rightScale
                    scaleY = rightScale
                    translationX = rightOrbit.translationXDp * density
                    translationY = (rightOrbit.translationYDp + idleFloatRightDp) * density
                    rotationX = rightPoseRotationX(rightOrbit.rotationXDeg, idleTiltXRight, touchTiltX.value)
                    rotationY = -animatedRotationY + rightOrbit.rotationYDeg + touchTiltY.value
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

private fun rightPoseRotationX(orbitRotX: Float, idleTiltX: Float, touchTiltX: Float): Float =
    orbitRotX + idleTiltX + touchTiltX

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

package com.aurades.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.ui.components.DualEarbudSplashEmblem
import com.aurades.app.ui.theme.IosColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sleek ~1020 ms Apple-style cold-start splash animation:
 * 1. Dual-earbud obsidian/platinum emblem fades in (0f -> 1f) and scales (0.90f -> 1.0f).
 * 2. "AuraPod Pro" reveals via a smooth left-to-right horizontal clip mask with subtle letter-spacing settle.
 * 3. Signals [onSplashFinished] so [AuraPodApp] cross-fades seamlessly into the active destination.
 */
@Composable
fun AuraSplashScreen(
    onSplashFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val emblemAlpha = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.90f) }
    val titleReveal = remember { Animatable(0f) }
    val titleLetterSpacing = remember { Animatable(3.2f) }
    val titleAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val emblemJob = launch {
            emblemAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing)
            )
        }
        val scaleJob = launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
            )
        }

        // Overlap horizontal title wipe smoothly as emblem settles
        delay(240L)
        val revealJob = launch {
            titleReveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing)
            )
        }
        val spacingJob = launch {
            titleLetterSpacing.animateTo(
                targetValue = 0.2f,
                animationSpec = tween(durationMillis = 540, easing = FastOutSlowInEasing)
            )
        }
        val titleAlphaJob = launch {
            titleAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
            )
        }

        emblemJob.join()
        scaleJob.join()
        revealJob.join()
        spacingJob.join()
        titleAlphaJob.join()

        // Crisp ~220 ms brand lockup settle before seamless fade-out (~1000 ms total)
        delay(220L)
        onSplashFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(IosColors.PureBlack),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            DualEarbudSplashEmblem(
                modifier = Modifier.graphicsLayer {
                    alpha = emblemAlpha.value
                    scaleX = emblemScale.value
                    scaleY = emblemScale.value
                }
            )

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "AuraPod Pro",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = titleLetterSpacing.value.sp
                ),
                color = Color.White.copy(alpha = titleAlpha.value),
                modifier = Modifier.drawWithContent {
                    val clipWidth = size.width * titleReveal.value.coerceIn(0f, 1f)
                    if (clipWidth > 0f) {
                        clipRect(
                            left = 0f,
                            top = 0f,
                            right = clipWidth,
                            bottom = size.height
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            )
        }
    }
}

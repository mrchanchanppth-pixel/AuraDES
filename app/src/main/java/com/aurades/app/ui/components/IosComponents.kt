package com.aurades.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aurades.app.data.MainTab
import com.aurades.app.data.SoundMode
import com.aurades.app.ui.theme.IosColors
import com.aurades.app.ui.theme.LocalAuraPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Native Apple iOS push-navigation top bar with "< Back" label, centered title,
 * optional trailing action, and Khmer-safe vertical clearance.
 */
@Composable
fun IosNavigationBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    showBottomDivider: Boolean = true,
    trailingAction: (@Composable () -> Unit)? = null
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IosBackButton(
                label = backLabel,
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .widthIn(max = 128.dp)
            )

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(start = 88.dp, end = 48.dp)
            )

            if (trailingAction != null) {
                Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                    trailingAction()
                }
            }
        }

        if (showBottomDivider) {
            HorizontalDivider(
                thickness = 0.6.dp,
                color = IosColors.Divider
            )
        }
    }
}

@Composable
fun IosSectionHeader(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp
        ),
        color = LocalAuraPalette.current.textSecondary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
    )
}

@Composable
fun IosSectionFooter(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
        color = LocalAuraPalette.current.textSecondary,
        modifier = modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
    )
}

/**
 * Subtle monochrome radial studio backdrop drawn over pure OLED `#000000` so translucent
 * iOS frosted glassmorphism cards and specular top borders visibly catch depth and light.
 */
@Composable
fun IosAmbientGlassBackdrop(
    modifier: Modifier = Modifier,
    glowCenterYFraction: Float = 0.21f,
    glowIntensity: Float = 1f
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val primaryCenter = Offset(w * 0.50f, h * glowCenterYFraction)
        val secondaryCenter = Offset(w * 0.50f, h * (glowCenterYFraction + 0.36f))

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    IosColors.AmbientBackdropGlow.copy(alpha = 0.24f * glowIntensity),
                    Color(0xFF4A4D58).copy(alpha = 0.11f * glowIntensity),
                    Color.Transparent
                ),
                center = primaryCenter,
                radius = w * 0.84f
            ),
            radius = w * 0.84f,
            center = primaryCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF5A6070).copy(alpha = 0.10f * glowIntensity),
                    Color.Transparent
                ),
                center = secondaryCenter,
                radius = w * 0.80f
            ),
            radius = w * 0.80f,
            center = secondaryCenter
        )
    }
}

/**
 * True Apple iOS Dark Glassmorphism grouped card with layered translucent dark-frost vertical
 * gradient fill (0.42f -> 0.58f) and crisp 1dp specular top-to-bottom glass rim border.
 */
@Composable
fun IosGroupedCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        IosColors.GlassCardTop.copy(alpha = 0.42f),
                        IosColors.GlassCardBottom.copy(alpha = 0.58f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        IosColors.GlassBorderTop,
                        IosColors.GlassBorderBottom
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

@Composable
fun IosHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 16.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = IosColors.GlassDivider
    )
}

@Composable
fun IosToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    checkedTrackColor: Color = IosColors.IosGreen
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) checkedTrackColor else IosColors.SwitchOffTrack,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "iosSwitchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "iosSwitchThumb"
    )

    Box(
        modifier = modifier
            .width(51.dp)
            .height(31.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(27.dp)
                .shadow(elevation = 3.dp, shape = CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun IosSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueText: String? = null,
    titleColor: Color = Color.White,
    showChevron: Boolean = false,
    enabled: Boolean = true,
    isLockedByAi: Boolean = false,
    animateValueChanges: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalAuraPalette.current
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.55f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "settingsRowAlpha"
    )

    val clickableModifier = if (onClick != null && enabled) {
        modifier.clickable(onClick = onClick)
    } else {
        modifier
    }

    Row(
        modifier = clickableModifier
            .fillMaxWidth()
            .alpha(contentAlpha)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                leadingIcon()
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Normal,
                    fontSize = 15.5.sp
                ),
                color = titleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailingContent()
        } else {
            if (!valueText.isNullOrEmpty()) {
                Spacer(modifier = Modifier.width(10.dp))
                if (animateValueChanges) {
                    AnimatedContent(
                        targetState = valueText,
                        transitionSpec = {
                            (slideInVertically(
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            ) { height -> height / 2 } + fadeIn()) togetherWith
                                (slideOutVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                ) { height -> -height / 2 } + fadeOut())
                        },
                        label = "rowValueCrossfade"
                    ) { animatedVal ->
                        Text(
                            text = animatedVal,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                            color = if (isLockedByAi) palette.accent else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isLockedByAi) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = IosColors.TextTertiary,
                    modifier = Modifier.size(15.dp)
                )
            } else if (showChevron) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = IosColors.TextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Apple-style checkmark preset option row for full-screen tuning and language sub-pages.
 */
@Composable
fun IosCheckmarkOptionRow(
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAuraPalette.current
    val titleColor by animateColorAsState(
        targetValue = if (selected) palette.accent else Color.White,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "checkmarkRowTitleColor"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 15.5.sp
                ),
                color = titleColor
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Box(
            modifier = Modifier.size(22.dp),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

/**
 * Spring-animated Apple iOS sliding segmented control with equal-width tabs and Khmer-safe height.
 */
@Composable
fun IosSlidingSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = options.size.coerceAtLeast(1)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(IosColors.CardSurface)
            .border(0.6.dp, IosColors.Divider, RoundedCornerShape(11.dp))
            .padding(3.dp)
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            ),
            label = "segmentedIndicator"
        )

        // Subtle vertical dividers between unselected items
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (index in 0 until count - 1) {
                Spacer(modifier = Modifier.weight(1f))
                val hideDivider = index == selectedIndex || index + 1 == selectedIndex
                Box(
                    modifier = Modifier
                        .width(0.8.dp)
                        .height(18.dp)
                        .background(
                            if (hideDivider) Color.Transparent
                            else IosColors.Divider.copy(alpha = 0.9f)
                        )
                )
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        // Sliding active capsule
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(elevation = 2.dp, shape = RoundedCornerShape(8.5.dp))
                .clip(RoundedCornerShape(8.5.dp))
                .background(IosColors.SegmentedThumb)
        )

        // Labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFFD1D1D6),
                    label = "segmentTextColor"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.5.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onOptionSelected(index) }
                        .padding(horizontal = if (count >= 4) 2.dp else 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = if (count >= 4) 11.5.sp else 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Apple iOS Control Center / Liquid Glass style pill-shaped 4-tab SOUND MODE selector.
 * Features a translucent dark glass pill track, crisp vector icon stacked above each label,
 * and a spring-gliding milky frosted-white glass indicator pill (16%-22% white + top rim highlight,
 * zero blue fill).
 */
@Composable
fun IosFrostedSoundModeSlider(
    modes: List<SoundMode>,
    selectedMode: SoundMode,
    labelProvider: (SoundMode) -> String,
    onModeSelected: (SoundMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = modes.size.coerceAtLeast(1)
    val selectedIndex = modes.indexOf(selectedMode).coerceIn(0, count - 1)
    val outerShape = RoundedCornerShape(28.dp)
    val innerPillShape = RoundedCornerShape(24.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(outerShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF212124).copy(alpha = 0.94f),
                        IosColors.CardSurface.copy(alpha = 0.96f),
                        Color(0xFF151517).copy(alpha = 0.98f)
                    )
                )
            )
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.16f),
                        Color.White.copy(alpha = 0.06f)
                    )
                ),
                shape = outerShape
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "frostedModeIndicatorOffset"
        )

        // Milky frosted-white glass sliding indicator pill (translucent white 16%-22% + 1dp top highlight)
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(innerPillShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.18f),
                            Color.White.copy(alpha = 0.16f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.44f),
                            Color.White.copy(alpha = 0.15f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = innerPillShape
                )
        )

        // 4 equal-width tabs: crisp custom monochrome vector icon stacked above label
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            modes.forEach { mode ->
                val isSelected = mode == selectedMode
                val contentTint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFF98989F),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "frostedModeTabTint"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(innerPillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onModeSelected(mode) }
                        .padding(horizontal = 3.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    SoundModeVectorIcon(
                        mode = mode,
                        tint = contentTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = labelProvider(mode),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            letterSpacing = 0.sp
                        ),
                        color = contentTint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundModeVectorIcon(
    mode: SoundMode,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        when (mode) {
            SoundMode.NATURAL -> drawNaturalWaveIcon(tint)
            SoundMode.SPATIAL_3D -> drawSpatialSunburstIcon(tint)
            SoundMode.AI_ADAPTIVE -> drawAiNodesIcon(tint)
            SoundMode.SUB_BASS_3D -> drawSubBassBoltIcon(tint)
        }
    }
}

// 1. Natural: clean acoustic wave / double-helix curve
private fun DrawScope.drawNaturalWaveIcon(tint: Color) {
    val w = size.width
    val h = size.height
    val cy = h / 2f
    val amp = h * 0.27f
    val strokeW = 1.65.dp.toPx()

    val primaryWave = Path().apply {
        moveTo(w * 0.10f, cy)
        cubicTo(w * 0.26f, cy - amp * 1.45f, w * 0.36f, cy - amp * 1.45f, w * 0.50f, cy)
        cubicTo(w * 0.64f, cy + amp * 1.45f, w * 0.74f, cy + amp * 1.45f, w * 0.90f, cy)
    }
    val counterWave = Path().apply {
        moveTo(w * 0.10f, cy)
        cubicTo(w * 0.26f, cy + amp * 1.15f, w * 0.36f, cy + amp * 1.15f, w * 0.50f, cy)
        cubicTo(w * 0.64f, cy - amp * 1.15f, w * 0.74f, cy - amp * 1.15f, w * 0.90f, cy)
    }

    drawPath(
        path = counterWave,
        color = tint.copy(alpha = 0.42f),
        style = Stroke(width = strokeW * 0.85f, cap = StrokeCap.Round)
    )
    drawPath(
        path = primaryWave,
        color = tint,
        style = Stroke(width = strokeW, cap = StrokeCap.Round)
    )
}

// 2. 3D Spatial: precision spatial sphere surrounded by 8 balanced sunburst rays + orbital arc
private fun DrawScope.drawSpatialSunburstIcon(tint: Color) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val coreR = size.minDimension * 0.15f
    val innerR = size.minDimension * 0.27f
    val outerR = size.minDimension * 0.44f
    val strokeW = 1.55.dp.toPx()

    // Core sphere
    drawCircle(color = tint, radius = coreR, center = Offset(cx, cy))

    // Subtle 3D orbital ellipse
    drawOval(
        color = tint.copy(alpha = 0.40f),
        topLeft = Offset(cx - outerR * 0.86f, cy - innerR * 0.72f),
        size = Size(outerR * 1.72f, innerR * 1.44f),
        style = Stroke(width = 1.1.dp.toPx())
    )

    // 8 balanced radial spatial rays
    for (i in 0 until 8) {
        val angle = (i * PI / 4.0)
        val rEnd = if (i % 2 == 0) outerR else outerR * 0.84f
        val start = Offset(
            x = cx + (innerR * cos(angle)).toFloat(),
            y = cy + (innerR * sin(angle)).toFloat()
        )
        val end = Offset(
            x = cx + (rEnd * cos(angle)).toFloat(),
            y = cy + (rEnd * sin(angle)).toFloat()
        )
        drawLine(
            color = tint,
            start = start,
            end = end,
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

// 3. AI Adaptive: minimalist interconnected neural/adaptive nodes constellation
private fun DrawScope.drawAiNodesIcon(tint: Color) {
    val w = size.width
    val h = size.height
    val top = Offset(w * 0.50f, h * 0.19f)
    val left = Offset(w * 0.21f, h * 0.67f)
    val right = Offset(w * 0.79f, h * 0.67f)
    val center = Offset(w * 0.50f, h * 0.52f)
    val lineW = 1.35.dp.toPx()

    // Connecting adaptive filaments
    drawLine(tint.copy(alpha = 0.55f), top, left, strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.55f), top, right, strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.55f), left, right, strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.85f), top, center, strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.85f), left, center, strokeWidth = lineW, cap = StrokeCap.Round)
    drawLine(tint.copy(alpha = 0.85f), right, center, strokeWidth = lineW, cap = StrokeCap.Round)

    // Crisp node circles
    val outerNodeR = w * 0.105f
    val centerNodeR = w * 0.125f
    drawCircle(color = tint, radius = outerNodeR, center = top)
    drawCircle(color = tint, radius = outerNodeR, center = left)
    drawCircle(color = tint, radius = outerNodeR, center = right)
    drawCircle(color = tint, radius = centerNodeR, center = center)
}

// 4. Sub-Bass 3D: crisp lightning bolt flanked by punchy curved bass pulse arcs
private fun DrawScope.drawSubBassBoltIcon(tint: Color) {
    val w = size.width
    val h = size.height
    val strokeW = 1.5.dp.toPx()

    // Flanking monochrome bass pressure arcs
    drawArc(
        color = tint.copy(alpha = 0.45f),
        startAngle = 142f,
        sweepAngle = 76f,
        useCenter = false,
        topLeft = Offset(w * 0.08f, h * 0.18f),
        size = Size(w * 0.34f, h * 0.64f),
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
    )
    drawArc(
        color = tint.copy(alpha = 0.45f),
        startAngle = -38f,
        sweepAngle = 76f,
        useCenter = false,
        topLeft = Offset(w * 0.58f, h * 0.18f),
        size = Size(w * 0.34f, h * 0.64f),
        style = Stroke(width = 1.3.dp.toPx(), cap = StrokeCap.Round)
    )

    // Crisp central high-energy bass bolt
    val bolt = Path().apply {
        moveTo(w * 0.56f, h * 0.12f)
        lineTo(w * 0.32f, h * 0.54f)
        lineTo(w * 0.50f, h * 0.54f)
        lineTo(w * 0.44f, h * 0.88f)
        lineTo(w * 0.68f, h * 0.46f)
        lineTo(w * 0.50f, h * 0.46f)
        close()
    }
    drawPath(path = bolt, color = tint)
    drawPath(
        path = bolt,
        color = tint,
        style = Stroke(width = strokeW * 0.45f, join = StrokeJoin.Round)
    )
}

@Composable
fun IosPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalAuraPalette.current.accent,
    contentColor: Color = Color.White,
    borderColor: Color? = null,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    minWidth: Dp = Dp.Unspecified,
    contentPadding: PaddingValues = PaddingValues(horizontal = 22.dp, vertical = 14.dp)
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !isLoading) 0.96f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "pillScale"
    )

    val baseModifier = if (minWidth != Dp.Unspecified) {
        modifier.widthIn(min = minWidth)
    } else {
        modifier
    }

    Surface(
        modifier = baseModifier
            .scale(scale)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled && !isLoading,
                onClick = onClick
            ),
        shape = CircleShape,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.45f),
        border = borderColor?.let { BorderStroke(0.8.dp, it) }
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = isLoading,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "pillLoadingState"
            ) { loading ->
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = contentColor,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun IosBackButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAuraPalette.current.accent
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
            contentDescription = label,
            tint = accent,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp
            ),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Pure, unit-testable math helpers for [IosSlider].
 */
object IosSliderMath {
    fun valueToFraction(value: Float, valueRange: ClosedFloatingPointRange<Float>): Float {
        val span = valueRange.endInclusive - valueRange.start
        if (span <= 0f) return 0f
        return ((value - valueRange.start) / span).coerceIn(0f, 1f)
    }

    fun fractionToValue(fraction: Float, valueRange: ClosedFloatingPointRange<Float>): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        val span = valueRange.endInclusive - valueRange.start
        if (span <= 0f) return valueRange.start
        return (valueRange.start + span * clamped).coerceIn(valueRange.start, valueRange.endInclusive)
    }
}

/**
 * Pure native Apple iOS Control Center / Settings Capsule Slider:
 * - Smooth 6dp rounded pill track (#0A84FF active fill, White @ 16% inactive track)
 * - Clean 22dp circular glossy white thumb with 4dp elevation shadow & 1.12f spring drag scale
 * - Zero Material3 vertical bar thumbs or tick clutter
 */
@Composable
fun IosSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..100f
) {
    val accent = LocalAuraPalette.current.accent
    val density = LocalDensity.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestValueRange by rememberUpdatedState(valueRange)

    var isPressed by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    val isInteracting = isPressed || isDragging

    val thumbScale by animateFloatAsState(
        targetValue = if (isInteracting) 1.12f else 1.0f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "iosCapsuleSliderThumbScale"
    )

    val thumbDiameter = 22.dp
    val trackHeight = 6.dp
    val fraction = IosSliderMath.valueToFraction(value, valueRange)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val totalWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val thumbDiameterPx = with(density) { thumbDiameter.toPx() }
        val thumbRadiusPx = thumbDiameterPx / 2f
        val usableWidthPx = (totalWidthPx - thumbDiameterPx).coerceAtLeast(1f)

        fun emitFromTouchX(touchX: Float) {
            val rawFraction = ((touchX - thumbRadiusPx) / usableWidthPx).coerceIn(0f, 1f)
            latestOnValueChange(IosSliderMath.fractionToValue(rawFraction, latestValueRange))
        }

        val thumbOffsetX = with(density) { (usableWidthPx * fraction).toDp() }
        val activeFillWidth = with(density) { (thumbRadiusPx + usableWidthPx * fraction).toDp() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(usableWidthPx) {
                    detectTapGestures(
                        onPress = { offset ->
                            isPressed = true
                            emitFromTouchX(offset.x)
                            tryAwaitRelease()
                            isPressed = false
                        }
                    )
                }
                .pointerInput(usableWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            emitFromTouchX(offset.x)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            emitFromTouchX(change.position.x)
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart
        ) {
            // Smooth 6dp rounded pill track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .width(activeFillWidth)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(accent)
                )
            }

            // Clean 22dp circular glossy white thumb with 4dp elevation shadow & 1.12f drag scale
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(thumbDiameter)
                    .scale(thumbScale)
                    .shadow(
                        elevation = if (isInteracting) 6.dp else 4.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .clip(CircleShape)
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White,
                                Color(0xFFF2F2F7)
                            )
                        )
                    )
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.9f),
                        shape = CircleShape
                    )
            )
        }
    }
}

/**
 * Floating bottom Apple iOS Frosted-Glass pill switcher (`AuraPod` | `Browser`) with
 * spring-gliding milky frosted-white glass indicator and zero neon clutter.
 */
@Composable
fun IosFloatingTabSwitcher(
    selectedTab: MainTab,
    auraPodLabel: String,
    browserLabel: String,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = listOf(MainTab.AURAPOD, MainTab.BROWSER)
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val outerShape = RoundedCornerShape(28.dp)
    val innerShape = RoundedCornerShape(24.dp)

    BoxWithConstraints(
        modifier = modifier
            .width(236.dp)
            .height(52.dp)
            .shadow(
                elevation = 14.dp,
                shape = outerShape,
                ambientColor = Color.Black,
                spotColor = Color.Black
            )
            .clip(outerShape)
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF28282C).copy(alpha = 0.86f),
                        Color(0xFF141416).copy(alpha = 0.92f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.06f)
                    )
                ),
                shape = outerShape
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "floatingTabPillOffset"
        )

        // Milky frosted-white sliding pill thumb
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(innerShape)
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.15f)
                        )
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.42f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    ),
                    shape = innerShape
                )
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = tab == selectedTab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) Color.White else Color(0xFF98989F),
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "floatingTabTint"
                )
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(innerShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (tab == MainTab.AURAPOD) {
                            Icons.Rounded.Headphones
                        } else {
                            Icons.Rounded.Language
                        },
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (tab == MainTab.AURAPOD) auraPodLabel else browserLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

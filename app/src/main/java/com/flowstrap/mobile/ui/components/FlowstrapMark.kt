package com.flowstrap.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Builds the 180°-symmetric liquid S-wave upper flow band path from `src-tauri/flowstrap.svg`,
 * centered at (0, 0) in 512x512 coordinate units.
 */
internal fun buildFlowBandPath(): Path = Path().apply {
    moveTo(-140f, -8f)
    lineTo(-140f, -106f)
    arcTo(
        rect = Rect(left = -140f, top = -140f, right = -72f, bottom = -72f),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    lineTo(106f, -140f)
    arcTo(
        rect = Rect(left = 72f, top = -140f, right = 140f, bottom = -72f),
        startAngleDegrees = 270f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false
    )
    lineTo(140f, -38f)
    quadraticTo(140f, -26f, 128f, -26f)
    cubicTo(92f, -26f, 86f, 12f, 56f, 12f)
    quadraticTo(45f, 12f, 45f, 0f)
    lineTo(45f, -35f)
    arcTo(
        rect = Rect(left = 25f, top = -45f, right = 45f, bottom = -25f),
        startAngleDegrees = 0f,
        sweepAngleDegrees = -90f,
        forceMoveTo = false
    )
    lineTo(-35f, -45f)
    arcTo(
        rect = Rect(left = -45f, top = -45f, right = -25f, bottom = -25f),
        startAngleDegrees = 270f,
        sweepAngleDegrees = -90f,
        forceMoveTo = false
    )
    quadraticTo(-45f, -34f, -56f, -34f)
    cubicTo(-86f, -34f, -92f, 4f, -128f, 4f)
    quadraticTo(-140f, 4f, -140f, -8f)
    close()
}

/**
 * Builds the subtle tonal liquid current crest clipped inside each flow band.
 */
internal fun buildFlowCrestPath(): Path = Path().apply {
    moveTo(-148f, -68f)
    cubicTo(-104f, -68f, -86f, -108f, -34f, -108f)
    cubicTo(26f, -108f, 62f, -76f, 148f, -78f)
    lineTo(148f, -148f)
    lineTo(-148f, -148f)
    close()
}

/**
 * Draws an 8-lobed scalloped cookie formed by two 45°-rotated rounded squares centered at (0, 0).
 */
internal fun DrawScope.drawCookieLayer(
    halfExtent: Float,
    cornerRadius: Float,
    color: Color
) {
    val rectSize = Size(halfExtent * 2f, halfExtent * 2f)
    val topLeft = Offset(-halfExtent, -halfExtent)
    val radius = CornerRadius(cornerRadius, cornerRadius)
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = rectSize,
        cornerRadius = radius
    )
    rotate(degrees = 45f, pivot = Offset.Zero) {
        drawRoundRect(
            color = color,
            topLeft = topLeft,
            size = rectSize,
            cornerRadius = radius
        )
    }
}

/**
 * Draws the Flowstrap interlocked liquid S-wave bands centered at (0, 0) in 512-unit coordinates.
 */
internal fun DrawScope.drawInterlockedFlowBands(
    flowBandPath: Path,
    flowCrestPath: Path,
    upperColor: Color,
    upperWaveColor: Color,
    lowerColor: Color,
    lowerWaveColor: Color
) {
    // Upper Flow Band
    clipPath(flowBandPath) {
        drawRect(
            color = upperColor,
            topLeft = Offset(-150f, -150f),
            size = Size(300f, 300f)
        )
        drawPath(path = flowCrestPath, color = upperWaveColor)
    }

    // Lower Flow Band (180° interlocked)
    rotate(degrees = 180f, pivot = Offset.Zero) {
        clipPath(flowBandPath) {
            drawRect(
                color = lowerColor,
                topLeft = Offset(-150f, -150f),
                size = Size(300f, 300f)
            )
            drawPath(path = flowCrestPath, color = lowerWaveColor)
        }
    }
}

/**
 * Native Compose Canvas port of `src-tauri/flowstrap.svg`:
 * 8-lobed scalloped cookie outer & inner concentric layers + 14° tilted interlocked
 * liquid S-wave upper/lower flow bands tinted with active Monet color roles.
 */
@Composable
fun FlowstrapMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    interactive: Boolean = false
) {
    val colorScheme = MaterialTheme.colorScheme
    val isLightSurface = colorScheme.surface.luminance() > 0.5f

    val outerColor = if (isLightSurface) {
        colorScheme.primaryContainer
    } else {
        lerp(colorScheme.primaryContainer, colorScheme.surface, 0.30f)
    }
    val innerColor = if (isLightSurface) {
        lerp(colorScheme.primaryContainer, colorScheme.inversePrimary, 0.52f)
    } else {
        colorScheme.primaryContainer
    }
    val upperColor = colorScheme.primary
    val upperWaveColor = if (isLightSurface) {
        lerp(colorScheme.primary, colorScheme.onPrimaryContainer, 0.22f)
    } else {
        lerp(colorScheme.primary, colorScheme.primaryContainer, 0.24f)
    }
    val lowerColor = colorScheme.onPrimaryContainer
    val lowerWaveColor = if (isLightSurface) {
        lerp(colorScheme.onPrimaryContainer, colorScheme.primary, 0.28f)
    } else {
        lerp(colorScheme.onPrimaryContainer, colorScheme.primary, 0.25f)
    }

    val flowBandPath = remember { buildFlowBandPath() }
    val flowCrestPath = remember { buildFlowCrestPath() }

    val rotationAnim = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }

    val clickModifier = if (interactive) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            scope.launch {
                launch {
                    scaleAnim.animateTo(
                        targetValue = 0.90f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessHigh
                        )
                    )
                    scaleAnim.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
                val targetAngle = rotationAnim.value + 90f
                rotationAnim.animateTo(
                    targetValue = targetAngle,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
        }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .size(size)
            .then(clickModifier)
    ) {
        val unitScale = (minOf(this.size.width, this.size.height) / 512f) * scaleAnim.value
        translate(left = center.x, top = center.y) {
            scale(scale = unitScale, pivot = Offset.Zero) {
                rotate(degrees = 14f + rotationAnim.value, pivot = Offset.Zero) {
                    drawCookieLayer(
                        halfExtent = 198f,
                        cornerRadius = 108f,
                        color = outerColor
                    )
                    drawCookieLayer(
                        halfExtent = 166f,
                        cornerRadius = 90f,
                        color = innerColor
                    )
                    scale(scale = 0.96f, pivot = Offset.Zero) {
                        drawInterlockedFlowBands(
                            flowBandPath = flowBandPath,
                            flowCrestPath = flowCrestPath,
                            upperColor = upperColor,
                            upperWaveColor = upperWaveColor,
                            lowerColor = lowerColor,
                            lowerWaveColor = lowerWaveColor
                        )
                    }
                }
            }
        }
    }
}

package com.flowstrap.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private fun buildScallopedSealPath(
    cx: Float,
    cy: Float,
    lobes: Int,
    rOuter: Float,
    rInner: Float,
    rotationDegrees: Float
): Path {
    val safeLobes = lobes.coerceAtLeast(3)
    val steps = safeLobes * 24
    val rotRad = (rotationDegrees * PI / 180.0).toFloat()
    val midR = (rOuter + rInner) * 0.5f
    val ampR = (rOuter - rInner) * 0.5f

    return Path().apply {
        for (i in 0 until steps) {
            val a = (i.toFloat() / steps.toFloat()) * (2.0 * PI).toFloat()
            val r = midR + ampR * cos(safeLobes * a)
            val x = cx + cos(a + rotRad) * r
            val y = cy + sin(a + rotRad) * r
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

private data class SealGeometry(
    val outerScale: Float,
    val innerScale: Float,
    val rotationDeg: Float,
    val patternSeed: Int
)

private fun AppUpdateChannel.sealGeometry(): SealGeometry = when (this) {
    AppUpdateChannel.DAILY -> SealGeometry(1.00f, 0.87f, 15f, 1)
    AppUpdateChannel.ALPHA -> SealGeometry(1.04f, 0.72f, 45f, 2)
    AppUpdateChannel.STABLE -> SealGeometry(1.00f, 0.85f, 22.5f, 3)
}

/**
 * Native Compose Canvas + overlay text port of Flowstrap Desktop's Monet-unified release banner
 * (`scripts/release-banner.js`).
 *
 * The entire banner stays strictly inside the active `MaterialTheme.colorScheme` Monet hue family
 * (low-chroma tonal mosaic stage + elevated pill plate + top/bottom ticker ribbons + high-chroma
 * scalloped seal with tilted Flowstrap emblem).
 */
@Composable
fun MonetReleaseBanner(
    channel: AppUpdateChannel,
    versionText: String,
    isUpgradeBanner: Boolean = false,
    latestVersionText: String? = null,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val isLightSurface = colorScheme.surface.luminance() > 0.5f
    val geometry = remember(channel) { channel.sealGeometry() }
    val flowBandPath = remember { buildFlowBandPath() }
    val flowCrestPath = remember { buildFlowCrestPath() }

    // Unified Monet tonal ramp derived purely from active colorScheme
    val stageBase = if (isLightSurface) {
        lerp(colorScheme.surfaceContainerHigh, colorScheme.primaryContainer, 0.34f)
    } else {
        lerp(colorScheme.surfaceContainerLow, colorScheme.primaryContainer, 0.22f)
    }
    val tileBright = if (isLightSurface) {
        lerp(stageBase, colorScheme.surfaceContainerLowest, 0.42f)
    } else {
        lerp(stageBase, colorScheme.primaryContainer, 0.24f)
    }
    val tileMid = if (isLightSurface) {
        lerp(stageBase, colorScheme.surfaceContainerLowest, 0.20f)
    } else {
        lerp(stageBase, colorScheme.primaryContainer, 0.12f)
    }
    val tileDeep = if (isLightSurface) {
        lerp(stageBase, colorScheme.primary, 0.08f)
    } else {
        lerp(stageBase, colorScheme.surfaceContainerLowest, 0.32f)
    }
    val tileDarker = if (isLightSurface) {
        lerp(stageBase, colorScheme.primary, 0.14f)
    } else {
        lerp(stageBase, colorScheme.surfaceContainerLowest, 0.52f)
    }
    val mosaicTones = remember(tileBright, tileMid, stageBase, tileDeep, tileDarker) {
        listOf(tileBright, tileMid, stageBase, tileDeep, tileDarker)
    }

    val plateColor = if (isLightSurface) {
        lerp(colorScheme.surfaceContainerLowest, colorScheme.primaryContainer, 0.14f)
    } else {
        lerp(colorScheme.surfaceContainerHigh, colorScheme.primaryContainer, 0.30f)
    }
    val ribbonBg = if (isLightSurface) {
        lerp(colorScheme.surfaceContainerHighest, colorScheme.primaryContainer, 0.48f)
    } else {
        lerp(colorScheme.surfaceContainerLowest, colorScheme.primaryContainer, 0.22f)
    }
    val ribbonText = if (isLightSurface) {
        lerp(colorScheme.onSurface, colorScheme.primary, 0.35f).copy(alpha = 0.84f)
    } else {
        lerp(colorScheme.onPrimaryContainer, colorScheme.primary, 0.22f).copy(alpha = 0.86f)
    }

    val sealOuter = if (isLightSurface) {
        lerp(colorScheme.primaryContainer, colorScheme.primary, 0.30f)
    } else {
        lerp(colorScheme.primaryContainer, colorScheme.primary, 0.24f)
    }
    val sealInner = if (isLightSurface) {
        lerp(colorScheme.primaryContainer, colorScheme.surfaceContainerLowest, 0.22f)
    } else {
        lerp(colorScheme.primaryContainer, colorScheme.surface, 0.34f)
    }
    val logoRibbonA = colorScheme.primary
    val logoRibbonAWave = if (isLightSurface) {
        lerp(colorScheme.primary, colorScheme.onPrimaryContainer, 0.20f)
    } else {
        lerp(colorScheme.primary, colorScheme.primaryContainer, 0.24f)
    }
    val logoRibbonB = colorScheme.onPrimaryContainer
    val logoRibbonBWave = lerp(colorScheme.onPrimaryContainer, colorScheme.primary, 0.26f)

    val titleColor = colorScheme.onSurface
    val accentColor = colorScheme.primary

    val showingUpgrade = isUpgradeBanner && !latestVersionText.isNullOrBlank()
    val versionPrefix = if (showingUpgrade) AppStrings.get(R.string.cmp_monetreleasebanner_b0b927, "新版本") else AppStrings.get(R.string.cmp_monetreleasebanner_46e66f, "当前版本")
    val displayedVersion = if (showingUpgrade) latestVersionText.orEmpty() else versionText
    val ribbonUnit = if (showingUpgrade) {
        "${channel.ribbonEn} / ${channel.badgeZh} / NEW UPDATE"
    } else {
        "CURRENT VERSION / ${channel.ribbonEn} / ${channel.badgeZh}"
    }
    val tickerLine = remember(ribbonUnit) { "$ribbonUnit    ".repeat(4) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(188.dp),
        shape = RoundedCornerShape(28.dp),
        color = stageBase,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.42f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Canvas layer: M3E tonal mosaic tiles + left pill plate + right scalloped seal & emblem
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val ribbonH = 24.dp.toPx()
                val midY = h * 0.5f

                // 1. Base stage
                drawRect(color = stageBase)

                // 2. Subtle M3E rounded-square & circle tonal mosaic
                val cell = (h * 0.28f).coerceAtLeast(36.dp.toPx())
                val cols = ceil(w / cell).toInt() + 2
                val rows = ceil(h / cell).toInt() + 1
                val gap = 3.dp.toPx()
                val tileSize = cell - gap

                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val progress = c.toFloat() / (cols - 1).coerceAtLeast(1).toFloat()
                        val hash = (r * 7 + c * 13 + geometry.patternSeed) % 5
                        val rawIdx = (progress * 3.2f).roundToInt() +
                            when (hash) {
                                0 -> -1
                                4 -> 1
                                else -> 0
                            }
                        val idx = rawIdx.coerceIn(0, mosaicTones.lastIndex)
                        val x = c * cell + if (r % 2 == 0) 0f else -cell * 0.45f
                        val y = r * cell
                        val corner = if ((r + c + geometry.patternSeed) % 3 == 0) {
                            tileSize * 0.5f
                        } else {
                            tileSize * 0.24f
                        }
                        drawRoundRect(
                            color = mosaicTones[idx],
                            topLeft = Offset(x, y),
                            size = Size(tileSize, tileSize),
                            cornerRadius = CornerRadius(corner, corner)
                        )
                    }
                }

                // 3. Left-anchored elevated pill plate (extends off left edge)
                val plateH = (h - ribbonH * 2f) * 0.68f
                val plateW = w * 0.67f
                val plateTop = midY - plateH * 0.5f
                drawRoundRect(
                    color = plateColor,
                    topLeft = Offset(-plateH * 0.5f, plateTop),
                    size = Size(plateW + plateH * 0.5f, plateH),
                    cornerRadius = CornerRadius(plateH * 0.5f, plateH * 0.5f)
                )

                // 4. Right-side scalloped seal + concentric inner cookie + 15° Flowstrap emblem
                val sealCx = w * 0.815f
                val sealR = ((h - ribbonH * 2f) * 0.43f).coerceAtMost(w * 0.165f)
                val sealPath = buildScallopedSealPath(
                    cx = sealCx,
                    cy = midY,
                    lobes = channel.sealLobes,
                    rOuter = sealR * geometry.outerScale,
                    rInner = sealR * geometry.innerScale,
                    rotationDegrees = geometry.rotationDeg
                )
                drawPath(path = sealPath, color = sealOuter)

                val markScale = (sealR * 1.16f) / 360f
                translate(left = sealCx, top = midY) {
                    scale(scale = markScale, pivot = Offset.Zero) {
                        rotate(degrees = 15f, pivot = Offset.Zero) {
                            drawCookieLayer(
                                halfExtent = 176f,
                                cornerRadius = 96f,
                                color = sealInner
                            )
                            drawInterlockedFlowBands(
                                flowBandPath = flowBandPath,
                                flowCrestPath = flowCrestPath,
                                upperColor = logoRibbonA,
                                upperWaveColor = logoRibbonAWave,
                                lowerColor = logoRibbonB,
                                lowerWaveColor = logoRibbonBWave
                            )
                        }
                    }
                }
            }

            // Top ticker ribbon
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(ribbonBg)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = tickerLine,
                    color = ribbonText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }

            // Left pill plate typography overlay
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.66f)
                    .padding(start = 20.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = channel.badgeZh,
                    color = titleColor,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = versionPrefix,
                        color = accentColor,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accentColor)
                    )
                    Text(
                        text = displayedVersion,
                        color = titleColor,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showingUpgrade) {
                    Text(
                        text = AppStrings.get(R.string.cmp_monetreleasebanner_9b1666, "当前 $versionText", versionText),
                        color = titleColor.copy(alpha = 0.68f),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Bottom ticker ribbon
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(ribbonBg)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = tickerLine,
                    color = ribbonText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip
                )
            }
        }
    }
}

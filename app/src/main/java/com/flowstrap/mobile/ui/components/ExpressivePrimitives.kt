package com.flowstrap.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.PrivilegeMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

enum class AdaptiveLayoutTier {
    COMPACT,
    MEDIUM,
    EXPANDED;

    val preferHorizontalRows: Boolean get() = this != COMPACT
    val preferTwoColumns: Boolean get() = this == EXPANDED
}

fun resolveAdaptiveLayoutTier(contentWidthDp: Float): AdaptiveLayoutTier = when {
    contentWidthDp >= 820f -> AdaptiveLayoutTier.EXPANDED
    contentWidthDp >= 660f -> AdaptiveLayoutTier.MEDIUM
    else -> AdaptiveLayoutTier.COMPACT
}

val LocalAdaptiveLayoutTier = staticCompositionLocalOf { AdaptiveLayoutTier.COMPACT }

@Composable
fun ExpressiveSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

/**
 * M3E connected list item corner radii: 20.dp outer, 4.dp inner (all 20.dp if count <= 1).
 */
fun expressiveListItemShape(index: Int, count: Int): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(20.dp)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = 4.dp,
            bottomEnd = 4.dp
        )
        count - 1 -> RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 4.dp,
            bottomStart = 20.dp,
            bottomEnd = 20.dp
        )
        else -> RoundedCornerShape(4.dp)
    }
}

@Composable
fun ExpressiveListGroup(
    modifier: Modifier = Modifier,
    items: List<@Composable (Shape) -> Unit>
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items.forEachIndexed { index, item ->
            item(expressiveListItemShape(index, items.size))
        }
    }
}

@Composable
fun ExpressiveListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    shape: Shape = RoundedCornerShape(20.dp),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null
) {
    val bgColor = containerColor ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (leading != null) {
                Box(contentAlignment = Alignment.Center) {
                    leading()
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Box(contentAlignment = Alignment.CenterEnd) {
                    trailing()
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = bgColor
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = bgColor
        ) {
            content()
        }
    }
}

enum class KpiShapeKind { COOKIE, CLOVER, SUNNY, ARCH }

private fun DrawScope.drawScallopedBadge(
    lobes: Int,
    innerRatio: Float,
    rotationDeg: Float,
    color: Color
) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f
    val rOuter = minOf(size.width, size.height) * 0.49f
    val rInner = rOuter * innerRatio
    val midR = (rOuter + rInner) * 0.5f
    val ampR = (rOuter - rInner) * 0.5f
    val rotRad = (rotationDeg * PI / 180.0).toFloat()
    val steps = lobes * 20

    val path = Path().apply {
        for (i in 0 until steps) {
            val a = (i.toFloat() / steps.toFloat()) * (2.0 * PI).toFloat()
            val r = midR + ampR * cos(lobes * a)
            val x = cx + cos(a + rotRad) * r
            val y = cy + sin(a + rotRad) * r
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawArchBadge(color: Color) {
    val w = size.width
    val h = size.height
    val inset = minOf(w, h) * 0.06f
    val left = inset
    val right = w - inset
    val top = inset
    val bottom = h - inset
    val archRadius = (right - left) * 0.5f
    val bottomCorner = archRadius * 0.28f

    val path = Path().apply {
        moveTo(left, bottom - bottomCorner)
        lineTo(left, top + archRadius)
        arcTo(
            rect = Rect(left, top, right, top + archRadius * 2f),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(right, bottom - bottomCorner)
        quadraticTo(right, bottom, right - bottomCorner, bottom)
        lineTo(left + bottomCorner, bottom)
        quadraticTo(left, bottom, left, bottom - bottomCorner)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawKpiShapeBadge(kind: KpiShapeKind, color: Color) {
    when (kind) {
        KpiShapeKind.COOKIE -> drawScallopedBadge(lobes = 8, innerRatio = 0.84f, rotationDeg = 22.5f, color = color)
        KpiShapeKind.CLOVER -> drawScallopedBadge(lobes = 4, innerRatio = 0.68f, rotationDeg = 45f, color = color)
        KpiShapeKind.SUNNY -> drawScallopedBadge(lobes = 12, innerRatio = 0.83f, rotationDeg = 15f, color = color)
        KpiShapeKind.ARCH -> drawArchBadge(color = color)
    }
}

private fun KpiShapeKind.tileShape(): RoundedCornerShape = when (this) {
    KpiShapeKind.COOKIE -> RoundedCornerShape(topStart = 26.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 26.dp)
    KpiShapeKind.CLOVER -> RoundedCornerShape(topStart = 16.dp, topEnd = 26.dp, bottomStart = 26.dp, bottomEnd = 16.dp)
    KpiShapeKind.SUNNY -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 14.dp, bottomEnd = 24.dp)
    KpiShapeKind.ARCH -> RoundedCornerShape(topStart = 24.dp, topEnd = 14.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
}

@Composable
fun ShapeKpiTile(
    label: String,
    value: String,
    hint: String,
    icon: ImageVector,
    shapeKind: KpiShapeKind,
    containerColor: Color,
    contentColor: Color,
    badgeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = shapeKind.tileShape(),
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawKpiShapeBadge(shapeKind, badgeColor)
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null
) {
    val pillContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(50),
            color = containerColor,
            contentColor = contentColor
        ) {
            pillContent()
        }
    } else {
        Surface(
            modifier = modifier,
            shape = RoundedCornerShape(50),
            color = containerColor,
            contentColor = contentColor
        ) {
            pillContent()
        }
    }
}

@Composable
fun PrivilegeBanner(
    mode: PrivilegeMode,
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleMaxLines: Int = 2
) {
    val colorScheme = MaterialTheme.colorScheme
    val (containerColor, contentColor, badgeColor, icon) = when (mode) {
        PrivilegeMode.ROOT -> Quadruple(
            colorScheme.primaryContainer,
            colorScheme.onPrimaryContainer,
            colorScheme.primary.copy(alpha = 0.20f),
            Icons.Rounded.VerifiedUser
        )
        PrivilegeMode.SHIZUKU -> Quadruple(
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
            colorScheme.secondary.copy(alpha = 0.20f),
            Icons.Rounded.Bolt
        )
        PrivilegeMode.ADB_HELPER -> Quadruple(
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
            colorScheme.secondary.copy(alpha = 0.20f),
            Icons.Rounded.Terminal
        )
        PrivilegeMode.NONE -> Quadruple(
            colorScheme.tertiaryContainer,
            colorScheme.onTertiaryContainer,
            colorScheme.tertiary.copy(alpha = 0.20f),
            Icons.Rounded.Shield
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawKpiShapeBadge(
                        kind = if (mode == PrivilegeMode.NONE) KpiShapeKind.ARCH else KpiShapeKind.COOKIE,
                        color = badgeColor
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.82f),
                    maxLines = subtitleMaxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FilledTonalButton(
                onClick = onAction,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = contentColor.copy(alpha = 0.14f),
                    contentColor = contentColor
                )
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloatingActionDock(
    hasUnsavedChanges: Boolean,
    isLaunching: Boolean,
    onReset: () -> Unit,
    onSave: () -> Unit,
    onLaunch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = hasUnsavedChanges,
            enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
            exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onReset,
                        enabled = !isLaunching
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = AppStrings.get(R.string.cmp_expressiveprimitives_469e02, "重置更改"),
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = onSave,
                        enabled = !isLaunching,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = AppStrings.get(R.string.cmp_expressiveprimitives_fadf24, "保存"),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = { if (!isLaunching) onLaunch() },
            shape = RoundedCornerShape(22.dp),
            containerColor = colorScheme.primary,
            contentColor = colorScheme.onPrimary,
            icon = {
                if (isLaunching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = colorScheme.onPrimary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                }
            },
            text = {
                Text(
                    text = when {
                        isLaunching -> AppStrings.get(R.string.cmp_expressiveprimitives_937425, "启动中…")
                        hasUnsavedChanges -> AppStrings.get(R.string.cmp_expressiveprimitives_bffb63, "保存并启动")
                        else -> AppStrings.get(R.string.cmp_expressiveprimitives_616a2f, "启动 Roblox")
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier.size(56.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawKpiShapeBadge(
                        kind = KpiShapeKind.COOKIE,
                        color = colorScheme.primaryContainer
                    )
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp)
                )
            }

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

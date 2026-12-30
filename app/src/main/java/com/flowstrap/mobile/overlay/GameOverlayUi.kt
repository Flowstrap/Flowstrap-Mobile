package com.flowstrap.mobile.overlay

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayNotice
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import com.flowstrap.mobile.domain.model.RobloxFriendRequest
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.ThemeConfig
import com.flowstrap.mobile.ui.components.FlowstrapMark
import com.flowstrap.mobile.ui.theme.FlowstrapTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal fun formatSessionDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val s = safe % 60L
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.ROOT, "%02d:%02d", m, s)
}

internal fun currentClockLabel(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

/**
 * Forces a crisp dark Monet palette for the floating HUD & Dynamic Island (matching Desktop's
 * high-contrast dark pill & iOS Dynamic Island) while preserving the user's exact Monet seed/style.
 */
@Composable
fun FlowstrapHudDarkTheme(
    themeConfig: ThemeConfig,
    timeSeedHex: String,
    content: @Composable () -> Unit
) {
    FlowstrapTheme(
        themeConfig = themeConfig.copy(darkMode = DarkModePreference.DARK),
        timeSeedHex = timeSeedHex,
        content = content
    )
}

/**
 * Sleek Desktop-grade M3E Status Capsule.
 * Zero shadowElevation avoids Android WindowManager rectangular shadow clipping.
 */
@Composable
fun OverlayHudPill(
    config: OverlayConfig,
    runtime: OverlayRuntimeState,
    clockText: String,
    pendingFriendCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val alpha = (config.opacityPercent.coerceIn(55, 100) / 100f)
    val compact = config.compact
    val padH = if (compact) 8.dp else 11.dp
    val padV = if (compact) 4.dp else 5.5.dp
    val gap = if (compact) 6.dp else 8.dp
    val textSize = if (compact) 10.5.sp else 11.5.sp
    val iconSize = if (compact) 11.5.dp else 13.dp

    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
    val borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val segments = buildList<@Composable () -> Unit> {
        if (config.showFps) {
            val fpsLabel = when {
                runtime.fps != null && runtime.fpsIsRealFrameRate -> "${runtime.fps} FPS"
                runtime.fps != null -> "${runtime.fps} Hz"
                else -> "-- FPS"
            }
            val fpsTint = when {
                (runtime.fps ?: 0) >= 90 -> MaterialTheme.colorScheme.primary
                (runtime.fps ?: 0) in 1..44 -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            }
            add {
                HudMetricSegment(
                    icon = Icons.Rounded.Speed,
                    text = fpsLabel,
                    iconTint = fpsTint,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    textSize = textSize,
                    iconSize = iconSize
                )
            }
        }
        if (config.showPing && (runtime.inGameServer || runtime.pingMs != null)) {
            val pingLabel = runtime.pingMs?.let { "$it ms" } ?: AppStrings.get(R.string.ovl_gameui_2d5618, "测速中")
            val pingTint = when {
                (runtime.pingMs ?: 0) >= 180 -> MaterialTheme.colorScheme.error
                (runtime.pingMs ?: 0) in 1..75 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.tertiary
            }
            add {
                HudMetricSegment(
                    icon = Icons.Rounded.NetworkPing,
                    text = pingLabel,
                    iconTint = pingTint,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    textSize = textSize,
                    iconSize = iconSize
                )
            }
        }
        if (config.showBatteryTemp) {
            val tempStr = runtime.batteryTempC?.let { String.format(Locale.ROOT, "%.0f°C", it) } ?: "--°C"
            val tempTint = if ((runtime.batteryTempC ?: 0f) >= 42f) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.secondary
            }
            add {
                HudMetricSegment(
                    icon = Icons.Rounded.DeviceThermostat,
                    text = tempStr,
                    iconTint = tempTint,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    textSize = textSize,
                    iconSize = iconSize
                )
            }
        }
        if (config.showPlayTime && runtime.sessionSeconds > 0L) {
            add {
                HudMetricSegment(
                    icon = Icons.Rounded.Timer,
                    text = formatSessionDuration(runtime.sessionSeconds),
                    iconTint = MaterialTheme.colorScheme.primary,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    textSize = textSize,
                    iconSize = iconSize
                )
            }
        }
        if (config.showClock || isEmpty()) {
            add {
                HudMetricSegment(
                    icon = Icons.Rounded.Schedule,
                    text = clockText,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    textSize = textSize,
                    iconSize = iconSize
                )
            }
        }
    }

    Box(modifier = modifier.padding(1.dp)) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = surfaceColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = padH, vertical = padV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap)
            ) {
                FlowstrapMark(size = if (compact) 13.dp else 15.dp)

                segments.forEachIndexed { index, segment ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(if (compact) 9.dp else 10.dp)
                                .background(dividerColor)
                        )
                    }
                    segment()
                }

                if (pendingFriendCount > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(if (compact) 9.dp else 10.dp)
                            .background(dividerColor)
                    )
                    HudMetricSegment(
                        icon = Icons.Rounded.PersonAdd,
                        text = "$pendingFriendCount",
                        iconTint = MaterialTheme.colorScheme.primary,
                        textColor = MaterialTheme.colorScheme.primary,
                        textSize = textSize,
                        iconSize = iconSize
                    )
                }

                if (runtime.touchLocked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = AppStrings.get(R.string.ovl_gameui_4037a0, "防误触已锁定"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSize)
                    )
                }
            }
        }
    }
}

@Composable
private fun HudMetricSegment(
    icon: ImageVector,
    text: String,
    iconTint: Color,
    textColor: Color,
    textSize: androidx.compose.ui.unit.TextUnit,
    iconSize: androidx.compose.ui.unit.Dp
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize)
        )
        Text(
            text = text,
            color = textColor,
            fontSize = textSize,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * M3E Expressive Dynamic Island toast notification (mirrors Desktop `island.html`).
 * Drops straight down from top-center and retracts straight up; never slides from the side.
 */
@Composable
internal fun DynamicIslandBanner(
    notice: OverlayNotice?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && notice != null,
        enter = slideInVertically(
            initialOffsetY = { -it - 48 },
            animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
        ) + scaleIn(
            initialScale = 0.86f,
            transformOrigin = TransformOrigin(0.5f, 0f),
            animationSpec = spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
        ) + fadeIn(tween(150)),
        exit = slideOutVertically(
            targetOffsetY = { -it - 48 },
            animationSpec = tween(220)
        ) + scaleOut(
            targetScale = 0.88f,
            transformOrigin = TransformOrigin(0.5f, 0f),
            animationSpec = tween(220)
        ) + fadeOut(tween(170)),
        modifier = modifier
    ) {
        val current = notice ?: return@AnimatedVisibility
        Box(modifier = Modifier.padding(2.dp)) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.98f),
                border = BorderStroke(
                    1.dp,
                    if (current.isAlert) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                ),
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(min = 200.dp, max = 340.dp)
                        .padding(start = 7.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (current.isAlert) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.primary
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        FlowstrapMark(size = 17.dp)
                    }
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (current.subtitle.isNotBlank()) {
                            Text(
                                text = current.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (current.badge.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (current.isAlert) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = current.badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (current.isAlert) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * In-Game Floating Control Panel (mirrors Desktop `overlay.html` drawer).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverlayControlPanel(
    target: RobloxTarget,
    engine: EngineConfig,
    activeFlagsCount: Int,
    config: OverlayConfig,
    runtime: OverlayRuntimeState,
    volumePercent: Int,
    muted: Boolean,
    hasRoot: Boolean,
    pendingFriendRequests: List<RobloxFriendRequest> = emptyList(),
    onAcceptFriend: (Long) -> Unit = {},
    onDeclineFriend: (Long) -> Unit = {},
    onDismiss: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onScreenshot: () -> Unit,
    onToggleTouchLock: () -> Unit,
    onLaunchRoblox: () -> Unit,
    onOpenFlowstrap: () -> Unit,
    onUpdateConfig: (OverlayConfig) -> Unit,
    onHideTemporarily: () -> Unit,
    onStopOverlay: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(20.dp)
                .widthIn(min = 300.dp, max = 440.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowstrapMark(size = 26.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.get(R.string.ovl_gameui_d57909, "Flowstrap 叠加层"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val fpsLabel = when (engine.fpsCap) {
                            0 -> AppStrings.get(R.string.ovl_gameui_3665dd, "默认帧率")
                            com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS -> AppStrings.get(R.string.ovl_gameui_f07a35, "无限制帧率")
                            else -> "${engine.fpsCap} FPS"
                        }
                        Text(
                            text = AppStrings.get(R.string.ovl_gameui_443b8f, "${target.displayName}，$fpsLabel，$activeFlagsCount 项 Flags", target.displayName, fpsLabel, activeFlagsCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = AppStrings.get(R.string.ovl_gameui_23aa71, "返回游戏"))
                    }
                }

                // Live Telemetry Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when {
                                    runtime.inGameServer && !runtime.serverEndpoint.isNullOrBlank() ->
                                        AppStrings.get(R.string.ovl_gameui_79d5d6, "已连接服务器 ${runtime.serverEndpoint}", runtime.serverEndpoint)
                                    runtime.inGameServer -> AppStrings.get(R.string.ovl_gameui_23b54f, "已加入体验服务器")
                                    runtime.robloxRunning -> AppStrings.get(R.string.ovl_gameui_5c2c86, "Roblox 大厅")
                                    else -> AppStrings.get(R.string.ovl_gameui_1a0db8, "待命")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (runtime.sessionSeconds > 0) AppStrings.get(R.string.ovl_gameui_a5d0d5, "时长 ${formatSessionDuration(runtime.sessionSeconds)}", formatSessionDuration(runtime.sessionSeconds)) else currentClockLabel(),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TelemetryTile(
                                label = if (runtime.fpsIsRealFrameRate || runtime.fps == null) AppStrings.get(R.string.ovl_gameui_18765a, "实时帧率") else AppStrings.get(R.string.ovl_gameui_bbe315, "屏幕刷新"),
                                value = when {
                                    runtime.fps != null && runtime.fpsIsRealFrameRate -> "${runtime.fps} FPS"
                                    runtime.fps != null -> "${runtime.fps} Hz"
                                    else -> "-- FPS"
                                },
                                icon = Icons.Rounded.Speed,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryTile(
                                label = if (runtime.inGameServer) AppStrings.get(R.string.ovl_gameui_d134ec, "游戏延迟") else AppStrings.get(R.string.ovl_gameui_c8041b, "网络延迟"),
                                value = when {
                                    runtime.pingMs != null -> "${runtime.pingMs} ms"
                                    runtime.inGameServer -> AppStrings.get(R.string.ovl_gameui_2d5618, "测速中")
                                    else -> AppStrings.get(R.string.ovl_gameui_71eefe, "待加入")
                                },
                                icon = Icons.Rounded.NetworkPing,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryTile(
                                label = AppStrings.get(R.string.ovl_gameui_f1169b, "温度 / 电量"),
                                value = buildString {
                                    append(runtime.batteryTempC?.let { String.format(Locale.ROOT, "%.1f°", it) } ?: "--")
                                    runtime.batteryPercent?.let { append(" $it%") }
                                },
                                icon = Icons.Rounded.BatteryStd,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Pending Friend Requests (in-game one-tap Accept / Decline)
                if (pendingFriendRequests.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PersonAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = AppStrings.get(R.string.ovl_gameui_ac3abc, "待处理好友请求 (${pendingFriendRequests.size})", pendingFriendRequests.size),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            pendingFriendRequests.take(3).forEach { req ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = req.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "@${req.username}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        FilledTonalIconButton(
                                            onClick = { onAcceptFriend(req.userId) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = AppStrings.get(R.string.ovl_gameui_ea955a, "同意好友请求"),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeclineFriend(req.userId) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = AppStrings.get(R.string.ovl_gameui_efe10e, "拒绝好友请求"),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onScreenshot,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.ovl_gameui_f277ce, "一键截图"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    FilledTonalButton(
                        onClick = onToggleTouchLock,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            if (runtime.touchLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (runtime.touchLocked) AppStrings.get(R.string.ovl_gameservice_60caa7, "解除穿透") else AppStrings.get(R.string.ovl_gameservice_cb8b6b, "防误触锁定"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onLaunchRoblox,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.ovl_gameui_be9f66, "切回 Roblox"), maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onOpenFlowstrap,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.ovl_gameui_2c2f23, "打开启动器"), maxLines = 1)
                    }
                }

                // Media Volume Control
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(AppStrings.get(R.string.ovl_gameui_398d93, "媒体音量"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (muted) AppStrings.get(R.string.ovl_gameui_a074ec, "已静音") else "$volumePercent%",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(onClick = onToggleMute, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (muted || volumePercent == 0) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = AppStrings.get(R.string.ovl_gameui_9df34c, "静音切换"),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Slider(
                                value = volumePercent.toFloat().coerceIn(0f, 100f),
                                onValueChange = { onVolumeChange(it.roundToInt()) },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Quick HUD toggles & opacity
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(AppStrings.get(R.string.ovl_gameui_8bfdda, "胶囊显示项与透明度"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${config.opacityPercent.coerceIn(55, 100)}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Slider(
                        value = config.opacityPercent.toFloat().coerceIn(55f, 100f),
                        onValueChange = { onUpdateConfig(config.copy(opacityPercent = it.roundToInt())) },
                        valueRange = 55f..100f,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = config.showFps,
                            onClick = { onUpdateConfig(config.copy(showFps = !config.showFps)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_7757a0, "帧率")) }
                        )
                        FilterChip(
                            selected = config.showPing,
                            onClick = { onUpdateConfig(config.copy(showPing = !config.showPing)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_e9f092, "延迟")) }
                        )
                        FilterChip(
                            selected = config.showBatteryTemp,
                            onClick = { onUpdateConfig(config.copy(showBatteryTemp = !config.showBatteryTemp)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_d3bea9, "温度")) }
                        )
                        FilterChip(
                            selected = config.showPlayTime,
                            onClick = { onUpdateConfig(config.copy(showPlayTime = !config.showPlayTime)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_29d055, "时长")) }
                        )
                        FilterChip(
                            selected = config.showClock,
                            onClick = { onUpdateConfig(config.copy(showClock = !config.showClock)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_cb6d97, "时钟")) }
                        )
                        FilterChip(
                            selected = config.compact,
                            onClick = { onUpdateConfig(config.copy(compact = !config.compact)) },
                            label = { Text(AppStrings.get(R.string.ovl_gameui_c837ed, "紧凑")) }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onHideTemporarily,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.ovl_gameservice_350e19, "暂时隐藏"), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onStopOverlay,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.ovl_gameservice_7155f1, "关闭叠加层"), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

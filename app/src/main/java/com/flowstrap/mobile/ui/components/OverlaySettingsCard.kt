package com.flowstrap.mobile.ui.components

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.ThemeConfig
import com.flowstrap.mobile.overlay.FlowstrapHudDarkTheme
import com.flowstrap.mobile.overlay.OverlayHudPill
import com.flowstrap.mobile.overlay.currentClockLabel
import kotlin.math.roundToInt

private data class GridAnchor(val label: String, val x: Int, val y: Int)

private val OVERLAY_GRID_ANCHORS = listOf(
    GridAnchor("左上", 0, 0),
    GridAnchor("顶中", 50, 0),
    GridAnchor("右上", 100, 0),
    GridAnchor("左中", 0, 50),
    GridAnchor("居中", 50, 50),
    GridAnchor("右中", 100, 50),
    GridAnchor("左下", 0, 100),
    GridAnchor("底中", 50, 100),
    GridAnchor("右下", 100, 100)
)

/**
 * Compact quick-access card shown on HomeScreen.
 */
@Composable
fun OverlayQuickHomeCard(
    config: OverlayConfig,
    runtime: OverlayRuntimeState,
    onToggleOverlay: () -> Unit,
    onUnlockTouchLock: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (runtime.running) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (runtime.running) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        } else {
            null
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSettings)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (runtime.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = null,
                        tint = if (runtime.running) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "悬浮叠加层",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        text = when {
                            runtime.running && runtime.touchLocked -> "已锁定"
                            runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> "待命"
                            runtime.running -> "运行中"
                            !runtime.hasPermission -> "需权限"
                            else -> "已关闭"
                        },
                        containerColor = if (runtime.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (runtime.running) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = when {
                        runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> "切入 Roblox 自动显示"
                        runtime.running -> "轻触胶囊展开控制面板"
                        !runtime.hasPermission -> "需悬浮窗权限"
                        else -> "游戏内帧率与延迟悬浮窗"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!runtime.hasPermission) {
                FilledTonalButton(
                    onClick = onToggleOverlay,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("去授权")
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (runtime.running && (runtime.touchLocked || config.touchThroughLocked)) {
                        FilledTonalButton(
                            onClick = onUnlockTouchLock,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("解锁")
                        }
                    }
                    Switch(
                        checked = runtime.running,
                        onCheckedChange = { onToggleOverlay() }
                    )
                }
            }
        }
    }
}

/**
 * Full Desktop-inspired M3E Overlay Studio embedded in EngineScreen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverlaySettingsStudio(
    themeConfig: ThemeConfig,
    timeSeedHex: String,
    config: OverlayConfig,
    runtime: OverlayRuntimeState,
    privilegeMode: PrivilegeMode,
    canPatchAppData: Boolean = privilegeMode == PrivilegeMode.ROOT,
    onOpenHelperSetup: () -> Unit,
    onToggleOverlay: () -> Unit,
    onRequestPermission: () -> Unit,
    onUpdateConfig: ((OverlayConfig) -> OverlayConfig) -> Unit,
    onToggleTouchLock: () -> Unit,
    onToggleRobloxPerfStats: (Boolean) -> Unit = {},
    onPreviewNotice: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showScreenshotGuide by remember { mutableStateOf(false) }
    val previewRuntime = OverlayRuntimeState(
        hasPermission = true,
        running = true,
        touchLocked = config.touchThroughLocked,
        fps = runtime.fps ?: 120,
        fpsIsRealFrameRate = runtime.fps == null || runtime.fpsIsRealFrameRate,
        pingMs = runtime.pingMs ?: 36,
        batteryTempC = runtime.batteryTempC ?: 34.0f,
        batteryPercent = runtime.batteryPercent ?: 88,
        sessionSeconds = if (runtime.sessionSeconds > 0L) runtime.sessionSeconds else 342L,
        robloxRunning = true,
        robloxForeground = true
    )

    val previewAlignment = when {
        config.anchorYPercent <= 25 && config.anchorXPercent <= 25 -> Alignment.TopStart
        config.anchorYPercent <= 25 && config.anchorXPercent >= 75 -> Alignment.TopEnd
        config.anchorYPercent <= 25 -> Alignment.TopCenter
        config.anchorYPercent >= 75 && config.anchorXPercent <= 25 -> Alignment.BottomStart
        config.anchorYPercent >= 75 && config.anchorXPercent >= 75 -> Alignment.BottomEnd
        config.anchorYPercent >= 75 -> Alignment.BottomCenter
        config.anchorXPercent <= 25 -> Alignment.CenterStart
        config.anchorXPercent >= 75 -> Alignment.CenterEnd
        else -> Alignment.Center
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "叠加层服务",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusPill(
                            text = when {
                                runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> "待命"
                                runtime.running -> "运行中"
                                runtime.hasPermission -> "已授权"
                                else -> "未授权"
                            },
                            containerColor = if (runtime.running) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (runtime.running) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = if (runtime.hasPermission) {
                            "进入 Roblox 时自动显示状态胶囊"
                        } else {
                            "请先授予悬浮窗权限"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                if (!runtime.hasPermission) {
                    Button(
                        onClick = onRequestPermission,
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("去授权")
                    }
                } else {
                    Switch(
                        checked = runtime.running,
                        onCheckedChange = { onToggleOverlay() }
                    )
                }
            }

            // WYSIWYG Dark-Monet HUD Preview over miniature game canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1E293B),
                                Color(0xFF334155)
                            )
                        )
                    )
                    .padding(12.dp),
                contentAlignment = previewAlignment
            ) {
                FlowstrapHudDarkTheme(themeConfig = themeConfig, timeSeedHex = timeSeedHex) {
                    OverlayHudPill(
                        config = config,
                        runtime = previewRuntime,
                        clockText = currentClockLabel()
                    )
                }
            }

            // Display metrics chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "显示内容",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = config.showFps,
                        onClick = { onUpdateConfig { it.copy(showFps = !it.showFps) } },
                        label = { Text("实时 FPS") }
                    )
                    FilterChip(
                        selected = config.showPing,
                        onClick = { onUpdateConfig { it.copy(showPing = !it.showPing) } },
                        label = { Text("延迟 Ping") }
                    )
                    FilterChip(
                        selected = config.showBatteryTemp,
                        onClick = { onUpdateConfig { it.copy(showBatteryTemp = !it.showBatteryTemp) } },
                        label = { Text("设备温度") }
                    )
                    FilterChip(
                        selected = config.showPlayTime,
                        onClick = { onUpdateConfig { it.copy(showPlayTime = !it.showPlayTime) } },
                        label = { Text("游玩时长") }
                    )
                    FilterChip(
                        selected = config.showClock,
                        onClick = { onUpdateConfig { it.copy(showClock = !it.showClock) } },
                        label = { Text("当前时钟") }
                    )
                }
            }

            // Density + Opacity
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "胶囊密度",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !config.compact,
                        onClick = { onUpdateConfig { it.copy(compact = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text("标准") }
                    )
                    SegmentedButton(
                        selected = config.compact,
                        onClick = { onUpdateConfig { it.copy(compact = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text("紧凑") }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "胶囊不透明度",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${config.opacityPercent.coerceIn(55, 100)}%",
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = config.opacityPercent.toFloat().coerceIn(55f, 100f),
                    onValueChange = { v -> onUpdateConfig { it.copy(opacityPercent = v.roundToInt()) } },
                    valueRange = 55f..100f,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Desktop-aligned 9-grid position picker
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "位置",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${config.anchorXPercent}%, ${config.anchorYPercent}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OVERLAY_GRID_ANCHORS.chunked(3).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            row.forEach { anchor ->
                                val selected = config.anchorXPercent == anchor.x && config.anchorYPercent == anchor.y
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = if (selected) {
                                        BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            onUpdateConfig { it.copy(anchorXPercent = anchor.x, anchorYPercent = anchor.y) }
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = anchor.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            // Behavior switches
            OverlaySwitchRow(
                icon = Icons.Rounded.Visibility,
                title = "仅在 Roblox 显示",
                subtitle = "切出游戏自动隐藏（需 Shizuku、ADB 或 Root）",
                checked = config.onlyShowInRoblox,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(onlyShowInRoblox = checked) } }
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.Speed,
                title = "Roblox 自带性能统计",
                subtitle = if (canPatchAppData) {
                    "开启游戏原生性能统计条，显示引擎实时帧率（重启游戏生效）"
                } else {
                    "需 Root 写入，或在 Mods 开启重打包解锁后重新打包生效"
                },
                checked = config.robloxBuiltInPerfStats,
                onCheckedChange = onToggleRobloxPerfStats
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.PlayCircleOutline,
                title = "随 Roblox 自动开启",
                subtitle = "启动游戏时自动弹出胶囊",
                checked = config.autoStartWithRoblox,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(autoStartWithRoblox = checked) } }
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.Lock,
                title = "防误触锁定",
                subtitle = "开启触摸穿透，可在通知栏或超级岛解锁",
                checked = config.touchThroughLocked,
                onCheckedChange = { onToggleTouchLock() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "灵动岛提示",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "截图、锁定切换与通知在顶部弹出",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (runtime.running && config.showIslandNotices) {
                    TextButton(
                        onClick = onPreviewNotice,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("测试")
                    }
                }
                Switch(
                    checked = config.showIslandNotices,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(showIslandNotices = checked) } }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            val screenshotBadge = when (privilegeMode) {
                PrivilegeMode.ROOT -> "Root 已就绪"
                PrivilegeMode.SHIZUKU -> "Shizuku 免 Root"
                PrivilegeMode.ADB_HELPER -> "ADB 免 Root"
                PrivilegeMode.NONE -> if (runtime.screenshotAccessibilityEnabled) "无障碍免 Root" else "待配置"
            }
            val screenshotReady = privilegeMode != PrivilegeMode.NONE || runtime.screenshotAccessibilityEnabled

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Screenshot,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "一键截图方式",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            StatusPill(
                                text = screenshotBadge,
                                containerColor = if (screenshotReady) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                contentColor = if (screenshotReady) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = if (screenshotReady) {
                                "已就绪，展开叠加层即可一键截屏"
                            } else {
                                "支持免 Root：连接 Shizuku / ADB 或开启无障碍截图"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showScreenshotGuide = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (screenshotReady) "配置引导" else "去配置")
                    }
                }
            }
        }
    }

    if (showScreenshotGuide) {
        ScreenshotGuideDialog(
            privilegeMode = privilegeMode,
            accessibilityEnabled = runtime.screenshotAccessibilityEnabled,
            onDismiss = { showScreenshotGuide = false },
            onOpenHelperSetup = {
                showScreenshotGuide = false
                onOpenHelperSetup()
            }
        )
    }
}

@Composable
private fun ScreenshotGuideDialog(
    privilegeMode: PrivilegeMode,
    accessibilityEnabled: Boolean,
    onDismiss: () -> Unit,
    onOpenHelperSetup: () -> Unit
) {
    val context = LocalContext.current
    val helperReady = privilegeMode != PrivilegeMode.NONE
    val accessibilitySupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("免 Root 截图引导") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "叠加层截图会优先使用权限助手，其次回退到系统无障碍截图，无需 Root 权限。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "方式一：Shizuku 或 ADB 助手",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = if (helperReady) privilegeMode.shortLabel else "推荐",
                                containerColor = if (helperReady) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = if (helperReady) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                        Text(
                            text = "无系统录屏弹窗，状态栏无投屏图标，截图直接保存到 Pictures/Flowstrap。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onOpenHelperSetup,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (helperReady) "查看权限助手" else "打开权限助手")
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "方式二：系统无障碍截图",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = when {
                                    !accessibilitySupported -> "需 Android 11+"
                                    accessibilityEnabled -> "已开启"
                                    else -> "免 Shizuku"
                                },
                                containerColor = if (accessibilityEnabled) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                contentColor = if (accessibilityEnabled) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "仅用于响应叠加层内的一键截屏，不读取屏幕文字或输入内容。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "若系统提示受限设置，请先点下方「应用信息」右上角允许受限设置，再回到无障碍页开启。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                enabled = accessibilitySupported,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("打开无障碍设置", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:${context.packageName}")
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("应用信息", maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}

@Composable
private fun OverlaySwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

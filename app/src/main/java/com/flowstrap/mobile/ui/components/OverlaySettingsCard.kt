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
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private data class GridAnchor(val label: String, val x: Int, val y: Int)

private val OVERLAY_GRID_ANCHORS
    get() = listOf(
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_734cc2, "左上"), 0, 0),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_910b29, "顶中"), 50, 0),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_34f14b, "右上"), 100, 0),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_e5c7e0, "左中"), 0, 50),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_500932, "居中"), 50, 50),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_50827c, "右中"), 100, 50),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_3f4046, "左下"), 0, 100),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_015a02, "底中"), 50, 100),
    GridAnchor(AppStrings.get(R.string.cmp_overlaysettings_a3b8fc, "右下"), 100, 100)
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
                        text = AppStrings.get(R.string.cmp_overlaysettings_c52fd2, "悬浮叠加层"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        text = when {
                            runtime.running && runtime.touchLocked -> AppStrings.get(R.string.ovl_hyperosisland_3cc7a5, "已锁定")
                            runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> AppStrings.get(R.string.ovl_gameui_1a0db8, "待命")
                            runtime.running -> AppStrings.get(R.string.ovl_quicktileservice_594249, "运行中")
                            !runtime.hasPermission -> AppStrings.get(R.string.cmp_overlaysettings_f48fe0, "需权限")
                            else -> AppStrings.get(R.string.ovl_android_f62876, "已关闭")
                        },
                        containerColor = if (runtime.running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = if (runtime.running) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = when {
                        runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> AppStrings.get(R.string.cmp_overlaysettings_4f23a2, "切入 Roblox 自动显示")
                        runtime.running -> AppStrings.get(R.string.ovl_hyperosisland_7a0101, "轻触展开面板")
                        !runtime.hasPermission -> AppStrings.get(R.string.cmp_overlaysettings_402afe, "需悬浮窗权限")
                        else -> AppStrings.get(R.string.cmp_overlaysettings_f76a63, "帧率与延迟悬浮窗")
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
                    Text(AppStrings.get(R.string.cmp_overlaysettings_762ec4, "去授权"))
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
                            Text(AppStrings.get(R.string.cmp_overlaysettings_eb7cf7, "解锁"))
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
                            text = AppStrings.get(R.string.cmp_overlaysettings_1ffe20, "叠加层服务"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusPill(
                            text = when {
                                runtime.running && config.onlyShowInRoblox && !runtime.robloxForeground -> AppStrings.get(R.string.ovl_gameui_1a0db8, "待命")
                                runtime.running -> AppStrings.get(R.string.ovl_quicktileservice_594249, "运行中")
                                runtime.hasPermission -> AppStrings.get(R.string.cmp_overlaysettings_284cc0, "已授权")
                                else -> AppStrings.get(R.string.cmp_overlaysettings_86bddc, "未授权")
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
                            AppStrings.get(R.string.cmp_overlaysettings_8d2854, "进游戏自动显示")
                        } else {
                            AppStrings.get(R.string.cmp_overlaysettings_402afe, "需悬浮窗权限")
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
                        Text(AppStrings.get(R.string.cmp_overlaysettings_762ec4, "去授权"))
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
                    text = AppStrings.get(R.string.cmp_overlaysettings_102d69, "显示内容"),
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
                        label = { Text(AppStrings.get(R.string.cmp_overlaysettings_9f85cf, "实时 FPS")) }
                    )
                    FilterChip(
                        selected = config.showPing,
                        onClick = { onUpdateConfig { it.copy(showPing = !it.showPing) } },
                        label = { Text(AppStrings.get(R.string.cmp_overlaysettings_7ff292, "延迟 Ping")) }
                    )
                    FilterChip(
                        selected = config.showBatteryTemp,
                        onClick = { onUpdateConfig { it.copy(showBatteryTemp = !it.showBatteryTemp) } },
                        label = { Text(AppStrings.get(R.string.cmp_overlaysettings_e333fd, "设备温度")) }
                    )
                    FilterChip(
                        selected = config.showPlayTime,
                        onClick = { onUpdateConfig { it.copy(showPlayTime = !it.showPlayTime) } },
                        label = { Text(AppStrings.get(R.string.cmp_overlaysettings_363cee, "游玩时长")) }
                    )
                    FilterChip(
                        selected = config.showClock,
                        onClick = { onUpdateConfig { it.copy(showClock = !it.showClock) } },
                        label = { Text(AppStrings.get(R.string.cmp_overlaysettings_430766, "当前时钟")) }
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
                    text = AppStrings.get(R.string.cmp_overlaysettings_1ac5ac, "胶囊密度"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(
                        selected = !config.compact,
                        onClick = { onUpdateConfig { it.copy(compact = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        label = { Text(AppStrings.get(R.string.dom_models_8beedd, "标准")) }
                    )
                    SegmentedButton(
                        selected = config.compact,
                        onClick = { onUpdateConfig { it.copy(compact = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        label = { Text(AppStrings.get(R.string.ovl_gameui_c837ed, "紧凑")) }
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
                        text = AppStrings.get(R.string.cmp_overlaysettings_b7223e, "胶囊不透明度"),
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
                        text = AppStrings.get(R.string.cmp_overlaysettings_88c344, "位置"),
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
                title = AppStrings.get(R.string.cmp_overlaysettings_d58cf0, "仅在 Roblox 显示"),
                subtitle = AppStrings.get(R.string.cmp_overlaysettings_865ec4, "切出游戏隐藏"),
                checked = config.onlyShowInRoblox,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(onlyShowInRoblox = checked) } }
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.Speed,
                title = AppStrings.get(R.string.cmp_overlaysettings_f8b4e4, "Roblox 自带性能统计"),
                subtitle = if (canPatchAppData) {
                    AppStrings.get(R.string.cmp_overlaysettings_d3ccd0, "显示游戏原生帧率，重启生效")
                } else {
                    AppStrings.get(R.string.cmp_overlaysettings_c937e4, "需 Root 或重打包解锁")
                },
                checked = config.robloxBuiltInPerfStats,
                onCheckedChange = onToggleRobloxPerfStats
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.PlayCircleOutline,
                title = AppStrings.get(R.string.cmp_overlaysettings_744aee, "随 Roblox 自动开启"),
                subtitle = AppStrings.get(R.string.cmp_overlaysettings_9fc7c3, "启动游戏时开启"),
                checked = config.autoStartWithRoblox,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(autoStartWithRoblox = checked) } }
            )

            OverlaySwitchRow(
                icon = Icons.Rounded.Lock,
                title = AppStrings.get(R.string.ovl_gameservice_cb8b6b, "防误触锁定"),
                subtitle = AppStrings.get(R.string.cmp_overlaysettings_f9d44b, "触摸穿透，通知栏或超级岛解锁"),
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
                        text = AppStrings.get(R.string.cmp_overlaysettings_b77408, "灵动岛提示"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = AppStrings.get(R.string.cmp_overlaysettings_643331, "顶部弹出通知"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (runtime.running && config.showIslandNotices) {
                    TextButton(
                        onClick = onPreviewNotice,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(AppStrings.get(R.string.cmp_overlaysettings_0b5d7e, "测试"))
                    }
                }
                Switch(
                    checked = config.showIslandNotices,
                    onCheckedChange = { checked -> onUpdateConfig { it.copy(showIslandNotices = checked) } }
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            val screenshotBadge = when (privilegeMode) {
                PrivilegeMode.ROOT -> AppStrings.get(R.string.cmp_overlaysettings_ee2199, "Root 已就绪")
                PrivilegeMode.SHIZUKU -> AppStrings.get(R.string.cmp_overlaysettings_fc5f84, "Shizuku 免 Root")
                PrivilegeMode.ADB_HELPER -> AppStrings.get(R.string.cmp_overlaysettings_6507e8, "ADB 免 Root")
                PrivilegeMode.NONE -> if (runtime.screenshotAccessibilityEnabled) AppStrings.get(R.string.cmp_overlaysettings_36adbc, "无障碍免 Root") else AppStrings.get(R.string.cmp_overlaysettings_516527, "待配置")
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
                                text = AppStrings.get(R.string.cmp_overlaysettings_a3c6b6, "一键截图方式"),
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
                                AppStrings.get(R.string.cmp_friendmonitor_f2afde, "已就绪")
                            } else {
                                AppStrings.get(R.string.cmp_overlaysettings_a4a531, "Shizuku / ADB 或无障碍")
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
                        Text(if (screenshotReady) AppStrings.get(R.string.cmp_overlaysettings_89a37a, "配置引导") else AppStrings.get(R.string.cmp_overlaysettings_a44dfc, "去配置"))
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
        title = { Text(AppStrings.get(R.string.cmp_overlaysettings_406f17, "免 Root 截图引导")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = AppStrings.get(R.string.cmp_overlaysettings_b2cffa, "优先使用权限助手，其次无障碍截图。"),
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
                                text = AppStrings.get(R.string.cmp_overlaysettings_3bc559, "方式一：Shizuku 或 ADB 助手"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = if (helperReady) privilegeMode.shortLabel else AppStrings.get(R.string.cmp_overlaysettings_62b46f, "推荐"),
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
                            text = AppStrings.get(R.string.cmp_overlaysettings_d20746, "无弹窗，保存到 Pictures/Flowstrap。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilledTonalButton(
                            onClick = onOpenHelperSetup,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (helperReady) AppStrings.get(R.string.cmp_overlaysettings_3cafad, "查看权限助手") else AppStrings.get(R.string.cmp_overlaysettings_8437c3, "打开权限助手"))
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
                                text = AppStrings.get(R.string.cmp_overlaysettings_37ee2e, "方式二：系统无障碍截图"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(
                                text = when {
                                    !accessibilitySupported -> AppStrings.get(R.string.cmp_overlaysettings_604cf0, "需 Android 11+")
                                    accessibilityEnabled -> AppStrings.get(R.string.cmp_overlaysettings_d78cde, "已开启")
                                    else -> AppStrings.get(R.string.cmp_overlaysettings_ce5edd, "免 Shizuku")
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
                            text = AppStrings.get(R.string.cmp_overlaysettings_ac3192, "仅用于叠加层截屏，不读取文字或输入。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = AppStrings.get(R.string.cmp_overlaysettings_d5a91e, "受限时先在「应用信息」右上角允许受限设置。"),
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
                                Text(AppStrings.get(R.string.cmp_overlaysettings_23b6f1, "打开无障碍设置"), maxLines = 1)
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
                                Text(AppStrings.get(R.string.cmp_overlaysettings_affeb0, "应用信息"), maxLines = 1)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get(R.string.dom_models_6c14bd, "关闭"))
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

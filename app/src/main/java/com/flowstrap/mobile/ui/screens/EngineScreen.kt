package com.flowstrap.mobile.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MsaaLevel
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.TextureQuality
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.FriendMonitorStudioCard
import com.flowstrap.mobile.ui.components.OverlaySettingsStudio
import com.flowstrap.mobile.ui.components.PrivilegeBanner
import com.flowstrap.mobile.ui.components.StatusPill
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EngineScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val engine = state.engineDraft
    val fpsPresets = listOf(
        0 to "默认",
        60 to "60",
        90 to "90",
        120 to "120",
        144 to "144",
        240 to "240",
        EngineConfig.UNLIMITED_FPS to "无限制"
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 104.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. 2x2 One-Click Performance Presets Grid
        item(key = "preset_header") {
            ExpressiveSectionHeader(title = "性能预设")
        }

        item(key = "preset_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EnginePreset.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowPresets.forEach { preset ->
                            EnginePresetCard(
                                preset = preset,
                                active = engine.activePreset == preset,
                                onClick = { viewModel.applyEnginePreset(preset) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 2. Frame Rate Cap Card
        item(key = "fps_header") {
            ExpressiveSectionHeader(title = "帧率与高刷")
        }

        item(key = "fps_card") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "帧率上限",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when {
                                    state.helperStatus.isNonRootShizuku -> "非 Root 的 Shizuku 修改此项不会生效"
                                    state.helperStatus.mode == PrivilegeMode.ADB_HELPER -> "ADB 助手无法直接修改游戏内 FPS"
                                    engine.fpsCap == EngineConfig.UNLIMITED_FPS -> "实际数值 9999 FPS"
                                    else -> "默认跟随系统策略"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.helperStatus.isNonRootShizuku) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = when (engine.fpsCap) {
                                0 -> "默认"
                                EngineConfig.UNLIMITED_FPS -> "无限制"
                                else -> "${engine.fpsCap} FPS"
                            },
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = if (engine.fpsCap == EngineConfig.UNLIMITED_FPS) 240f else engine.fpsCap.toFloat().coerceIn(0f, 240f),
                        onValueChange = { raw ->
                            val next = raw.roundToInt().coerceIn(0, 240)
                            viewModel.updateEngine {
                                it.copy(
                                    fpsCap = next,
                                    unlockAndroid60HzCap = if (next > 60) true else it.unlockAndroid60HzCap
                                )
                            }
                        },
                        valueRange = 0f..240f,
                        steps = 23,
                        onValueChangeFinished = {
                            if (state.engineDraft.fpsCap > 0) {
                                viewModel.notifyNonRootShizukuFpsLimitation()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        fpsPresets.forEach { (fpsValue, label) ->
                            FilterChip(
                                selected = engine.fpsCap == fpsValue,
                                onClick = {
                                    viewModel.updateEngine {
                                        it.copy(
                                            fpsCap = fpsValue,
                                            unlockAndroid60HzCap = if (fpsValue > 60) true else it.unlockAndroid60HzCap
                                        )
                                    }
                                    if (fpsValue > 0) {
                                        viewModel.notifyNonRootShizukuFpsLimitation()
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (state.helperStatus.isNonRootShizuku) {
                        PrivilegeBanner(
                            mode = state.helperStatus.mode,
                            title = "非 Root Shizuku 修改 FPS 不会生效",
                            subtitle = "受系统沙盒限制，无法改写 Roblox 私有 FramerateCap。白名单 FastFlags 仍可生效，修改游戏内 FPS 需改用 Root 或 Root 模式 Shizuku。",
                            actionLabel = "切换权限",
                            onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                            subtitleMaxLines = 4
                        )
                    } else if (state.helperStatus.mode.canUnlockRefreshRate && !state.helperStatus.canPatchAppData) {
                        PrivilegeBanner(
                            mode = state.helperStatus.mode,
                            title = "ADB 助手无法修改游戏内 FPS",
                            subtitle = "Shell 权限无法改写 Roblox 私有 FramerateCap，仅可同步白名单 FastFlags 与尝试解除系统 60Hz 限帧。",
                            actionLabel = "切换权限",
                            onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                            subtitleMaxLines = 4
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    )

                    // Android-exclusive 60Hz unlock switch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                viewModel.updateEngine {
                                    it.copy(unlockAndroid60HzCap = !it.unlockAndroid60HzCap)
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "解除系统 60Hz 限帧",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (state.helperStatus.canPatchAppData) {
                                    "写入 FramerateCap 并解除系统 60Hz 限帧"
                                } else {
                                    "解除系统 60Hz 限帧与系统级帧率干预"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = engine.unlockAndroid60HzCap,
                            onCheckedChange = { enabled ->
                                viewModel.updateEngine {
                                    it.copy(unlockAndroid60HzCap = enabled)
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "将 Roblox 标记为游戏",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "写入系统游戏分类，便于游戏空间与高刷识别（Flowstrap 安装的包可免特权直写；其他来源需 Shizuku / Root）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { viewModel.markRobloxAsGame() },
                            enabled = state.selectedAppInfo?.installed == true && !state.busy,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("标记")
                        }
                    }

                    if (!state.helperStatus.mode.canUnlockRefreshRate) {
                        PrivilegeBanner(
                            mode = state.helperStatus.mode,
                            title = "需要权限助手",
                            subtitle = "连接 Shizuku、ADB 或 Root 后可解除 60Hz 限帧",
                            actionLabel = "去配置",
                            onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                        )
                    }
                }
            }
        }

        // 3. Graphics & Rendering ExpressiveListGroup
        item(key = "graphics_header") {
            ExpressiveSectionHeader(title = "图形与渲染")
        }

        item(key = "graphics_group") {
            ExpressiveListGroup(
                items = listOf(
                    // Allowlist info banner strip
                    { shape ->
                        ExpressiveListItem(
                            title = "Allowlist 兼容模式",
                            subtitle = "与当前方案合并，非允许列表项可能被游戏忽略",
                            shape = shape,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                            leading = {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Verified,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        )
                    },
                    // Graphics API selector chips
                    { shape ->
                        SelectorGroupItem(
                            title = "图形接口",
                            subtitle = "现代设备推荐 Vulkan",
                            shape = shape
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GraphicsApi.entries.forEach { api ->
                                    FilterChip(
                                        selected = engine.graphicsApi == api,
                                        onClick = {
                                            viewModel.updateEngine { it.copy(graphicsApi = api) }
                                        },
                                        label = { Text(api.label) }
                                    )
                                }
                            }
                        }
                    },
                    // Lighting Technology selector chips
                    { shape ->
                        SelectorGroupItem(
                            title = "光照技术",
                            subtitle = "Voxel 更省性能，Future 观感更精细",
                            shape = shape
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LightingTechnology.entries.forEach { tech ->
                                    FilterChip(
                                        selected = engine.lightingTechnology == tech,
                                        onClick = {
                                            viewModel.updateEngine {
                                                it.copy(lightingTechnology = tech)
                                            }
                                        },
                                        label = { Text(tech.label) }
                                    )
                                }
                            }
                        }
                    },
                    // Texture Quality selector chips
                    { shape ->
                        SelectorGroupItem(
                            title = "纹理质量",
                            subtitle = "调低可减少显存占用与掉帧",
                            shape = shape
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextureQuality.entries.forEach { quality ->
                                    FilterChip(
                                        selected = engine.textureQuality == quality,
                                        onClick = {
                                            viewModel.updateEngine {
                                                it.copy(textureQuality = quality)
                                            }
                                        },
                                        label = { Text(quality.label) }
                                    )
                                }
                            }
                        }
                    },
                    // MSAA selector chips
                    { shape ->
                        SelectorGroupItem(
                            title = "抗锯齿 (MSAA)",
                            subtitle = "关闭或自动可获得更稳帧率",
                            shape = shape
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MsaaLevel.entries.forEach { level ->
                                    FilterChip(
                                        selected = engine.msaa == level,
                                        onClick = {
                                            viewModel.updateEngine { it.copy(msaa = level) }
                                        },
                                        label = { Text(level.label) }
                                    )
                                }
                            }
                        }
                    },
                    // simplifyGrass
                    { shape ->
                        ExpressiveListItem(
                            title = "简化草地",
                            subtitle = "缩短草丛渲染距离",
                            shape = shape,
                            leading = {
                                Icon(
                                    imageVector = Icons.Rounded.Grass,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailing = {
                                Switch(
                                    checked = engine.simplifyGrass,
                                    onCheckedChange = { checked ->
                                        viewModel.updateEngine {
                                            it.copy(simplifyGrass = checked)
                                        }
                                    }
                                )
                            },
                            onClick = {
                                viewModel.updateEngine {
                                    it.copy(simplifyGrass = !it.simplifyGrass)
                                }
                            }
                        )
                    },
                    // greySky
                    { shape ->
                        ExpressiveListItem(
                            title = "纯灰天空",
                            subtitle = "替换天空盒为纯灰背景",
                            shape = shape,
                            leading = {
                                Icon(
                                    imageVector = Icons.Rounded.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailing = {
                                Switch(
                                    checked = engine.greySky,
                                    onCheckedChange = { checked ->
                                        viewModel.updateEngine { it.copy(greySky = checked) }
                                    }
                                )
                            },
                            onClick = {
                                viewModel.updateEngine { it.copy(greySky = !it.greySky) }
                            }
                        )
                    },
                    // disableShadows
                    { shape ->
                        ExpressiveListItem(
                            title = "禁用阴影",
                            subtitle = "关闭实时阴影，降低发热",
                            shape = shape,
                            leading = {
                                Icon(
                                    imageVector = Icons.Rounded.Contrast,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailing = {
                                Switch(
                                    checked = engine.disableShadows,
                                    onCheckedChange = { checked ->
                                        viewModel.updateEngine {
                                            it.copy(disableShadows = checked)
                                        }
                                    }
                                )
                            },
                            onClick = {
                                viewModel.updateEngine {
                                    it.copy(disableShadows = !it.disableShadows)
                                }
                            }
                        )
                    }
                )
            )
        }
        // 5. Floating Game Overlay Studio (Desktop-aligned)
        item(key = "overlay_header") {
            ExpressiveSectionHeader(title = "悬浮叠加层")
        }

        item(key = "overlay_studio") {
            OverlaySettingsStudio(
                themeConfig = state.themeConfig,
                timeSeedHex = state.currentTimeSeed.hex,
                config = state.overlayConfig,
                runtime = state.overlayRuntime,
                onToggleOverlay = { viewModel.toggleOverlay() },
                onRequestPermission = { viewModel.openOverlayPermissionSettings() },
                onUpdateConfig = { viewModel.updateOverlayConfig(it) },
                onToggleTouchLock = { viewModel.toggleOverlayTouchLock() },
                onPreviewNotice = { viewModel.previewOverlayNotice() }
            )
        }

        // 6. Real-time Friend Request Monitor (Root-only)
        item(key = "friend_monitor_header") {
            ExpressiveSectionHeader(title = "好友通知监测")
        }

        item(key = "friend_monitor_studio") {
            FriendMonitorStudioCard(
                privilegeMode = state.helperStatus.mode,
                config = state.friendMonitorConfig,
                state = state.friendMonitorState,
                onOpenHelperSetup = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                onUpdateConfig = { viewModel.updateFriendMonitorConfig(it) },
                onRefreshNow = { viewModel.refreshFriendRequestsNow() },
                onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                onDeclineRequest = { viewModel.declineFriendRequest(it) }
            )
        }
    }
}

@Composable
private fun EnginePresetCard(
    preset: EnginePreset,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "presetCardBg"
    )
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val icon = when (preset) {
        EnginePreset.BALANCED -> Icons.Rounded.Balance
        EnginePreset.BATTERY -> Icons.Rounded.BatteryChargingFull
        EnginePreset.COMPETITIVE -> Icons.Rounded.Bolt
        EnginePreset.HIGH_VISUAL -> Icons.Rounded.AutoAwesome
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = if (active) {
            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatusPill(
                    text = preset.summaryChip,
                    containerColor = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (active) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Icon(
                    imageVector = if (active) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = preset.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SelectorGroupItem(
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            content()
        }
    }
}

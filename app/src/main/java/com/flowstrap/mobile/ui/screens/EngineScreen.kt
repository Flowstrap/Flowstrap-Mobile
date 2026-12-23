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
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MsaaLevel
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
        240 to "240"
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
            ExpressiveSectionHeader(
                title = "一键性能预设",
                subtitle = "按设备散热与游玩场景快速切换帧率和画质组合"
            )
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
            ExpressiveSectionHeader(
                title = "帧率与高刷控制",
                subtitle = "自定义渲染帧率上限，并管理 Android 系统默认限帧"
            )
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
                                text = "目标帧率上限",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "设为「默认」则遵循游戏与系统原生策略",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (engine.fpsCap == 0) "默认" else "${engine.fpsCap} FPS",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFeatureSettings = "tnum"
                            ),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Slider(
                        value = engine.fpsCap.toFloat().coerceIn(0f, 240f),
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
                                },
                                label = { Text(label) }
                            )
                        }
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
                                text = "解除系统默认 60Hz 限帧",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "同步写入 GlobalBasicSettings_13.xml (FramerateCap)、关闭 Android 15 默认游戏 60Hz 限帧并切至性能模式",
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

                    if (!state.helperStatus.mode.canUnlockRefreshRate) {
                        PrivilegeBanner(
                            mode = state.helperStatus.mode,
                            title = "需要权限助手以解除 60Hz 限帧",
                            subtitle = "当前为「${state.helperStatus.mode.shortLabel}」，配置 Shizuku、ADB 助手或 Root 后即可生效。",
                            actionLabel = "去配置",
                            onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                        )
                    }
                }
            }
        }

        // 3. Graphics & Rendering ExpressiveListGroup
        item(key = "graphics_header") {
            ExpressiveSectionHeader(
                title = "图形与渲染",
                subtitle = "底层图形管线、光照、纹理与抗锯齿精细调节"
            )
        }

        item(key = "graphics_group") {
            ExpressiveListGroup(
                items = listOf(
                    // Allowlist info banner strip
                    { shape ->
                        ExpressiveListItem(
                            title = "官方 Allowlist 兼容模式",
                            subtitle = "引擎设置会与所选方案合并，同名项以方案为准。部分帧率和光照选项不在允许列表，游戏可能忽略。",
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
                            title = "图形接口 (Graphics API)",
                            subtitle = "Vulkan 在多数现代 Android 设备上具备更低绘制开销",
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
                            title = "光照技术 (Lighting Technology)",
                            subtitle = "Voxel 性能开销最低，Future 提供更精细的动态光影",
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
                            title = "纹理质量 (Texture Quality)",
                            subtitle = "调低纹理等级可减少显存占用与场景加载掉帧",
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
                            title = "多重采样抗锯齿 (MSAA)",
                            subtitle = "高分屏移动端关闭或保持自动通常能获得更稳帧率",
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
                            subtitle = "缩短地形草丛渲染距离（FRMMinGrassDistance），减少 GPU 负担",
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
                            title = "纯净灰色天空",
                            subtitle = "替换天空盒为纯灰背景（FFlagDebugSkyGray），竞技视野更干净",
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
                            subtitle = "关闭实时全局阴影投射，降低发热并稳定复杂场景帧率",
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
            ExpressiveSectionHeader(
                title = "游戏悬浮叠加层",
                subtitle = "对标桌面端状态胶囊、灵动岛通知与游戏内快捷控制面板"
            )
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
            ExpressiveSectionHeader(
                title = "好友通知监测",
                subtitle = "实时捕获游戏账号收到的好友请求，支持自动同意或手动处理（仅 Root）"
            )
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

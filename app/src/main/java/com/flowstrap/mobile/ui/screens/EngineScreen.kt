package com.flowstrap.mobile.ui.screens

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balance
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Grass
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.isVivoOrIqooDevice
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MsaaLevel
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.TextureQuality
import com.flowstrap.mobile.domain.model.formatFpsCapLabel
import com.flowstrap.mobile.domain.resolveMaxDisplayHz
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.FriendMonitorStudioCard
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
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
    val layoutTier = LocalAdaptiveLayoutTier.current
    val horizontalPadding = if (layoutTier.preferTwoColumns) 24.dp else 16.dp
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
            start = horizontalPadding,
            end = horizontalPadding
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. One-Click Performance Presets Grid (1x4 on tablets, 2x2 on phones)
        item(key = "preset_header") {
            ExpressiveSectionHeader(title = "性能预设")
        }

        item(key = "preset_grid") {
            if (layoutTier.preferHorizontalRows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EnginePreset.entries.forEach { preset ->
                        EnginePresetCard(
                            preset = preset,
                            active = engine.activePreset == preset,
                            onClick = { viewModel.applyEnginePreset(preset) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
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
        }

        // 2 & 3. Frame Rate + Graphics & Rendering (side-by-side on wide tablets)
        if (layoutTier.preferTwoColumns) {
            item(key = "fps_and_graphics_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveSectionHeader(title = "帧率与高刷")
                        FrameRateSection(
                            state = state,
                            engine = engine,
                            fpsPresets = fpsPresets,
                            viewModel = viewModel
                        )
                        FpsDiagnosticMonitorCard(
                            state = state,
                            viewModel = viewModel
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveSectionHeader(title = "图形与渲染")
                        GraphicsSection(
                            engine = engine,
                            viewModel = viewModel
                        )
                    }
                }
            }
        } else {
            item(key = "fps_header") {
                ExpressiveSectionHeader(title = "帧率与高刷")
            }

            item(key = "fps_card") {
                FrameRateSection(
                    state = state,
                    engine = engine,
                    fpsPresets = fpsPresets,
                    viewModel = viewModel
                )
            }

            item(key = "fps_diag_card") {
                FpsDiagnosticMonitorCard(
                    state = state,
                    viewModel = viewModel
                )
            }

            item(key = "graphics_header") {
                ExpressiveSectionHeader(title = "图形与渲染")
            }

            item(key = "graphics_group") {
                GraphicsSection(
                    engine = engine,
                    viewModel = viewModel
                )
            }
        }

        // 5 & 6. Floating Game Overlay Studio + Friend Request Monitor (side-by-side on wide tablets)
        if (layoutTier.preferTwoColumns) {
            item(key = "overlay_and_friends_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveSectionHeader(title = "悬浮叠加层")
                        OverlaySettingsStudio(
                            themeConfig = state.themeConfig,
                            timeSeedHex = state.currentTimeSeed.hex,
                            config = state.overlayConfig,
                            runtime = state.overlayRuntime,
                            privilegeMode = state.helperStatus.mode,
                            canPatchAppData = state.helperStatus.canPatchAppData,
                            onOpenHelperSetup = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                            onToggleOverlay = { viewModel.toggleOverlay() },
                            onRequestPermission = { viewModel.openOverlayPermissionSettings() },
                            onUpdateConfig = { viewModel.updateOverlayConfig(it) },
                            onToggleTouchLock = { viewModel.toggleOverlayTouchLock() },
                            onToggleRobloxPerfStats = { viewModel.toggleRobloxBuiltInPerfStats(it) },
                            onPreviewNotice = { viewModel.previewOverlayNotice() }
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveSectionHeader(title = "好友通知监测")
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
        } else {
            item(key = "overlay_header") {
                ExpressiveSectionHeader(title = "悬浮叠加层")
            }

            item(key = "overlay_studio") {
                OverlaySettingsStudio(
                    themeConfig = state.themeConfig,
                    timeSeedHex = state.currentTimeSeed.hex,
                    config = state.overlayConfig,
                    runtime = state.overlayRuntime,
                    privilegeMode = state.helperStatus.mode,
                    canPatchAppData = state.helperStatus.canPatchAppData,
                    onOpenHelperSetup = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                    onToggleOverlay = { viewModel.toggleOverlay() },
                    onRequestPermission = { viewModel.openOverlayPermissionSettings() },
                    onUpdateConfig = { viewModel.updateOverlayConfig(it) },
                    onToggleTouchLock = { viewModel.toggleOverlayTouchLock() },
                    onToggleRobloxPerfStats = { viewModel.toggleRobloxBuiltInPerfStats(it) },
                    onPreviewNotice = { viewModel.previewOverlayNotice() }
                )
            }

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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrameRateSection(
    state: FlowstrapUiState,
    engine: EngineConfig,
    fpsPresets: List<Pair<Int, String>>,
    viewModel: FlowstrapViewModel
) {
    val context = LocalContext.current
    val maxDisplayHz = remember(context) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        if (Build.VERSION.SDK_INT >= 23 && display != null) {
            resolveMaxDisplayHz(display.supportedModes.map { it.refreshRate })
        } else null
    }
    val isOriginOs = remember { isVivoOrIqooDevice(Build.MANUFACTURER, Build.BRAND) }
    val repack = state.modRepackState
    val needsRepack = repack.needsRepackForFps(engine.fpsCap)
    val exceedsPanelHz = maxDisplayHz != null &&
        (engine.fpsCap > maxDisplayHz || engine.fpsCap == EngineConfig.UNLIMITED_FPS)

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
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "帧率上限",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            needsRepack -> "已打包 ${formatFpsCapLabel(repack.bakedFpsCap!!)}，重新打包后更新"
                            repack.experimentalFpsUnlockEnabled -> "重打包解锁已开启，改完重新打包"
                            state.helperStatus.canPatchAppData ->
                                if (engine.fpsCap == EngineConfig.UNLIMITED_FPS) "实际数值 9999 FPS" else "默认跟随系统"
                            else -> "免 Root 可在 Mods 页开启重打包解锁"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (needsRepack) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (maxDisplayHz != null) {
                        Text(
                            text = if (exceedsPanelHz) {
                                "当前屏幕最高 ${maxDisplayHz}Hz，实际显示帧率不会超过屏幕上限"
                            } else {
                                "当前屏幕最高 ${maxDisplayHz}Hz"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = formatFpsCapLabel(engine.fpsCap),
                    maxLines = 1,
                    softWrap = false,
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

            if (needsRepack) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = "需重新打包才会生效",
                    subtitle = "当前重打包固定为 ${formatFpsCapLabel(repack.bakedFpsCap!!)}，改到 ${formatFpsCapLabel(engine.fpsCap)} 后请到 Mods 页重新打包安装。",
                    actionLabel = "去 Mods 页",
                    onAction = { viewModel.navigateTo(MainDestination.MODS) },
                    subtitleMaxLines = 4
                )
            } else if (!state.helperStatus.canPatchAppData && !repack.experimentalFpsUnlockEnabled) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = "如何解除游戏内帧率限制",
                    subtitle = "免 Root 可在 Mods 页开启实验性重打包解锁（有高封号风险），或使用 Root 直接写入 FramerateCap。新版 Roblox 已忽略手动添加的帧率 Flag。",
                    actionLabel = "去 Mods 页",
                    onAction = { viewModel.navigateTo(MainDestination.MODS) },
                    subtitleMaxLines = 4
                )
            }

            if (isOriginOs && (engine.fpsCap > 60 || engine.fpsCap == EngineConfig.UNLIMITED_FPS)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "OriginOS 高刷说明",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "未在白名单的应用常被系统锁在 120Hz 或 60Hz，请在系统设置开启高刷应用列表与 Monster 模式。游戏魔盒超帧属于插帧，会增加输入延迟。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            )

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
                        text = "写入系统游戏分类，方便游戏空间和高刷识别。Flowstrap 安装的包可直接写入，其他来源需要 Shizuku 或 Root。",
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

@Composable
private fun FpsDiagnosticMonitorCard(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val diag = state.fpsDiagnosticState
    val totalRecords = diag.hookEventCount + diag.displayChangeCount + diag.snapshotCount
    val statusText = when {
        diag.monitoring -> "监测中"
        diag.capturing -> "采样中"
        totalRecords > 0 -> "已记录 $totalRecords 条"
        else -> "待机"
    }
    val pillContainer = when {
        diag.monitoring || diag.capturing -> MaterialTheme.colorScheme.primaryContainer
        totalRecords > 0 -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val pillContent = when {
        diag.monitoring || diag.capturing -> MaterialTheme.colorScheme.onPrimaryContainer
        totalRecords > 0 -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BugReport,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "帧率诊断监测",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                StatusPill(
                    text = statusText,
                    containerColor = pillContainer,
                    contentColor = pillContent,
                    dotColor = if (diag.monitoring) MaterialTheme.colorScheme.primary else null
                )
            }

            Text(
                text = if (state.helperStatus.mode == PrivilegeMode.NONE) {
                    "启动游戏后记录屏幕刷新率变化与重打包注入状态。连接 Shizuku 后还可采集系统层限帧日志。"
                } else {
                    "启动游戏后会在前台自动采样屏幕模式、系统限帧投票、SurfaceFlinger 帧率与重打包注入日志。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (diag.monitoring) {
                            viewModel.stopFpsDiagnosticMonitor()
                        } else {
                            viewModel.startFpsDiagnosticMonitor(launchGame = true)
                        }
                    },
                    enabled = !state.busy,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = if (diag.monitoring) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (diag.monitoring) "停止监测" else "监测并启动")
                }
                FilledTonalButton(
                    onClick = { viewModel.openDiagnosticLogSheet() },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("查看与导出")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GraphicsSection(
    engine: EngineConfig,
    viewModel: FlowstrapViewModel
) {
    ExpressiveListGroup(
        items = listOf(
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

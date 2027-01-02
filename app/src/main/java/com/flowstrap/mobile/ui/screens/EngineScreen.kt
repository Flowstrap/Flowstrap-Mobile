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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.isNubiaOrRedMagicDevice
import com.flowstrap.mobile.domain.isVivoOrIqooDevice
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MsaaLevel
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.TextureQuality
import com.flowstrap.mobile.domain.model.formatFpsCapLabel
import com.flowstrap.mobile.domain.model.formatResolutionScaleLabel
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
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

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
        0 to AppStrings.get(R.string.dom_models_c8d09c, "默认"),
        60 to "60",
        90 to "90",
        120 to "120",
        144 to "144",
        240 to "240",
        EngineConfig.UNLIMITED_FPS to AppStrings.get(R.string.dom_models_725811, "无限制")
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
            ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_84a379, "性能预设"))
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
                        ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_360de2, "帧率与高刷"))
                        FrameRateSection(
                            state = state,
                            engine = engine,
                            fpsPresets = fpsPresets,
                            viewModel = viewModel
                        )
                        ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_res_section, "分辨率缩放"))
                        ResolutionSection(
                            state = state,
                            engine = engine,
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
                        ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_9cdbc2, "图形与渲染"))
                        GraphicsSection(
                            engine = engine,
                            viewModel = viewModel
                        )
                    }
                }
            }
        } else {
            item(key = "fps_header") {
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_360de2, "帧率与高刷"))
            }

            item(key = "fps_card") {
                FrameRateSection(
                    state = state,
                    engine = engine,
                    fpsPresets = fpsPresets,
                    viewModel = viewModel
                )
            }

            item(key = "resolution_header") {
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_res_section, "分辨率缩放"))
            }

            item(key = "resolution_card") {
                ResolutionSection(
                    state = state,
                    engine = engine,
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
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_9cdbc2, "图形与渲染"))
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
                        ExpressiveSectionHeader(title = AppStrings.get(R.string.cmp_overlaysettings_c52fd2, "悬浮叠加层"))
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
                        ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_3d4910, "好友通知监测"))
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
                ExpressiveSectionHeader(title = AppStrings.get(R.string.cmp_overlaysettings_c52fd2, "悬浮叠加层"))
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
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_engine_3d4910, "好友通知监测"))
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
    val isRedMagic = remember { isNubiaOrRedMagicDevice(Build.MANUFACTURER, Build.BRAND, Build.MODEL) }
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
                        text = AppStrings.get(R.string.scr_engine_dc812f, "帧率上限"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            needsRepack -> AppStrings.get(R.string.scr_engine_a77452, "已打包 ${formatFpsCapLabel(repack.bakedFpsCap!!)}，重新打包后更新", formatFpsCapLabel(repack.bakedFpsCap!!))
                            repack.experimentalFpsUnlockEnabled -> AppStrings.get(R.string.scr_engine_ac2d17, "重打包解锁已开启，改完重新打包")
                            state.helperStatus.canPatchAppData ->
                                if (engine.fpsCap == EngineConfig.UNLIMITED_FPS) AppStrings.get(R.string.scr_engine_b44332, "实际数值 9999 FPS") else AppStrings.get(R.string.scr_engine_558a74, "默认跟随系统")
                            else -> AppStrings.get(R.string.scr_engine_d609c9, "免 Root 需到 Mods 重打包")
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
                            text = AppStrings.get(R.string.scr_engine_a409ee, "屏幕最高 ${maxDisplayHz}Hz", maxDisplayHz),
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
                    title = AppStrings.get(R.string.scr_engine_40c70c, "需重新打包"),
                    subtitle = AppStrings.get(R.string.scr_engine_105c86, "当前包固定为 ${formatFpsCapLabel(repack.bakedFpsCap!!)}", formatFpsCapLabel(repack.bakedFpsCap!!)),
                    actionLabel = AppStrings.get(R.string.scr_engine_02aeb1, "去 Mods 页"),
                    onAction = { viewModel.navigateTo(MainDestination.MODS) },
                    subtitleMaxLines = 3
                )
            } else if (!state.helperStatus.canPatchAppData && !repack.experimentalFpsUnlockEnabled) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = AppStrings.get(R.string.scr_engine_a3a5ff, "解锁游戏内帧率"),
                    subtitle = AppStrings.get(R.string.scr_engine_3353c9, "需 Root 或 Mods 重打包解锁"),
                    actionLabel = AppStrings.get(R.string.scr_engine_02aeb1, "去 Mods 页"),
                    onAction = { viewModel.navigateTo(MainDestination.MODS) },
                    subtitleMaxLines = 3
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
                            text = AppStrings.get(R.string.scr_engine_89b0c4, "OriginOS 高刷"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = AppStrings.get(R.string.scr_engine_4c9277, "请在系统开启高刷白名单与 Monster 模式。"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (isRedMagic && (engine.fpsCap > 60 || engine.fpsCap == EngineConfig.UNLIMITED_FPS)) {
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
                            text = AppStrings.get(R.string.scr_engine_nubia_title, "红魔高刷"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = AppStrings.get(R.string.scr_engine_nubia_desc, "若仍掉回 60Hz，请在游戏空间或显示设置里将刷新率从自动改为固定高刷。"),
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
                        text = AppStrings.get(R.string.scr_engine_09255f, "解除系统 60Hz 限帧"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (state.helperStatus.canPatchAppData) {
                            AppStrings.get(R.string.scr_engine_2ed366, "写入 FramerateCap 并解锁 60Hz")
                        } else {
                            AppStrings.get(R.string.scr_engine_09255f, "解除系统 60Hz 限帧")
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
                        text = AppStrings.get(R.string.scr_engine_d9c242, "将 Roblox 标记为游戏"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AppStrings.get(R.string.scr_engine_3ce43a, "非本应用安装的包需 Shizuku 或 Root"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { viewModel.markRobloxAsGame() },
                    enabled = state.selectedAppInfo?.installed == true && !state.busy,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(AppStrings.get(R.string.scr_engine_c51524, "标记"))
                }
            }

            if (!state.helperStatus.mode.canUnlockRefreshRate) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = AppStrings.get(R.string.scr_engine_db19cd, "需要权限助手"),
                    subtitle = AppStrings.get(R.string.scr_engine_5f904b, "需 Shizuku、ADB 或 Root"),
                    actionLabel = AppStrings.get(R.string.cmp_overlaysettings_a44dfc, "去配置"),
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
        diag.monitoring -> AppStrings.get(R.string.cmp_friendmonitor_f84014, "监测中")
        diag.capturing -> AppStrings.get(R.string.ui_app_a38e9c, "采样中")
        totalRecords > 0 -> AppStrings.get(R.string.scr_engine_e236b7, "已记录 $totalRecords 条", totalRecords)
        else -> AppStrings.get(R.string.scr_engine_8dead1, "待机")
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
                        text = AppStrings.get(R.string.scr_engine_ea27c6, "帧率诊断监测"),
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
                    AppStrings.get(R.string.scr_engine_e1b6ad, "记录刷新率变化与注入状态")
                } else {
                    AppStrings.get(R.string.scr_engine_a9bcde, "采样屏幕模式、限帧与帧率日志")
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
                    Text(if (diag.monitoring) AppStrings.get(R.string.scr_engine_3d92a3, "停止监测") else AppStrings.get(R.string.scr_engine_13c589, "监测并启动"))
                }
                FilledTonalButton(
                    onClick = { viewModel.openDiagnosticLogSheet() },
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(AppStrings.get(R.string.scr_engine_639f01, "查看与导出"))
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
                    title = AppStrings.get(R.string.scr_engine_2880aa, "Allowlist 兼容"),
                    subtitle = AppStrings.get(R.string.scr_engine_b380d0, "合并到当前方案"),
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
                    title = AppStrings.get(R.string.scr_engine_fe0038, "图形接口"),
                    subtitle = "",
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
                    title = AppStrings.get(R.string.scr_engine_61f89d, "光照技术"),
                    subtitle = "",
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
                    title = AppStrings.get(R.string.scr_engine_978c26, "纹理质量"),
                    subtitle = "",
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
                    title = AppStrings.get(R.string.scr_engine_58b513, "抗锯齿 (MSAA)"),
                    subtitle = "",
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
                    title = AppStrings.get(R.string.scr_engine_disable_dpi, "关闭高分屏缩放"),
                    subtitle = AppStrings.get(R.string.scr_engine_disable_dpi_sub, "避免系统 DPI 缩放导致画面发糊"),
                    shape = shape,
                    leading = {
                        Icon(
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailing = {
                        Switch(
                            checked = engine.disableDpiScale,
                            onCheckedChange = { checked ->
                                viewModel.updateEngine {
                                    it.copy(disableDpiScale = checked)
                                }
                            }
                        )
                    },
                    onClick = {
                        viewModel.updateEngine {
                            it.copy(disableDpiScale = !it.disableDpiScale)
                        }
                    }
                )
            },
            { shape ->
                ExpressiveListItem(
                    title = AppStrings.get(R.string.ui_viewmodel_49be75, "简化草地"),
                    subtitle = null,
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
                    title = AppStrings.get(R.string.scr_engine_30f9a9, "纯灰天空"),
                    subtitle = null,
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
                    title = AppStrings.get(R.string.scr_engine_cac1ae, "禁用阴影"),
                    subtitle = null,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResolutionSection(
    state: FlowstrapUiState,
    engine: EngineConfig,
    viewModel: FlowstrapViewModel
) {
    val context = LocalContext.current
    val nativeSize = remember(context) {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        if (Build.VERSION.SDK_INT >= 23 && display != null) {
            val mode = display.mode
            val w = minOf(mode.physicalWidth, mode.physicalHeight)
            val h = maxOf(mode.physicalWidth, mode.physicalHeight)
            if (w > 0 && h > 0) w to h else null
        } else null
    }
    val resolutionPresets = listOf(
        0 to AppStrings.get(R.string.dom_models_c8d09c, "默认"),
        100 to AppStrings.get(R.string.dom_models_res_native, "原生 100%"),
        90 to "90%",
        85 to "85%",
        75 to "75%",
        65 to "65%",
        50 to "50%"
    )
    var customInput by remember {
        mutableStateOf(
            if (engine.resolutionScalePercent in EngineConfig.MIN_RESOLUTION_SCALE..EngineConfig.MAX_RESOLUTION_SCALE) {
                engine.resolutionScalePercent.toString()
            } else ""
        )
    }
    LaunchedEffect(engine.resolutionScalePercent) {
        val expected = if (engine.resolutionScalePercent in EngineConfig.MIN_RESOLUTION_SCALE..EngineConfig.MAX_RESOLUTION_SCALE) {
            engine.resolutionScalePercent.toString()
        } else ""
        if (customInput != expected) customInput = expected
    }
    val parsedCustom = customInput.trim().toIntOrNull()
    val customValid = parsedCustom != null && parsedCustom in EngineConfig.MIN_RESOLUTION_SCALE..EngineConfig.MAX_RESOLUTION_SCALE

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
                        text = AppStrings.get(R.string.scr_engine_res_title, "游戏渲染分辨率"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (engine.resolutionScalePercent) {
                            0 -> AppStrings.get(R.string.scr_engine_res_sub_default, "保持系统默认缩放")
                            100 -> AppStrings.get(R.string.scr_engine_res_sub_native, "禁止系统游戏模式降采样，画面最清晰")
                            else -> AppStrings.get(R.string.scr_engine_res_sub_scaled, "通过 Shizuku / 系统游戏服务缩放渲染分辨率（需重启游戏）")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (nativeSize != null) {
                        val (nw, nh) = nativeSize
                        val previewText = if (engine.resolutionScalePercent in EngineConfig.MIN_RESOLUTION_SCALE until EngineConfig.MAX_RESOLUTION_SCALE) {
                            val sw = (nw * engine.resolutionScalePercent / 100f).roundToInt()
                            val sh = (nh * engine.resolutionScalePercent / 100f).roundToInt()
                            AppStrings.get(R.string.scr_engine_res_preview_scaled, "屏幕原生 ${nw}×${nh} → 约 ${sw}×${sh}", nw, nh, sw, sh)
                        } else {
                            AppStrings.get(R.string.scr_engine_res_preview_native, "屏幕原生 ${nw}×${nh}", nw, nh)
                        }
                        Text(
                            text = previewText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = formatResolutionScaleLabel(engine.resolutionScalePercent),
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Slider(
                value = if (engine.resolutionScalePercent == 0) 100f else engine.resolutionScalePercent.toFloat().coerceIn(30f, 100f),
                onValueChange = { raw ->
                    val next = raw.roundToInt().coerceIn(EngineConfig.MIN_RESOLUTION_SCALE, EngineConfig.MAX_RESOLUTION_SCALE)
                    viewModel.updateEngine { it.copy(resolutionScalePercent = next) }
                },
                valueRange = 30f..100f,
                steps = 13,
                modifier = Modifier.fillMaxWidth()
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                resolutionPresets.forEach { (scaleValue, label) ->
                    FilterChip(
                        selected = engine.resolutionScalePercent == scaleValue,
                        onClick = {
                            viewModel.updateEngine { it.copy(resolutionScalePercent = scaleValue) }
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { raw ->
                        customInput = raw.filter { it.isDigit() }.take(3)
                    },
                    label = { Text(AppStrings.get(R.string.scr_engine_res_custom_label, "自定义比例 (30–100%)")) },
                    placeholder = { Text("85") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    suffix = { Text("%") },
                    isError = customInput.isNotBlank() && !customValid,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    enabled = customValid,
                    onClick = {
                        parsedCustom?.let { pct ->
                            viewModel.updateEngine { it.copy(resolutionScalePercent = pct) }
                        }
                    }
                ) {
                    Text(AppStrings.get(R.string.scr_engine_res_custom_apply, "应用"))
                }
            }

            if (state.helperStatus.mode == PrivilegeMode.NONE) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = AppStrings.get(R.string.scr_engine_res_need_helper, "需连接 Shizuku / ADB / Root"),
                    subtitle = AppStrings.get(R.string.scr_engine_res_need_helper_sub, "连接权限助手后，保存配置即可通过系统游戏服务应用分辨率缩放（Android 12+）"),
                    actionLabel = AppStrings.get(R.string.scr_engine_res_connect_btn, "连接助手"),
                    onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                    subtitleMaxLines = 3
                )
            } else if (Build.VERSION.SDK_INT < 31) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = AppStrings.get(R.string.scr_engine_res_low_api, "当前系统低于 Android 12，可能不支持系统级游戏分辨率缩放。"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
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

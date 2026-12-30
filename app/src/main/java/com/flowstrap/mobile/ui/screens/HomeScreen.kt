package com.flowstrap.mobile.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.EmptyStateCard
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.FriendMonitorHomeCard
import com.flowstrap.mobile.ui.components.KpiShapeKind
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import com.flowstrap.mobile.ui.components.MonetReleaseBanner
import com.flowstrap.mobile.ui.components.summarizeReleaseNotes
import com.flowstrap.mobile.ui.components.OverlayQuickHomeCard
import com.flowstrap.mobile.ui.components.ShapeKpiTile
import com.flowstrap.mobile.ui.components.StatusPill
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

@Composable
fun HomeScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val layoutTier = LocalAdaptiveLayoutTier.current
    val horizontalPadding = if (layoutTier.preferTwoColumns) 24.dp else 16.dp
    var quickJoinInput by rememberSaveable { mutableStateOf("") }
    val pinnedExperiences = remember(state.recentExperiences) {
        state.recentExperiences.filter { it.pinned }
    }
    val showFriendMonitorCard = state.friendMonitorConfig.enabled || state.friendMonitorState.pendingRequests.isNotEmpty()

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
        // 1. Hero Launch Card
        item(key = "hero_launch") {
            HeroLaunchCard(
                state = state,
                viewModel = viewModel,
                horizontalLayout = layoutTier.preferHorizontalRows
            )
        }

        // 2. Conditional Update Card
        if (state.updateState.hasUpdate) {
            item(key = "update_card") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MonetReleaseBanner(
                            channel = state.updateState.channel,
                            versionText = state.updateState.currentVersion,
                            isUpgradeBanner = true,
                            latestVersionText = state.updateState.latestVersion,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val notesSummary = remember(state.updateState.releaseNotes) {
                                summarizeReleaseNotes(state.updateState.releaseNotes)
                            }
                            Text(
                                text = notesSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { viewModel.navigateTo(MainDestination.ABOUT) },
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(AppStrings.get(R.string.scr_home_dfc1ac, "查看更新"))
                            }
                        }
                    }
                }
            }
        }

        // 3. M3E ShapeKpiTile Grid (1x4 on tablets, 2x2 on phones)
        item(key = "kpi_grid") {
            val kpiTiles = listOf(
                HomeKpiTileSpec(
                    label = AppStrings.get(R.string.scr_engine_dc812f, "帧率上限"),
                    value = when (state.engineDraft.fpsCap) {
                        0 -> AppStrings.get(R.string.dom_models_c8d09c, "默认")
                        com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS -> AppStrings.get(R.string.dom_models_725811, "无限制")
                        else -> "${state.engineDraft.fpsCap} FPS"
                    },
                    hint = when {
                        state.engineDraft.fpsCap > 0 && state.modRepackState.experimentalFpsUnlockEnabled ->
                            AppStrings.get(R.string.scr_home_57bcad, "重打包解锁")
                        state.engineDraft.fpsCap > 0 && !state.helperStatus.canPatchAppData ->
                            AppStrings.get(R.string.scr_home_091e52, "需重打包或 Root")
                        else -> state.engineDraft.activePreset.title
                    },
                    icon = Icons.Rounded.Speed,
                    shapeKind = KpiShapeKind.COOKIE,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    badgeColor = MaterialTheme.colorScheme.primary,
                    onClick = { viewModel.navigateTo(MainDestination.ENGINE) }
                ),
                HomeKpiTileSpec(
                    label = "FastFlags",
                    value = AppStrings.get(R.string.scr_fastflags_275006, "${state.activeFlags.size} 项", state.activeFlags.size),
                    hint = state.activeProfile?.name ?: AppStrings.get(R.string.scr_home_6242cc, "默认方案"),
                    icon = Icons.Rounded.Tune,
                    shapeKind = KpiShapeKind.CLOVER,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    badgeColor = MaterialTheme.colorScheme.secondary,
                    onClick = { viewModel.navigateTo(MainDestination.FLAGS) }
                ),
                HomeKpiTileSpec(
                    label = AppStrings.get(R.string.scr_home_4d7557, "Mods & 字体"),
                    value = AppStrings.get(R.string.scr_home_e980ff, "${state.enabledModsCount} 启用", state.enabledModsCount),
                    hint = state.fontConfig.selectedFont.label,
                    icon = Icons.Rounded.Extension,
                    shapeKind = KpiShapeKind.SUNNY,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    badgeColor = MaterialTheme.colorScheme.tertiary,
                    onClick = { viewModel.navigateTo(MainDestination.MODS) }
                ),
                HomeKpiTileSpec(
                    label = AppStrings.get(R.string.ui_app_3b9c7f, "权限助手"),
                    value = state.helperStatus.mode.shortLabel,
                    hint = if (state.helperStatus.helperRunning) AppStrings.get(R.string.scr_home_65fe35, "已连接") else AppStrings.get(R.string.scr_home_e8f1c2, "点击配置"),
                    icon = Icons.Rounded.VerifiedUser,
                    shapeKind = KpiShapeKind.ARCH,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    badgeColor = MaterialTheme.colorScheme.primary,
                    onClick = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                )
            )
            if (layoutTier.preferHorizontalRows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    kpiTiles.forEach { spec ->
                        ShapeKpiTile(
                            label = spec.label,
                            value = spec.value,
                            hint = spec.hint,
                            icon = spec.icon,
                            shapeKind = spec.shapeKind,
                            containerColor = spec.containerColor,
                            contentColor = spec.contentColor,
                            badgeColor = spec.badgeColor,
                            onClick = spec.onClick,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    kpiTiles.chunked(2).forEach { rowTiles ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowTiles.forEach { spec ->
                                ShapeKpiTile(
                                    label = spec.label,
                                    value = spec.value,
                                    hint = spec.hint,
                                    icon = spec.icon,
                                    shapeKind = spec.shapeKind,
                                    containerColor = spec.containerColor,
                                    contentColor = spec.contentColor,
                                    badgeColor = spec.badgeColor,
                                    onClick = spec.onClick,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3.5 Floating Game Overlay + Friend Request Monitor Quick Cards
        if (layoutTier.preferTwoColumns && showFriendMonitorCard) {
            item(key = "quick_status_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OverlayQuickHomeCard(
                        config = state.overlayConfig,
                        runtime = state.overlayRuntime,
                        onToggleOverlay = { viewModel.toggleOverlay() },
                        onUnlockTouchLock = { viewModel.toggleOverlayTouchLock() },
                        onOpenSettings = { viewModel.navigateTo(MainDestination.ENGINE) },
                        modifier = Modifier.weight(1f)
                    )
                    FriendMonitorHomeCard(
                        config = state.friendMonitorConfig,
                        state = state.friendMonitorState,
                        onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                        onDeclineRequest = { viewModel.declineFriendRequest(it) },
                        onRefreshNow = { viewModel.refreshFriendRequestsNow() },
                        onOpenSettings = { viewModel.navigateTo(MainDestination.ENGINE) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            item(key = "overlay_quick") {
                OverlayQuickHomeCard(
                    config = state.overlayConfig,
                    runtime = state.overlayRuntime,
                    onToggleOverlay = { viewModel.toggleOverlay() },
                    onUnlockTouchLock = { viewModel.toggleOverlayTouchLock() },
                    onOpenSettings = { viewModel.navigateTo(MainDestination.ENGINE) }
                )
            }

            if (showFriendMonitorCard) {
                item(key = "friend_monitor_quick") {
                    FriendMonitorHomeCard(
                        config = state.friendMonitorConfig,
                        state = state.friendMonitorState,
                        onAcceptRequest = { viewModel.acceptFriendRequest(it) },
                        onDeclineRequest = { viewModel.declineFriendRequest(it) },
                        onRefreshNow = { viewModel.refreshFriendRequestsNow() },
                        onOpenSettings = { viewModel.navigateTo(MainDestination.ENGINE) }
                    )
                }
            }
        }

        // 4. Quick Join Experience Card
        item(key = "quick_join") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppStrings.get(R.string.scr_home_5ed0f1, "快速直连"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = AppStrings.get(R.string.scr_home_fc188e, "输入 Place ID 或 Roblox 链接"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = quickJoinInput,
                            onValueChange = { quickJoinInput = it },
                            placeholder = { Text(AppStrings.get(R.string.scr_home_6961d3, "Place ID 或游戏链接")) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (quickJoinInput.isNotEmpty()) {
                                    IconButton(onClick = { quickJoinInput = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Clear,
                                            contentDescription = AppStrings.get(R.string.scr_home_7b15e5, "清除"),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    if (quickJoinInput.isNotBlank() && !state.isLaunching) {
                                        viewModel.launchRoblox(
                                            placeIdOrUrl = quickJoinInput.trim(),
                                            saveFirst = true
                                        )
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        Button(
                            onClick = {
                                viewModel.launchRoblox(
                                    placeIdOrUrl = quickJoinInput.trim(),
                                    saveFirst = true
                                )
                            },
                            enabled = quickJoinInput.isNotBlank() && !state.isLaunching,
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 15.dp)
                        ) {
                            Text(AppStrings.get(R.string.scr_home_584525, "立即加入"))
                        }
                    }

                    if (pinnedExperiences.isNotEmpty()) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(pinnedExperiences, key = { "pin_${it.placeId}" }) { exp ->
                                FilterChip(
                                    selected = true,
                                    onClick = {
                                        viewModel.launchRoblox(
                                            placeIdOrUrl = exp.placeId,
                                            saveFirst = true
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = exp.title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Recent Experiences Section
        item(key = "recent_header") {
            ExpressiveSectionHeader(
                title = AppStrings.get(R.string.scr_home_c9a4fa, "最近游玩"),
                trailing = {
                    if (state.recentExperiences.any { !it.pinned }) {
                        TextButton(onClick = { viewModel.clearRecentExperiences() }) {
                            Text(AppStrings.get(R.string.ui_app_84fcd7, "清空"))
                        }
                    }
                }
            )
        }

        item(key = "recent_list") {
            if (state.recentExperiences.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = AppStrings.get(R.string.scr_home_52c444, "暂无游玩记录"),
                    subtitle = if (state.helperStatus.canPatchAppData) {
                        AppStrings.get(R.string.scr_home_84c98c, "进入游戏后自动记录")
                    } else {
                        AppStrings.get(R.string.scr_home_7a9794, "直连或分享链接后显示")
                    }
                )
            } else if (layoutTier.preferTwoColumns && state.recentExperiences.size >= 2) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.recentExperiences.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowItems.forEach { exp ->
                                RecentExperienceListItem(
                                    exp = exp,
                                    shape = RoundedCornerShape(20.dp),
                                    viewModel = viewModel,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                ExpressiveListGroup(
                    items = state.recentExperiences.map { exp ->
                        { shape ->
                            RecentExperienceListItem(
                                exp = exp,
                                shape = shape,
                                viewModel = viewModel
                            )
                        }
                    }
                )
            }
        }
    }
}

private data class HomeKpiTileSpec(
    val label: String,
    val value: String,
    val hint: String,
    val icon: ImageVector,
    val shapeKind: KpiShapeKind,
    val containerColor: Color,
    val contentColor: Color,
    val badgeColor: Color,
    val onClick: () -> Unit
)

@Composable
private fun RecentExperienceListItem(
    exp: com.flowstrap.mobile.domain.model.RecentExperience,
    shape: Shape,
    viewModel: FlowstrapViewModel,
    modifier: Modifier = Modifier
) {
    ExpressiveListItem(
        title = exp.title,
        subtitle = "${exp.subtitle}，ID ${exp.placeId}，${exp.lastPlayed}",
        shape = shape,
        modifier = modifier,
        leading = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (exp.pinned) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.SportsEsports,
                        contentDescription = null,
                        tint = if (exp.pinned) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        trailing = {
            IconButton(
                onClick = { viewModel.togglePinExperience(exp.placeId) }
            ) {
                Icon(
                    imageVector = if (exp.pinned) {
                        Icons.Rounded.Star
                    } else {
                        Icons.Rounded.StarOutline
                    },
                    contentDescription = if (exp.pinned) AppStrings.get(R.string.scr_home_26acae, "取消收藏") else AppStrings.get(R.string.scr_home_7944c3, "置顶收藏"),
                    tint = if (exp.pinned) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        onClick = {
            viewModel.launchRoblox(
                placeIdOrUrl = exp.placeId,
                saveFirst = true
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroLaunchCard(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    horizontalLayout: Boolean
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val targetLabel = buildString {
        append(state.selectedTarget.shortName)
        val info = state.selectedAppInfo
        when {
            info == null -> Unit
            !info.installed -> append(AppStrings.get(R.string.scr_home_2df5e9, "（未安装）"))
            !info.versionName.isNullOrBlank() -> append(" v${info.versionName}")
        }
    }

    val privilegeDot = when (state.helperStatus.mode) {
        PrivilegeMode.NONE -> MaterialTheme.colorScheme.outline
        PrivilegeMode.SHIZUKU, PrivilegeMode.ADB_HELPER -> MaterialTheme.colorScheme.primary
        PrivilegeMode.ROOT -> MaterialTheme.colorScheme.tertiary
    }

    val fpsSummary = when (state.engineDraft.fpsCap) {
        0 -> AppStrings.get(R.string.ovl_gameui_3665dd, "默认帧率")
        com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS -> AppStrings.get(R.string.ovl_gameui_f07a35, "无限制帧率")
        else -> "${state.engineDraft.fpsCap} FPS"
    }
    val configSummary = AppStrings.get(R.string.ovl_gameui_443b8f, "$fpsSummary，${state.engineDraft.graphicsApi.label}，${state.activeFlags.size} 项 Flags", fpsSummary, state.engineDraft.graphicsApi.label, state.activeFlags.size)

    val infoContent: @Composable (Modifier) -> Unit = { colModifier ->
        Column(
            modifier = colModifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = targetLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    icon = Icons.Rounded.SportsEsports,
                    onClick = { viewModel.openSheet(ActiveSheet.TARGET_APP) }
                )
                StatusPill(
                    text = state.helperStatus.mode.shortLabel,
                    containerColor = if (state.helperStatus.mode == PrivilegeMode.NONE) {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (state.helperStatus.mode == PrivilegeMode.NONE) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    },
                    dotColor = privilegeDot,
                    onClick = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = state.selectedTarget.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = configSummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.hasUnsavedChanges) {
                    Text(
                        text = AppStrings.get(R.string.scr_home_7fbaa2, "有未保存更改"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    val launchButtons: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.launchRoblox(saveFirst = true) },
                enabled = !state.isLaunching,
                shape = RoundedCornerShape(
                    topStart = 28.dp,
                    bottomStart = 28.dp,
                    topEnd = 6.dp,
                    bottomEnd = 6.dp
                ),
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                if (state.isLaunching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = AppStrings.get(R.string.scr_home_4fe381, "正在启动…"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = AppStrings.get(R.string.cmp_expressiveprimitives_616a2f, "启动 Roblox"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.width(3.dp))

            Box {
                Button(
                    onClick = { menuExpanded = true },
                    shape = RoundedCornerShape(
                        topStart = 6.dp,
                        bottomStart = 6.dp,
                        topEnd = 28.dp,
                        bottomEnd = 28.dp
                    ),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .width(52.dp)
                        .height(54.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = AppStrings.get(R.string.scr_home_0ee011, "更多启动选项")
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(AppStrings.get(R.string.scr_home_7fb596, "切换国际版 / VNG")) },
                        leadingIcon = {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            viewModel.openSheet(ActiveSheet.TARGET_APP)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(AppStrings.get(R.string.scr_home_a44aed, "配置权限助手")) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Security, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            viewModel.openSheet(ActiveSheet.HELPER_SETUP)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(AppStrings.get(R.string.scr_home_f90330, "关于 Flowstrap")) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Info, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            viewModel.navigateTo(MainDestination.ABOUT)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(AppStrings.get(R.string.scr_home_727e33, "查看启动日志")) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null)
                        },
                        onClick = {
                            menuExpanded = false
                            viewModel.openSheet(ActiveSheet.LAUNCH_LOG)
                        }
                    )
                }
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (horizontalLayout) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                infoContent(Modifier.weight(1f))
                launchButtons(Modifier.width(264.dp))
            }
        } else {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                infoContent(Modifier.fillMaxWidth())
                launchButtons(Modifier.fillMaxWidth())
            }
        }
    }
}

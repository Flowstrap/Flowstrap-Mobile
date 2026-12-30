package com.flowstrap.mobile.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.InstalledAppInfo
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.ThemeSeedMode
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.CustomColorPickerDialog
import com.flowstrap.mobile.ui.components.CustomColorSwatchButton
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.FlowstrapMark
import com.flowstrap.mobile.ui.components.StatusPill
import com.flowstrap.mobile.ui.theme.TimePalette
import com.flowstrap.mobile.ui.theme.isWallpaperDynamicColorSupported
import com.flowstrap.mobile.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

@Composable
fun OnboardingScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    modifier: Modifier = Modifier
) {
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: step indicator pills + Skip button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    repeat(4) { index ->
                        val active = pagerState.currentPage == index
                        val width by animateDpAsState(
                            targetValue = if (active) 28.dp else 8.dp,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "stepPillWidth"
                        )
                        val color by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else if (index < pagerState.currentPage) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            label = "stepPillColor"
                        )
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(width)
                                .clip(CircleShape)
                                .background(color)
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(index) }
                                }
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${pagerState.currentPage + 1} / 4",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(onClick = { viewModel.completeOnboarding() }) {
                    Text(AppStrings.get(R.string.scr_onboarding_31a985, "跳过"))
                }
            }

            // Pager body
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> WelcomeStep()
                    1 -> ClientDetectStep(state = state, viewModel = viewModel)
                    2 -> HelperSetupStep(state = state, viewModel = viewModel)
                    3 -> ThemeReadyStep(state = state, viewModel = viewModel)
                }
            }

            // Bottom action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (pagerState.currentPage > 0) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.scr_onboarding_75ef12, "上一步"))
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                if (pagerState.currentPage < 3) {
                    Button(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Text(AppStrings.get(R.string.scr_onboarding_ea0ef2, "下一步"))
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = { viewModel.completeOnboarding() },
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RocketLaunch,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(AppStrings.get(R.string.scr_onboarding_ffbdd0, "进入 Flowstrap"))
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    val highlights = remember {
        listOf(
            Triple(Icons.Rounded.Speed, AppStrings.get(R.string.scr_onboarding_d9388b, "高帧引擎"), AppStrings.get(R.string.scr_onboarding_8678d9, "重打包解锁帧率与高刷")),
            Triple(Icons.Rounded.Tune, "FastFlags", AppStrings.get(R.string.scr_onboarding_dd0c65, "多方案与 JSON 导入导出")),
            Triple(Icons.Rounded.Extension, AppStrings.get(R.string.scr_onboarding_fa12b0, "Mods 与字体"), AppStrings.get(R.string.scr_onboarding_a6a481, "重打包或 Root 挂载")),
            Triple(Icons.Rounded.Palette, AppStrings.get(R.string.scr_onboarding_e7bcc5, "莫奈配色"), AppStrings.get(R.string.scr_onboarding_227d09, "壁纸、时段与自定义主色"))
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(36.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.size(124.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FlowstrapMark(size = 88.dp, interactive = true)
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = AppStrings.get(R.string.scr_onboarding_e6eb1b, "欢迎使用 Flowstrap"),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = AppStrings.get(R.string.scr_onboarding_ee4acb, "Roblox Android 启动器"),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        ExpressiveListGroup(
            items = highlights.map { (icon, title, subtitle) ->
                { shape ->
                    ExpressiveListItem(
                        title = title,
                        subtitle = subtitle,
                        shape = shape,
                        leading = {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ClientDetectStep(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val uriHandler = LocalUriHandler.current
    val targets = listOf(RobloxTarget.GLOBAL, RobloxTarget.VNG)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = AppStrings.get(R.string.scr_onboarding_65534a, "选择目标客户端"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = AppStrings.get(R.string.scr_onboarding_cb8e40, "支持国际版与 VNG 越南服"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val installedCount = targets.count { t ->
                state.installedApps.firstOrNull { it.target == t }?.installed == true
            }
            StatusPill(
                text = AppStrings.get(R.string.scr_onboarding_a41ac5, "已检测到 $installedCount / ${targets.size} 个客户端", installedCount, targets.size),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                dotColor = MaterialTheme.colorScheme.secondary
            )
            FilledTonalButton(
                onClick = { viewModel.refreshInstalledApps() },
                shape = RoundedCornerShape(20.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.get(R.string.scr_onboarding_7bdeca, "重新检测"))
            }
        }

        targets.forEach { target ->
            val info = state.installedApps.firstOrNull { it.target == target }
                ?: InstalledAppInfo(
                    target = target,
                    installed = false,
                    versionName = null,
                    versionCode = null
                )
            val selected = state.selectedTarget == target
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                label = "targetCardBg"
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = containerColor,
                border = if (selected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { viewModel.selectTarget(target) }
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.SportsEsports,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = target.packageName,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        RadioButton(
                            selected = selected,
                            onClick = { viewModel.selectTarget(target) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (info.installed) {
                            StatusPill(
                                text = AppStrings.get(R.string.scr_onboarding_b90458, "已安装 v${info.versionName ?: AppStrings.get(R.string.data_targets_d9c32a, "未知")}", info.versionName ?: AppStrings.get(R.string.data_targets_d9c32a, "未知")),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                dotColor = MaterialTheme.colorScheme.primary
                            )
                            StatusPill(
                                text = info.abi,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            StatusPill(
                                text = AppStrings.get(R.string.ui_app_6f7dc9, "未安装"),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                dotColor = MaterialTheme.colorScheme.outline
                            )
                        }
                    }

                    if (!info.installed) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = AppStrings.get(R.string.scr_onboarding_929fee, "未安装，可前往商店下载"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    runCatching { uriHandler.openUri(target.storeUrl) }
                                }
                            ) {
                                Text(AppStrings.get(R.string.scr_onboarding_51f79a, "商店链接"))
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun HelperSetupStep(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val clipboard = LocalClipboardManager.current
    var copiedCommand by remember { mutableStateOf(false) }

    val statusDotColor = when (state.helperStatus.mode) {
        PrivilegeMode.NONE -> MaterialTheme.colorScheme.outline
        PrivilegeMode.SHIZUKU, PrivilegeMode.ADB_HELPER -> MaterialTheme.colorScheme.primary
        PrivilegeMode.ROOT -> MaterialTheme.colorScheme.tertiary
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = AppStrings.get(R.string.ui_app_3b9c7f, "权限助手"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = AppStrings.get(R.string.scr_onboarding_d5c895, "按需配置"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Live status pill
        StatusPill(
            text = AppStrings.get(R.string.scr_onboarding_335143, "当前状态：${state.helperStatus.mode.label}", state.helperStatus.mode.label),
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
            dotColor = statusDotColor
        )

        // 3-tier comparison matrix
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = AppStrings.get(R.string.scr_onboarding_14f305, "权限能力对照"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = AppStrings.get(R.string.scr_onboarding_6d871e, "功能项"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1.4f)
                    )
                    Text(
                        text = AppStrings.get(R.string.dom_models_2e0cce, "基础模式"),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Shizuku / ADB",
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1.15f)
                    )
                    Text(
                        text = "Root",
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                CapabilityMatrixRow(AppStrings.get(R.string.scr_onboarding_e0ace4, "启动与直连游戏"), basic = true, helper = true, root = true)
                CapabilityMatrixRow(AppStrings.get(R.string.scr_onboarding_0e4805, "Mods、字体与实验性高帧"), basic = true, helper = true, root = true)
                CapabilityMatrixRow(AppStrings.get(R.string.scr_onboarding_d64c89, "FastFlags 与高刷保持"), basic = false, helper = true, root = true)
                CapabilityMatrixRow(AppStrings.get(R.string.cmp_friendmonitor_cfda5b, "好友请求监测"), basic = false, helper = false, root = true)
                Text(
                    text = AppStrings.get(R.string.scr_onboarding_69dec4, "无权限走重打包，Root 免重装挂载。"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Action Card 1: Shizuku
        HelperActionCard(
            icon = Icons.Rounded.Security,
            title = AppStrings.get(R.string.scr_onboarding_0f0c48, "Shizuku 授权"),
            subtitle = when {
                state.helperStatus.mode == PrivilegeMode.SHIZUKU -> AppStrings.get(R.string.scr_onboarding_1ef18a, "已连接，可同步 FastFlags 并维持高刷")
                state.helperStatus.shizukuRunning -> AppStrings.get(R.string.scr_onboarding_f45427, "运行中，点击授权")
                state.helperStatus.shizukuInstalled -> AppStrings.get(R.string.scr_onboarding_7e4814, "已安装，请先启动 Shizuku")
                else -> AppStrings.get(R.string.scr_onboarding_7613b5, "免 Root 同步 FastFlags 和系统高刷")
            },
            actionLabel = if (state.helperStatus.mode == PrivilegeMode.SHIZUKU) AppStrings.get(R.string.scr_home_65fe35, "已连接") else AppStrings.get(R.string.scr_onboarding_15782d, "授权 Shizuku"),
            highlighted = state.helperStatus.mode == PrivilegeMode.SHIZUKU,
            onAction = { viewModel.requestShizukuAuth() }
        )

        // Action Card 2: ADB Helper with copyable command
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (state.helperStatus.mode == PrivilegeMode.ADB_HELPER) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.get(R.string.dom_models_2a0dc6, "ADB 助手"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = AppStrings.get(R.string.scr_onboarding_c6b7a8, "运行下方命令后点击验证"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.helperStatus.adbStartCommand,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(state.helperStatus.adbStartCommand))
                                copiedCommand = true
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = if (copiedCommand) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = AppStrings.get(R.string.scr_onboarding_1ab08a, "复制 ADB 命令"),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.verifyAdbHelper() },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            if (state.helperStatus.mode == PrivilegeMode.ADB_HELPER) {
                                AppStrings.get(R.string.scr_onboarding_3284c9, "重新验证 ADB 助手")
                            } else {
                                AppStrings.get(R.string.scr_onboarding_7bf1a9, "验证 ADB 助手")
                            }
                        )
                    }
                }
            }
        }

        // Action Card 3: Root
        HelperActionCard(
            icon = Icons.Rounded.AdminPanelSettings,
            title = AppStrings.get(R.string.scr_onboarding_958906, "Root 权限"),
            subtitle = if (state.helperStatus.rootProvider != null) {
                AppStrings.get(R.string.scr_onboarding_e12400, "已连接 ${state.helperStatus.rootProvider}，全部功能可用", state.helperStatus.rootProvider)
            } else {
                AppStrings.get(R.string.scr_onboarding_5e36a2, "支持免重装挂载 Mods、直接改帧率和好友监测")
            },
            actionLabel = if (state.helperStatus.mode == PrivilegeMode.ROOT) AppStrings.get(R.string.cmp_overlaysettings_284cc0, "已授权") else AppStrings.get(R.string.scr_onboarding_bf5a47, "检测 Root"),
            highlighted = state.helperStatus.mode == PrivilegeMode.ROOT,
            onAction = { viewModel.detectRootAccess() }
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CapabilityMatrixRow(
    label: String,
    basic: Boolean,
    helper: Boolean,
    root: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.4f)
        )
        MatrixMark(supported = basic, modifier = Modifier.weight(1f))
        MatrixMark(supported = helper, modifier = Modifier.weight(1.15f))
        MatrixMark(supported = root, modifier = Modifier.weight(0.8f))
    }
}

@Composable
private fun MatrixMark(supported: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = if (supported) "✓" else "—",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (supported) FontWeight.Bold else FontWeight.Normal,
        color = if (supported) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline
        },
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@Composable
private fun HelperActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String,
    highlighted: Boolean,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (highlighted) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (highlighted) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeReadyStep(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val wallpaperSupported = remember { isWallpaperDynamicColorSupported() }
    val theme = state.themeConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = AppStrings.get(R.string.scr_onboarding_298657, "初始配色"),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = AppStrings.get(R.string.scr_onboarding_cc3ec4, "随时可在「外观」页修改"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Seed Mode selection
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = AppStrings.get(R.string.scr_onboarding_e316fd, "莫奈取色来源"),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeSeedMode.entries.forEach { mode ->
                        val enabled = mode != ThemeSeedMode.WALLPAPER || wallpaperSupported
                        FilterChip(
                            selected = theme.seedMode == mode,
                            onClick = { if (enabled) viewModel.setThemeSeedMode(mode) },
                            enabled = enabled,
                            label = {
                                Text(
                                    if (mode == ThemeSeedMode.WALLPAPER && !wallpaperSupported) {
                                        AppStrings.get(R.string.scr_onboarding_7a1371, "${mode.label}（需 Android 12+）", mode.label)
                                    } else {
                                        mode.label
                                    }
                                )
                            }
                        )
                    }
                }

                when (theme.seedMode) {
                    ThemeSeedMode.WALLPAPER -> {
                        Text(
                            text = AppStrings.get(R.string.scr_onboarding_f47c8b, "跟随系统壁纸生成莫奈配色"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ThemeSeedMode.TIME -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(state.currentTimeSeed.color)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            CircleShape
                                        )
                                )
                                Column {
                                    Text(
                                        text = "${state.currentTimePeriod.name}（${state.currentTimeSeed.name}）",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = AppStrings.get(R.string.scr_onboarding_b72a50, "当前时段 ${state.currentTimePeriod.range}", state.currentTimePeriod.range),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            TextButton(onClick = { viewModel.shuffleTimeSeed() }) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(AppStrings.get(R.string.scr_onboarding_b3fa60, "换一色"))
                            }
                        }
                    }
                    ThemeSeedMode.FIXED -> {
                        var showColorPicker by remember { mutableStateOf(false) }
                        val isCustomSelected = TimePalette.fixedPresets
                            .none { it.second.equals(theme.fixedSeedHex, ignoreCase = true) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TimePalette.fixedPresets.forEach { (name, hex) ->
                                val selected = theme.fixedSeedHex.equals(hex, ignoreCase = true)
                                val swatchColor = parseHexColor(hex)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { viewModel.setFixedSeedHex(hex) }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            CustomColorSwatchButton(
                                currentHex = theme.fixedSeedHex,
                                isCustomSelected = isCustomSelected,
                                size = 36.dp,
                                onClick = { showColorPicker = true }
                            )
                        }

                        if (showColorPicker) {
                            CustomColorPickerDialog(
                                initialHex = theme.fixedSeedHex,
                                onDismiss = { showColorPicker = false },
                                onConfirm = { pickedHex ->
                                    viewModel.setFixedSeedHex(pickedHex)
                                    showColorPicker = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Quick Dark / Light mode toggle
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = AppStrings.get(R.string.scr_onboarding_3d64d7, "明暗外观"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { viewModel.toggleQuickDarkMode() }) {
                        Icon(
                            imageVector = if (theme.darkMode == DarkModePreference.DARK) {
                                Icons.Rounded.LightMode
                            } else {
                                Icons.Rounded.DarkMode
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (theme.darkMode == DarkModePreference.DARK) AppStrings.get(R.string.scr_onboarding_8dcac5, "切到浅色") else AppStrings.get(R.string.scr_onboarding_fbbab9, "切到深色"))
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DarkModePreference.entries.forEach { pref ->
                        val icon = when (pref) {
                            DarkModePreference.SYSTEM -> Icons.Rounded.BrightnessAuto
                            DarkModePreference.DARK -> Icons.Rounded.DarkMode
                            DarkModePreference.LIGHT -> Icons.Rounded.LightMode
                        }
                        FilterChip(
                            selected = theme.darkMode == pref,
                            onClick = { viewModel.setDarkMode(pref) },
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(pref.label) }
                        )
                    }
                }
            }
        }

        // Ready summary card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = AppStrings.get(R.string.scr_onboarding_f2eaea, "一切就绪"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                SummaryKeyValue(AppStrings.get(R.string.ui_app_dab0ef, "目标客户端"), state.selectedTarget.displayName)
                SummaryKeyValue(AppStrings.get(R.string.scr_onboarding_23dc5a, "权限层级"), state.helperStatus.mode.label)
                SummaryKeyValue(
                    AppStrings.get(R.string.scr_onboarding_3ff837, "初始主题"),
                    AppStrings.get(R.string.scr_onboarding_40e252, "${theme.seedMode.label}取色，${theme.darkMode.label}", theme.seedMode.label, theme.darkMode.label)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SummaryKeyValue(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

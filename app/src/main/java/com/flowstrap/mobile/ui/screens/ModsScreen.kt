package com.flowstrap.mobile.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.LinearProgressIndicator
import com.flowstrap.mobile.ui.rememberFilePicker
import com.flowstrap.mobile.ui.rememberRepackExportPicker
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.CatalogMod
import com.flowstrap.mobile.domain.model.CursorStyle
import com.flowstrap.mobile.domain.model.FontOption
import com.flowstrap.mobile.domain.model.FontScope
import com.flowstrap.mobile.domain.model.ModDownloadStage
import com.flowstrap.mobile.domain.model.ModDownloadState
import com.flowstrap.mobile.domain.model.ModRepackStage
import com.flowstrap.mobile.domain.model.ModRepackState
import com.flowstrap.mobile.domain.model.RepackUninstallMode
import com.flowstrap.mobile.domain.model.SoundPreset
import com.flowstrap.mobile.domain.model.formatFpsCapLabel
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.EmptyStateCard
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import com.flowstrap.mobile.ui.components.PrivilegeBanner
import com.flowstrap.mobile.ui.components.StatusPill
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModsScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val layoutTier = LocalAdaptiveLayoutTier.current
    val horizontalPadding = if (layoutTier.preferTwoColumns) 24.dp else 16.dp
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("全部") }

    val pickPack = rememberFilePicker(viewModel::importLocalModArchive)
    val pickFont = rememberFilePicker(viewModel::importFont)
    val repack = state.modRepackState
    val pickExportDest = rememberRepackExportPicker(
        fileNameProvider = {
            val isSplit = repack.stagedSplitCount > 1
            val ext = if (isSplit) "apks" else "apk"
            val outTarget = if (repack.coexistRepackEnabled) state.selectedTarget.coexistTarget else state.selectedTarget
            "Flowstrap-${outTarget.shortName}-modded.$ext"
        },
        mimeTypeProvider = {
            if (repack.stagedSplitCount > 1) "application/octet-stream"
            else "application/vnd.android.package-archive"
        },
        onSelection = viewModel::exportRepackedPackage
    )
    var confirmAction by rememberSaveable { mutableStateOf<String?>(null) } // "apply" | "apply_direct" | "export" | "restore" | "uninstall"
    var riskAcknowledgedSession by rememberSaveable { mutableStateOf(false) }
    var dialogRiskChecked by rememberSaveable { mutableStateOf(false) }
    val canSilentUninstall = state.helperStatus.mode.canUnlockRefreshRate
    var selectedUninstallMode by remember {
        mutableStateOf(if (canSilentUninstall) RepackUninstallMode.AUTO_SILENT else RepackUninstallMode.SYSTEM_PROMPT)
    }
    LaunchedEffect(canSilentUninstall) {
        if (!canSilentUninstall && selectedUninstallMode == RepackUninstallMode.AUTO_SILENT) {
            selectedUninstallMode = RepackUninstallMode.SYSTEM_PROMPT
        }
    }
    val selectFont: (FontOption) -> Unit = { if (it == FontOption.LOCAL_CUSTOM) pickFont() else viewModel.selectFontOption(it) }
    LaunchedEffect(Unit) {
        if (state.catalogMods.isEmpty() && !state.catalogLoading) viewModel.refreshCatalog()
    }
    val categories = remember(state.catalogMods) {
        listOf("全部") + state.catalogMods.map { it.category }.distinct()
    }
    val filteredCatalog = remember(state.catalogMods, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        state.catalogMods.filter { mod ->
            val matchesCat = selectedCategory == "全部" || mod.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                mod.name.contains(q, ignoreCase = true) ||
                mod.author.contains(q, ignoreCase = true) ||
                mod.summary.contains(q, ignoreCase = true) ||
                mod.category.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Root mount OR Non-Root APK Repack Card
        item(key = "root_banner") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!state.helperStatus.mode.canApplyMods) {
                    NonRootRepackCard(
                        state = state,
                        repack = repack,
                        onOpenHelper = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) },
                        onApply = {
                            if (!repack.coexistRepackEnabled && !repack.installedUsesFlowstrapSignature && state.selectedAppInfo?.installed == true) {
                                dialogRiskChecked = false
                                confirmAction = "apply"
                            } else if (!riskAcknowledgedSession) {
                                dialogRiskChecked = false
                                confirmAction = "apply_direct"
                            } else {
                                viewModel.applyModsToRoblox(RepackUninstallMode.SYSTEM_PROMPT)
                            }
                        },
                        onExport = {
                            if (!riskAcknowledgedSession) {
                                dialogRiskChecked = false
                                confirmAction = "export"
                            } else {
                                pickExportDest()
                            }
                        },
                        onRestore = {
                            if (repack.installedUsesFlowstrapSignature) {
                                confirmAction = "restore"
                            } else {
                                viewModel.restoreOriginalRobloxFiles(RepackUninstallMode.SYSTEM_PROMPT)
                            }
                        },
                        onUninstall = { confirmAction = "uninstall" },
                        onInstallStaged = { viewModel.commitStagedRepackInstall() },
                        onClearBackup = { viewModel.clearRepackBackup() },
                        onToggleExperimentalFps = { enable ->
                            if (enable) {
                                dialogRiskChecked = false
                                confirmAction = "enable_exp_fps"
                            } else {
                                viewModel.setExperimentalRepackFpsUnlock(false)
                            }
                        },
                        onToggleCoexist = { enable ->
                            viewModel.setCoexistRepack(enable)
                        }
                    )
                } else {
                    val provider = state.helperStatus.rootProvider ?: "Root"
                    PrivilegeBanner(
                        mode = state.helperStatus.mode,
                        title = "$provider 已就绪",
                        subtitle = "已启用 ${state.enabledModsCount} 个 Mod，${state.fontConfig.selectedFont.label}",
                        actionLabel = "权限",
                        onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { viewModel.applyModsToRoblox() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("立即应用到 Roblox")
                        }
                        FilledTonalButton(
                            onClick = { viewModel.restoreOriginalRobloxFiles() },
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("还原原始文件")
                        }
                    }
                }
            }
        }

        // 2. Active Mod / Preset Download Banner (always visible across tabs)
        state.modDownload?.let { dl ->
            item(key = "active_mod_download") {
                ActiveModDownloadBanner(download = dl)
            }
        }

        // 3. Top Segmented Button
        item(key = "mods_tabs") {
            val tabs = listOf("发现社区", "已安装与字体")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                tabs.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                        label = { Text(label) }
                    )
                }
            }
        }

        if (selectedTab == 0) {
            // --- Tab 0: 发现社区 ---
            item(key = "catalog_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("搜索 Mod 或作者") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清除搜索"
                                    )
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories, key = { it }) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }
            }

            if (state.catalogLoading) {
                item(key = "catalog_loading") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (filteredCatalog.isEmpty()) {
                item(key = "catalog_empty") {
                    EmptyStateCard(
                        icon = Icons.Rounded.Extension,
                        title = if (state.catalogError != null) "加载失败" else "无匹配 Mod",
                        subtitle = state.catalogError ?: "可清除筛选，或切换标签导入本地压缩包",
                        actionLabel = if (state.catalogError != null) "重试" else "重置筛选",
                        onAction = {
                            if (state.catalogError != null) viewModel.refreshCatalog()
                            searchQuery = ""
                            selectedCategory = "全部"
                        }
                    )
                }
            } else if (layoutTier.preferTwoColumns) {
                items(
                    items = filteredCatalog.chunked(2),
                    key = { row -> row.joinToString("|") { it.id } }
                ) { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        row.forEach { mod ->
                            val activeForThis = state.modDownload?.takeIf { it.modId == mod.id }
                            CatalogModCard(
                                mod = mod,
                                downloadState = activeForThis,
                                anyDownloading = state.modDownload != null,
                                onDownload = { viewModel.downloadCatalogMod(mod.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (row.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(filteredCatalog, key = { it.id }) { mod ->
                    val activeForThis = state.modDownload?.takeIf { it.modId == mod.id }
                    CatalogModCard(
                        mod = mod,
                        downloadState = activeForThis,
                        anyDownloading = state.modDownload != null,
                        onDownload = { viewModel.downloadCatalogMod(mod.id) }
                    )
                }
            }
        } else if (layoutTier.preferTwoColumns) {
            item(key = "installed_and_fonts_two_col") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LocalModsSection(
                            state = state,
                            viewModel = viewModel,
                            onPickPack = pickPack
                        )
                        QuickCustomizeSection(
                            state = state,
                            viewModel = viewModel
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        GameFontsSection(
                            state = state,
                            viewModel = viewModel,
                            onSelectFont = selectFont
                        )
                    }
                }
            }
        } else {
            // --- Tab 1: 已安装与字体 ---
            item(key = "local_mods_section") {
                LocalModsSection(
                    state = state,
                    viewModel = viewModel,
                    onPickPack = pickPack
                )
            }

            item(key = "quick_customize") {
                QuickCustomizeSection(
                    state = state,
                    viewModel = viewModel
                )
            }

            item(key = "game_fonts") {
                GameFontsSection(
                    state = state,
                    viewModel = viewModel,
                    onSelectFont = selectFont
                )
            }
        }
    }

    confirmAction?.let { action ->
        val requiresRiskCheck = action in setOf("apply", "apply_direct", "export", "enable_exp_fps")
        val showUninstallModes = action in setOf("apply", "restore", "uninstall")
        val title = when (action) {
            "restore" -> "还原官方原版？"
            "uninstall" -> "选择卸载方式"
            "export" -> "导出前风险确认"
            "apply_direct" -> "重打包风险确认"
            "enable_exp_fps" -> "开启实验性 FPS 解除？"
            else -> "首次切换为本地签名"
        }
        val notice = when (action) {
            "restore" -> "还原原版前需卸载当前自签名版（会清除本地登录状态）。"
            "uninstall" -> "请选择如何卸载当前 ${state.selectedTarget.shortName}："
            "export" -> if (repack.experimentalFpsUnlockEnabled) {
                "当前已开启实验性 FPS 注入（DEX + 清单修改），导出安装包存在极大封号风险，请先确认。"
            } else {
                "即将生成并导出使用本地密钥重签名的 Roblox 安装包，请先确认已知晓风险。"
            }
            "apply_direct" -> when {
                repack.coexistRepackEnabled && repack.experimentalFpsUnlockEnabled ->
                    "即将生成独立共存版（${state.selectedTarget.coexistAppLabel}）并注入实验性 FPS 解锁，无需卸载原版，但存在极大封号风险，请先确认。"
                repack.coexistRepackEnabled ->
                    "即将生成独立共存版（${state.selectedTarget.coexistAppLabel}），可与原版或其他启动器并存、无需卸载原版，请先确认已知晓风险。"
                repack.experimentalFpsUnlockEnabled ->
                    "当前已开启实验性 FPS 注入（DEX + 清单修改），覆盖安装存在极大封号风险，请先确认。"
                else ->
                    "即将使用本地密钥重签名并覆盖安装 Roblox（不丢失登录态），请先确认已知晓风险。"
            }
            "enable_exp_fps" -> "此功能仅用于用户自行测试：重打包时会向 Roblox 的 base.apk 注入额外 DEX（classesN.dex）并修改 AndroidManifest.xml，用于启动时改写 GlobalBasicSettings_13.xml 的 FramerateCap。"
            else -> "首次应用需卸载官方原版并重装本地签名版（会清除登录态）。后续增删 Mod 或换字体可直接覆盖更新、不丢登录。\n\n" +
                if (repack.experimentalFpsUnlockEnabled) {
                    "当前已开启实验性 FPS 注入（DEX + 清单修改），存在极大封号风险；使用期间无法通过 Play 商店直接增量更新。"
                } else {
                    "当前仅替换资源（Mod / 字体 / 音效 / 光标），不会解锁游戏内 FPS；使用期间无法通过 Play 商店直接增量更新，部分设备可能无法使用 Google 快捷登录。"
                }
        }
        val confirmText = when (action) {
            "restore" -> "继续还原"
            "uninstall" -> "开始卸载"
            "export" -> "知晓并导出"
            "apply_direct" -> "知晓并安装"
            "enable_exp_fps" -> "确认开启实验功能"
            else -> "知晓并打包"
        }
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(title) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = notice,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (requiresRiskCheck) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = if (action == "enable_exp_fps" || repack.experimentalFpsUnlockEnabled) "极高封号风险警告" else "封号与免责说明",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (action == "enable_exp_fps" || repack.experimentalFpsUnlockEnabled) {
                                            "注入额外 DEX 并修改 AndroidManifest.xml 属于客户端代码与清单篡改，极易触发 Roblox / Hyperion 反作弊检测，存在极高的账号永久封禁、设备受限或启动闪退风险，且随游戏更新随时可能失效。仅建议用小号自行测试，Flowstrap 不承担任何责任，全部后果由你本人承担。"
                                        } else {
                                            "重打包并更改 Roblox 安装包签名属于第三方修改行为，可能违反 Roblox 服务条款并触发反作弊或完整性检测，存在账号受限、临时或永久封禁等风险。Flowstrap 仅在设备本地提供文件处理，不对任何封号、数据丢失或无法更新承担责任，继续使用即代表你知情并自行承担全部后果。"
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = { dialogRiskChecked = !dialogRiskChecked },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Checkbox(
                                    checked = dialogRiskChecked,
                                    onCheckedChange = { dialogRiskChecked = it }
                                )
                                Text(
                                    text = if (action == "enable_exp_fps" || repack.experimentalFpsUnlockEnabled) {
                                        "我已知晓注入 DEX/修改清单存在极大封号风险，仅自愿自行测试并承担全部后果"
                                    } else {
                                        "我已知晓上述封号及使用风险，愿意自行承担全部后果"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    if (showUninstallModes) {
                        Text(
                            text = "卸载方式",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        RepackUninstallMode.entries.forEach { mode ->
                            val enabled = mode != RepackUninstallMode.AUTO_SILENT || canSilentUninstall
                            val selected = selectedUninstallMode == mode
                            Surface(
                                onClick = { if (enabled) selectedUninstallMode = mode },
                                enabled = enabled,
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        onClick = { if (enabled) selectedUninstallMode = mode },
                                        enabled = enabled
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (mode == RepackUninstallMode.AUTO_SILENT && !canSilentUninstall) {
                                                "${mode.label}（需先连接 Shizuku / ADB）"
                                            } else {
                                                mode.label
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = if (enabled) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            }
                                        )
                                        Text(
                                            text = mode.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !requiresRiskCheck || dialogRiskChecked,
                    onClick = {
                        val chosen = selectedUninstallMode
                        if (requiresRiskCheck) {
                            riskAcknowledgedSession = true
                        }
                        confirmAction = null
                        when (action) {
                            "enable_exp_fps" -> viewModel.setExperimentalRepackFpsUnlock(true)
                            "export" -> pickExportDest()
                            "apply_direct" -> viewModel.applyModsToRoblox(RepackUninstallMode.SYSTEM_PROMPT)
                            "restore" -> viewModel.restoreOriginalRobloxFiles(chosen)
                            "uninstall" -> viewModel.triggerRepackUninstall(chosen)
                            else -> viewModel.applyModsToRoblox(chosen)
                        }
                    }
                ) {
                    Text(confirmText)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) {
                    Text("取消")
                }
            }
        )
    }
}

private fun formatTransferBytes(downloaded: Long, total: Long): String {
    fun fmt(bytes: Long): String = when {
        bytes < 1024L -> "${bytes} B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    }
    return when {
        total > 0L -> "${fmt(downloaded)} / ${fmt(total)}"
        downloaded > 0L -> fmt(downloaded)
        else -> ""
    }
}

@Composable
private fun ActiveModDownloadBanner(download: ModDownloadState) {
    val pct = download.progress?.let { (it.coerceIn(0f, 1f) * 100).toInt() }
    val transferText = formatTransferBytes(download.downloadedBytes, download.totalBytes)
    val detailText = buildString {
        append(download.stage.label)
        if (download.stage == ModDownloadStage.DOWNLOADING && transferText.isNotEmpty()) {
            append(" ")
            append(transferText)
        }
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.4.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = download.modName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
                StatusPill(
                    text = pct?.let { "$it%" } ?: download.stage.label,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
            if (download.progress != null && download.stage == ModDownloadStage.DOWNLOADING) {
                LinearProgressIndicator(
                    progress = { download.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}

@Composable
private fun LocalModsSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    onPickPack: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExpressiveSectionHeader(
            title = "本地 Mod 包",
            subtitle = "已启用 ${state.enabledModsCount} / ${state.localMods.size}",
            trailing = {
                FilledTonalButton(
                    onClick = onPickPack,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("导入压缩包")
                }
            }
        )

        if (state.localMods.isEmpty()) {
            EmptyStateCard(
                icon = Icons.Rounded.Extension,
                title = "暂无本地 Mod",
                subtitle = "可从社区下载，或导入本地 .zip / .7z 包",
                actionLabel = "选择压缩包",
                onAction = onPickPack
            )
        } else {
            ExpressiveListGroup(
                items = state.localMods.map { mod ->
                    { shape ->
                        val sizeLabel = String.format(Locale.US, "%.1f MB", mod.sizeMb)
                        val meta = buildString {
                            append("${mod.author} / ${mod.version} / $sizeLabel")
                            if (mod.hasConflict && !mod.conflictHint.isNullOrBlank()) {
                                append("\n冲突提示：${mod.conflictHint}")
                            }
                        }
                        ExpressiveListItem(
                            title = mod.name,
                            subtitle = meta,
                            shape = shape,
                            trailing = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Switch(
                                        checked = mod.enabled,
                                        onCheckedChange = { enabled ->
                                            viewModel.toggleLocalMod(mod.id, enabled)
                                        }
                                    )
                                    IconButton(
                                        onClick = { viewModel.removeLocalMod(mod.id) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除 Mod",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        )
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickCustomizeSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpressiveSectionHeader(title = "音效与光标")

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "音效预设",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SoundPreset.entries.forEach { preset ->
                        val selected = state.soundPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectSoundPreset(preset) },
                            label = { Text(preset.label) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mouse,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "光标样式",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CursorStyle.entries.forEach { style ->
                        val selected = state.cursorStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectCursorStyle(style) },
                            label = { Text(style.label) },
                            leadingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GameFontsSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    onSelectFont: (FontOption) -> Unit
) {
    val selectedFont = state.fontConfig.selectedFont
    val previewFamily = when (selectedFont) {
        FontOption.JETBRAINS_MONO -> FontFamily.Monospace
        FontOption.INTER, FontOption.NOTO_SANS_SC -> FontFamily.SansSerif
        FontOption.DEFAULT, FontOption.LOCAL_CUSTOM -> FontFamily.Default
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveSectionHeader(title = "游戏字体")

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            FontScope.entries.forEachIndexed { index, scope ->
                SegmentedButton(
                    selected = state.fontConfig.scope == scope,
                    onClick = { viewModel.selectFontScope(scope) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = FontScope.entries.size
                    ),
                    label = { Text(scope.label) }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FontDownload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = selectedFont.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    StatusPill(
                        text = state.fontConfig.scope.label,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }

                Text(
                    text = selectedFont.previewSample,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = previewFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )

                state.fontConfig.customFontName?.let { fileName ->
                    Text(
                        text = "本地字体文件：$fileName",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        ExpressiveListGroup(
            items = FontOption.entries.map { option ->
                { shape ->
                    val isSelected = selectedFont == option
                    ExpressiveListItem(
                        title = option.label,
                        subtitle = option.previewSample,
                        shape = shape,
                        leading = {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectFont(option) }
                            )
                        },
                        onClick = { onSelectFont(option) }
                    )
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogModCard(
    mod: CatalogMod,
    downloadState: ModDownloadState?,
    anyDownloading: Boolean,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sizeLabel = String.format(Locale.US, "%.1f MB", mod.sizeMb)
    val isDownloadingThis = downloadState != null
    val pct = downloadState?.progress?.let { (it.coerceIn(0f, 1f) * 100).toInt() }
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isDownloadingThis) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = mod.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${mod.author} / ${mod.version}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                when {
                    isDownloadingThis -> {
                        FilledTonalButton(
                            onClick = {},
                            enabled = false,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(15.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (downloadState!!.stage) {
                                    ModDownloadStage.DOWNLOADING -> pct?.let { "$it%" } ?: "下载中"
                                    ModDownloadStage.VERIFYING -> "校验中"
                                    ModDownloadStage.EXTRACTING -> "安装中"
                                }
                            )
                        }
                    }
                    mod.hasUpdate -> {
                        Button(
                            onClick = onDownload,
                            enabled = !anyDownloading,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Update,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("更新")
                        }
                    }
                    mod.installed -> {
                        FilledTonalButton(
                            onClick = {},
                            enabled = false,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("已安装")
                        }
                    }
                    else -> {
                        FilledTonalButton(
                            onClick = onDownload,
                            enabled = !anyDownloading,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("下载")
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isDownloadingThis,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                downloadState?.let { dl ->
                    val transfer = formatTransferBytes(dl.downloadedBytes, dl.totalBytes)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (dl.stage == ModDownloadStage.DOWNLOADING && transfer.isNotEmpty()) {
                                    "${dl.stage.label} $transfer"
                                } else {
                                    "${dl.stage.label}…"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (pct != null && dl.stage == ModDownloadStage.DOWNLOADING) {
                                Text(
                                    text = "$pct%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        if (dl.progress != null && dl.stage == ModDownloadStage.DOWNLOADING) {
                            LinearProgressIndicator(
                                progress = { dl.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                strokeCap = StrokeCap.Round
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }

            Text(
                text = mod.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (mod.hasUpdate) {
                    StatusPill(
                        text = "有可用更新",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        dotColor = MaterialTheme.colorScheme.tertiary
                    )
                }
                StatusPill(
                    text = mod.source,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                StatusPill(
                    text = mod.category,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPill(
                    text = sizeLabel,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (mod.downloads != "—") {
                    StatusPill(
                        text = "${mod.downloads} 下载",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NonRootRepackCard(
    state: FlowstrapUiState,
    repack: ModRepackState,
    onOpenHelper: () -> Unit,
    onApply: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onUninstall: () -> Unit,
    onInstallStaged: () -> Unit,
    onClearBackup: () -> Unit,
    onToggleExperimentalFps: (Boolean) -> Unit,
    onToggleCoexist: (Boolean) -> Unit
) {
    val sourceInstalled = state.installedApps.firstOrNull { it.target == state.selectedTarget.sourceTarget }?.installed == true
    val installed = state.selectedAppInfo?.installed == true || sourceInstalled
    val backupSizeMb = repack.backupSizeBytes / (1024.0 * 1024.0)
    val sigPillText = when {
        repack.coexistRepackEnabled && repack.installedUsesFlowstrapSignature -> "共存版已安装"
        repack.coexistRepackEnabled -> "共存模式"
        repack.installedUsesFlowstrapSignature -> "本地签名"
        installed -> "官方原版"
        repack.hasPristineBackup -> "已有备份"
        else -> "未安装"
    }
    val sigContainer = when {
        repack.installedUsesFlowstrapSignature -> MaterialTheme.colorScheme.primaryContainer
        installed -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val sigContent = when {
        repack.installedUsesFlowstrapSignature -> MaterialTheme.colorScheme.onPrimaryContainer
        installed -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val targetFps = state.engineDraft.fpsCap
    val fpsLabel = if (targetFps == 0) "未设置" else formatFpsCapLabel(targetFps)
    val needsFpsRepack = repack.needsRepackForFps(targetFps)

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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "免 Root 重打包",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(
                            text = sigPillText,
                            containerColor = sigContainer,
                            contentColor = sigContent
                        )
                        if (repack.installedUsesFlowstrapSignature && repack.bakedFpsCap != null) {
                            StatusPill(
                                text = "已打包 ${formatFpsCapLabel(repack.bakedFpsCap)}",
                                containerColor = if (needsFpsRepack) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                contentColor = if (needsFpsRepack) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        if (repack.hasPristineBackup) {
                            StatusPill(
                                text = String.format(Locale.US, "备份 %.0f MB", backupSizeMb),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        repack.preferredInstallerName?.let { installerName ->
                            StatusPill(
                                text = "安装器：$installerName",
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                TextButton(onClick = onOpenHelper) {
                    Text("配置 Root")
                }
            }

            Text(
                text = if (repack.experimentalFpsUnlockEnabled) {
                    "已启用 ${state.enabledModsCount} 个 Mod，${state.fontConfig.selectedFont.label}（已开启 FPS 注入，目标 $fpsLabel）"
                } else {
                    "已启用 ${state.enabledModsCount} 个 Mod，${state.fontConfig.selectedFont.label}（仅替换资源）"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "共存版重打包",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "改写包名为 ${state.selectedTarget.coexistTarget.packageName}，可与原版或 Void 并存，无需卸载原版",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = repack.coexistRepackEnabled,
                        enabled = !state.busy && !repack.isBusy && !state.selectedTarget.isCoexist,
                        onCheckedChange = onToggleCoexist
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(
                    alpha = if (repack.experimentalFpsUnlockEnabled) 1f else 0.72f
                ),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "实验性：免 Root 解除帧率上限",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(
                                    text = "极大封号风险",
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            }
                            Text(
                                text = when {
                                    needsFpsRepack ->
                                        "已安装版本固定为 ${formatFpsCapLabel(repack.bakedFpsCap!!)}，点击「打包并安装」更新为 $fpsLabel"
                                    targetFps > 0 ->
                                        "打包时注入 DEX 与清单，启动后改写 FramerateCap（当前目标 $fpsLabel）"
                                    else ->
                                        "打包时注入 DEX 与清单，需先在「引擎」页设置大于 0 的目标帧率"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = repack.experimentalFpsUnlockEnabled,
                            enabled = !state.busy && !repack.isBusy,
                            onCheckedChange = onToggleExperimentalFps
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(15.dp)
                        )
                        Text(
                            text = "注意：无论是否开启实验功能，免 Root 重打包均会更改 Roblox 签名并可能违反服务条款；开启 FPS 注入会篡改代码与清单，存在极高封号风险，后果需自行承担。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = repack.isBusy,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = repack.detail.ifBlank { "正在处理…" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (repack.progress != null) {
                        LinearProgressIndicator(
                            progress = { repack.progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = repack.hasStagedInstall && (repack.stage == ModRepackStage.AWAITING_UNINSTALL || repack.stage == ModRepackStage.READY_TO_INSTALL),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (repack.stage == ModRepackStage.READY_TO_INSTALL) {
                                when {
                                    repack.stagedIsRestore -> "旧版已卸载，点击装回原版 Roblox"
                                    repack.installedUsesFlowstrapSignature -> "重打包版本已就绪，点击覆盖安装"
                                    else -> "旧版已卸载，点击安装重打包版本"
                                }
                            } else {
                                if (repack.stagedIsRestore) "原版安装包已就绪，请先卸载当前自签名版" else "重打包已完成，请先卸载原版 Roblox 后安装"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (repack.stage == ModRepackStage.AWAITING_UNINSTALL) {
                                FilledTonalButton(
                                    onClick = onUninstall,
                                    enabled = !state.busy && !repack.isBusy,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("卸载旧版")
                                }
                            }
                            Button(
                                onClick = onInstallStaged,
                                enabled = !state.busy && !repack.isBusy,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.InstallMobile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("立即安装")
                            }
                        }
                    }
                }
            }

            if (!repack.isBusy && repack.stage == ModRepackStage.FAILED && repack.detail.isNotBlank()) {
                Text(
                    text = repack.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onApply,
                    enabled = !state.busy && !repack.isBusy && (installed || repack.hasPristineBackup),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("打包并安装")
                }
                FilledTonalButton(
                    onClick = onExport,
                    enabled = !state.busy && !repack.isBusy && (installed || repack.hasPristineBackup),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("导出安装包")
                }
            }

            if (repack.hasPristineBackup || repack.installedUsesFlowstrapSignature) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (repack.hasPristineBackup) {
                        if (!repack.coexistRepackEnabled) {
                            FilledTonalButton(
                                onClick = onRestore,
                                enabled = !state.busy && !repack.isBusy,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Restore,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("还原原版")
                            }
                        }
                        TextButton(
                            onClick = onClearBackup,
                            enabled = !state.busy && !repack.isBusy
                        ) {
                            Text("清理备份")
                        }
                    }
                }
            }
        }
    }
}

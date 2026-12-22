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
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.Button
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.LinearProgressIndicator
import com.flowstrap.mobile.ui.rememberFilePicker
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
import com.flowstrap.mobile.domain.model.SoundPreset
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.EmptyStateCard
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf("全部") }

    val pickPack = rememberFilePicker(viewModel::importLocalModArchive)
    val pickFont = rememberFilePicker(viewModel::importFont)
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
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Root status PrivilegeBanner + Root action buttons
        item(key = "root_banner") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!state.helperStatus.mode.canApplyMods) {
                    PrivilegeBanner(
                        mode = state.helperStatus.mode,
                        title = "应用 Mods 与字体需要 Root 权限",
                        subtitle = "你现在就可以自由下载、导入并管理本地 Mod 包与字体预设；将资源实际写入 Roblox 客户端需授权 Root（Magisk / KernelSU / APatch）。",
                        actionLabel = "配置 Root",
                        onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                    )
                } else {
                    val provider = state.helperStatus.rootProvider ?: "Root"
                    PrivilegeBanner(
                        mode = state.helperStatus.mode,
                        title = "$provider 已授权 · 仅替换独立资源文件",
                        subtitle = "当前已启用 ${state.enabledModsCount} 个 Mod 包，字体：${state.fontConfig.selectedFont.label}。",
                        actionLabel = "权限详情",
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
                        placeholder = { Text("搜索社区 Mod、作者或分类...") },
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
                        title = if (state.catalogError != null) "无法加载社区清单" else "没有找到匹配的社区 Mod",
                        subtitle = state.catalogError ?: "可以清除筛选条件，或切换到「已安装与字体」导入本地资源包。",
                        actionLabel = if (state.catalogError != null) "重试" else "重置筛选",
                        onAction = {
                            if (state.catalogError != null) viewModel.refreshCatalog()
                            searchQuery = ""
                            selectedCategory = "全部"
                        }
                    )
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
        } else {
            // --- Tab 1: 已安装与字体 ---
            // Local Mod Packs
            item(key = "local_mods_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveSectionHeader(
                        title = "本地 Mod 包",
                        subtitle = "已启用 ${state.enabledModsCount} / ${state.localMods.size}",
                        trailing = {
                            FilledTonalButton(
                                onClick = pickPack,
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
                            title = "暂未安装本地 Mod",
                            subtitle = "可从「发现社区」下载精选资源包，或直接导入本地 .zip / .7z Mod 包。",
                            actionLabel = "选择压缩包",
                            onAction = pickPack
                        )
                    } else {
                        ExpressiveListGroup(
                            items = state.localMods.map { mod ->
                                { shape ->
                                    val sizeLabel = String.format(Locale.US, "%.1f MB", mod.sizeMb)
                                    val meta = buildString {
                                        append("${mod.author} · ${mod.version} · $sizeLabel")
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

            // Quick Customize (Sound Preset + Cursor Style)
            item(key = "quick_customize") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ExpressiveSectionHeader(
                            title = "快捷自定义",
                            subtitle = "一键替换经典音效与指针外观"
                        )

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

            // Game Fonts section
            item(key = "game_fonts") {
                val selectedFont = state.fontConfig.selectedFont
                val previewFamily = when (selectedFont) {
                    FontOption.JETBRAINS_MONO -> FontFamily.Monospace
                    FontOption.INTER, FontOption.NOTO_SANS_SC -> FontFamily.SansSerif
                    FontOption.DEFAULT, FontOption.LOCAL_CUSTOM -> FontFamily.Default
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExpressiveSectionHeader(
                        title = "游戏字体",
                        subtitle = "选择字库与生效范围，下方提供实时排版预览"
                    )

                    // Scope segmented selector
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

                    // Live Font Preview Card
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

                    // FontOption list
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
                                            onClick = { selectFont(option) }
                                        )
                                    },
                                    onClick = { selectFont(option) }
                                )
                            }
                        }
                    )
                }
            }
        }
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
            append(" · ")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogModCard(
    mod: CatalogMod,
    downloadState: ModDownloadState?,
    anyDownloading: Boolean,
    onDownload: () -> Unit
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
        modifier = Modifier.fillMaxWidth()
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
                        text = "${mod.author} · ${mod.version}",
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
                                    "${dl.stage.label} · $transfer"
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

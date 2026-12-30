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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.FastFlagEntry
import com.flowstrap.mobile.domain.model.FlagCategory
import com.flowstrap.mobile.ui.rememberJsonPicker
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.EmptyStateCard
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import com.flowstrap.mobile.ui.components.PrivilegeBanner
import com.flowstrap.mobile.ui.components.StatusPill
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FastFlagsScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val layoutTier = LocalAdaptiveLayoutTier.current
    val horizontalPadding = if (layoutTier.preferTwoColumns) 24.dp else 16.dp
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf(FlagCategory.ALL) }
    var showQuickAdd by rememberSaveable { mutableStateOf(false) }
    var quickAddKey by rememberSaveable { mutableStateOf("") }
    var quickAddValue by rememberSaveable { mutableStateOf("") }
    var quickAddCategory by rememberSaveable { mutableStateOf(FlagCategory.CUSTOM) }
    var editingFlag by remember { mutableStateOf<FastFlagEntry?>(null) }

    val documents = rememberJsonPicker(viewModel, backup = false)
    val activeFlags = state.activeFlags
    val filteredFlags = remember(activeFlags, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        activeFlags.filter { entry ->
            val matchesCategory = selectedCategory == FlagCategory.ALL || entry.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                entry.key.contains(q, ignoreCase = true) ||
                entry.value.contains(q, ignoreCase = true) ||
                entry.note.contains(q, ignoreCase = true)
            matchesCategory && matchesQuery
        }
    }

    val syncPath = state.helperStatus.lastSyncedPath ?: "/data/local/tmp/ClientAppSettings.json"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Sync status PrivilegeBanner
        item(key = "sync_banner") {
            if (state.helperStatus.mode.canSyncFlags) {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = AppStrings.get(R.string.scr_fastflags_104842, "同步已就绪"),
                    subtitle = AppStrings.get(R.string.scr_fastflags_90adca, "写入 $syncPath", syncPath),
                    actionLabel = AppStrings.get(R.string.scr_fastflags_62e951, "状态"),
                    onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                )
            } else {
                PrivilegeBanner(
                    mode = state.helperStatus.mode,
                    title = AppStrings.get(R.string.scr_fastflags_884241, "未连接助手"),
                    subtitle = AppStrings.get(R.string.scr_engine_5f904b, "需 Shizuku、ADB 或 Root"),
                    actionLabel = AppStrings.get(R.string.scr_fastflags_d7d7ce, "配置"),
                    onAction = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                )
            }
        }

        // 2. Profile Switcher + Action Bar
        item(key = "profiles_and_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveSectionHeader(
                    title = AppStrings.get(R.string.scr_fastflags_851c4e, "配置方案"),
                    subtitle = AppStrings.get(R.string.scr_fastflags_275006, "${activeFlags.size} 项", activeFlags.size)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.profilesDraft, key = { it.id }) { profile ->
                        val selected = profile.id == state.activeProfileId
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectFlagProfile(profile.id) },
                            label = {
                                Text(
                                    text = "${profile.name} (${profile.flags.size})",
                                    maxLines = 1
                                )
                            },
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
                if (layoutTier.preferHorizontalRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.openSheet(ActiveSheet.JSON_EDITOR) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(AppStrings.get(R.string.scr_fastflags_ab0b1e, "JSON 编辑"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = documents.open,
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(AppStrings.get(R.string.scr_fastflags_d2045d, "导入 JSON"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = documents.save,
                            enabled = !state.busy,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(AppStrings.get(R.string.scr_fastflags_79b750, "导出合并设置"), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearActiveProfileFlags() },
                            enabled = activeFlags.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(AppStrings.get(R.string.ui_app_84fcd7, "清空"), maxLines = 1)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.openSheet(ActiveSheet.JSON_EDITOR) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Code,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(AppStrings.get(R.string.scr_fastflags_ab0b1e, "JSON 编辑"))
                        }
                        OutlinedButton(
                            onClick = { viewModel.clearActiveProfileFlags() },
                            enabled = activeFlags.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(AppStrings.get(R.string.ui_app_84fcd7, "清空"))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = documents.open, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text(AppStrings.get(R.string.scr_fastflags_d2045d, "导入 JSON")) }
                        OutlinedButton(onClick = documents.save, enabled = !state.busy, modifier = Modifier.weight(1f)) { Text(AppStrings.get(R.string.scr_fastflags_79b750, "导出合并设置")) }
                    }
                }
            }
        }

        // 3. Beginner quick allowlist presets
        item(key = "quick_presets") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveSectionHeader(
                    title = AppStrings.get(R.string.scr_fastflags_1ab357, "快捷预设"),
                    subtitle = null
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FlowstrapViewModel.quickFlagPresets.forEach { preset ->
                        val enabled = activeFlags.any { it.key.equals(preset.key, ignoreCase = true) }
                        FilterChip(
                            selected = enabled,
                            onClick = { viewModel.toggleQuickFlagPreset(preset) },
                            label = { Text(preset.label) },
                            leadingIcon = if (enabled) {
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

        // 4. Search + Category FilterChips + Collapsible Quick Add
        item(key = "search_and_quick_add") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveSectionHeader(
                    title = AppStrings.get(R.string.scr_fastflags_d6d580, "Flag 列表"),
                    subtitle = if (filteredFlags.size == activeFlags.size) {
                        AppStrings.get(R.string.scr_fastflags_d9f3c2, "显示全部 ${activeFlags.size} 项", activeFlags.size)
                    } else {
                        AppStrings.get(R.string.scr_fastflags_eb182b, "筛选结果 ${filteredFlags.size} / ${activeFlags.size} 项", filteredFlags.size, activeFlags.size)
                    },
                    trailing = {
                        FilledTonalButton(
                            onClick = { showQuickAdd = !showQuickAdd },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                imageVector = if (showQuickAdd) Icons.Rounded.ExpandLess else Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (showQuickAdd) AppStrings.get(R.string.scr_fastflags_0ef507, "收起添加") else AppStrings.get(R.string.scr_fastflags_207d1a, "快速添加"))
                        }
                    }
                )

                AnimatedVisibility(
                    visible = showQuickAdd,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = AppStrings.get(R.string.scr_fastflags_fe22af, "快速添加 FastFlag"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (layoutTier.preferHorizontalRows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = quickAddKey,
                                        onValueChange = { quickAddKey = it },
                                        label = { Text(AppStrings.get(R.string.scr_fastflags_f0b357, "键名")) },
                                        placeholder = { Text("DFIntTaskSchedulerTargetFps") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.3f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    OutlinedTextField(
                                        value = quickAddValue,
                                        onValueChange = { quickAddValue = it },
                                        label = { Text(AppStrings.get(R.string.scr_fastflags_321b95, "值")) },
                                        placeholder = { Text("True / 120") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = quickAddKey,
                                    onValueChange = { quickAddKey = it },
                                    label = { Text(AppStrings.get(R.string.scr_fastflags_f0b357, "键名")) },
                                    placeholder = { Text("DFIntTaskSchedulerTargetFps") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                OutlinedTextField(
                                    value = quickAddValue,
                                    onValueChange = { quickAddValue = it },
                                    label = { Text(AppStrings.get(R.string.scr_fastflags_321b95, "值")) },
                                    placeholder = { Text("True / 120") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                FlagCategory.entries
                                    .filter { it != FlagCategory.ALL }
                                    .forEach { category ->
                                        FilterChip(
                                            selected = quickAddCategory == category,
                                            onClick = { quickAddCategory = category },
                                            label = { Text(category.label) }
                                        )
                                    }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Button(
                                    onClick = {
                                        if (viewModel.upsertFlag(quickAddKey, quickAddValue, quickAddCategory)) {
                                            quickAddKey = ""
                                            quickAddValue = ""
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(AppStrings.get(R.string.scr_fastflags_c0503c, "添加到方案"))
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(AppStrings.get(R.string.scr_fastflags_933026, "搜索 Flag")) },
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
                                    contentDescription = AppStrings.get(R.string.scr_fastflags_318ea1, "清除搜索")
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(FlagCategory.entries, key = { it.name }) { category ->
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(category.label) }
                        )
                    }
                }
            }
        }

        // 5. Flag List or EmptyStateCard
        if (filteredFlags.isEmpty()) {
            item(key = "empty_flags") {
                val isFiltered = searchQuery.isNotBlank() || selectedCategory != FlagCategory.ALL
                EmptyStateCard(
                    icon = Icons.Rounded.Flag,
                    title = if (isFiltered) AppStrings.get(R.string.scr_fastflags_79b78d, "无匹配项") else AppStrings.get(R.string.scr_fastflags_46c340, "暂无 FastFlags"),
                    subtitle = if (isFiltered) {
                        AppStrings.get(R.string.scr_fastflags_4a162b, "清除搜索词或切换分类")
                    } else {
                        AppStrings.get(R.string.scr_fastflags_63f33d, "开启上方预设或手动添加")
                    },
                    actionLabel = if (isFiltered) AppStrings.get(R.string.scr_fastflags_b63e28, "重置筛选") else AppStrings.get(R.string.scr_fastflags_207d1a, "快速添加"),
                    onAction = {
                        if (isFiltered) {
                            searchQuery = ""
                            selectedCategory = FlagCategory.ALL
                        } else {
                            showQuickAdd = true
                        }
                    }
                )
            }
        } else if (layoutTier.preferTwoColumns) {
            items(
                items = filteredFlags.chunked(2),
                key = { row -> row.joinToString("|") { it.key } }
            ) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    row.forEach { entry ->
                        FlagEntryCard(
                            entry = entry,
                            shape = RoundedCornerShape(22.dp),
                            onEdit = { editingFlag = entry },
                            onDelete = { viewModel.removeFlag(entry.key) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (row.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            itemsIndexed(
                items = filteredFlags,
                key = { _, item -> item.key }
            ) { index, entry ->
                FlagEntryCard(
                    entry = entry,
                    shape = groupedItemShape(index, filteredFlags.size),
                    onEdit = { editingFlag = entry },
                    onDelete = { viewModel.removeFlag(entry.key) }
                )
            }
        }
    }

    // Edit Dialog
    editingFlag?.let { target ->
        EditFlagDialog(
            entry = target,
            onDismiss = { editingFlag = null },
            onSave = { newValue, newCategory ->
                viewModel.upsertFlag(target.key, newValue, newCategory)
                editingFlag = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagEntryCard(
    entry: FastFlagEntry,
    shape: Shape,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = entry.key,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 4.dp, end = 8.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = AppStrings.get(R.string.scr_fastflags_e66e51, "编辑 Flag"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = AppStrings.get(R.string.scr_fastflags_e91d79, "删除 Flag"),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusPill(
                    text = entry.value,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (entry.allowlisted) {
                    StatusPill(
                        text = AppStrings.get(R.string.scr_fastflags_8f74cd, "白名单"),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        dotColor = MaterialTheme.colorScheme.primary
                    )
                } else {
                    StatusPill(
                        text = AppStrings.get(R.string.dom_clientsettings_9ef30e, "非白名单"),
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        dotColor = MaterialTheme.colorScheme.error
                    )
                }
                StatusPill(
                    text = entry.category.label,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (entry.note.isNotBlank()) {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditFlagDialog(
    entry: FastFlagEntry,
    onDismiss: () -> Unit,
    onSave: (String, FlagCategory) -> Unit
) {
    var valueText by remember(entry.key) { mutableStateOf(entry.value) }
    var category by remember(entry.key) { mutableStateOf(entry.category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = AppStrings.get(R.string.scr_fastflags_a1ac30, "编辑 FastFlag"),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = entry.key,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text(AppStrings.get(R.string.scr_fastflags_8509ad, "Flag 值")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FlagCategory.entries
                        .filter { it != FlagCategory.ALL }
                        .forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) }
                            )
                        }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(valueText, category) },
                enabled = valueText.isNotBlank()
            ) {
                Text(AppStrings.get(R.string.cmp_expressiveprimitives_fadf24, "保存"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get(R.string.cmp_colorpicker_4d0b46, "取消"))
            }
        }
    )
}

private fun groupedItemShape(index: Int, total: Int): Shape {
    if (total <= 1) return RoundedCornerShape(22.dp)
    return when (index) {
        0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
        total - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
        else -> RoundedCornerShape(6.dp)
    }
}

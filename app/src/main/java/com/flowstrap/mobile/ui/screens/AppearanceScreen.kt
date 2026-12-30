package com.flowstrap.mobile.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RestorePage
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.flowstrap.mobile.ui.rememberJsonPicker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.flowstrap.mobile.i18n.AppLanguage
import com.flowstrap.mobile.i18n.AppLocales
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.ContrastPreference
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.MonetPaletteStyle
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.ThemeSeedMode
import com.flowstrap.mobile.ui.ActiveSheet
import com.flowstrap.mobile.ui.FlowstrapUiState
import com.flowstrap.mobile.ui.FlowstrapViewModel
import com.flowstrap.mobile.ui.components.CustomColorPickerDialog
import com.flowstrap.mobile.ui.components.CustomColorSwatchButton
import com.flowstrap.mobile.ui.components.ExpressiveListGroup
import com.flowstrap.mobile.ui.components.ExpressiveListItem
import com.flowstrap.mobile.ui.components.ExpressiveSectionHeader
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import com.flowstrap.mobile.ui.components.MonetReleaseBanner
import com.flowstrap.mobile.ui.components.ReleaseNotesMarkdown
import com.flowstrap.mobile.ui.components.StatusPill
import com.flowstrap.mobile.ui.theme.TimePalette
import com.flowstrap.mobile.ui.theme.isWallpaperDynamicColorSupported
import com.flowstrap.mobile.ui.theme.parseHexColor
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

@Suppress("DEPRECATION")
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val layoutTier = LocalAdaptiveLayoutTier.current
    val horizontalPadding = if (layoutTier.preferTwoColumns) 24.dp else 16.dp
    val documents = rememberJsonPicker(viewModel, backup = true)
    val wallpaperSupported = isWallpaperDynamicColorSupported()
    var demoExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 104.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (layoutTier.preferTwoColumns) {
            item(key = "appearance_two_col") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        MonetColorSection(
                            state = state,
                            viewModel = viewModel,
                            wallpaperSupported = wallpaperSupported
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        DeviceAndPermissionsSection(state = state, viewModel = viewModel)
                        BackupAndDebugSection(
                            state = state,
                            viewModel = viewModel,
                            onExport = documents.save,
                            onImport = documents.open,
                            demoExpanded = demoExpanded,
                            onToggleDemoExpanded = { demoExpanded = !demoExpanded }
                        )
                    }
                }
            }
        } else {
            item(key = "monet_section") {
                MonetColorSection(
                    state = state,
                    viewModel = viewModel,
                    wallpaperSupported = wallpaperSupported
                )
            }

            item(key = "device_permissions") {
                DeviceAndPermissionsSection(state = state, viewModel = viewModel)
            }

            item(key = "backup_and_debug") {
                BackupAndDebugSection(
                    state = state,
                    viewModel = viewModel,
                    onExport = documents.save,
                    onImport = documents.open,
                    demoExpanded = demoExpanded,
                    onToggleDemoExpanded = { demoExpanded = !demoExpanded }
                )
            }
        }
        item(key = "about") {
            FilledTonalButton(
                onClick = { viewModel.navigateTo(MainDestination.ABOUT) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(AppStrings.get(R.string.scr_appearance_855c33, "关于 Flowstrap 和版本更新"))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MonetColorSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    wallpaperSupported: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_appearance_7fc214, "莫奈取色"))

                // 3-way ThemeSeedMode selector
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ThemeSeedMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.themeConfig.seedMode == mode,
                            onClick = { viewModel.setThemeSeedMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ThemeSeedMode.entries.size
                            ),
                            label = { Text(mode.label) }
                        )
                    }
                }

                // System Monet card (Android 12+) or fallback notice (< Android 12)
                if (state.themeConfig.seedMode == ThemeSeedMode.WALLPAPER) {
                    if (wallpaperSupported) {
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val primaryHex = String.format("#%06X", primaryColor.toArgb() and 0xFFFFFF)
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(primaryColor)
                                                .border(
                                                    width = 2.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape
                                                )
                                        )
                                        Column {
                                            Text(
                                                text = AppStrings.get(R.string.scr_appearance_0651e6, "系统莫奈取色"),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = primaryHex,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    StatusPill(
                                        text = AppStrings.get(R.string.scr_appearance_76c628, "已跟随系统"),
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_bc1274, "跟随壁纸自动换色"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_a2a2d8, "Android 12 以下使用时段配色"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                // TIME seed card
                if (state.themeConfig.seedMode == ThemeSeedMode.TIME) {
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = AppStrings.get(R.string.scr_appearance_fb5c66, "当前时段：${state.currentTimePeriod.name}", state.currentTimePeriod.name),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = state.currentTimePeriod.range,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatusPill(
                                    text = state.localClock,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(state.currentTimeSeed.color)
                                        .border(
                                            width = 2.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                )
                                Column {
                                    Text(
                                        text = state.currentTimeSeed.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = state.currentTimeSeed.hex,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { viewModel.shuffleTimeSeed() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shuffle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(AppStrings.get(R.string.scr_appearance_2e31ca, "再抽一枚"))
                                }
                                OutlinedButton(
                                    onClick = { viewModel.useCurrentTimeSeedAsFixed() },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(AppStrings.get(R.string.scr_appearance_193e00, "用作固定色"))
                                }
                            }
                        }
                    }
                }

                // FIXED seed presets + custom picker
                if (state.themeConfig.seedMode == ThemeSeedMode.FIXED) {
                    var showColorPicker by remember { mutableStateOf(false) }
                    val matchedPreset = TimePalette.fixedPresets
                        .firstOrNull { it.second.equals(state.themeConfig.fixedSeedHex, ignoreCase = true) }
                    val matchedName = matchedPreset?.first ?: AppStrings.get(R.string.cmp_colorpicker_13fba9, "自定义主色")
                    val isCustomSelected = matchedPreset == null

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
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_b17661, "固定莫奈主色：$matchedName", matchedName),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatusPill(
                                    text = state.themeConfig.fixedSeedHex.uppercase(),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    onClick = { showColorPicker = true }
                                )
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TimePalette.fixedPresets.forEach { (name, hex) ->
                                    val selected = state.themeConfig.fixedSeedHex.equals(hex, ignoreCase = true)
                                    val swatchColor = parseHexColor(hex)
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.clickable { viewModel.setFixedSeedHex(hex) }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    },
                                                    shape = CircleShape
                                                )
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = AppStrings.get(R.string.scr_appearance_9c5ac6, "已选中 $name", name),
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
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
                                    currentHex = state.themeConfig.fixedSeedHex,
                                    isCustomSelected = isCustomSelected,
                                    size = 44.dp,
                                    onClick = { showColorPicker = true }
                                )
                            }
                        }
                    }

                    if (showColorPicker) {
                        CustomColorPickerDialog(
                            initialHex = state.themeConfig.fixedSeedHex,
                            onDismiss = { showColorPicker = false },
                            onConfirm = { pickedHex ->
                                viewModel.setFixedSeedHex(pickedHex)
                                showColorPicker = false
                            }
                        )
                    }
                }

                // Dark mode, Palette Style, Contrast, Expressive Motion, Live 5-swatch strip
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val context = LocalContext.current
                        val currentLanguage = remember { AppLocales.current(context) }
                        var languageMenuExpanded by remember { mutableStateOf(false) }
                        val languageOptions = listOf(
                            AppLanguage.SYSTEM to AppStrings.get(R.string.lang_system, "跟随系统"),
                            AppLanguage.ZH_CN to AppStrings.get(R.string.lang_zh_cn, "中文"),
                            AppLanguage.EN to AppStrings.get(R.string.lang_en, "English")
                        )
                        val currentLanguageLabel = languageOptions.firstOrNull { it.first == currentLanguage }?.second
                            ?: AppStrings.get(R.string.lang_system, "跟随系统")
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = AppStrings.get(R.string.lang_section_title, "语言"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            ExposedDropdownMenuBox(
                                expanded = languageMenuExpanded,
                                onExpandedChange = { languageMenuExpanded = it },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = currentLanguageLabel,
                                    onValueChange = {},
                                    readOnly = true,
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    trailingIcon = {
                                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = languageMenuExpanded)
                                    },
                                    colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                                    modifier = Modifier
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                        .fillMaxWidth()
                                )
                                ExposedDropdownMenu(
                                    expanded = languageMenuExpanded,
                                    onDismissRequest = { languageMenuExpanded = false }
                                ) {
                                    languageOptions.forEach { (lang, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label) },
                                            trailingIcon = if (lang == currentLanguage) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else {
                                                null
                                            },
                                            onClick = {
                                                languageMenuExpanded = false
                                                if (currentLanguage != lang) {
                                                    AppLocales.apply(context, lang)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = AppStrings.get(R.string.scr_appearance_b6fc7b, "深浅色模式"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                DarkModePreference.entries.forEachIndexed { index, pref ->
                                    SegmentedButton(
                                        selected = state.themeConfig.darkMode == pref,
                                        onClick = { viewModel.setDarkMode(pref) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = DarkModePreference.entries.size
                                        ),
                                        label = { Text(pref.label) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = AppStrings.get(R.string.scr_appearance_571346, "色板风格"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MonetPaletteStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = state.themeConfig.paletteStyle == style,
                                        onClick = { viewModel.setPaletteStyle(style) },
                                        label = { Text(style.label) }
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = AppStrings.get(R.string.scr_appearance_9212a1, "对比度"),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                ContrastPreference.entries.forEachIndexed { index, pref ->
                                    SegmentedButton(
                                        selected = state.themeConfig.contrast == pref,
                                        onClick = { viewModel.setContrast(pref) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = index,
                                            count = ContrastPreference.entries.size
                                        ),
                                        label = { Text(pref.label) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_4cf828, "弹性动效"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_0f0894, "弹簧过渡"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = state.themeConfig.expressiveMotion,
                                onCheckedChange = { viewModel.setExpressiveMotion(it) }
                            )
                        }

                        // Live 5-swatch Monet color strip
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = AppStrings.get(R.string.scr_appearance_dafce8, "实时莫奈色板预览"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val scheme = MaterialTheme.colorScheme
                            val swatches = listOf(
                                Triple("Primary", scheme.primary, scheme.onPrimary),
                                Triple("Secondary", scheme.secondary, scheme.onSecondary),
                                Triple("Tertiary", scheme.tertiary, scheme.onTertiary),
                                Triple("Container", scheme.primaryContainer, scheme.onPrimaryContainer),
                                Triple("Surface", scheme.surfaceContainerHigh, scheme.onSurface)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp)),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                swatches.forEach { (label, bg, fg) ->
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .background(bg)
                                            .padding(horizontal = 2.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
}

@Composable
internal fun UpdatesSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val upd = state.updateState
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_appearance_e669ab, "启动器更新"))

                MonetReleaseBanner(
                    channel = upd.channel,
                    versionText = upd.currentVersion,
                    isUpgradeBanner = upd.hasUpdate,
                    latestVersionText = upd.latestVersion
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AppUpdateChannel.entries.forEachIndexed { index, channel ->
                        SegmentedButton(
                            selected = upd.channel == channel,
                            onClick = { viewModel.setUpdateChannel(channel) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = AppUpdateChannel.entries.size
                            ),
                            label = { Text(channel.label) }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_71a7dc, "当前版本：${upd.currentVersion}", upd.currentVersion),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = upd.currentSemver,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (upd.hasUpdate && upd.latestVersion != null) {
                                StatusPill(
                                    text = AppStrings.get(R.string.scr_appearance_d578db, "新版本 ${upd.latestVersion}", upd.latestVersion),
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    dotColor = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }

                        Text(
                            text = upd.channel.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = AppStrings.get(R.string.scr_appearance_c62021, "更新说明"),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ReleaseNotesMarkdown(
                                    markdown = upd.releaseNotes,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (upd.downloading) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { upd.downloadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = upd.downloadStatus?.let {
                                        AppStrings.get(R.string.scr_appearance_6f4a83, "正在下载 ${(upd.downloadProgress * 100).toInt()}%，$it", (upd.downloadProgress * 100).toInt(), it)
                                    } ?: AppStrings.get(R.string.scr_appearance_1297b8, "正在下载更新 ${(upd.downloadProgress * 100).toInt()}%", (upd.downloadProgress * 100).toInt()),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else if (upd.checking) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.checkForUpdates() },
                                enabled = !upd.checking && !upd.downloading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(AppStrings.get(R.string.scr_appearance_a6df38, "检查更新"))
                            }
                            Button(
                                onClick = { viewModel.downloadUpdate() },
                                enabled = upd.hasUpdate && !upd.downloading,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(AppStrings.get(R.string.scr_appearance_c1f18f, "下载更新"))
                            }
                        }
                    }
                }

                RobloxUpdateCard(state = state, viewModel = viewModel)
            }
}

@Composable
private fun RobloxUpdateCard(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val upd = state.robloxUpdateState
    val isVng = state.selectedTarget.sourceTarget == com.flowstrap.mobile.domain.model.RobloxTarget.VNG
    val installedText = upd.installedVersion ?: state.installedApps
        .firstOrNull { it.target == com.flowstrap.mobile.domain.model.RobloxTarget.GLOBAL }
        ?.takeIf { it.installed }
        ?.versionName
        ?: AppStrings.get(R.string.ui_app_6f7dc9, "未安装")

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_appearance_5d86df, "Roblox 客户端更新"))
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = AppStrings.get(R.string.scr_appearance_33202c, "国际版 Roblox"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (upd.latestVersion != null) {
                                AppStrings.get(R.string.scr_appearance_5e097f, "当前 $installedText，最新 ${upd.latestVersion}", installedText, upd.latestVersion)
                            } else {
                                AppStrings.get(R.string.cmp_monetreleasebanner_9b1666, "当前 $installedText", installedText)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (upd.hasUpdate && upd.latestVersion != null) {
                        StatusPill(
                            text = AppStrings.get(R.string.scr_appearance_d578db, "新版本 ${upd.latestVersion}", upd.latestVersion),
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            dotColor = MaterialTheme.colorScheme.tertiary
                        )
                    } else if (upd.latestVersion != null && !upd.hasUpdate) {
                        StatusPill(
                            text = AppStrings.get(R.string.scr_appearance_80eb58, "已最新"),
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Text(
                    text = if (isVng) {
                        AppStrings.get(R.string.scr_appearance_613a07, "仅支持国际版 Roblox")
                    } else {
                        upd.status
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (upd.failure != null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )

                if (upd.downloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { upd.downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = upd.downloadStatus?.let {
                                AppStrings.get(R.string.scr_appearance_6f4a83, "正在下载 ${(upd.downloadProgress * 100).toInt()}%，$it", (upd.downloadProgress * 100).toInt(), it)
                            } ?: AppStrings.get(R.string.scr_appearance_e3d913, "正在下载 Roblox ${(upd.downloadProgress * 100).toInt()}%", (upd.downloadProgress * 100).toInt()),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else if (upd.checking) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.checkRobloxUpdates() },
                        enabled = !upd.checking && !upd.downloading && !isVng,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(AppStrings.get(R.string.scr_appearance_a6df38, "检查更新"))
                    }
                    Button(
                        onClick = { viewModel.downloadRobloxUpdate() },
                        enabled = upd.hasUpdate && upd.latestVersion != null && !upd.downloading && !isVng,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (installedText == AppStrings.get(R.string.ui_app_6f7dc9, "未安装")) AppStrings.get(R.string.scr_appearance_a5020b, "下载安装") else AppStrings.get(R.string.scr_appearance_c1f18f, "下载更新"))
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceAndPermissionsSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel
) {
    val selectedApp = state.selectedAppInfo
    val targetSubtitle = if (selectedApp?.installed == true) {
        "${state.selectedTarget.displayName} v${selectedApp.versionName ?: "未知"}"
    } else {
        AppStrings.get(R.string.scr_appearance_70d18f, "${state.selectedTarget.displayName}（未安装）", state.selectedTarget.displayName)
    }
    val helperSubtitle = buildString {
        append(state.helperStatus.mode.label)
        state.helperStatus.rootProvider?.let { append(" ($it)") }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveSectionHeader(title = AppStrings.get(R.string.scr_appearance_e23c91, "设备与权限"))
                ExpressiveListGroup(
                    items = listOf(
                        { shape ->
                            ExpressiveListItem(
                                title = AppStrings.get(R.string.ui_app_dab0ef, "目标客户端"),
                                subtitle = targetSubtitle,
                                shape = shape,
                                leading = {
                                    Icon(
                                        imageVector = Icons.Rounded.SportsEsports,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailing = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null
                                    )
                                },
                                onClick = { viewModel.openSheet(ActiveSheet.TARGET_APP) }
                            )
                        },
                        { shape ->
                            ExpressiveListItem(
                                title = AppStrings.get(R.string.ui_app_3b9c7f, "权限助手"),
                                subtitle = helperSubtitle,
                                shape = shape,
                                leading = {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailing = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null
                                    )
                                },
                                onClick = { viewModel.openSheet(ActiveSheet.HELPER_SETUP) }
                            )
                        },
                        { shape ->
                            ExpressiveListItem(
                                title = AppStrings.get(R.string.scr_appearance_d2cca2, "重新打开引导"),
                                subtitle = AppStrings.get(R.string.scr_appearance_cff33e, "初始设置"),
                                shape = shape,
                                leading = {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailing = {
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null
                                    )
                                },
                                onClick = { viewModel.reopenOnboarding() }
                            )
                        }
                    )
                )
            }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupAndDebugSection(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    onExport: () -> Unit,
    onImport: () -> Unit,
    demoExpanded: Boolean,
    onToggleDemoExpanded: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ExpressiveSectionHeader(
            title = AppStrings.get(R.string.scr_appearance_2aadd3, "备份"),
            subtitle = if (state.hasUnsavedChanges) AppStrings.get(R.string.scr_appearance_89ad42, "请先保存或重置修改") else AppStrings.get(R.string.scr_appearance_0b424e, "不含 Mod 与字体文件")
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onExport,
                enabled = !state.busy && !state.hasUnsavedChanges,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(AppStrings.get(R.string.scr_appearance_3b9ec1, "导出 JSON"))
            }
            OutlinedButton(
                onClick = onImport,
                enabled = !state.busy && !state.hasUnsavedChanges,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestorePage,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(AppStrings.get(R.string.scr_appearance_a26f1a, "导入备份"))
            }
        }

        if (state.hasDemoControls) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleDemoExpanded() },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BugReport,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_9842be, "UI 演示模拟"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_51e218, "模拟权限与安装状态"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (demoExpanded) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = if (demoExpanded) AppStrings.get(R.string.scr_appearance_5d5815, "收起") else AppStrings.get(R.string.scr_appearance_b0e248, "展开")
                        )
                    }

                    AnimatedVisibility(
                        visible = demoExpanded,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_1feacf, "模拟权限等级"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PrivilegeMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = state.helperStatus.mode == mode,
                                            onClick = { viewModel.setSimulatedPrivilegeMode(mode) },
                                            label = { Text(mode.shortLabel) }
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = AppStrings.get(R.string.scr_appearance_22c9cf, "模拟客户端安装状态"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                RobloxTarget.entries.forEach { target ->
                                    val installed = state.installedApps
                                        .firstOrNull { it.target == target }
                                        ?.installed == true
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = target.displayName,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Switch(
                                            checked = installed,
                                            onCheckedChange = { checked ->
                                                viewModel.setSimulatedAppInstalled(target, checked)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

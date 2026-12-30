package com.flowstrap.mobile.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Info
import com.flowstrap.mobile.ui.screens.AboutScreen
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.material3.LinearProgressIndicator
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.FpsDiagnosticState
import com.flowstrap.mobile.domain.model.InstalledAppInfo
import com.flowstrap.mobile.domain.model.LaunchLogEntry
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.ui.components.FloatingActionDock
import com.flowstrap.mobile.ui.components.FlowstrapMark
import com.flowstrap.mobile.ui.components.LocalAdaptiveLayoutTier
import com.flowstrap.mobile.ui.components.StatusPill
import com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier
import com.flowstrap.mobile.ui.screens.AppearanceScreen
import com.flowstrap.mobile.ui.screens.EngineScreen
import com.flowstrap.mobile.ui.screens.FastFlagsScreen
import com.flowstrap.mobile.ui.screens.HomeScreen
import com.flowstrap.mobile.ui.screens.ModsScreen
import com.flowstrap.mobile.ui.screens.OnboardingScreen
import com.flowstrap.mobile.ui.theme.FlowstrapTheme
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowstrapApp(
    viewModel: FlowstrapViewModel = viewModel(),
    sharedUrl: String? = null,
    onSharedUrlHandled: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(
        state.overlayRuntime.running,
        state.overlayConfig.touchThroughLocked,
        state.friendMonitorConfig.enabled
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            (state.overlayRuntime.running || state.overlayConfig.touchThroughLocked || state.friendMonitorConfig.enabled) &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDevice() }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    LaunchedEffect(sharedUrl, state.onboardingCompleted) {
        if (!sharedUrl.isNullOrBlank() && state.onboardingCompleted) {
            viewModel.navigateTo(MainDestination.HOME)
            viewModel.launchRoblox(placeIdOrUrl = sharedUrl, saveFirst = false)
            onSharedUrlHandled()
        }
    }

    FlowstrapTheme(
        themeConfig = state.themeConfig,
        timeSeedHex = state.currentTimeSeed.hex
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            if (!state.onboardingCompleted) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OnboardingScreen(
                        state = state,
                        viewModel = viewModel,
                        modifier = Modifier.fillMaxSize()
                    )
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(16.dp)
                    )
                }
            } else {
                AdaptiveMainShell(
                    state = state,
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptiveMainShell(
    state: FlowstrapUiState,
    viewModel: FlowstrapViewModel,
    snackbarHostState: SnackbarHostState
) {
    val showDock = state.destination == MainDestination.ENGINE ||
        state.destination == MainDestination.FLAGS ||
        state.hasUnsavedChanges

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isExpanded) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    header = {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 12.dp, bottom = 16.dp)
                        ) {
                            FlowstrapMark(size = 40.dp, interactive = true)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Flowstrap",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                ) {
                    Spacer(modifier = Modifier.weight(0.5f))
                    MainDestination.entries.forEach { dest ->
                        val selected = state.destination == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.navigateTo(dest) },
                            icon = {
                                Icon(
                                    imageVector = destinationIcon(dest, selected),
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label) }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Column {
                        FlowstrapTopAppBar(
                            state = state,
                            isCompact = !isExpanded,
                            onOpenTargetSheet = { viewModel.openSheet(ActiveSheet.TARGET_APP) },
                            onToggleDarkMode = { viewModel.toggleQuickDarkMode() },
                            onOpenLaunchLog = { viewModel.openSheet(ActiveSheet.LAUNCH_LOG) }
                        )
                        AnimatedVisibility(visible = state.busy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ) {
                            MainDestination.entries.filterNot { it == MainDestination.ABOUT }.forEach { dest ->
                                val selected = state.destination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest) },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest, selected),
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                },
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (showDock) 84.dp else 8.dp)
                    )
                }
            ) { innerPadding ->
                val screenContentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = innerPadding.calculateBottomPadding() + if (showDock) 104.dp else 20.dp
                )

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val layoutTier = resolveAdaptiveLayoutTier(maxWidth.value)
                    CompositionLocalProvider(LocalAdaptiveLayoutTier provides layoutTier) {
                        AnimatedContent(
                            targetState = state.destination,
                            transitionSpec = { fadeIn() togetherWith fadeOut() },
                            label = "MainDestinationContent"
                        ) { destination ->
                            when (destination) {
                                MainDestination.HOME -> HomeScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = screenContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                )
                                MainDestination.ENGINE -> EngineScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = screenContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                )
                                MainDestination.FLAGS -> FastFlagsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = screenContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                )
                                MainDestination.MODS -> ModsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = screenContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                )
                                MainDestination.ABOUT -> AboutScreen(state, viewModel, screenContentPadding)
                                MainDestination.APPEARANCE -> AppearanceScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    contentPadding = screenContentPadding,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showDock,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = innerPadding.calculateBottomPadding() + 12.dp
                                )
                                .let { mod ->
                                    if (isExpanded) mod.navigationBarsPadding() else mod
                                }
                        ) {
                            FloatingActionDock(
                                hasUnsavedChanges = state.hasUnsavedChanges,
                                isLaunching = state.isLaunching || state.busy,
                                onReset = { viewModel.resetUnsavedChanges() },
                                onSave = { viewModel.saveAllChanges() },
                                onLaunch = { viewModel.launchRoblox(saveFirst = true) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.activeSheet != ActiveSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.dismissSheet() },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            if (state.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            state.snackbarMessage?.let {
                Text(it, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.primary)
            }
            when (state.activeSheet) {
                ActiveSheet.TARGET_APP -> TargetAppSheetContent(
                    installedApps = state.installedApps,
                    selectedTarget = state.selectedTarget,
                    onSelectTarget = { target ->
                        viewModel.selectTarget(target)
                        viewModel.dismissSheet()
                    },
                    onRefresh = { viewModel.refreshInstalledApps() }
                )
                ActiveSheet.HELPER_SETUP -> HelperSetupSheetContent(
                    state = state,
                    onShizukuAuth = { viewModel.requestShizukuAuth() },
                    onVerifyAdb = { viewModel.verifyAdbHelper() },
                    onDetectRoot = { viewModel.detectRootAccess() },
                    onDisconnect = { viewModel.stopHelper() }
                )
                ActiveSheet.LAUNCH_LOG -> LaunchLogSheetContent(
                    logs = state.launchLogs,
                    diagnosticState = state.fpsDiagnosticState,
                    initialTab = state.logSheetInitialTab,
                    onCaptureDiagnostic = { viewModel.captureFpsDiagnosticNow() },
                    onClearDiagnostic = { viewModel.clearFpsDiagnostics() },
                    onExportDiagnostic = { uri -> viewModel.exportFpsDiagnosticReport(uri) },
                    onDismiss = { viewModel.dismissSheet() }
                )
                ActiveSheet.JSON_EDITOR -> JsonEditorSheetContent(
                    draft = state.jsonEditorDraft,
                    onDraftChange = { viewModel.updateJsonEditorDraft(it) },
                    onCancel = { viewModel.dismissSheet() },
                    onApply = { viewModel.applyJsonEditorDraft() }
                )
                ActiveSheet.NONE -> Unit
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowstrapTopAppBar(
    state: FlowstrapUiState,
    isCompact: Boolean,
    onOpenTargetSheet: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onOpenLaunchLog: () -> Unit
) {
    val selectedApp = state.selectedAppInfo
    val installed = selectedApp?.installed == true
    val isDark = state.themeConfig.darkMode == DarkModePreference.DARK

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isCompact) {
                    FlowstrapMark(size = 28.dp)
                }
                Text(
                    text = state.destination.label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        actions = {
            StatusPill(
                text = state.selectedTarget.shortName,
                containerColor = if (installed) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                contentColor = if (installed) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                },
                dotColor = if (installed) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                onClick = onOpenTargetSheet
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onToggleDarkMode) {
                Icon(
                    imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = if (isDark) AppStrings.get(R.string.ui_app_1cc481, "切换浅色模式") else AppStrings.get(R.string.ui_app_a592dc, "切换深色模式")
                )
            }
            IconButton(onClick = onOpenLaunchLog) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = AppStrings.get(R.string.ui_app_8ad868, "启动日志")
                )
            }
        }
    )
}

@Composable
private fun TargetAppSheetContent(
    installedApps: List<InstalledAppInfo>,
    selectedTarget: RobloxTarget,
    onSelectTarget: (RobloxTarget) -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = AppStrings.get(R.string.ui_app_dab0ef, "目标客户端"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AppStrings.get(R.string.ui_app_2ce5d8, "切换国际版、VNG 或共存版"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onRefresh) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.get(R.string.ui_app_38108e, "刷新"))
            }
        }

        val visibleTargets = RobloxTarget.entries.filter { target ->
            !target.isCoexist ||
                target == selectedTarget ||
                installedApps.firstOrNull { it.target == target }?.installed == true
        }
        visibleTargets.forEach { target ->
            val info = installedApps.firstOrNull { it.target == target }
            val installed = info?.installed == true
            val isSelected = target == selectedTarget

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onSelectTarget(target) },
                shape = RoundedCornerShape(20.dp),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (isSelected) {
                    BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = target.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = AppStrings.get(R.string.ui_app_0a3020, "已选中"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Text(
                            text = target.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (installed) {
                                "v${info?.versionName ?: "未知"} (${info?.abi ?: "arm64-v8a"})"
                            } else {
                                AppStrings.get(R.string.ui_app_6f7dc9, "未安装")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (installed) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    StatusPill(
                        text = if (installed) AppStrings.get(R.string.ui_app_eb88ff, "已安装") else AppStrings.get(R.string.ui_app_6f7dc9, "未安装"),
                        containerColor = if (installed) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (installed) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HelperSetupSheetContent(
    state: FlowstrapUiState,
    onShizukuAuth: () -> Unit,
    onVerifyAdb: () -> Unit,
    onDetectRoot: () -> Unit,
    onDisconnect: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val helper = state.helperStatus
    var adbCommandCopied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppStrings.get(R.string.ui_app_3b9c7f, "权限助手"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = AppStrings.get(R.string.ui_app_6cb1f9, "FastFlags 与高刷"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                text = helper.mode.shortLabel,
                containerColor = if (helper.mode == PrivilegeMode.NONE) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (helper.mode == PrivilegeMode.NONE) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                }
            )
        }

        // Shizuku Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = AppStrings.get(R.string.ui_app_1e49ee, "Shizuku（免 Root）"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = when {
                        helper.mode == PrivilegeMode.SHIZUKU && helper.canPatchAppData ->
                            AppStrings.get(R.string.ui_app_ca40bf, "Root 已连接")
                        helper.isNonRootShizuku ->
                            AppStrings.get(R.string.ui_app_796c89, "非 Root，改帧率需 Root 或重打包")
                        helper.shizukuAuthorized -> AppStrings.get(R.string.ui_app_9901c4, "已授权，点击连接")
                        helper.shizukuRunning -> AppStrings.get(R.string.ui_app_019d7f, "等待授权，未弹窗请手动打开 Shizuku")
                        helper.shizukuInstalled -> AppStrings.get(R.string.ui_app_83e461, "请先启动 Shizuku")
                        else -> AppStrings.get(R.string.ui_app_0b54e5, "未安装，可改用 ADB 或重打包")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (helper.shizukuInstalled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onShizukuAuth,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(AppStrings.get(R.string.ui_app_dd7cec, "连接 Shizuku"))
                        }
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    context.packageManager
                                        .getLaunchIntentForPackage("moe.shizuku.privileged.api")
                                        ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        ?.let(context::startActivity)
                                }
                            }
                        ) {
                            Text(AppStrings.get(R.string.ui_app_894a72, "打开 Shizuku"))
                        }
                    }
                } else {
                    Button(
                        onClick = onShizukuAuth,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppStrings.get(R.string.ui_app_dd7cec, "连接 Shizuku"))
                    }
                }
            }
        }

        // ADB Helper Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = AppStrings.get(R.string.dom_models_2a0dc6, "ADB 助手"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = helper.adbStartCommand,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp
                        ),
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(helper.adbStartCommand))
                            adbCommandCopied = true
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (adbCommandCopied) AppStrings.get(R.string.ui_app_254339, "已复制命令") else AppStrings.get(R.string.ui_app_3ac2a7, "复制命令"))
                    }
                    FilledTonalButton(
                        onClick = onVerifyAdb,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(AppStrings.get(R.string.ui_app_eceb8b, "验证助手连接"))
                    }
                }
            }
        }

        // Root Card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = AppStrings.get(R.string.ui_app_61a433, "Root（完整权限）"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = AppStrings.get(R.string.ui_app_d0aa5e, "挂载 Mods、改帧率、好友监测"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onDetectRoot,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(AppStrings.get(R.string.ui_app_df14a7, "申请 Root"))
                }
            }
        }

        if (helper.mode != PrivilegeMode.NONE) {
            OutlinedButton(
                onClick = onDisconnect,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.LinkOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(AppStrings.get(R.string.ui_app_9c9601, "断开助手"))
            }
        }
    }
}

@Composable
private fun LaunchLogSheetContent(
    logs: List<LaunchLogEntry>,
    diagnosticState: FpsDiagnosticState,
    initialTab: Int,
    onCaptureDiagnostic: () -> Unit,
    onClearDiagnostic: () -> Unit,
    onExportDiagnostic: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var copiedReport by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val exportText = rememberTextExportPicker(
        fileNameProvider = {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US).format(java.util.Date())
            "Flowstrap-fps-diag-$stamp.txt"
        },
        onSelection = onExportDiagnostic
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = if (selectedTab == 0) AppStrings.get(R.string.ui_app_731b46, "启动与同步日志") else AppStrings.get(R.string.ui_app_5171f0, "帧率诊断日志"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (selectedTab == 0) {
                        AppStrings.get(R.string.ui_app_0f407b, "共 ${logs.size} 条运行记录", logs.size)
                    } else {
                        AppStrings.get(R.string.ui_app_26afe2, "注入事件 ${diagnosticState.hookEventCount} 条，刷新变化 ${diagnosticState.displayChangeCount} 条，系统快照 ${diagnosticState.snapshotCount} 次", diagnosticState.hookEventCount, diagnosticState.displayChangeCount, diagnosticState.snapshotCount)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get(R.string.dom_models_6c14bd, "关闭"))
            }
        }

        val tabs = listOf(AppStrings.get(R.string.ui_app_a8ce40, "运行日志"), AppStrings.get(R.string.ui_app_eb23ae, "帧率诊断"))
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

        if (selectedTab == 0) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 380.dp)
            ) {
                if (logs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = AppStrings.get(R.string.ui_app_ca2baa, "暂无启动日志"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(logs) { entry ->
                            val levelColor = when (entry.level.uppercase()) {
                                "OK" -> MaterialTheme.colorScheme.primary
                                "WARN" -> MaterialTheme.colorScheme.tertiary
                                "ERROR" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.secondary
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = entry.timestamp,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "[${entry.level}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = levelColor
                                )
                                Text(
                                    text = entry.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCaptureDiagnostic,
                    enabled = !diagnosticState.capturing,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (diagnosticState.capturing) AppStrings.get(R.string.ui_app_a38e9c, "采样中") else AppStrings.get(R.string.ui_app_c2d51e, "立即采样"))
                }
                FilledTonalButton(
                    onClick = {
                        if (diagnosticState.reportText.isNotBlank()) {
                            clipboard.setText(AnnotatedString(diagnosticState.reportText))
                            copiedReport = true
                        }
                    },
                    enabled = diagnosticState.reportText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (copiedReport) AppStrings.get(R.string.ui_app_e381a5, "已复制") else AppStrings.get(R.string.ui_app_6d31be, "复制报告"))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = exportText,
                    enabled = diagnosticState.reportText.isNotBlank(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(AppStrings.get(R.string.ui_app_5e8188, "导出 .txt"))
                }
                OutlinedButton(
                    onClick = {
                        copiedReport = false
                        onClearDiagnostic()
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(AppStrings.get(R.string.ui_app_84fcd7, "清空"))
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 340.dp)
            ) {
                val previewText = diagnosticState.reportText.ifBlank {
                    AppStrings.get(R.string.ui_app_5ce891, "暂无数据，点「监测并启动」或「立即采样」。")
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            lineHeight = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun JsonEditorSheetContent(
    draft: String,
    onDraftChange: (String) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = AppStrings.get(R.string.ui_app_f59ee8, "编辑 ClientAppSettings.json"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = AppStrings.get(R.string.ui_app_4df23d, "应用后将覆盖当前方案"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 220.dp, max = 360.dp),
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                lineHeight = 19.sp
            ),
            shape = RoundedCornerShape(16.dp)
        )
        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f)
            ) {
                Text(AppStrings.get(R.string.cmp_colorpicker_4d0b46, "取消"))
            }
            Button(
                onClick = onApply,
                modifier = Modifier.weight(1f)
            ) {
                Text(AppStrings.get(R.string.ui_app_ee52d3, "应用 JSON"))
            }
        }
    }
}

private fun destinationIcon(destination: MainDestination, selected: Boolean): ImageVector =
    when (destination) {
        MainDestination.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
        MainDestination.ENGINE -> if (selected) Icons.Rounded.Tune else Icons.Outlined.Tune
        MainDestination.FLAGS -> if (selected) Icons.Rounded.Flag else Icons.Outlined.Flag
        MainDestination.MODS -> if (selected) Icons.Rounded.Extension else Icons.Outlined.Extension
        MainDestination.ABOUT -> if (selected) Icons.Rounded.Info else Icons.Outlined.Info
        MainDestination.APPEARANCE -> if (selected) Icons.Rounded.Palette else Icons.Outlined.Palette
    }

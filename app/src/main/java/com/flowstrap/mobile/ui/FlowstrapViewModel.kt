package com.flowstrap.mobile.ui

import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.model.OpResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.flowstrap.mobile.di.AppContainer
import com.flowstrap.mobile.domain.bridge.FlowstrapMobileBridge
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.AppUpdateState
import com.flowstrap.mobile.domain.model.RobloxUpdateState
import com.flowstrap.mobile.domain.model.CatalogMod
import com.flowstrap.mobile.domain.model.ContrastPreference
import com.flowstrap.mobile.domain.model.CursorStyle
import com.flowstrap.mobile.domain.model.DarkModePreference
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.FastFlagEntry
import com.flowstrap.mobile.domain.model.FlagCategory
import com.flowstrap.mobile.domain.model.FlagProfile
import com.flowstrap.mobile.domain.model.FontOption
import com.flowstrap.mobile.domain.model.FontScope
import com.flowstrap.mobile.domain.model.FpsDiagnosticState
import com.flowstrap.mobile.domain.model.FriendMonitorConfig
import com.flowstrap.mobile.domain.model.FriendMonitorState
import com.flowstrap.mobile.domain.model.GameFontConfig
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.HelperStatus
import com.flowstrap.mobile.domain.model.InstalledAppInfo
import com.flowstrap.mobile.domain.model.LaunchLogEntry
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MainDestination
import com.flowstrap.mobile.domain.model.ModDownloadState
import com.flowstrap.mobile.domain.model.ModPack
import com.flowstrap.mobile.domain.model.ModRepackStage
import com.flowstrap.mobile.domain.model.ModRepackState
import com.flowstrap.mobile.domain.model.MonetPaletteStyle
import com.flowstrap.mobile.domain.model.MsaaLevel
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.QuickFlagPreset
import com.flowstrap.mobile.domain.model.RecentExperience
import com.flowstrap.mobile.domain.model.RepackUninstallMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.SoundPreset
import com.flowstrap.mobile.domain.model.TextureQuality
import com.flowstrap.mobile.domain.model.ThemeConfig
import com.flowstrap.mobile.domain.model.ThemeSeedMode
import com.flowstrap.mobile.domain.model.formatFpsCapLabel
import com.flowstrap.mobile.ui.theme.TimePalette
import com.flowstrap.mobile.ui.theme.TimePeriod
import com.flowstrap.mobile.ui.theme.TimeSeedColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

enum class ActiveSheet {
    NONE,
    TARGET_APP,
    HELPER_SETUP,
    LAUNCH_LOG,
    JSON_EDITOR
}

data class FlowstrapUiState(
    val onboardingCompleted: Boolean = false,
    val destination: MainDestination = MainDestination.HOME,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val selectedTarget: RobloxTarget = RobloxTarget.GLOBAL,
    val helperStatus: HelperStatus = HelperStatus(
        mode = PrivilegeMode.NONE,
        helperRunning = false,
        shizukuInstalled = false,
        shizukuRunning = false
    ),
    val recentExperiences: List<RecentExperience> = emptyList(),
    val launchLogs: List<LaunchLogEntry> = emptyList(),
    val engineDraft: EngineConfig = EngineConfig(),
    val savedEngine: EngineConfig = EngineConfig(),
    val profilesDraft: List<FlagProfile> = emptyList(),
    val savedProfiles: List<FlagProfile> = emptyList(),
    val activeProfileId: String = "default",
    val savedActiveProfileId: String = "default",
    val catalogMods: List<CatalogMod> = emptyList(),
    val localMods: List<ModPack> = emptyList(),
    val fontConfig: GameFontConfig = GameFontConfig(),
    val soundPreset: SoundPreset = SoundPreset.DEFAULT,
    val cursorStyle: CursorStyle = CursorStyle.DEFAULT,
    val modDownload: ModDownloadState? = null,
    val modRepackState: ModRepackState = ModRepackState(),
    val overlayConfig: OverlayConfig = OverlayConfig(),
    val overlayRuntime: OverlayRuntimeState = OverlayRuntimeState(),
    val friendMonitorConfig: FriendMonitorConfig = FriendMonitorConfig(),
    val friendMonitorState: FriendMonitorState = FriendMonitorState(),
    val fpsDiagnosticState: FpsDiagnosticState = FpsDiagnosticState(),
    val logSheetInitialTab: Int = 0,
    val themeConfig: ThemeConfig = ThemeConfig(),
    val currentTimePeriod: TimePeriod = TimePalette.currentPeriod(),
    val currentTimeSeed: TimeSeedColor = TimePalette.chooseColor(TimePalette.currentPeriod()),
    val localClock: String = TimePalette.formatLocalClock(),
    val updateState: AppUpdateState = AppUpdateState(),
    val robloxUpdateState: RobloxUpdateState = RobloxUpdateState(),
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val jsonEditorDraft: String = "",
    val isLaunching: Boolean = false,
    val busy: Boolean = false,
    val catalogLoading: Boolean = false,
    val catalogError: String? = null,
    val snackbarMessage: String? = null,
    val hasDemoControls: Boolean = false
) {
    val activeProfile: FlagProfile?
        get() = profilesDraft.firstOrNull { it.id == activeProfileId } ?: profilesDraft.firstOrNull()

    val activeFlags: List<FastFlagEntry>
        get() = activeProfile?.flags.orEmpty()

    val selectedAppInfo: InstalledAppInfo?
        get() = installedApps.firstOrNull { it.target == selectedTarget }

    val enabledModsCount: Int
        get() = localMods.count { it.enabled }

    val hasUnsavedChanges: Boolean
        get() = engineDraft != savedEngine ||
            profilesDraft != savedProfiles ||
            activeProfileId != savedActiveProfileId
}

class FlowstrapViewModel(
    private val bridge: FlowstrapMobileBridge = AppContainer.bridge
) : ViewModel() {

    companion object {
        val quickFlagPresets: List<QuickFlagPreset>
            get() = listOf(
            QuickFlagPreset("FFlagDebugGraphicsPreferVulkan", AppStrings.get(R.string.ui_viewmodel_642a20, "优先 Vulkan"), "true", FlagCategory.RENDER),
            QuickFlagPreset("FIntDebugForceMSAASamples", AppStrings.get(R.string.ui_viewmodel_b183d4, "关闭抗锯齿"), "1", FlagCategory.RENDER),
            QuickFlagPreset("FIntFRMMinGrassDistance", AppStrings.get(R.string.ui_viewmodel_49be75, "简化草地"), "0", FlagCategory.RENDER),
            QuickFlagPreset("FFlagDebugSkyGray", AppStrings.get(R.string.ui_viewmodel_e5e4e0, "纯净灰天"), "true", FlagCategory.RENDER),
            QuickFlagPreset("DFFlagTextureQualityOverrideEnabled", AppStrings.get(R.string.ui_viewmodel_683e9c, "启用纹理覆盖"), "true", FlagCategory.RENDER),
            QuickFlagPreset("DFFlagDebugPauseVoxelizer", AppStrings.get(R.string.ui_viewmodel_fc794d, "禁用体素阴影"), "true", FlagCategory.RENDER),
            QuickFlagPreset("FFlagDebugGraphicsPreferOpenGL", AppStrings.get(R.string.ui_viewmodel_30aaa7, "优先 OpenGL"), "true", FlagCategory.RENDER)
        )
    }

    private val _uiState = MutableStateFlow(
        FlowstrapUiState(
            onboardingCompleted = bridge.theme.onboardingCompleted.value,
            installedApps = bridge.robloxTarget.installedApps.value,
            selectedTarget = bridge.robloxTarget.selectedTarget.value,
            helperStatus = bridge.helper.status.value,
            recentExperiences = bridge.robloxTarget.recentExperiences.value,
            launchLogs = bridge.robloxTarget.launchLogs.value,
            engineDraft = bridge.flags.engineConfig.value,
            savedEngine = bridge.flags.engineConfig.value,
            profilesDraft = bridge.flags.profiles.value,
            savedProfiles = bridge.flags.profiles.value,
            activeProfileId = bridge.flags.activeProfileId.value,
            savedActiveProfileId = bridge.flags.activeProfileId.value,
            catalogMods = bridge.mods.catalogMods.value,
            localMods = bridge.mods.localMods.value,
            fontConfig = bridge.mods.fontConfig.value,
            soundPreset = bridge.mods.soundPreset.value,
            cursorStyle = bridge.mods.cursorStyle.value,
            modDownload = bridge.mods.downloadState.value,
            modRepackState = bridge.mods.repackState.value,
            overlayConfig = bridge.overlay.config.value,
            overlayRuntime = bridge.overlay.runtimeState.value,
            friendMonitorConfig = bridge.friendMonitor.config.value,
            friendMonitorState = bridge.friendMonitor.state.value,
            fpsDiagnosticState = bridge.diagnostics?.state?.value ?: FpsDiagnosticState(),
            themeConfig = bridge.theme.themeConfig.value,
            updateState = bridge.updates.updateState.value,
            robloxUpdateState = bridge.robloxUpdates.state.value,
            hasDemoControls = bridge.demoControls != null
        )
    )
    val uiState: StateFlow<FlowstrapUiState> = _uiState.asStateFlow()

    init {
        observeBridgeFlows()
    }

    private fun observeBridgeFlows() {
        viewModelScope.launch {
            bridge.robloxTarget.installedApps.collect { apps ->
                _uiState.update { it.copy(installedApps = apps) }
            }
        }
        viewModelScope.launch {
            bridge.robloxTarget.selectedTarget.collect { target ->
                _uiState.update { it.copy(selectedTarget = target) }
            }
        }
        viewModelScope.launch {
            bridge.robloxTarget.recentExperiences.collect { recents ->
                _uiState.update { it.copy(recentExperiences = recents) }
            }
        }
        viewModelScope.launch {
            bridge.robloxTarget.launchLogs.collect { logs ->
                _uiState.update { it.copy(launchLogs = logs) }
            }
        }
        viewModelScope.launch {
            bridge.helper.status.collect { status ->
                _uiState.update { it.copy(helperStatus = status) }
            }
        }
        viewModelScope.launch {
            bridge.flags.engineConfig.collect { saved ->
                _uiState.update { state ->
                    val syncDraft = state.engineDraft == state.savedEngine
                    state.copy(
                        savedEngine = saved,
                        engineDraft = if (syncDraft) saved else state.engineDraft
                    )
                }
            }
        }
        viewModelScope.launch {
            bridge.flags.profiles.collect { saved ->
                _uiState.update { state ->
                    val syncDraft = state.profilesDraft == state.savedProfiles
                    state.copy(
                        savedProfiles = saved,
                        profilesDraft = if (syncDraft) saved else state.profilesDraft
                    )
                }
            }
        }
        viewModelScope.launch {
            bridge.flags.activeProfileId.collect { savedId ->
                _uiState.update { state ->
                    val syncDraft = state.activeProfileId == state.savedActiveProfileId
                    state.copy(
                        savedActiveProfileId = savedId,
                        activeProfileId = if (syncDraft) savedId else state.activeProfileId
                    )
                }
            }
        }
        viewModelScope.launch {
            bridge.mods.catalogMods.collect { catalog ->
                _uiState.update { it.copy(catalogMods = catalog) }
            }
        }
        viewModelScope.launch {
            bridge.mods.localMods.collect { local ->
                _uiState.update { it.copy(localMods = local) }
            }
        }
        viewModelScope.launch {
            bridge.mods.fontConfig.collect { font ->
                _uiState.update { it.copy(fontConfig = font) }
            }
        }
        viewModelScope.launch {
            bridge.mods.soundPreset.collect { preset ->
                _uiState.update { it.copy(soundPreset = preset) }
            }
        }
        viewModelScope.launch {
            bridge.mods.cursorStyle.collect { style ->
                _uiState.update { it.copy(cursorStyle = style) }
            }
        }
        viewModelScope.launch {
            bridge.mods.downloadState.collect { dl ->
                _uiState.update { it.copy(modDownload = dl) }
            }
        }
        viewModelScope.launch {
            bridge.mods.repackState.collect { rs ->
                val prevStage = _uiState.value.modRepackState.stage
                _uiState.update { it.copy(modRepackState = rs) }
                if (rs.stage == ModRepackStage.SUCCEEDED && prevStage != ModRepackStage.SUCCEEDED) {
                    bridge.robloxTarget.refreshInstalledApps()
                }
            }
        }
        viewModelScope.launch {
            bridge.overlay.config.collect { cfg ->
                _uiState.update { it.copy(overlayConfig = cfg) }
            }
        }
        viewModelScope.launch {
            bridge.overlay.runtimeState.collect { rt ->
                _uiState.update { it.copy(overlayRuntime = rt) }
            }
        }
        viewModelScope.launch {
            bridge.friendMonitor.config.collect { cfg ->
                _uiState.update { it.copy(friendMonitorConfig = cfg) }
            }
        }
        viewModelScope.launch {
            bridge.friendMonitor.state.collect { st ->
                _uiState.update { it.copy(friendMonitorState = st) }
            }
        }
        viewModelScope.launch {
            bridge.theme.themeConfig.collect { config ->
                _uiState.update { it.copy(themeConfig = config) }
            }
        }
        viewModelScope.launch {
            bridge.theme.onboardingCompleted.collect { done ->
                _uiState.update { it.copy(onboardingCompleted = done) }
            }
        }
        viewModelScope.launch {
            bridge.updates.updateState.collect { upd ->
                _uiState.update { it.copy(updateState = upd) }
            }
        }
        viewModelScope.launch {
            bridge.robloxUpdates.state.collect { upd ->
                _uiState.update { it.copy(robloxUpdateState = upd) }
            }
        }
        bridge.diagnostics?.let { diag ->
            viewModelScope.launch {
                diag.state.collect { ds ->
                    _uiState.update { it.copy(fpsDiagnosticState = ds) }
                }
            }
        }
    }

    private fun task(block: suspend () -> Unit) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { postSnackbar(e.message?.take(180) ?: AppStrings.get(R.string.ovl_gameservice_09e424, "操作失败")) }
            finally { _uiState.update { it.copy(busy = false) } }
        }
    }

    fun refreshDevice() {
        viewModelScope.launch { bridge.robloxTarget.refreshInstalledApps() }
        viewModelScope.launch { bridge.helper.refreshStatus() }
        viewModelScope.launch { bridge.mods.refreshRepackState() }
        bridge.diagnostics?.refreshReport()
        bridge.overlay.refreshPermission()
    }

    fun refreshCatalog() {
        if (_uiState.value.catalogLoading) return
        _uiState.update { it.copy(catalogLoading = true, catalogError = null) }
        viewModelScope.launch {
            val result = bridge.mods.refreshCatalog()
            _uiState.update { it.copy(catalogLoading = false, catalogError = result.message.takeUnless { result.success }) }
        }
    }

    fun navigateTo(destination: MainDestination) {
        _uiState.update { it.copy(destination = destination) }
    }

    fun openSheet(sheet: ActiveSheet) {
        if (sheet == ActiveSheet.JSON_EDITOR) {
            task {
                val state = _uiState.value
                val json = withContext(Dispatchers.Default) {
                    ClientSettings.merge(state.engineDraft, state.activeFlags).toString()
                }
                _uiState.update { it.copy(activeSheet = sheet, jsonEditorDraft = json) }
            }
        } else if (sheet == ActiveSheet.LAUNCH_LOG) {
            bridge.diagnostics?.refreshReport()
            _uiState.update { it.copy(activeSheet = sheet, logSheetInitialTab = 0) }
        } else {
            _uiState.update { it.copy(activeSheet = sheet) }
        }
    }

    fun openDiagnosticLogSheet() {
        bridge.diagnostics?.refreshReport()
        _uiState.update { it.copy(activeSheet = ActiveSheet.LAUNCH_LOG, logSheetInitialTab = 1) }
    }

    fun startFpsDiagnosticMonitor(launchGame: Boolean = true) {
        val diag = bridge.diagnostics ?: run {
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_9b7dac, "当前环境不支持诊断监测"))
            return
        }
        viewModelScope.launch {
            val res = diag.startMonitoring()
            postSnackbar(res.message)
            if (launchGame && res.success) {
                launchRoblox(saveFirst = false)
            }
        }
    }

    fun stopFpsDiagnosticMonitor() {
        val diag = bridge.diagnostics ?: return
        viewModelScope.launch {
            postSnackbar(diag.stopMonitoring().message)
        }
    }

    fun captureFpsDiagnosticNow() {
        val diag = bridge.diagnostics ?: run {
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_78554a, "当前环境不支持诊断采样"))
            return
        }
        viewModelScope.launch {
            postSnackbar(diag.captureNow().message)
        }
    }

    fun clearFpsDiagnostics() {
        val diag = bridge.diagnostics ?: return
        viewModelScope.launch {
            postSnackbar(diag.clear().message)
        }
    }

    fun exportFpsDiagnosticReport(document: String) = task {
        bridge.diagnostics?.refreshReport()
        val text = _uiState.value.fpsDiagnosticState.reportText.ifBlank { AppStrings.get(R.string.ui_viewmodel_4f6bd5, "暂无帧率诊断数据") }
        postSnackbar(requireNotNull(bridge.documents).writeText(document, text).message)
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun postSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    // --- Onboarding ---

    fun completeOnboarding() {
        viewModelScope.launch {
            bridge.theme.setOnboardingCompleted(true)
        }
    }

    fun reopenOnboarding() {
        viewModelScope.launch {
            bridge.theme.setOnboardingCompleted(false)
        }
    }

    // --- Target App & Launch ---

    fun refreshInstalledApps() {
        viewModelScope.launch {
            bridge.robloxTarget.refreshInstalledApps()
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_68a90d, "已刷新客户端列表"))
        }
    }

    fun selectTarget(target: RobloxTarget) {
        viewModelScope.launch {
            bridge.robloxTarget.selectTarget(target)
            bridge.mods.refreshRepackState()
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_4917ee, "已切换至 ${target.displayName}", target.displayName))
        }
    }

    fun launchRoblox(placeIdOrUrl: String? = null, saveFirst: Boolean = false) {
        task {
            _uiState.update { it.copy(isLaunching = true) }
            try {
                val state = _uiState.value
                val needsSync = state.helperStatus.mode.canSyncFlags && (state.activeFlags.isNotEmpty() || state.engineDraft != EngineConfig())
                var syncWarning: String? = null
                if (saveFirst && (state.hasUnsavedChanges || needsSync)) {
                    val save = save(state)
                    if (!save.success) {
                        if (!state.hasUnsavedChanges && !placeIdOrUrl.isNullOrBlank()) {
                            syncWarning = save.message
                        } else {
                            postSnackbar(save.message)
                            return@task
                        }
                    }
                }
                val result = bridge.robloxTarget.launchRoblox(placeIdOrUrl)
                postSnackbar(if (syncWarning != null) AppStrings.get(R.string.ui_viewmodel_21c5f9, "${result.message}（同步跳过：$syncWarning）", result.message, syncWarning) else result.message)
            } finally { _uiState.update { it.copy(isLaunching = false) } }
        }
    }

    fun togglePinExperience(placeId: String) {
        viewModelScope.launch {
            bridge.robloxTarget.togglePinExperience(placeId)
        }
    }

    fun clearRecentExperiences() {
        viewModelScope.launch {
            bridge.robloxTarget.clearRecentExperiences()
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_655278, "已清空未收藏记录"))
        }
    }

    // --- Helper / Privilege ---

    fun requestShizukuAuth() {
        task {
            val res = bridge.helper.requestShizukuAuthorization()
            postSnackbar(res.message)
        }
    }

    fun verifyAdbHelper() {
        task {
            val res = bridge.helper.verifyAdbHelper()
            postSnackbar(res.message)
        }
    }

    fun detectRootAccess() {
        task {
            val res = bridge.helper.detectRootAccess()
            postSnackbar(res.message)
        }
    }

    fun stopHelper() {
        task {
            val res = bridge.helper.stopHelper()
            postSnackbar(res.message)
        }
    }

    fun markRobloxAsGame() {
        task {
            val res = bridge.helper.markTargetAsGame(_uiState.value.selectedTarget)
            postSnackbar(res.message)
        }
    }

    // --- Engine ---

    fun applyEnginePreset(preset: EnginePreset) {
        val next = when (preset) {
            EnginePreset.BALANCED -> EngineConfig(
                activePreset = preset,
                fpsCap = 0,
                unlockAndroid60HzCap = false,
                resolutionScalePercent = 0,
                disableDpiScale = false,
                graphicsApi = GraphicsApi.AUTO,
                lightingTechnology = LightingTechnology.DEFAULT,
                textureQuality = TextureQuality.DEFAULT,
                msaa = MsaaLevel.AUTO,
                simplifyGrass = false,
                greySky = false,
                disableShadows = false
            )
            EnginePreset.BATTERY -> EngineConfig(
                activePreset = preset,
                fpsCap = 60,
                unlockAndroid60HzCap = false,
                resolutionScalePercent = 75,
                disableDpiScale = false,
                graphicsApi = GraphicsApi.VULKAN,
                lightingTechnology = LightingTechnology.VOXEL,
                textureQuality = TextureQuality.LOW,
                msaa = MsaaLevel.OFF,
                simplifyGrass = true,
                greySky = false,
                disableShadows = true
            )
            EnginePreset.COMPETITIVE -> EngineConfig(
                activePreset = preset,
                fpsCap = 120,
                unlockAndroid60HzCap = true,
                resolutionScalePercent = 85,
                disableDpiScale = true,
                graphicsApi = GraphicsApi.VULKAN,
                lightingTechnology = LightingTechnology.VOXEL,
                textureQuality = TextureQuality.LOW,
                msaa = MsaaLevel.OFF,
                simplifyGrass = true,
                greySky = true,
                disableShadows = true
            )
            EnginePreset.HIGH_VISUAL -> EngineConfig(
                activePreset = preset,
                fpsCap = 60,
                unlockAndroid60HzCap = false,
                resolutionScalePercent = 100,
                disableDpiScale = true,
                graphicsApi = GraphicsApi.VULKAN,
                lightingTechnology = LightingTechnology.FUTURE,
                textureQuality = TextureQuality.HIGH,
                msaa = MsaaLevel.X4,
                simplifyGrass = false,
                greySky = false,
                disableShadows = false
            )
        }
        _uiState.update { state ->
            val updatedProfiles = state.profilesDraft.map { profile ->
                if (profile.id != state.activeProfileId) profile
                else profile.copy(flags = ClientSettings.syncEngineToFlags(next, profile.flags))
            }
            state.copy(engineDraft = next, profilesDraft = updatedProfiles)
        }
        if (next.fpsCap > 0 && !_uiState.value.helperStatus.canPatchAppData) {
            notifyNonRootShizukuFpsLimitation()
        }
    }

    fun updateEngine(transform: (EngineConfig) -> EngineConfig) {
        _uiState.update { state ->
            val next = transform(state.engineDraft)
            val updatedProfiles = state.profilesDraft.map { profile ->
                if (profile.id != state.activeProfileId) profile
                else profile.copy(flags = ClientSettings.syncEngineToFlags(next, profile.flags))
            }
            state.copy(engineDraft = next, profilesDraft = updatedProfiles)
        }
    }

    fun notifyNonRootShizukuFpsLimitation() {
        val state = _uiState.value
        if (state.helperStatus.canPatchAppData) return
        val repack = state.modRepackState
        val targetFps = state.engineDraft.fpsCap
        val msg = when {
            repack.needsRepackForFps(targetFps) ->
                AppStrings.get(R.string.ui_viewmodel_1f46b3, "当前重打包为 ${formatFpsCapLabel(repack.bakedFpsCap!!)}，改完需重新打包", formatFpsCapLabel(repack.bakedFpsCap!!))
            repack.experimentalFpsUnlockEnabled ->
                AppStrings.get(R.string.ui_viewmodel_335319, "改完需重新打包")
            else ->
                AppStrings.get(R.string.ui_viewmodel_5c0fbe, "改 FPS 需 Root 或重打包解锁")
        }
        postSnackbar(msg)
    }

    // --- FastFlags ---

    fun selectFlagProfile(profileId: String) {
        _uiState.update { state ->
            val nextFlags = state.profilesDraft.firstOrNull { it.id == profileId }?.flags.orEmpty()
            state.copy(
                activeProfileId = profileId,
                engineDraft = ClientSettings.deriveEngineFromFlags(state.engineDraft, nextFlags)
            )
        }
    }

    fun upsertFlag(key: String, value: String, category: FlagCategory = FlagCategory.CUSTOM): Boolean {
        val trimmedKey = key.trim()
        val trimmedValue = value.trim()
        if (trimmedKey.isEmpty() || trimmedValue.isEmpty()) {
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_e0f1be, "Flag 名称与值不能为空"))
            return false
        }
        val allowlisted = ClientSettings.allowed(trimmedKey)
        try { ClientSettings.validate(FastFlagEntry(trimmedKey, trimmedValue, category, allowlisted)) }
        catch (e: IllegalArgumentException) { postSnackbar(e.message ?: AppStrings.get(R.string.ui_viewmodel_fd9833, "无效的 Flag")); return false }

        _uiState.update { state ->
            var activeNextFlags: List<FastFlagEntry> = state.activeFlags
            val updatedProfiles = state.profilesDraft.map { profile ->
                if (profile.id != state.activeProfileId) profile
                else {
                    val exists = profile.flags.any { it.key.equals(trimmedKey, ignoreCase = true) }
                    val nextFlags = if (exists) {
                        profile.flags.map { entry ->
                            if (entry.key.equals(trimmedKey, ignoreCase = true)) {
                                ClientSettings.validate(entry.copy(key = trimmedKey, value = trimmedValue, category = category))
                            } else entry
                        }
                    } else {
                        listOf(
                            ClientSettings.validate(
                                FastFlagEntry(
                                    key = trimmedKey,
                                    value = trimmedValue,
                                    category = category,
                                    allowlisted = allowlisted
                                )
                            )
                        ) + profile.flags
                    }
                    activeNextFlags = nextFlags
                    profile.copy(flags = nextFlags)
                }
            }
            state.copy(
                profilesDraft = updatedProfiles,
                engineDraft = ClientSettings.deriveEngineFromFlags(state.engineDraft, activeNextFlags)
            )
        }
        return true
    }

    fun removeFlag(key: String) {
        _uiState.update { state ->
            var activeNextFlags: List<FastFlagEntry> = state.activeFlags
            val updatedProfiles = state.profilesDraft.map { profile ->
                if (profile.id != state.activeProfileId) profile
                else {
                    val nextFlags = profile.flags.filterNot { it.key.equals(key, true) }
                    activeNextFlags = nextFlags
                    profile.copy(flags = nextFlags)
                }
            }
            state.copy(
                profilesDraft = updatedProfiles,
                engineDraft = ClientSettings.deriveEngineFromFlags(state.engineDraft, activeNextFlags)
            )
        }
    }

    fun toggleQuickFlagPreset(preset: QuickFlagPreset) {
        val exists = _uiState.value.activeFlags.any { it.key.equals(preset.key, ignoreCase = true) }
        if (exists) {
            removeFlag(preset.key)
        } else {
            upsertFlag(preset.key, preset.value, preset.category)
        }
    }

    fun clearActiveProfileFlags() {
        _uiState.update { state ->
            val updated = state.profilesDraft.map { profile ->
                if (profile.id == state.activeProfileId) profile.copy(flags = emptyList()) else profile
            }
            state.copy(
                profilesDraft = updated,
                engineDraft = ClientSettings.deriveEngineFromFlags(state.engineDraft, emptyList())
            )
        }
    }

    fun updateJsonEditorDraft(text: String) {
        _uiState.update { it.copy(jsonEditorDraft = text) }
    }

    private suspend fun replaceDraft(json: String) {
        val flags = withContext(Dispatchers.Default) { ClientSettings.parse(json) }
        _uiState.update { state ->
            state.copy(
                activeSheet = ActiveSheet.NONE,
                profilesDraft = state.profilesDraft.map {
                    if (it.id == state.activeProfileId) it.copy(flags = flags) else it
                },
                engineDraft = ClientSettings.deriveEngineFromFlags(state.engineDraft, flags)
            )
        }
        postSnackbar(AppStrings.get(R.string.ui_viewmodel_4a3c4e, "已导入 ${flags.size} 项，保存后生效", flags.size))
    }

    fun applyJsonEditorDraft() = task { replaceDraft(_uiState.value.jsonEditorDraft) }

    private suspend fun save(state: FlowstrapUiState): OpResult {
        val result = bridge.flags.saveEngineAndFlags(
            state.engineDraft, state.profilesDraft, state.activeProfileId
        )
        if (result.success) {
            val savedEngine = bridge.flags.engineConfig.value
            val savedProfiles = bridge.flags.profiles.value
            val savedActiveId = bridge.flags.activeProfileId.value
            _uiState.update { current ->
                current.copy(
                    savedEngine = savedEngine,
                    engineDraft = if (current.engineDraft == state.engineDraft) savedEngine else current.engineDraft,
                    savedProfiles = savedProfiles,
                    profilesDraft = if (current.profilesDraft == state.profilesDraft) savedProfiles else current.profilesDraft,
                    savedActiveProfileId = savedActiveId,
                    activeProfileId = if (current.activeProfileId == state.activeProfileId) savedActiveId else current.activeProfileId
                )
            }
        }
        return result
    }
    fun saveAllChanges() = task { postSnackbar(save(_uiState.value).message) }

    fun resetUnsavedChanges() {
        _uiState.update { state ->
            state.copy(
                engineDraft = state.savedEngine,
                profilesDraft = state.savedProfiles,
                activeProfileId = state.savedActiveProfileId
            )
        }
        postSnackbar(AppStrings.get(R.string.ui_viewmodel_cc681c, "已重置未保存的修改"))
    }

    // --- Mods & Fonts ---

    fun downloadCatalogMod(modId: String) {
        if (_uiState.value.modDownload != null) {
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_7f2dcd, "正在下载 ${_uiState.value.modDownload?.modName ?: AppStrings.get(R.string.fallback_resource, "资源")}，请稍候", _uiState.value.modDownload?.modName ?: AppStrings.get(R.string.fallback_resource, "资源")))
            return
        }
        task {
            val res = bridge.mods.downloadCatalogMod(modId)
            postSnackbar(res.message)
        }
    }

    fun toggleLocalMod(modId: String, enabled: Boolean) {
        task {
            val res = bridge.mods.toggleLocalMod(modId, enabled)
            if (!res.success) postSnackbar(res.message)
        }
    }

    fun removeLocalMod(modId: String) {
        task {
            val res = bridge.mods.removeLocalMod(modId)
            postSnackbar(res.message)
        }
    }

    fun importLocalModArchive(document: String) {
        task {
            val res = bridge.mods.importLocalArchive(document)
            postSnackbar(res.message)
        }
    }

    fun importFont(document: String) = task { postSnackbar(bridge.mods.importFont(document).message) }

    fun selectFontOption(option: FontOption) {
        task {
            val next = _uiState.value.fontConfig.copy(
                selectedFont = option,
                customFontName = null
            )
            val res = bridge.mods.updateFontConfig(next)
            postSnackbar(res.message)
        }
    }

    fun selectFontScope(scope: FontScope) {
        task {
            val res = bridge.mods.updateFontConfig(_uiState.value.fontConfig.copy(scope = scope))
            if (!res.success) postSnackbar(res.message)
        }
    }

    fun selectSoundPreset(preset: SoundPreset) {
        task {
            val res = bridge.mods.updateSoundPreset(preset)
            postSnackbar(res.message)
        }
    }

    fun selectCursorStyle(style: CursorStyle) {
        task {
            val res = bridge.mods.updateCursorStyle(style)
            postSnackbar(res.message)
        }
    }

    fun applyModsToRoblox(uninstallMode: RepackUninstallMode = RepackUninstallMode.SYSTEM_PROMPT) {
        task {
            val res = bridge.mods.applyAllToRoblox(uninstallMode)
            postSnackbar(res.message)
        }
    }

    fun restoreOriginalRobloxFiles(uninstallMode: RepackUninstallMode = RepackUninstallMode.SYSTEM_PROMPT) {
        task {
            val res = bridge.mods.restoreOriginalFiles(uninstallMode)
            postSnackbar(res.message)
        }
    }

    fun triggerRepackUninstall(mode: RepackUninstallMode) {
        task {
            val res = bridge.mods.triggerTargetUninstall(mode)
            postSnackbar(res.message)
        }
    }

    fun commitStagedRepackInstall() {
        task {
            val res = bridge.mods.commitStagedRepackInstall()
            postSnackbar(res.message)
        }
    }

    fun exportRepackedPackage(document: String) {
        task {
            val res = bridge.mods.exportRepackedPackage(document)
            postSnackbar(res.message)
        }
    }

    fun clearRepackBackup() {
        task {
            val res = bridge.mods.clearRepackBackup()
            postSnackbar(res.message)
        }
    }

    fun setExperimentalRepackFpsUnlock(enabled: Boolean) {
        task {
            val res = bridge.mods.setExperimentalRepackFpsUnlock(enabled)
            postSnackbar(res.message)
        }
    }

    fun setCoexistRepack(enabled: Boolean) {
        task {
            val res = bridge.mods.setCoexistRepack(enabled)
            postSnackbar(res.message)
        }
    }

    // --- Appearance & Theme ---

    private fun updateTheme(transform: (ThemeConfig) -> ThemeConfig) {
        var nextConfig: ThemeConfig? = null
        _uiState.update { state ->
            val updated = transform(state.themeConfig)
            nextConfig = updated
            state.copy(themeConfig = updated)
        }
        val persisted = nextConfig ?: return
        viewModelScope.launch {
            bridge.theme.updateThemeConfig(persisted)
        }
    }

    fun setThemeSeedMode(mode: ThemeSeedMode) = updateTheme { it.copy(seedMode = mode) }
    fun setDarkMode(mode: DarkModePreference) = updateTheme { it.copy(darkMode = mode) }
    fun toggleQuickDarkMode() {
        val current = _uiState.value.themeConfig.darkMode
        val next = if (current == DarkModePreference.DARK) DarkModePreference.LIGHT else DarkModePreference.DARK
        setDarkMode(next)
    }
    fun setPaletteStyle(style: MonetPaletteStyle) = updateTheme { it.copy(paletteStyle = style) }
    fun setContrast(contrast: ContrastPreference) = updateTheme { it.copy(contrast = contrast) }
    fun setFixedSeedHex(hex: String) {
        val clean = hex.filterNot { it.isWhitespace() }.removePrefix("#")
        val normalized = when (clean.length) {
            3 -> "#" + clean.map { "$it$it" }.joinToString("").uppercase()
            6 -> "#${clean.uppercase()}"
            8 -> "#${clean.substring(2).uppercase()}"
            else -> return
        }
        if (!normalized.matches(Regex("#[0-9A-F]{6}"))) return
        updateTheme { it.copy(seedMode = ThemeSeedMode.FIXED, fixedSeedHex = normalized) }
    }
    fun setExpressiveMotion(enabled: Boolean) = updateTheme { it.copy(expressiveMotion = enabled) }

    fun shuffleTimeSeed() {
        _uiState.update { state ->
            val period = TimePalette.currentPeriod()
            val next = TimePalette.chooseColor(period, previousHex = state.currentTimeSeed.hex)
            state.copy(
                currentTimePeriod = period,
                currentTimeSeed = next,
                localClock = TimePalette.formatLocalClock()
            )
        }
    }

    fun useCurrentTimeSeedAsFixed() {
        val hex = _uiState.value.currentTimeSeed.hex
        setFixedSeedHex(hex)
        postSnackbar(AppStrings.get(R.string.ui_viewmodel_74ac17, "已将「${_uiState.value.currentTimeSeed.name}」设为固定主色", _uiState.value.currentTimeSeed.name))
    }

    fun checkRobloxUpdates(target: RobloxTarget = _uiState.value.selectedTarget) {
        viewModelScope.launch {
            val result = bridge.robloxUpdates.check(target)
            _uiState.update { it.copy(robloxUpdateState = result) }
            postSnackbar(result.failure ?: result.status)
        }
    }

    fun downloadRobloxUpdate() {
        task { postSnackbar(bridge.robloxUpdates.downloadAndInstall().message) }
    }

    // --- Updates & Backup ---

    fun setUpdateChannel(channel: AppUpdateChannel) {
        viewModelScope.launch {
            bridge.updates.setChannel(channel)
        }
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            val state = bridge.updates.checkForUpdates()
            postSnackbar(state.failure ?: if (state.hasUpdate) AppStrings.get(R.string.ui_viewmodel_f3338d, "发现新版本：${state.latestVersion}", state.latestVersion) else AppStrings.get(R.string.ui_viewmodel_db620f, "当前已是最新版本"))
        }
    }

    fun downloadUpdate() {
        task {
            val res = bridge.updates.downloadAndInstallUpdate()
            postSnackbar(res.message)
        }
    }

    fun exportJson(document: String, backup: Boolean) = task {
        val state = _uiState.value
        val json = if (backup) {
            check(!state.hasUnsavedChanges) { AppStrings.get(R.string.ui_viewmodel_988864, "请先保存或重置修改，再导出完整备份") }
            bridge.backup.exportFullBackupJson()
        } else withContext(Dispatchers.Default) { ClientSettings.merge(state.engineDraft, state.activeFlags).toString() }
        postSnackbar(requireNotNull(bridge.documents).writeJson(document, json).message)
    }

    fun importJson(document: String, backup: Boolean) = task {
        val json = requireNotNull(bridge.documents).readJson(document)
        if (backup) {
            check(!_uiState.value.hasUnsavedChanges) { AppStrings.get(R.string.ui_viewmodel_958590, "请先保存或重置当前修改") }
            val result = bridge.backup.importFullBackupJson(json)
            postSnackbar(result.message)
        } else replaceDraft(json)
    }

    // --- Game Floating Overlay ---

    fun toggleOverlay() {
        viewModelScope.launch {
            val running = _uiState.value.overlayRuntime.running
            val res = if (running) bridge.overlay.stopOverlay() else bridge.overlay.startOverlay()
            postSnackbar(res.message)
        }
    }

    fun openOverlayPermissionSettings() {
        val res = bridge.overlay.openOverlayPermissionSettings()
        postSnackbar(res.message)
    }

    fun updateOverlayConfig(transform: (OverlayConfig) -> OverlayConfig) {
        var nextConfig: OverlayConfig? = null
        _uiState.update { state ->
            val updated = transform(state.overlayConfig)
            nextConfig = updated
            state.copy(overlayConfig = updated)
        }
        val persisted = nextConfig ?: return
        viewModelScope.launch {
            bridge.overlay.updateConfig(persisted)
        }
    }

    fun toggleOverlayTouchLock() {
        viewModelScope.launch {
            val next = !_uiState.value.overlayConfig.touchThroughLocked
            val res = bridge.overlay.setTouchLocked(next)
            postSnackbar(res.message)
        }
    }

    fun toggleRobloxBuiltInPerfStats(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(overlayConfig = state.overlayConfig.copy(robloxBuiltInPerfStats = enabled))
        }
        viewModelScope.launch {
            val res = bridge.overlay.setRobloxBuiltInPerfStats(enabled)
            postSnackbar(res.message)
        }
    }

    fun previewOverlayNotice() {
        bridge.overlay.postNotice(
            title = AppStrings.get(R.string.ui_viewmodel_f0d821, "灵动岛预览"),
            subtitle = AppStrings.get(R.string.ui_viewmodel_35eca4, "帧率、延迟和游戏通知会在这里显示"),
            badge = "M3E"
        )
    }

    // --- Friend Request Monitor (Root-only) ---

    fun updateFriendMonitorConfig(transform: (FriendMonitorConfig) -> FriendMonitorConfig) {
        val current = _uiState.value.friendMonitorConfig
        val next = transform(current)
        viewModelScope.launch {
            val res = bridge.friendMonitor.updateConfig(next)
            if (!res.success || next.enabled != current.enabled || next.mode != current.mode) {
                postSnackbar(res.message)
            }
        }
    }

    fun refreshFriendRequestsNow() {
        viewModelScope.launch {
            val res = bridge.friendMonitor.refreshNow()
            postSnackbar(res.message)
        }
    }

    fun acceptFriendRequest(userId: Long) {
        viewModelScope.launch {
            val res = bridge.friendMonitor.acceptRequest(userId)
            postSnackbar(res.message)
        }
    }

    fun declineFriendRequest(userId: Long) {
        viewModelScope.launch {
            val res = bridge.friendMonitor.declineRequest(userId)
            postSnackbar(res.message)
        }
    }

    // --- Demo Controls ---

    fun setSimulatedPrivilegeMode(mode: PrivilegeMode) {
        val controls = bridge.demoControls ?: return
        viewModelScope.launch {
            controls.setSimulatedPrivilegeMode(mode)
            postSnackbar(AppStrings.get(R.string.ui_viewmodel_0d2a92, "演示模拟：已切换为「${mode.label}」", mode.label))
        }
    }

    fun setSimulatedAppInstalled(target: RobloxTarget, installed: Boolean) {
        val controls = bridge.demoControls ?: return
        viewModelScope.launch {
            controls.setSimulatedAppInstalled(target, installed)
        }
    }
}

package com.flowstrap.mobile.domain.bridge

import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.AppUpdateState
import com.flowstrap.mobile.domain.model.CatalogMod
import com.flowstrap.mobile.domain.model.CursorStyle
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.FlagProfile
import com.flowstrap.mobile.domain.model.FpsDiagnosticState
import com.flowstrap.mobile.domain.model.FriendMonitorConfig
import com.flowstrap.mobile.domain.model.FriendMonitorState
import com.flowstrap.mobile.domain.model.GameFontConfig
import com.flowstrap.mobile.domain.model.HelperStatus
import com.flowstrap.mobile.domain.model.InstalledAppInfo
import com.flowstrap.mobile.domain.model.LaunchLogEntry
import com.flowstrap.mobile.domain.model.LaunchResult
import com.flowstrap.mobile.domain.model.ModDownloadState
import com.flowstrap.mobile.domain.model.ModPack
import com.flowstrap.mobile.domain.model.ModRepackState
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RecentExperience
import com.flowstrap.mobile.domain.model.RepackUninstallMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.RobloxUpdateState
import com.flowstrap.mobile.domain.model.SoundPreset
import com.flowstrap.mobile.domain.model.ThemeConfig
import kotlinx.coroutines.flow.StateFlow
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Detects, switches, and launches Roblox Android packages (Global & VNG).
 *
 * Real Android implementation notes:
 * - Query PackageManager for [RobloxTarget.GLOBAL] (`com.roblox.client`) and [RobloxTarget.VNG] (`com.roblox.client.vnggames`).
 * - Deep-link joining uses `roblox://experiences/start?placeId=<id>` targeting the selected package.
 */
interface RobloxTargetBridge {
    val installedApps: StateFlow<List<InstalledAppInfo>>
    val selectedTarget: StateFlow<RobloxTarget>
    val recentExperiences: StateFlow<List<RecentExperience>>
    val launchLogs: StateFlow<List<LaunchLogEntry>>

    suspend fun refreshInstalledApps(): List<InstalledAppInfo>
    suspend fun selectTarget(target: RobloxTarget)
    suspend fun launchRoblox(placeIdOrUrl: String? = null): LaunchResult
    suspend fun togglePinExperience(placeId: String)
    suspend fun clearRecentExperiences()
}

/**
 * Manages Android privilege tiers (None / Shizuku / ADB Helper / Root), inspired by Voidstrap's
 * `Helper.java` + `libvoidstrap_helper.so` daemon model.
 *
 * Real Android implementation notes:
 * - Shizuku: bind via `rikka.shizuku.Shizuku` and spawn native `libflowstrap_helper.so` in privileged shell.
 * - ADB Helper: verify local socket / PID of helper started via `adb shell`.
 * - Root: probe `su -c id` (Magisk / KernelSU / APatch).
 */
interface HelperBridge {
    val status: StateFlow<HelperStatus>

    suspend fun refreshStatus(): HelperStatus
    suspend fun requestShizukuAuthorization(): OpResult
    suspend fun verifyAdbHelper(): OpResult
    suspend fun detectRootAccess(): OpResult
    suspend fun stopHelper(): OpResult
    suspend fun markTargetAsGame(target: RobloxTarget): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_29ceb5, "当前环境不支持"))
}

/**
 * Reads & writes Roblox FastFlags (`ClientAppSettings.json`) and Android high-refresh-rate system flags.
 *
 * Real Android implementation notes:
 * - Write active profile JSON to `/data/local/tmp/ClientAppSettings.json` (via Helper/Root) and sync to target data dir.
 * - Toggle `debug.graphics.game_default_frame_rate.disabled` via `setprop` when [EngineConfig.unlockAndroid60HzCap] changes.
 */
interface FlagRepository {
    val engineConfig: StateFlow<EngineConfig>
    val profiles: StateFlow<List<FlagProfile>>
    val activeProfileId: StateFlow<String>

    suspend fun saveEngineAndFlags(
        engineConfig: EngineConfig,
        profiles: List<FlagProfile>,
        activeProfileId: String
    ): OpResult

    suspend fun exportProfileJson(profileId: String): String
    suspend fun importProfileJson(profileId: String, rawJson: String): OpResult
}

/**
 * Manages community catalog mods, local mod packs, audio/cursor presets, and game fonts.
 *
 * Real Android implementation notes:
 * - Download/extract local packs into app private storage (available even without Root).
 * - Applying overlays / fonts into Roblox app data or patched APK requires [PrivilegeMode.ROOT].
 */
interface ModRepository {
    val catalogMods: StateFlow<List<CatalogMod>>
    val localMods: StateFlow<List<ModPack>>
    val fontConfig: StateFlow<GameFontConfig>
    val soundPreset: StateFlow<SoundPreset>
    val cursorStyle: StateFlow<CursorStyle>
    val downloadState: StateFlow<ModDownloadState?>
    val repackState: StateFlow<ModRepackState>

    suspend fun refreshCatalog(): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_f5e13b, "社区目录不可用"))
    suspend fun refreshRepackState() {}
    suspend fun importFont(document: String): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_b16f5f, "无法导入字体"))
    suspend fun downloadCatalogMod(modId: String): OpResult
    suspend fun toggleLocalMod(modId: String, enabled: Boolean): OpResult
    suspend fun removeLocalMod(modId: String): OpResult
    suspend fun importLocalArchive(displayName: String): OpResult
    suspend fun updateFontConfig(config: GameFontConfig): OpResult
    suspend fun updateSoundPreset(preset: SoundPreset): OpResult
    suspend fun updateCursorStyle(style: CursorStyle): OpResult
    suspend fun applyAllToRoblox(uninstallMode: RepackUninstallMode = RepackUninstallMode.SYSTEM_PROMPT): OpResult
    suspend fun restoreOriginalFiles(uninstallMode: RepackUninstallMode = RepackUninstallMode.SYSTEM_PROMPT): OpResult
    suspend fun triggerTargetUninstall(mode: RepackUninstallMode): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_29ceb5, "当前环境不支持"))
    suspend fun commitStagedRepackInstall(): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_447c7b, "没有待安装的重打包"))
    suspend fun exportRepackedPackage(document: String): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_e33aeb, "不支持导出安装包"))
    suspend fun clearRepackBackup(): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_80b208, "没有可清理的备份"))
    suspend fun setExperimentalRepackFpsUnlock(enabled: Boolean): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_29ceb5, "当前环境不支持"))
    suspend fun setCoexistRepack(enabled: Boolean): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_29ceb5, "当前环境不支持"))
}

/**
 * Persists M3E Monet theme preferences and onboarding completion state (DataStore / SharedPreferences).
 */
interface ThemePreferencesStore {
    val themeConfig: StateFlow<ThemeConfig>
    val onboardingCompleted: StateFlow<Boolean>

    suspend fun updateThemeConfig(config: ThemeConfig)
    suspend fun setOnboardingCompleted(completed: Boolean)
}

/**
 * Checks and downloads Flowstrap Mobile launcher releases across Daily / Alpha / Stable channels.
 */
interface RobloxUpdateBridge {
    val state: StateFlow<RobloxUpdateState>
    suspend fun check(target: RobloxTarget): RobloxUpdateState
    suspend fun downloadAndInstall(): OpResult
}

interface AppUpdateBridge {
    val updateState: StateFlow<AppUpdateState>

    suspend fun setChannel(channel: AppUpdateChannel)
    suspend fun checkForUpdates(): AppUpdateState
    suspend fun downloadAndInstallUpdate(): OpResult
}

/**
 * Exports and imports full launcher configuration backups (Engine + FastFlags + Theme).
 */
interface ConfigBackupBridge {
    suspend fun exportFullBackupJson(): String
    suspend fun importFullBackupJson(rawJson: String): OpResult
}

/**
 * Optional demo-only controller exposed by [com.flowstrap.mobile.data.mock.MockFlowstrapBridge]
 * so reviewers can simulate privilege tiers and Roblox installation states in UI previews.
 * Real production bridge implementations can return `null` for [FlowstrapMobileBridge.demoControls].
 */
interface DemoSimulationControls {
    suspend fun setSimulatedPrivilegeMode(mode: PrivilegeMode)
    suspend fun setSimulatedAppInstalled(target: RobloxTarget, installed: Boolean)
}

/**
 * Controls the floating M3E game HUD overlay (status pill, Dynamic Island notices, and in-game drawer).
 */
interface OverlayBridge {
    val config: StateFlow<OverlayConfig>
    val runtimeState: StateFlow<OverlayRuntimeState>

    suspend fun updateConfig(config: OverlayConfig)
    fun refreshPermission(): Boolean
    fun openOverlayPermissionSettings(): OpResult
    suspend fun startOverlay(): OpResult
    suspend fun stopOverlay(): OpResult
    suspend fun setTouchLocked(locked: Boolean): OpResult
    suspend fun setRobloxBuiltInPerfStats(enabled: Boolean): OpResult = OpResult(false, AppStrings.get(R.string.dom_bridges_29ceb5, "当前环境不支持"))
    fun postNotice(title: String, subtitle: String = "", badge: String = "", isAlert: Boolean = false)
}

/**
 * Monitors incoming Roblox friend requests for the locally logged-in game account (Root-only).
 */
interface FriendMonitorBridge {
    val config: StateFlow<FriendMonitorConfig>
    val state: StateFlow<FriendMonitorState>

    suspend fun updateConfig(config: FriendMonitorConfig): OpResult
    suspend fun refreshNow(): OpResult
    suspend fun acceptRequest(userId: Long): OpResult
    suspend fun declineRequest(userId: Long): OpResult
}

interface FpsDiagnosticsBridge {
    val state: StateFlow<FpsDiagnosticState>

    suspend fun startMonitoring(): OpResult
    suspend fun stopMonitoring(): OpResult
    suspend fun captureNow(): OpResult
    suspend fun clear(): OpResult
    fun refreshReport()
}

/**
 * Single aggregated contract injected into [com.flowstrap.mobile.ui.FlowstrapViewModel].
 * To wire real Android / Shizuku / Root / Rust JNI logic, implement this interface and swap it
 * in [com.flowstrap.mobile.di.AppContainer].
 */
interface FlowstrapMobileBridge {
    val documents: DocumentBridge? get() = null
    val diagnostics: FpsDiagnosticsBridge? get() = null
    val robloxTarget: RobloxTargetBridge
    val helper: HelperBridge
    val flags: FlagRepository
    val mods: ModRepository
    val overlay: OverlayBridge
    val friendMonitor: FriendMonitorBridge
    val theme: ThemePreferencesStore
    val updates: AppUpdateBridge
    val robloxUpdates: RobloxUpdateBridge
    val backup: ConfigBackupBridge
    val demoControls: DemoSimulationControls? get() = null
}

/** Opaque SAF handles, never filesystem paths supplied by a document provider. */
interface DocumentBridge {
    suspend fun readJson(document: String): String
    suspend fun writeJson(document: String, json: String): OpResult
    suspend fun writeText(document: String, text: String): OpResult = writeJson(document, text)
}

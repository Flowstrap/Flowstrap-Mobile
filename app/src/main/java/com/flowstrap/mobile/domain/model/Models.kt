package com.flowstrap.mobile.domain.model

import kotlinx.serialization.Serializable

/**
 * Supported Roblox Android client targets (aligned with Voidstrap Android).
 */
enum class RobloxTarget(
    val packageName: String,
    val displayName: String,
    val shortName: String,
    val storeUrl: String,
    val isCoexist: Boolean = false
) {
    GLOBAL(
        packageName = "com.roblox.client",
        displayName = "Roblox（国际版）",
        shortName = "国际版",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client"
    ),
    GLOBAL_COEXIST(
        packageName = "com.roblox.client.flowstrap",
        displayName = "Roblox（国际共存版）",
        shortName = "国际共存版",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client",
        isCoexist = true
    ),
    VNG(
        packageName = "com.roblox.client.vnggames",
        displayName = "Roblox VNG（越南服）",
        shortName = "VNG",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client.vnggames"
    ),
    VNG_COEXIST(
        packageName = "com.roblox.client.vnggames.flowstrap",
        displayName = "Roblox VNG（共存版）",
        shortName = "VNG 共存版",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client.vnggames",
        isCoexist = true
    );

    val sourceTarget: RobloxTarget
        get() = when (this) {
            GLOBAL, GLOBAL_COEXIST -> GLOBAL
            VNG, VNG_COEXIST -> VNG
        }

    val coexistTarget: RobloxTarget
        get() = when (this) {
            GLOBAL, GLOBAL_COEXIST -> GLOBAL_COEXIST
            VNG, VNG_COEXIST -> VNG_COEXIST
        }

    val coexistAppLabel: String
        get() = when (sourceTarget) {
            VNG -> "Roblox VNG (Flowstrap)"
            else -> "Roblox (Flowstrap)"
        }
}

data class InstalledAppInfo(
    val target: RobloxTarget,
    val installed: Boolean,
    val versionName: String?,
    val versionCode: Long?,
    val abi: String = "未知"
)

/**
 * Android privilege tiers (aligned with Voidstrap Android Helper / Root architecture).
 * - NONE: Basic launcher only (can launch Roblox & deep-link games, cannot write /data/local/tmp or patch APK/data).
 * - SHIZUKU: Privileged helper started via Shizuku Binder (can write ClientAppSettings.json & unlock Android 60Hz cap).
 * - ADB_HELPER: Privileged helper started via Wireless Debugging / PC ADB shell.
 * - ROOT: Magisk / KernelSU / APatch root access (full FastFlags + Mods + Game Fonts + APK/data patching).
 */
enum class PrivilegeMode(
    val label: String,
    val shortLabel: String,
    val canSyncFlags: Boolean,
    val canUnlockRefreshRate: Boolean,
    val canApplyMods: Boolean
) {
    NONE(
        label = "基础模式",
        shortLabel = "基础模式",
        canSyncFlags = false,
        canUnlockRefreshRate = false,
        canApplyMods = false
    ),
    SHIZUKU(
        label = "Shizuku 已连接",
        shortLabel = "Shizuku",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = false
    ),
    ADB_HELPER(
        label = "ADB 助手已连接",
        shortLabel = "ADB 助手",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = false
    ),
    ROOT(
        label = "Root 已授权",
        shortLabel = "Root",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = true
    )
}

data class HelperStatus(
    val mode: PrivilegeMode,
    val helperRunning: Boolean,
    val shizukuInstalled: Boolean,
    val shizukuRunning: Boolean,
    val shizukuAuthorized: Boolean = false,
    val rootProvider: String? = null,
    val lastSyncedPath: String? = null,
    val adbStartCommand: String = "adb shell sh /sdcard/Android/data/com.flowstrap.mobile/files/start_helper.sh",
    val privilegedUid: Int? = null
) {
    val canPatchAppData: Boolean
        get() = mode == PrivilegeMode.ROOT || (mode == PrivilegeMode.SHIZUKU && privilegedUid == 0)
    val isNonRootShizuku: Boolean
        get() = mode == PrivilegeMode.SHIZUKU && !canPatchAppData
}

enum class RepackUninstallMode(val label: String, val description: String) {
    AUTO_SILENT("自动卸载", "打包后由 Shizuku 或 ADB 直接卸载原版并安装"),
    SYSTEM_PROMPT("系统确认卸载", "打包后弹出系统卸载框，确认后回来安装"),
    MANUAL("手动卸载", "仅暂存安装包，可自行卸载或先导出")
}

enum class ModRepackStage {
    IDLE,
    BACKING_UP,
    PATCHING,
    SIGNING,
    UNINSTALLING,
    AWAITING_UNINSTALL,
    READY_TO_INSTALL,
    INSTALLING,
    SUCCEEDED,
    FAILED
}

data class ModRepackState(
    val stage: ModRepackStage = ModRepackStage.IDLE,
    val progress: Float? = null,
    val detail: String = "",
    val hasPristineBackup: Boolean = false,
    val backupVersionName: String? = null,
    val backupSizeBytes: Long = 0L,
    val installedUsesFlowstrapSignature: Boolean = false,
    val hasStagedInstall: Boolean = false,
    val stagedIsRestore: Boolean = false,
    val stagedAssetCount: Int = 0,
    val stagedSplitCount: Int = 0,
    val stagedVersionName: String? = null,
    val experimentalFpsUnlockEnabled: Boolean = false,
    val coexistRepackEnabled: Boolean = false,
    val preferredInstallerName: String? = null,
    val bakedFpsCap: Int? = null
) {
    val isBusy: Boolean
        get() = stage in setOf(
            ModRepackStage.BACKING_UP,
            ModRepackStage.PATCHING,
            ModRepackStage.SIGNING,
            ModRepackStage.UNINSTALLING,
            ModRepackStage.INSTALLING
        )

    fun needsRepackForFps(targetFpsCap: Int): Boolean =
        experimentalFpsUnlockEnabled &&
            installedUsesFlowstrapSignature &&
            bakedFpsCap != null &&
            targetFpsCap > 0 &&
            bakedFpsCap != targetFpsCap
}

fun formatFpsCapLabel(fps: Int): String = when (fps) {
    0 -> "默认"
    EngineConfig.UNLIMITED_FPS -> "无限制"
    else -> "$fps FPS"
}

enum class EnginePreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val summaryChip: String
) {
    BALANCED("balanced", "默认均衡", "跟随系统画质与帧率", "均衡"),
    BATTERY("battery", "省电流畅", "锁定 60 帧，降低画质减少发热", "60 FPS"),
    COMPETITIVE("competitive", "高帧竞技", "120 帧，关闭抗锯齿和草地", "120 FPS"),
    HIGH_VISUAL("high_visual", "高清画质", "开启 Future 光照和 4x 抗锯齿", "高画质")
}

enum class GraphicsApi(val label: String, val flagValue: String) {
    AUTO("自动选择", "Auto"),
    VULKAN("Vulkan（推荐）", "Vulkan"),
    OPENGL_ES("OpenGL ES 3", "OpenGLES")
}

enum class LightingTechnology(val label: String) {
    DEFAULT("默认"),
    VOXEL("Voxel（体素）"),
    SHADOW_MAP("ShadowMap（阴影贴图）"),
    FUTURE("Future（未来光照）")
}

enum class TextureQuality(val label: String) {
    DEFAULT("默认"),
    LOW("低（省显存）"),
    MEDIUM("中"),
    HIGH("高")
}

enum class MsaaLevel(val label: String, val value: Int) {
    AUTO("自动", 0),
    OFF("关闭", 1),
    X2("2x", 2),
    X4("4x", 4)
}

@Serializable
data class EngineConfig(
    val activePreset: EnginePreset = EnginePreset.BALANCED,
    val fpsCap: Int = 0, // 0 = system default, 9999 = unlimited
    val unlockAndroid60HzCap: Boolean = false,
    val graphicsApi: GraphicsApi = GraphicsApi.AUTO,
    val lightingTechnology: LightingTechnology = LightingTechnology.DEFAULT,
    val textureQuality: TextureQuality = TextureQuality.DEFAULT,
    val msaa: MsaaLevel = MsaaLevel.AUTO,
    val simplifyGrass: Boolean = false,
    val greySky: Boolean = false,
    val disableShadows: Boolean = false
) {
    companion object {
        const val UNLIMITED_FPS = 9999
        fun isValidFpsCap(fps: Int): Boolean = fps in 0..360 || fps == UNLIMITED_FPS
    }
}

enum class FlagCategory(val label: String) {
    ALL("全部"),
    RENDER("渲染"),
    UI("界面"),
    NETWORK("网络"),
    CUSTOM("自定义")
}

@Serializable
data class FastFlagEntry(
    val key: String,
    val value: String,
    val category: FlagCategory,
    val allowlisted: Boolean,
    val note: String = ""
)

@Serializable
data class FlagProfile(
    val id: String,
    val name: String,
    val flags: List<FastFlagEntry>
)

data class QuickFlagPreset(
    val key: String,
    val label: String,
    val value: String,
    val category: FlagCategory,
    val allowlisted: Boolean = true
)

@Serializable
data class ModPack(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val category: String,
    val sizeMb: Double,
    val enabled: Boolean,
    val description: String,
    val hasConflict: Boolean = false,
    val conflictHint: String? = null
)

data class CatalogMod(
    val id: String,
    val name: String,
    val author: String,
    val version: String,
    val category: String,
    val source: String,
    val sizeMb: Double,
    val downloads: String,
    val summary: String,
    val installed: Boolean = false,
    val hasUpdate: Boolean = false
)

enum class ModDownloadStage(val label: String) {
    DOWNLOADING("正在下载"),
    VERIFYING("正在校验"),
    EXTRACTING("正在解压安装")
}

data class ModDownloadState(
    val modId: String,
    val modName: String,
    val stage: ModDownloadStage = ModDownloadStage.DOWNLOADING,
    val progress: Float? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

enum class SoundPreset(val label: String) {
    DEFAULT("游戏默认"),
    CLASSIC_OOF("经典 Oof 音效"),
    CLEAN_UI("清脆界面提示音")
}

enum class CursorStyle(val label: String) {
    DEFAULT("默认指针"),
    CLASSIC_2013("经典 2013 光标"),
    MINIMAL_DOT("极简圆点准星")
}

enum class FontOption(val id: String, val label: String, val previewSample: String) {
    DEFAULT("default", "游戏默认字体", "Flowstrap Roblox 默认字形 123456"),
    INTER("inter", "Inter", "Flowstrap 清晰无衬线排版 123456"),
    NOTO_SANS_SC("noto_sc", "思源黑体（Noto Sans SC）", "Flowstrap 中文排版预览 123456"),
    JETBRAINS_MONO("jb_mono", "JetBrains Mono", "FPS: 120 | PING: 38ms | FFLAG_OK"),
    LOCAL_CUSTOM("local", "本地导入字体 (.ttf / .otf)", "Flowstrap 自定义本地字库预览")
}

enum class FontScope(val label: String) {
    UI_ONLY("仅界面与聊天文字"),
    ALL_GAME_TEXT("全部游戏内字体")
}

@Serializable
data class GameFontConfig(
    val selectedFont: FontOption = FontOption.DEFAULT,
    val customFontName: String? = null,
    val scope: FontScope = FontScope.UI_ONLY
)

enum class ThemeSeedMode(val label: String) {
    WALLPAPER("系统莫奈"),
    TIME("时段"),
    FIXED("固定")
}

enum class DarkModePreference(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色")
}

enum class MonetPaletteStyle(val label: String) {
    EXPRESSIVE("Expressive"),
    TONAL_SPOT("Tonal Spot"),
    VIBRANT("Vibrant"),
    MONOCHROME("Monochrome")
}

enum class ContrastPreference(val label: String, val contrastLevel: Double) {
    STANDARD("标准", 0.0),
    MEDIUM("中等", 0.5),
    HIGH("高", 1.0)
}

@Serializable
data class ThemeConfig(
    val seedMode: ThemeSeedMode = ThemeSeedMode.WALLPAPER,
    val darkMode: DarkModePreference = DarkModePreference.SYSTEM,
    val paletteStyle: MonetPaletteStyle = MonetPaletteStyle.EXPRESSIVE,
    val contrast: ContrastPreference = ContrastPreference.STANDARD,
    val fixedSeedHex: String = "#177C89",
    val expressiveMotion: Boolean = true
)

enum class AppUpdateChannel(
    val id: String,
    val label: String,
    val badgeZh: String,
    val ribbonEn: String,
    val description: String,
    val sealLobes: Int
) {
    DAILY(
        id = "daily",
        label = "Daily",
        badgeZh = "每日构建版",
        ribbonEn = "DAILY BUILD",
        description = "跟随主分支自动构建，抢先体验最新改动。",
        sealLobes = 12
    ),
    ALPHA(
        id = "alpha",
        label = "Alpha",
        badgeZh = "预览测试版",
        ribbonEn = "ALPHA PREVIEW",
        description = "阶段性测试版本，适合尝鲜。",
        sealLobes = 4
    ),
    STABLE(
        id = "stable",
        label = "Stable",
        badgeZh = "正式稳定版",
        ribbonEn = "STABLE RELEASE",
        description = "正式发布版本，日常使用最稳定。",
        sealLobes = 8
    )
}

data class RobloxUpdateState(
    val target: RobloxTarget = RobloxTarget.GLOBAL,
    val installedVersion: String? = null,
    val latestVersion: String? = null,
    val hasUpdate: Boolean = false,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadStatus: String? = null,
    val status: String = "尚未检查 Roblox 版本",
    val failure: String? = null
)

data class AppUpdateState(
    val channel: AppUpdateChannel = AppUpdateChannel.DAILY,
    val currentVersion: String = "2026.12.22 #79",
    val currentSemver: String = "v0.1.0-alpha+daily.79.2026-12-22",
    val latestVersion: String? = "2026.12.23 #82",
    val hasUpdate: Boolean = true,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadStatus: String? = null,
    val failure: String? = null,
    val releaseNotes: String = "优化 Android 15 边到边沉浸布局、增强 Shizuku 助手重连提示与莫奈主题融合度。"
)

@Serializable
data class RecentExperience(
    val placeId: String,
    val title: String,
    val subtitle: String,
    val lastPlayed: String,
    val pinned: Boolean = false
)

data class LaunchLogEntry(
    val timestamp: String,
    val level: String,
    val message: String
)

data class LaunchResult(
    val success: Boolean,
    val message: String,
    val logs: List<LaunchLogEntry>
)

data class OpResult(
    val success: Boolean,
    val message: String
)

@Serializable
data class OverlayConfig(
    val enabled: Boolean = false,
    val autoStartWithRoblox: Boolean = true,
    val onlyShowInRoblox: Boolean = true,
    val showFps: Boolean = true,
    val showPing: Boolean = true,
    val showBatteryTemp: Boolean = false,
    val showPlayTime: Boolean = false,
    val showClock: Boolean = true,
    val showIslandNotices: Boolean = true,
    val compact: Boolean = false,
    val opacityPercent: Int = 92,
    val anchorXPercent: Int = 50,
    val anchorYPercent: Int = 0,
    val touchThroughLocked: Boolean = false,
    val robloxBuiltInPerfStats: Boolean = false
)

data class OverlayNotice(
    val id: Long,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val isAlert: Boolean = false
)

data class OverlayRuntimeState(
    val hasPermission: Boolean = false,
    val screenshotAccessibilityEnabled: Boolean = false,
    val running: Boolean = false,
    val touchLocked: Boolean = false,
    val fps: Int? = null,
    val fpsIsRealFrameRate: Boolean = false,
    val pingMs: Int? = null,
    val inGameServer: Boolean = false,
    val serverEndpoint: String? = null,
    val batteryTempC: Float? = null,
    val batteryPercent: Int? = null,
    val sessionSeconds: Long = 0L,
    val robloxRunning: Boolean = false,
    val robloxForeground: Boolean = false,
    val activeNotice: OverlayNotice? = null
)

enum class FriendRequestMode(val label: String) {
    MANUAL("手动同意"),
    AUTO_ACCEPT("自动同意")
}

@Serializable
data class FriendMonitorConfig(
    val enabled: Boolean = false,
    val mode: FriendRequestMode = FriendRequestMode.MANUAL,
    val pollIntervalSeconds: Int = 15,
    val notifyInOverlay: Boolean = true
)

data class RobloxFriendRequest(
    val userId: Long,
    val username: String,
    val displayName: String,
    val sentAt: String = "",
    val originSource: String = ""
)

data class FriendMonitorState(
    val active: Boolean = false,
    val checking: Boolean = false,
    val accountUserId: Long? = null,
    val accountName: String? = null,
    val accountDisplayName: String? = null,
    val pendingRequests: List<RobloxFriendRequest> = emptyList(),
    val autoAcceptedCount: Int = 0,
    val lastError: String? = null,
    val lastCheckedLabel: String? = null
)

data class FpsDiagnosticState(
    val monitoring: Boolean = false,
    val capturing: Boolean = false,
    val startedAt: String? = null,
    val lastUpdatedAt: String? = null,
    val hookEventCount: Int = 0,
    val displayChangeCount: Int = 0,
    val snapshotCount: Int = 0,
    val reportText: String = ""
)

enum class MainDestination(val label: String) {
    HOME("概览"),
    ENGINE("引擎"),
    FLAGS("Flags"),
    MODS("Mods"),
    APPEARANCE("外观"),
    ABOUT("关于")
}

package com.flowstrap.mobile.domain.model

import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings
import kotlinx.serialization.Serializable

/**
 * Supported Roblox Android client targets (aligned with Voidstrap Android).
 */
enum class RobloxTarget(
    val packageName: String,
    private val displayNameRaw: String,
    private val shortNameRaw: String,
    val storeUrl: String,
    val isCoexist: Boolean = false
) {
    GLOBAL(
        packageName = "com.roblox.client",
        displayNameRaw = "Roblox（国际版）",
        shortNameRaw = "国际版",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client"
    ),
    GLOBAL_COEXIST(
        packageName = "com.roblox.client.flowstrap",
        displayNameRaw = "Roblox（国际共存版）",
        shortNameRaw = "国际共存版",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client",
        isCoexist = true
    ),
    VNG(
        packageName = "com.roblox.client.vnggames",
        displayNameRaw = "Roblox VNG（越南服）",
        shortNameRaw = "VNG",
        storeUrl = "https://play.google.com/store/apps/details?id=com.roblox.client.vnggames"
    ),
    VNG_COEXIST(
        packageName = "com.roblox.client.vnggames.flowstrap",
        displayNameRaw = "Roblox VNG（共存版）",
        shortNameRaw = "VNG 共存版",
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

    val displayName: String
        get() = when (this) {
            GLOBAL -> AppStrings.get(R.string.dom_models_58c3aa, "Roblox（国际版）")
            GLOBAL_COEXIST -> AppStrings.get(R.string.dom_models_a96654, "Roblox（国际共存版）")
            VNG -> AppStrings.get(R.string.dom_models_be0d36, "Roblox VNG（越南服）")
            VNG_COEXIST -> AppStrings.get(R.string.dom_models_416743, "Roblox VNG（共存版）")
        }

    val shortName: String
        get() = when (this) {
            GLOBAL -> AppStrings.get(R.string.dom_models_9121a6, "国际版")
            GLOBAL_COEXIST -> AppStrings.get(R.string.dom_models_ec7748, "国际共存版")
            VNG -> "VNG"
            VNG_COEXIST -> AppStrings.get(R.string.dom_models_1bd571, "VNG 共存版")
        }
}

data class InstalledAppInfo(
    val target: RobloxTarget,
    val installed: Boolean,
    val versionName: String?,
    val versionCode: Long?,
    val abi: String = AppStrings.get(R.string.data_targets_d9c32a, "未知")
)

/**
 * Android privilege tiers (aligned with Voidstrap Android Helper / Root architecture).
 * - NONE: Basic launcher only (can launch Roblox & deep-link games, cannot write /data/local/tmp or patch APK/data).
 * - SHIZUKU: Privileged helper started via Shizuku Binder (can write ClientAppSettings.json & unlock Android 60Hz cap).
 * - ADB_HELPER: Privileged helper started via Wireless Debugging / PC ADB shell.
 * - ROOT: Magisk / KernelSU / APatch root access (full FastFlags + Mods + Game Fonts + APK/data patching).
 */
enum class PrivilegeMode(
    private val labelRaw: String,
    private val shortLabelRaw: String,
    val canSyncFlags: Boolean,
    val canUnlockRefreshRate: Boolean,
    val canApplyMods: Boolean
) {
    NONE(
        labelRaw = "基础模式",
        shortLabelRaw = "基础模式",
        canSyncFlags = false,
        canUnlockRefreshRate = false,
        canApplyMods = false
    ),
    SHIZUKU(
        labelRaw = "Shizuku 已连接",
        shortLabelRaw = "Shizuku",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = false
    ),
    ADB_HELPER(
        labelRaw = "ADB 助手已连接",
        shortLabelRaw = "ADB 助手",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = false
    ),
    ROOT(
        labelRaw = "Root 已授权",
        shortLabelRaw = "Root",
        canSyncFlags = true,
        canUnlockRefreshRate = true,
        canApplyMods = true
    );

    val label: String
        get() = when (this) {
            NONE -> AppStrings.get(R.string.dom_models_2e0cce, "基础模式")
            SHIZUKU -> AppStrings.get(R.string.dom_models_172cee, "Shizuku 已连接")
            ADB_HELPER -> AppStrings.get(R.string.dom_models_a18dbd, "ADB 助手已连接")
            ROOT -> AppStrings.get(R.string.dom_models_5ce6a2, "Root 已授权")
        }

    val shortLabel: String
        get() = when (this) {
            NONE -> AppStrings.get(R.string.dom_models_2e0cce, "基础模式")
            SHIZUKU -> "Shizuku"
            ADB_HELPER -> AppStrings.get(R.string.dom_models_2a0dc6, "ADB 助手")
            ROOT -> "Root"
        }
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

enum class RepackUninstallMode(private val labelRaw: String, private val descriptionRaw: String) {
    AUTO_SILENT("自动卸载", "助手直接卸载原版"),
    SYSTEM_PROMPT("系统确认卸载", "弹出系统卸载框"),
    MANUAL("手动卸载", "手动卸载或先导出");

    val label: String
        get() = when (this) {
            AUTO_SILENT -> AppStrings.get(R.string.dom_models_2e9ad2, "自动卸载")
            SYSTEM_PROMPT -> AppStrings.get(R.string.dom_models_674676, "系统确认卸载")
            MANUAL -> AppStrings.get(R.string.dom_models_9e18d6, "手动卸载")
        }

    val description: String
        get() = when (this) {
            AUTO_SILENT -> AppStrings.get(R.string.dom_models_119c11, "助手直接卸载原版")
            SYSTEM_PROMPT -> AppStrings.get(R.string.dom_models_1e859f, "弹出系统卸载框")
            MANUAL -> AppStrings.get(R.string.dom_models_fa5451, "手动卸载或先导出")
        }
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
    0 -> AppStrings.get(R.string.dom_models_c8d09c, "默认")
    EngineConfig.UNLIMITED_FPS -> AppStrings.get(R.string.dom_models_725811, "无限制")
    else -> "$fps FPS"
}

fun formatResolutionScaleLabel(percent: Int): String = when (percent) {
    0 -> AppStrings.get(R.string.dom_models_res_system, "跟随系统")
    EngineConfig.MAX_RESOLUTION_SCALE -> AppStrings.get(R.string.dom_models_res_native, "原生 100%")
    else -> "$percent%"
}

enum class EnginePreset(
    val id: String,
    private val titleRaw: String,
    private val subtitleRaw: String,
    private val summaryChipRaw: String
) {
    BALANCED("balanced", "默认均衡", "跟随系统", "均衡"),
    BATTERY("battery", "省电流畅", "60 帧，低画质", "60 FPS"),
    COMPETITIVE("competitive", "高帧竞技", "120 帧，关抗锯齿和草地", "120 FPS"),
    HIGH_VISUAL("high_visual", "高清画质", "Future 光照，4x 抗锯齿", "高画质");

    val title: String
        get() = when (this) {
            BALANCED -> AppStrings.get(R.string.dom_models_5b5059, "默认均衡")
            BATTERY -> AppStrings.get(R.string.dom_models_f64e9a, "省电流畅")
            COMPETITIVE -> AppStrings.get(R.string.dom_models_b418d5, "高帧竞技")
            HIGH_VISUAL -> AppStrings.get(R.string.dom_models_38a2a7, "高清画质")
        }

    val subtitle: String
        get() = when (this) {
            BALANCED -> AppStrings.get(R.string.dom_models_f4bbd9, "跟随系统")
            BATTERY -> AppStrings.get(R.string.dom_models_d5f010, "60 帧，低画质")
            COMPETITIVE -> AppStrings.get(R.string.dom_models_873cd1, "120 帧，关抗锯齿和草地")
            HIGH_VISUAL -> AppStrings.get(R.string.dom_models_9f8add, "Future 光照，4x 抗锯齿")
        }

    val summaryChip: String
        get() = when (this) {
            BALANCED -> AppStrings.get(R.string.dom_models_48bf60, "均衡")
            BATTERY -> "60 FPS"
            COMPETITIVE -> "120 FPS"
            HIGH_VISUAL -> AppStrings.get(R.string.dom_models_7cac22, "高画质")
        }
}

enum class GraphicsApi(private val labelRaw: String, val flagValue: String) {
    AUTO("自动选择", "Auto"),
    VULKAN("Vulkan（推荐）", "Vulkan"),
    OPENGL_ES("OpenGL ES 3", "OpenGLES");

    val label: String
        get() = when (this) {
            AUTO -> AppStrings.get(R.string.dom_models_9741bc, "自动选择")
            VULKAN -> AppStrings.get(R.string.dom_models_ad3368, "Vulkan（推荐）")
            OPENGL_ES -> "OpenGL ES 3"
        }
}

enum class LightingTechnology(private val labelRaw: String) {
    DEFAULT("默认"),
    VOXEL("Voxel（体素）"),
    SHADOW_MAP("ShadowMap（阴影贴图）"),
    FUTURE("Future（未来光照）");

    val label: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_c8d09c, "默认")
            VOXEL -> AppStrings.get(R.string.dom_models_c7560b, "Voxel（体素）")
            SHADOW_MAP -> AppStrings.get(R.string.dom_models_05ebe5, "ShadowMap（阴影贴图）")
            FUTURE -> AppStrings.get(R.string.dom_models_2ebd28, "Future（未来光照）")
        }
}

enum class TextureQuality(private val labelRaw: String) {
    DEFAULT("默认"),
    LOW("低（省显存）"),
    MEDIUM("中"),
    HIGH("高");

    val label: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_c8d09c, "默认")
            LOW -> AppStrings.get(R.string.dom_models_034161, "低（省显存）")
            MEDIUM -> AppStrings.get(R.string.dom_models_086907, "中")
            HIGH -> AppStrings.get(R.string.dom_models_b096b3, "高")
        }
}

enum class MsaaLevel(private val labelRaw: String, val value: Int) {
    AUTO("自动", 0),
    OFF("关闭", 1),
    X2("2x", 2),
    X4("4x", 4);

    val label: String
        get() = when (this) {
            AUTO -> AppStrings.get(R.string.dom_models_4afad8, "自动")
            OFF -> AppStrings.get(R.string.dom_models_6c14bd, "关闭")
            X2 -> "2x"
            X4 -> "4x"
        }
}

@Serializable
data class EngineConfig(
    val activePreset: EnginePreset = EnginePreset.BALANCED,
    val fpsCap: Int = 0, // 0 = system default, 9999 = unlimited
    val unlockAndroid60HzCap: Boolean = false,
    val resolutionScalePercent: Int = 0, // 0 = follow system, 30..100 = game_overlay downscale (100 = disable downscale / native)
    val disableDpiScale: Boolean = false,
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
        const val MIN_RESOLUTION_SCALE = 30
        const val MAX_RESOLUTION_SCALE = 100
        fun isValidFpsCap(fps: Int): Boolean = fps in 0..360 || fps == UNLIMITED_FPS
        fun isValidResolutionScale(percent: Int): Boolean =
            percent == 0 || percent in MIN_RESOLUTION_SCALE..MAX_RESOLUTION_SCALE
    }
}

enum class FlagCategory(private val labelRaw: String) {
    ALL("全部"),
    RENDER("渲染"),
    UI("界面"),
    NETWORK("网络"),
    CUSTOM("自定义");

    val label: String
        get() = when (this) {
            ALL -> AppStrings.get(R.string.dom_models_778fc8, "全部")
            RENDER -> AppStrings.get(R.string.dom_models_0d2759, "渲染")
            UI -> AppStrings.get(R.string.dom_models_3c4065, "界面")
            NETWORK -> AppStrings.get(R.string.dom_models_0cbda6, "网络")
            CUSTOM -> AppStrings.get(R.string.data_preferences_c49333, "自定义")
        }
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

enum class ModDownloadStage(private val labelRaw: String) {
    DOWNLOADING("正在下载"),
    VERIFYING("正在校验"),
    EXTRACTING("正在解压安装");

    val label: String
        get() = when (this) {
            DOWNLOADING -> AppStrings.get(R.string.dom_models_837ce6, "正在下载")
            VERIFYING -> AppStrings.get(R.string.dom_models_a29b31, "正在校验")
            EXTRACTING -> AppStrings.get(R.string.dom_models_48e2c2, "正在解压安装")
        }
}

data class ModDownloadState(
    val modId: String,
    val modName: String,
    val stage: ModDownloadStage = ModDownloadStage.DOWNLOADING,
    val progress: Float? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

enum class SoundPreset(private val labelRaw: String) {
    DEFAULT("游戏默认"),
    CLASSIC_OOF("经典 Oof 音效"),
    CLEAN_UI("清脆界面提示音");

    val label: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_933128, "游戏默认")
            CLASSIC_OOF -> AppStrings.get(R.string.dom_models_ddfd84, "经典 Oof 音效")
            CLEAN_UI -> AppStrings.get(R.string.dom_models_cae9f2, "清脆界面提示音")
        }
}

enum class CursorStyle(private val labelRaw: String) {
    DEFAULT("默认指针"),
    CLASSIC_2013("经典 2013 光标"),
    MINIMAL_DOT("极简圆点准星");

    val label: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_7f9512, "默认指针")
            CLASSIC_2013 -> AppStrings.get(R.string.dom_models_71768f, "经典 2013 光标")
            MINIMAL_DOT -> AppStrings.get(R.string.dom_models_07e7e4, "极简圆点准星")
        }
}

enum class FontOption(val id: String, private val labelRaw: String, private val previewSampleRaw: String) {
    DEFAULT("default", "游戏默认字体", "默认字体 123456"),
    INTER("inter", "Inter", "无衬线 123456"),
    NOTO_SANS_SC("noto_sc", "思源黑体（Noto Sans SC）", "中文预览 123456"),
    JETBRAINS_MONO("jb_mono", "JetBrains Mono", "FPS: 120 | PING: 38ms | FFLAG_OK"),
    LOCAL_CUSTOM("local", "本地导入字体 (.ttf / .otf)", "自定义字体预览");

    val label: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_90cf8f, "游戏默认字体")
            INTER -> "Inter"
            NOTO_SANS_SC -> AppStrings.get(R.string.dom_models_2833d7, "思源黑体（Noto Sans SC）")
            JETBRAINS_MONO -> "JetBrains Mono"
            LOCAL_CUSTOM -> AppStrings.get(R.string.dom_models_d42fd1, "本地导入字体 (.ttf / .otf)")
        }

    val previewSample: String
        get() = when (this) {
            DEFAULT -> AppStrings.get(R.string.dom_models_5273c2, "默认字体 123456")
            INTER -> AppStrings.get(R.string.dom_models_a5cda0, "无衬线 123456")
            NOTO_SANS_SC -> AppStrings.get(R.string.dom_models_33b439, "中文预览 123456")
            JETBRAINS_MONO -> "FPS: 120 | PING: 38ms | FFLAG_OK"
            LOCAL_CUSTOM -> AppStrings.get(R.string.dom_models_bdcc84, "自定义字体预览")
        }
}

enum class FontScope(private val labelRaw: String) {
    UI_ONLY("仅界面与聊天文字"),
    ALL_GAME_TEXT("全部游戏内字体");

    val label: String
        get() = when (this) {
            UI_ONLY -> AppStrings.get(R.string.dom_models_4fdaeb, "仅界面与聊天文字")
            ALL_GAME_TEXT -> AppStrings.get(R.string.dom_models_b10bb9, "全部游戏内字体")
        }
}

@Serializable
data class GameFontConfig(
    val selectedFont: FontOption = FontOption.DEFAULT,
    val customFontName: String? = null,
    val scope: FontScope = FontScope.UI_ONLY
)

enum class ThemeSeedMode(private val labelRaw: String) {
    WALLPAPER("系统莫奈"),
    TIME("时段"),
    FIXED("固定");

    val label: String
        get() = when (this) {
            WALLPAPER -> AppStrings.get(R.string.dom_models_7ac8e0, "系统莫奈")
            TIME -> AppStrings.get(R.string.dom_models_f453a4, "时段")
            FIXED -> AppStrings.get(R.string.dom_models_f34fcf, "固定")
        }
}

enum class DarkModePreference(private val labelRaw: String) {
    SYSTEM("跟随系统"),
    DARK("深色"),
    LIGHT("浅色");

    val label: String
        get() = when (this) {
            SYSTEM -> AppStrings.get(R.string.dom_models_f4bbd9, "跟随系统")
            DARK -> AppStrings.get(R.string.dom_models_30b2c9, "深色")
            LIGHT -> AppStrings.get(R.string.dom_models_80ec9e, "浅色")
        }
}

enum class MonetPaletteStyle(val label: String) {
    EXPRESSIVE("Expressive"),
    TONAL_SPOT("Tonal Spot"),
    VIBRANT("Vibrant"),
    MONOCHROME("Monochrome")
}

enum class ContrastPreference(private val labelRaw: String, val contrastLevel: Double) {
    STANDARD("标准", 0.0),
    MEDIUM("中等", 0.5),
    HIGH("高", 1.0);

    val label: String
        get() = when (this) {
            STANDARD -> AppStrings.get(R.string.dom_models_8beedd, "标准")
            MEDIUM -> AppStrings.get(R.string.dom_models_839de2, "中等")
            HIGH -> AppStrings.get(R.string.dom_models_b096b3, "高")
        }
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
    private val badgeZhRaw: String,
    val ribbonEn: String,
    private val descriptionRaw: String,
    val sealLobes: Int
) {
    DAILY(
        id = "daily",
        label = "Daily",
        badgeZhRaw = "每日构建版",
        ribbonEn = "DAILY BUILD",
        descriptionRaw = "主分支自动构建",
        sealLobes = 12
    ),
    ALPHA(
        id = "alpha",
        label = "Alpha",
        badgeZhRaw = "预览测试版",
        ribbonEn = "ALPHA PREVIEW",
        descriptionRaw = "阶段性测试版",
        sealLobes = 4
    ),
    STABLE(
        id = "stable",
        label = "Stable",
        badgeZhRaw = "正式稳定版",
        ribbonEn = "STABLE RELEASE",
        descriptionRaw = "正式发布版",
        sealLobes = 8
    );

    val badgeZh: String
        get() = when (this) {
            DAILY -> AppStrings.get(R.string.dom_models_98e140, "每日构建版")
            ALPHA -> AppStrings.get(R.string.dom_models_0e9bc3, "预览测试版")
            STABLE -> AppStrings.get(R.string.dom_models_2b1995, "正式稳定版")
        }

    val description: String
        get() = when (this) {
            DAILY -> AppStrings.get(R.string.dom_models_7e42a6, "主分支自动构建")
            ALPHA -> AppStrings.get(R.string.dom_models_3bf636, "阶段性测试版")
            STABLE -> AppStrings.get(R.string.dom_models_8c8714, "正式发布版")
        }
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
    val status: String = AppStrings.get(R.string.dom_models_4ed01c, "尚未检查 Roblox 版本"),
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
    val releaseNotes: String = AppStrings.get(R.string.dom_models_6dd28f, "暂无说明")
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

enum class FriendRequestMode(private val labelRaw: String) {
    MANUAL("手动同意"),
    AUTO_ACCEPT("自动同意");

    val label: String
        get() = when (this) {
            MANUAL -> AppStrings.get(R.string.dom_models_32fa86, "手动同意")
            AUTO_ACCEPT -> AppStrings.get(R.string.dom_models_d3cafb, "自动同意")
        }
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

enum class MainDestination(private val labelRaw: String) {
    HOME("概览"),
    ENGINE("引擎"),
    FLAGS("Flags"),
    MODS("Mods"),
    APPEARANCE("外观"),
    ABOUT("关于");

    val label: String
        get() = when (this) {
            HOME -> AppStrings.get(R.string.dom_models_506042, "概览")
            ENGINE -> AppStrings.get(R.string.dom_models_9413bd, "引擎")
            FLAGS -> "Flags"
            MODS -> "Mods"
            APPEARANCE -> AppStrings.get(R.string.dom_models_09b58a, "外观")
            ABOUT -> AppStrings.get(R.string.dom_models_bed172, "关于")
        }
}

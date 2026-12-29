package com.flowstrap.mobile.data.mock

import com.flowstrap.mobile.domain.bridge.AppUpdateBridge
import com.flowstrap.mobile.domain.bridge.ConfigBackupBridge
import com.flowstrap.mobile.domain.bridge.DemoSimulationControls
import com.flowstrap.mobile.domain.bridge.FlagRepository
import com.flowstrap.mobile.domain.bridge.FlowstrapMobileBridge
import com.flowstrap.mobile.domain.bridge.FriendMonitorBridge
import com.flowstrap.mobile.domain.bridge.HelperBridge
import com.flowstrap.mobile.domain.bridge.ModRepository
import com.flowstrap.mobile.domain.bridge.OverlayBridge
import com.flowstrap.mobile.domain.bridge.RobloxTargetBridge
import com.flowstrap.mobile.domain.bridge.RobloxUpdateBridge
import com.flowstrap.mobile.domain.bridge.ThemePreferencesStore
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.AppUpdateState
import com.flowstrap.mobile.domain.model.CatalogMod
import com.flowstrap.mobile.domain.model.CursorStyle
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.FastFlagEntry
import com.flowstrap.mobile.domain.model.FlagCategory
import com.flowstrap.mobile.domain.model.FlagProfile
import com.flowstrap.mobile.domain.model.FriendMonitorConfig
import com.flowstrap.mobile.domain.model.FriendMonitorState
import com.flowstrap.mobile.domain.model.GameFontConfig
import com.flowstrap.mobile.domain.model.HelperStatus
import com.flowstrap.mobile.domain.model.InstalledAppInfo
import com.flowstrap.mobile.domain.model.LaunchLogEntry
import com.flowstrap.mobile.domain.model.LaunchResult
import com.flowstrap.mobile.domain.model.ModDownloadState
import com.flowstrap.mobile.domain.model.ModPack
import com.flowstrap.mobile.domain.model.ModRepackStage
import com.flowstrap.mobile.domain.model.ModRepackState
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayNotice
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RecentExperience
import com.flowstrap.mobile.domain.model.RepackUninstallMode
import com.flowstrap.mobile.domain.model.RobloxFriendRequest
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.RobloxUpdateState
import com.flowstrap.mobile.domain.model.SoundPreset
import com.flowstrap.mobile.domain.model.ThemeConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full interactive in-memory mock implementation of [FlowstrapMobileBridge].
 * Enables immediate UI/UX review across all 5 screens, onboarding, and privilege tiers
 * without requiring Shizuku, Root, or a compiled Rust JNI library.
 */
class MockFlowstrapBridge(
    initialOnboardingCompleted: Boolean = false
) : FlowstrapMobileBridge {

    private fun nowStamp(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    private val _installedApps = MutableStateFlow(
        listOf(
            InstalledAppInfo(
                target = RobloxTarget.GLOBAL,
                installed = true,
                versionName = "2.674.786",
                versionCode = 267400786L,
                abi = "arm64-v8a"
            ),
            InstalledAppInfo(
                target = RobloxTarget.VNG,
                installed = false,
                versionName = null,
                versionCode = null,
                abi = "arm64-v8a"
            )
        )
    )

    private val _selectedTarget = MutableStateFlow(RobloxTarget.GLOBAL)

    private val _recentExperiences = MutableStateFlow(
        listOf(
            RecentExperience(
                placeId = "2753915549",
                title = "Blox Fruits",
                subtitle = "动作冒险",
                lastPlayed = "18 分钟前",
                pinned = true
            ),
            RecentExperience(
                placeId = "6516141723",
                title = "DOORS 👁️",
                subtitle = "恐怖解谜，推荐 Future 光照",
                lastPlayed = "昨天 22:14",
                pinned = true
            ),
            RecentExperience(
                placeId = "286090429",
                title = "Arsenal",
                subtitle = "射击竞技，推荐 120 帧",
                lastPlayed = "3 天前",
                pinned = false
            ),
            RecentExperience(
                placeId = "920587237",
                title = "Adopt Me!",
                subtitle = "休闲社交",
                lastPlayed = "1 周前",
                pinned = false
            )
        )
    )

    private val _launchLogs = MutableStateFlow(
        listOf(
            LaunchLogEntry("19:12:04", "INFO", "Flowstrap Mobile UI 演示会话已初始化"),
            LaunchLogEntry("19:12:05", "INFO", "已检测到 Roblox 国际版 (com.roblox.client v2.674.786)"),
            LaunchLogEntry("19:12:05", "OK", "Shizuku 特权助手已就绪，可同步 /data/local/tmp/ClientAppSettings.json")
        )
    )

    private val _helperStatus = MutableStateFlow(
        HelperStatus(
            mode = PrivilegeMode.SHIZUKU,
            helperRunning = true,
            shizukuInstalled = true,
            shizukuRunning = true,
            rootProvider = null,
            lastSyncedPath = "/data/local/tmp/ClientAppSettings.json"
        )
    )

    private val _engineConfig = MutableStateFlow(
        EngineConfig(
            fpsCap = 120,
            unlockAndroid60HzCap = true
        )
    )

    private val _profiles = MutableStateFlow(
        listOf(
            FlagProfile(
                id = "default",
                name = "日常高帧配置",
                flags = listOf(
                    FastFlagEntry(
                        key = "DFIntTaskSchedulerTargetFps",
                        value = "120",
                        category = FlagCategory.RENDER,
                        allowlisted = true,
                        note = "设定目标帧率上限"
                    ),
                    FastFlagEntry(
                        key = "FFlagDebugGraphicsPreferVulkan",
                        value = "True",
                        category = FlagCategory.RENDER,
                        allowlisted = true,
                        note = "优先使用 Android Vulkan 渲染管线"
                    ),
                    FastFlagEntry(
                        key = "FIntDebugForceMSAASamples",
                        value = "1",
                        category = FlagCategory.RENDER,
                        allowlisted = true,
                        note = "关闭 MSAA 以降低移动端 GPU 负载"
                    ),
                    FastFlagEntry(
                        key = "FFlagEnableInGameMenuChromeABTest4",
                        value = "True",
                        category = FlagCategory.UI,
                        allowlisted = true,
                        note = "启用新版精简顶栏菜单"
                    ),
                    FastFlagEntry(
                        key = "DFIntConnectionMTUSize",
                        value = "1392",
                        category = FlagCategory.NETWORK,
                        allowlisted = false,
                        note = "非官方 Allowlist 项，部分客户端版本可能忽略"
                    )
                )
            ),
            FlagProfile(
                id = "battery",
                name = "外出省电档",
                flags = listOf(
                    FastFlagEntry(
                        key = "DFIntTaskSchedulerTargetFps",
                        value = "60",
                        category = FlagCategory.RENDER,
                        allowlisted = true,
                        note = "锁定 60 FPS 兼顾续航"
                    ),
                    FastFlagEntry(
                        key = "DFIntTextureQualityOverride",
                        value = "1",
                        category = FlagCategory.RENDER,
                        allowlisted = true,
                        note = "降低纹理清晰度以减少发热"
                    )
                )
            )
        )
    )

    private val _activeProfileId = MutableStateFlow("default")

    private val _catalogMods = MutableStateFlow(
        listOf(
            CatalogMod(
                id = "cat_clean_sky",
                name = "M3E 清透天空盒",
                author = "Flowstrap Community",
                version = "2.1.0",
                category = "天空与光照",
                source = "官方精选",
                sizeMb = 4.2,
                downloads = "18.4k",
                summary = "柔和低眩光莫奈色调天空盒，提升夜间游玩观感并减少画面杂乱。",
                installed = true,
                hasUpdate = false
            ),
            CatalogMod(
                id = "cat_fps_textures",
                name = "移动端轻量低噪纹理包",
                author = "VoidCraft",
                version = "1.4.2",
                category = "性能优化",
                source = "社区热门",
                sizeMb = 12.8,
                downloads = "42.1k",
                summary = "精简草地与地面材质贴图，显著降低中端 SoC 发热降频概率。",
                installed = false,
                hasUpdate = false
            ),
            CatalogMod(
                id = "cat_classic_sfx",
                name = "经典复古音效合集",
                author = "RetroBlox",
                version = "3.0.1",
                category = "音效",
                source = "社区热门",
                sizeMb = 6.5,
                downloads = "29.7k",
                summary = "还原经典 Oof 与旧版交互提示音，支持独立开关。",
                installed = true,
                hasUpdate = true
            ),
            CatalogMod(
                id = "cat_dark_loading",
                name = "深色护眼加载界面",
                author = "MonetLab",
                version = "1.1.0",
                category = "界面外观",
                source = "官方精选",
                sizeMb = 1.9,
                downloads = "11.2k",
                summary = "替换刺眼纯白过场背景为低对比度深色画布，适配 OLED 屏幕。",
                installed = false,
                hasUpdate = false
            )
        )
    )

    private val _localMods = MutableStateFlow(
        listOf(
            ModPack(
                id = "cat_clean_sky",
                name = "M3E 清透天空盒",
                author = "Flowstrap Community",
                version = "2.1.0",
                category = "天空与光照",
                sizeMb = 4.2,
                enabled = true,
                description = "柔和低眩光天空材质包"
            ),
            ModPack(
                id = "cat_classic_sfx",
                name = "经典复古音效合集",
                author = "RetroBlox",
                version = "3.0.0",
                category = "音效",
                sizeMb = 6.5,
                enabled = true,
                description = "经典 Oof 与旧版 UI 音效"
            )
        )
    )

    private val _fontConfig = MutableStateFlow(GameFontConfig())
    private val _soundPreset = MutableStateFlow(SoundPreset.DEFAULT)
    private val _cursorStyle = MutableStateFlow(CursorStyle.DEFAULT)
    private val _themeConfig = MutableStateFlow(ThemeConfig())
    private val _onboardingCompleted = MutableStateFlow(initialOnboardingCompleted)
    private val _updateState = MutableStateFlow(AppUpdateState())

    private fun appendLog(level: String, message: String) {
        _launchLogs.update { list ->
            (list + LaunchLogEntry(nowStamp(), level, message)).takeLast(40)
        }
    }

    private fun extractPlaceId(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        if (trimmed.all { it.isDigit() }) return trimmed
        val match = Regex("""/games/(\d+)""").find(trimmed)
            ?: Regex("""placeId=(\d+)""").find(trimmed)
        return match?.groupValues?.getOrNull(1)
    }

    override val robloxTarget: RobloxTargetBridge = object : RobloxTargetBridge {
        override val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()
        override val selectedTarget: StateFlow<RobloxTarget> = _selectedTarget.asStateFlow()
        override val recentExperiences: StateFlow<List<RecentExperience>> = _recentExperiences.asStateFlow()
        override val launchLogs: StateFlow<List<LaunchLogEntry>> = _launchLogs.asStateFlow()

        override suspend fun refreshInstalledApps(): List<InstalledAppInfo> {
            appendLog("INFO", "已重新扫描已安装的 Roblox 客户端包")
            return _installedApps.value
        }

        override suspend fun selectTarget(target: RobloxTarget) {
            _selectedTarget.value = target
            appendLog("INFO", "已切换目标客户端至 ${target.displayName} (${target.packageName})")
        }

        override suspend fun launchRoblox(placeIdOrUrl: String?): LaunchResult {
            val target = _selectedTarget.value
            val app = _installedApps.value.firstOrNull { it.target == target }
            if (app == null || !app.installed) {
                val msg = "未检测到 ${target.displayName}，请先安装或切换目标客户端"
                appendLog("WARN", msg)
                return LaunchResult(false, msg, _launchLogs.value)
            }

            val placeId = extractPlaceId(placeIdOrUrl)
            val mode = _helperStatus.value.mode
            appendLog("INFO", "准备启动 ${target.displayName} (v${app.versionName})")
            if (mode.canSyncFlags) {
                appendLog("OK", "已通过 ${mode.shortLabel} 写入 ClientAppSettings.json")
                if (_engineConfig.value.unlockAndroid60HzCap) {
                    appendLog("OK", "已应用 debug.graphics.game_default_frame_rate.disabled=1")
                }
            } else {
                appendLog("WARN", "当前为基础模式，跳过 FastFlags 写入与 60Hz 解锁")
            }

            if (placeId != null) {
                appendLog("OK", "正在拉起体验 Place ID: $placeId")
                _recentExperiences.update { existing ->
                    val already = existing.firstOrNull { it.placeId == placeId }
                    val updated = already?.copy(lastPlayed = "刚刚")
                        ?: RecentExperience(
                            placeId = placeId,
                            title = "体验 #$placeId",
                            subtitle = "通过快速加入启动",
                            lastPlayed = "刚刚",
                            pinned = false
                        )
                    listOf(updated) + existing.filterNot { it.placeId == placeId }
                }
            } else {
                appendLog("OK", "正在启动 ${target.packageName} 主界面")
            }

            return LaunchResult(
                success = true,
                message = if (placeId != null) "已模拟拉起体验 #$placeId" else "已模拟启动 ${target.displayName}",
                logs = _launchLogs.value
            )
        }

        override suspend fun togglePinExperience(placeId: String) {
            _recentExperiences.update { list ->
                list.map { if (it.placeId == placeId) it.copy(pinned = !it.pinned) else it }
            }
        }

        override suspend fun clearRecentExperiences() {
            _recentExperiences.update { list -> list.filter { it.pinned } }
            appendLog("INFO", "已清空未收藏的最近游玩记录")
        }
    }

    override val helper: HelperBridge = object : HelperBridge {
        override val status: StateFlow<HelperStatus> = _helperStatus.asStateFlow()

        override suspend fun refreshStatus(): HelperStatus {
            appendLog("INFO", "权限助手状态校验完成：${_helperStatus.value.mode.label}")
            return _helperStatus.value
        }

        override suspend fun requestShizukuAuthorization(): OpResult {
            _helperStatus.value = _helperStatus.value.copy(
                mode = PrivilegeMode.SHIZUKU,
                helperRunning = true,
                shizukuInstalled = true,
                shizukuRunning = true,
                rootProvider = null,
                lastSyncedPath = "/data/local/tmp/ClientAppSettings.json"
            )
            appendLog("OK", "Shizuku 授权成功，Helper 守护进程已就绪")
            return OpResult(true, "Shizuku 助手已连接")
        }

        override suspend fun verifyAdbHelper(): OpResult {
            _helperStatus.value = _helperStatus.value.copy(
                mode = PrivilegeMode.ADB_HELPER,
                helperRunning = true,
                rootProvider = null,
                lastSyncedPath = "/data/local/tmp/ClientAppSettings.json"
            )
            appendLog("OK", "已检测到通过无线调试 ADB 启动的 Helper 守护进程")
            return OpResult(true, "ADB 助手已连接")
        }

        override suspend fun detectRootAccess(): OpResult {
            _helperStatus.value = _helperStatus.value.copy(
                mode = PrivilegeMode.ROOT,
                helperRunning = true,
                rootProvider = "KernelSU Next",
                lastSyncedPath = "/data/local/tmp/ClientAppSettings.json"
            )
            appendLog("OK", "已通过 KernelSU Next 获取 Root 权限，Mods 与字体应用已解锁")
            return OpResult(true, "已授权 Root（KernelSU Next）")
        }

        override suspend fun stopHelper(): OpResult {
            _helperStatus.value = _helperStatus.value.copy(
                mode = PrivilegeMode.NONE,
                helperRunning = false,
                rootProvider = null,
                lastSyncedPath = null
            )
            appendLog("INFO", "已断开特权助手，切换回基础模式")
            return OpResult(true, "已切换为基础模式")
        }

        override suspend fun markTargetAsGame(target: RobloxTarget): OpResult {
            appendLog("OK", "演示模式：已将 ${target.shortName} 标记为游戏分类")
            return OpResult(true, "演示模式：已将 ${target.shortName} 标记为游戏分类")
        }
    }

    override val flags: FlagRepository = object : FlagRepository {
        override val engineConfig: StateFlow<EngineConfig> = _engineConfig.asStateFlow()
        override val profiles: StateFlow<List<FlagProfile>> = _profiles.asStateFlow()
        override val activeProfileId: StateFlow<String> = _activeProfileId.asStateFlow()

        override suspend fun saveEngineAndFlags(
            engineConfig: EngineConfig,
            profiles: List<FlagProfile>,
            activeProfileId: String
        ): OpResult {
            _engineConfig.value = engineConfig
            _profiles.value = profiles
            _activeProfileId.value = activeProfileId
            val mode = _helperStatus.value.mode
            val msg = if (mode.canSyncFlags) {
                "已保存配置并通过 ${mode.shortLabel} 同步 ClientAppSettings.json"
            } else {
                "已保存本地配置（连接 Shizuku/Root 后将自动同步到 Roblox）"
            }
            appendLog("OK", msg)
            return OpResult(true, msg)
        }

        override suspend fun exportProfileJson(profileId: String): String {
            val profile = _profiles.value.firstOrNull { it.id == profileId } ?: _profiles.value.first()
            val body = profile.flags.joinToString(",\n") { entry ->
                val raw = entry.value.trim()
                val formattedValue = when {
                    raw.equals("true", ignoreCase = true) -> "true"
                    raw.equals("false", ignoreCase = true) -> "false"
                    raw.toLongOrNull() != null -> raw
                    else -> "\"${raw.replace("\"", "\\\"")}\""
                }
                "  \"${entry.key}\": $formattedValue"
            }
            return "{\n$body\n}"
        }

        override suspend fun importProfileJson(profileId: String, rawJson: String): OpResult {
            val regex = Regex(""""([^"]+)"\s*:\s*("([^"]*)"|true|false|-?\d+)""", RegexOption.IGNORE_CASE)
            val matches = regex.findAll(rawJson).toList()
            if (matches.isEmpty()) {
                return OpResult(false, "未解析到有效的 FastFlag JSON 键值对")
            }
            val parsed = matches.map { m ->
                val key = m.groupValues[1]
                val rawVal = m.groupValues[3].ifEmpty { m.groupValues[2] }
                val category = when {
                    key.contains("Fps", true) || key.contains("Graphics", true) || key.contains("Texture", true) || key.contains("MSAA", true) -> FlagCategory.RENDER
                    key.contains("Menu", true) || key.contains("Gui", true) || key.contains("UI", true) -> FlagCategory.UI
                    key.contains("Network", true) || key.contains("MTU", true) -> FlagCategory.NETWORK
                    else -> FlagCategory.CUSTOM
                }
                FastFlagEntry(
                    key = key,
                    value = rawVal,
                    category = category,
                    allowlisted = key.startsWith("DFIntTaskScheduler") || key.startsWith("FFlagDebugGraphics") || key.startsWith("FIntDebugForceMSAA"),
                    note = "来自 JSON 导入"
                )
            }
            _profiles.update { list ->
                list.map { if (it.id == profileId) it.copy(flags = parsed) else it }
            }
            appendLog("OK", "已导入 ${parsed.size} 条 FastFlags 到当前配置档")
            return OpResult(true, "已导入 ${parsed.size} 条 FastFlags")
        }
    }

    override val mods: ModRepository = object : ModRepository {
        private val _downloadState = MutableStateFlow<ModDownloadState?>(null)
        private val _repackState = MutableStateFlow(ModRepackState())
        override val catalogMods: StateFlow<List<CatalogMod>> = _catalogMods.asStateFlow()
        override val localMods: StateFlow<List<ModPack>> = _localMods.asStateFlow()
        override val fontConfig: StateFlow<GameFontConfig> = _fontConfig.asStateFlow()
        override val soundPreset: StateFlow<SoundPreset> = _soundPreset.asStateFlow()
        override val cursorStyle: StateFlow<CursorStyle> = _cursorStyle.asStateFlow()
        override val downloadState: StateFlow<ModDownloadState?> = _downloadState.asStateFlow()
        override val repackState: StateFlow<ModRepackState> = _repackState.asStateFlow()

        override suspend fun refreshRepackState() {
            _repackState.update { it }
        }

        override suspend fun downloadCatalogMod(modId: String): OpResult {
            val item = _catalogMods.value.firstOrNull { it.id == modId }
                ?: return OpResult(false, "未找到该社区资源包")
            _catalogMods.update { list ->
                list.map { if (it.id == modId) it.copy(installed = true, hasUpdate = false) else it }
            }
            _localMods.update { list ->
                if (list.any { it.id == modId }) {
                    list.map { if (it.id == modId) it.copy(version = item.version) else it }
                } else {
                    list + ModPack(
                        id = item.id,
                        name = item.name,
                        author = item.author,
                        version = item.version,
                        category = item.category,
                        sizeMb = item.sizeMb,
                        enabled = true,
                        description = item.summary
                    )
                }
            }
            appendLog("OK", "已下载资源包：${item.name} v${item.version}")
            return OpResult(true, "已下载「${item.name}」到本地")
        }

        override suspend fun toggleLocalMod(modId: String, enabled: Boolean): OpResult {
            _localMods.update { list ->
                list.map { if (it.id == modId) it.copy(enabled = enabled) else it }
            }
            return OpResult(true, if (enabled) "已启用资源包" else "已停用资源包")
        }

        override suspend fun removeLocalMod(modId: String): OpResult {
            _localMods.update { list -> list.filterNot { it.id == modId } }
            _catalogMods.update { list ->
                list.map { if (it.id == modId) it.copy(installed = false) else it }
            }
            return OpResult(true, "已移除本地资源包")
        }

        override suspend fun importLocalArchive(displayName: String): OpResult {
            val id = "local_${System.currentTimeMillis()}"
            _localMods.update { list ->
                list + ModPack(
                    id = id,
                    name = displayName.removeSuffix(".zip").removeSuffix(".7z"),
                    author = "本地导入",
                    version = "1.0.0",
                    category = "自定义包",
                    sizeMb = 3.4,
                    enabled = true,
                    description = "从设备本地导入的资源压缩包"
                )
            }
            return OpResult(true, "已导入本地资源包：$displayName")
        }

        override suspend fun updateFontConfig(config: GameFontConfig): OpResult {
            _fontConfig.value = config
            return OpResult(true, "已更新游戏字体为「${config.selectedFont.label}」")
        }

        override suspend fun updateSoundPreset(preset: SoundPreset): OpResult {
            _soundPreset.value = preset
            return OpResult(true, "音效预设已切换为「${preset.label}」")
        }

        override suspend fun updateCursorStyle(style: CursorStyle): OpResult {
            _cursorStyle.value = style
            return OpResult(true, "光标样式已切换为「${style.label}」")
        }

        override suspend fun applyAllToRoblox(uninstallMode: RepackUninstallMode): OpResult {
            val enabledCount = _localMods.value.count { it.enabled }
            if (_helperStatus.value.mode.canApplyMods) {
                appendLog("OK", "已通过 Root 将 $enabledCount 个资源包与字体覆盖至 ${_selectedTarget.value.packageName}")
                return OpResult(true, "已将 $enabledCount 个资源包与字体应用到 Roblox")
            }
            _repackState.value = ModRepackState(
                stage = ModRepackStage.SUCCEEDED,
                hasPristineBackup = true,
                backupVersionName = "2.650.0",
                backupSizeBytes = 186L shl 20,
                installedUsesFlowstrapSignature = true,
                stagedAssetCount = enabledCount,
                detail = "演示模式：已模拟重打包签名并安装"
            )
            appendLog("OK", "演示模式：已模拟免 Root 重打包安装（$enabledCount 个资源包）")
            return OpResult(true, "演示模式：已重打包并安装 $enabledCount 个资源包")
        }

        override suspend fun restoreOriginalFiles(uninstallMode: RepackUninstallMode): OpResult {
            if (_helperStatus.value.mode.canApplyMods) {
                appendLog("INFO", "已还原 ${_selectedTarget.value.packageName} 原始资源文件")
                return OpResult(true, "已还原 Roblox 原始文件")
            }
            _repackState.value = ModRepackState(stage = ModRepackStage.IDLE)
            appendLog("INFO", "演示模式：已还原 ${_selectedTarget.value.packageName} 原始安装包")
            return OpResult(true, "演示模式：已还原原始安装包")
        }

        override suspend fun triggerTargetUninstall(mode: RepackUninstallMode): OpResult {
            _repackState.update { it.copy(stage = ModRepackStage.READY_TO_INSTALL) }
            return OpResult(true, "演示模式：已模拟卸载原版")
        }

        override suspend fun commitStagedRepackInstall(): OpResult {
            _repackState.update {
                it.copy(
                    stage = ModRepackStage.SUCCEEDED,
                    hasStagedInstall = false,
                    installedUsesFlowstrapSignature = !it.stagedIsRestore
                )
            }
            return OpResult(true, "演示模式：已模拟提交安装")
        }

        override suspend fun exportRepackedPackage(document: String): OpResult {
            return OpResult(true, "演示模式：已导出重打包安装包")
        }

        override suspend fun clearRepackBackup(): OpResult {
            _repackState.value = ModRepackState()
            return OpResult(true, "演示模式：已清理原包备份")
        }

        override suspend fun setExperimentalRepackFpsUnlock(enabled: Boolean): OpResult {
            _repackState.update { it.copy(experimentalFpsUnlockEnabled = enabled) }
            return OpResult(true, if (enabled) "演示模式：已开启实验性 FPS 解除" else "演示模式：已关闭实验性 FPS 解除")
        }
    }

    override val theme: ThemePreferencesStore = object : ThemePreferencesStore {
        override val themeConfig: StateFlow<ThemeConfig> = _themeConfig.asStateFlow()
        override val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

        override suspend fun updateThemeConfig(config: ThemeConfig) {
            _themeConfig.value = config
        }

        override suspend fun setOnboardingCompleted(completed: Boolean) {
            _onboardingCompleted.value = completed
        }
    }

    override val robloxUpdates: RobloxUpdateBridge = object : RobloxUpdateBridge {
        private val flow = MutableStateFlow(RobloxUpdateState())
        override val state: StateFlow<RobloxUpdateState> = flow.asStateFlow()
        override suspend fun check(target: RobloxTarget) = flow.value.copy(target=target, installedVersion="2.740.931", latestVersion="2.750.2046", hasUpdate=true, status="发现 Roblox 新版本").also { flow.value=it }
        override suspend fun downloadAndInstall() = OpResult(false, "测试模式不会安装 Roblox")
    }

    override val updates: AppUpdateBridge = object : AppUpdateBridge {
        override val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

        override suspend fun setChannel(channel: AppUpdateChannel) {
            val (ver, latest) = when (channel) {
                AppUpdateChannel.DAILY -> "2026.12.22 #79" to "2026.12.23 #82"
                AppUpdateChannel.ALPHA -> "v0.1.0-alpha.4" to "v0.1.0-alpha.5"
                AppUpdateChannel.STABLE -> "v0.1.0" to null
            }
            _updateState.update {
                it.copy(
                    channel = channel,
                    currentVersion = ver,
                    latestVersion = latest,
                    hasUpdate = latest != null,
                    downloading = false,
                    downloadProgress = 0f
                )
            }
        }

        override suspend fun checkForUpdates(): AppUpdateState {
            _updateState.update { it.copy(checking = true) }
            delay(350)
            _updateState.update { it.copy(checking = false) }
            return _updateState.value
        }

        override suspend fun downloadAndInstallUpdate(): OpResult {
            _updateState.update { it.copy(downloading = true, downloadProgress = 0.15f) }
            delay(200)
            _updateState.update { it.copy(downloadProgress = 0.65f) }
            delay(200)
            _updateState.update {
                it.copy(
                    downloading = false,
                    downloadProgress = 1f,
                    currentVersion = it.latestVersion ?: it.currentVersion,
                    hasUpdate = false
                )
            }
            return OpResult(true, "演示模式：已模拟下载并准备安装更新包")
        }
    }

    override val backup: ConfigBackupBridge = object : ConfigBackupBridge {
        override suspend fun exportFullBackupJson(): String {
            val cfg = _engineConfig.value
            val th = _themeConfig.value
            return """
                {
                  "schema": "flowstrap-mobile-v1",
                  "target": "${_selectedTarget.value.packageName}",
                  "engine": {
                    "fpsCap": ${cfg.fpsCap},
                    "unlockAndroid60HzCap": ${cfg.unlockAndroid60HzCap},
                    "graphicsApi": "${cfg.graphicsApi.name}"
                  },
                  "theme": {
                    "seedMode": "${th.seedMode.name}",
                    "darkMode": "${th.darkMode.name}",
                    "paletteStyle": "${th.paletteStyle.name}"
                  }
                }
            """.trimIndent()
        }

        override suspend fun importFullBackupJson(rawJson: String): OpResult {
            if (!rawJson.contains("flowstrap-mobile")) {
                return OpResult(false, "备份文件格式不匹配（缺少 flowstrap-mobile 标识）")
            }
            return OpResult(true, "已成功导入配置备份")
        }
    }

    private val _overlayConfig = MutableStateFlow(OverlayConfig(enabled = false))
    private val _overlayRuntime = MutableStateFlow(
        OverlayRuntimeState(
            hasPermission = true,
            running = false,
            fps = 120,
            fpsIsRealFrameRate = true,
            pingMs = 38,
            batteryTempC = 34.2f,
            batteryPercent = 88
        )
    )

    override val overlay: OverlayBridge = object : OverlayBridge {
        override val config: StateFlow<OverlayConfig> = _overlayConfig.asStateFlow()
        override val runtimeState: StateFlow<OverlayRuntimeState> = _overlayRuntime.asStateFlow()

        override suspend fun updateConfig(config: OverlayConfig) {
            _overlayConfig.value = config
            _overlayRuntime.update { it.copy(touchLocked = config.touchThroughLocked) }
        }

        override fun refreshPermission(): Boolean = _overlayRuntime.value.hasPermission

        override fun openOverlayPermissionSettings(): OpResult =
            OpResult(true, "演示模式：悬浮窗权限已就绪")

        override suspend fun startOverlay(): OpResult {
            _overlayConfig.update { it.copy(enabled = true) }
            _overlayRuntime.update { it.copy(running = true) }
            return OpResult(true, "演示模式：游戏悬浮叠加层已开启")
        }

        override suspend fun stopOverlay(): OpResult {
            _overlayConfig.update { it.copy(enabled = false) }
            _overlayRuntime.update { it.copy(running = false) }
            return OpResult(true, "演示模式：游戏悬浮叠加层已关闭")
        }

        override suspend fun setTouchLocked(locked: Boolean): OpResult {
            _overlayConfig.update { it.copy(touchThroughLocked = locked) }
            _overlayRuntime.update { it.copy(touchLocked = locked) }
            return OpResult(true, if (locked) "已开启防误触穿透" else "已解除防误触穿透")
        }

        override fun postNotice(title: String, subtitle: String, badge: String, isAlert: Boolean) {
            _overlayRuntime.update {
                it.copy(activeNotice = OverlayNotice(System.currentTimeMillis(), title, subtitle, badge, isAlert))
            }
        }
    }

    private val _friendMonitorConfig = MutableStateFlow(FriendMonitorConfig())
    private val _friendMonitorState = MutableStateFlow(
        FriendMonitorState(
            active = false,
            accountUserId = 10001L,
            accountName = "FlowstrapDemo",
            accountDisplayName = "Flowstrap",
            pendingRequests = listOf(
                RobloxFriendRequest(
                    userId = 204801L,
                    username = "PixelRunner",
                    displayName = "Pixel",
                    sentAt = "2026-12-23T12:00:00Z",
                    originSource = "InGame"
                )
            ),
            lastCheckedLabel = "刚刚"
        )
    )

    override val friendMonitor: FriendMonitorBridge = object : FriendMonitorBridge {
        override val config: StateFlow<FriendMonitorConfig> = _friendMonitorConfig.asStateFlow()
        override val state: StateFlow<FriendMonitorState> = _friendMonitorState.asStateFlow()

        override suspend fun updateConfig(config: FriendMonitorConfig): OpResult {
            if (config.enabled && _helperStatus.value.mode != PrivilegeMode.ROOT) {
                return OpResult(false, "好友通知监测仅支持 Root 模式（实测 Shizuku 无权读取 Roblox 私有会话数据）")
            }
            _friendMonitorConfig.value = config
            _friendMonitorState.update { it.copy(active = config.enabled, lastError = null) }
            return OpResult(true, if (config.enabled) "已开启好友通知监测（${config.mode.label}）" else "已关闭好友通知监测")
        }

        override suspend fun refreshNow(): OpResult {
            if (_helperStatus.value.mode != PrivilegeMode.ROOT) {
                return OpResult(false, "需要 Root 权限才能读取 Roblox 会话并检测好友请求")
            }
            _friendMonitorState.update { it.copy(lastCheckedLabel = nowStamp(), lastError = null) }
            return OpResult(true, "演示模式：已刷新好友请求列表")
        }

        override suspend fun acceptRequest(userId: Long): OpResult {
            val target = _friendMonitorState.value.pendingRequests.firstOrNull { it.userId == userId }
            _friendMonitorState.update { st ->
                st.copy(pendingRequests = st.pendingRequests.filterNot { it.userId == userId })
            }
            return OpResult(true, "已同意 ${target?.displayName ?: "#$userId"} 的好友请求")
        }

        override suspend fun declineRequest(userId: Long): OpResult {
            val target = _friendMonitorState.value.pendingRequests.firstOrNull { it.userId == userId }
            _friendMonitorState.update { st ->
                st.copy(pendingRequests = st.pendingRequests.filterNot { it.userId == userId })
            }
            return OpResult(true, "已拒绝 ${target?.displayName ?: "#$userId"} 的好友请求")
        }
    }

    override val demoControls: DemoSimulationControls = object : DemoSimulationControls {
        override suspend fun setSimulatedPrivilegeMode(mode: PrivilegeMode) {
            _helperStatus.value = _helperStatus.value.copy(
                mode = mode,
                helperRunning = mode != PrivilegeMode.NONE,
                shizukuRunning = mode == PrivilegeMode.SHIZUKU,
                rootProvider = if (mode == PrivilegeMode.ROOT) "KernelSU Next" else null,
                lastSyncedPath = if (mode.canSyncFlags) "/data/local/tmp/ClientAppSettings.json" else null
            )
            appendLog("INFO", "[UI 演示模拟] 权限档位已切换为：${mode.label}")
        }

        override suspend fun setSimulatedAppInstalled(target: RobloxTarget, installed: Boolean) {
            _installedApps.update { list ->
                list.map { app ->
                    if (app.target == target) {
                        app.copy(
                            installed = installed,
                            versionName = if (installed) (app.versionName ?: "2.674.786") else null,
                            versionCode = if (installed) (app.versionCode ?: 267400786L) else null
                        )
                    } else app
                }
            }
        }
    }
}

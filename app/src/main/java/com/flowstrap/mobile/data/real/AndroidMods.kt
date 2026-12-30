package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.bridge.ModRepository
import com.flowstrap.mobile.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal class AndroidMods(
    private val context: Context, private val prefs: Preferences, private val docs: Documents,
    private val helper: AndroidHelper, private val journal: LaunchJournal, scope: CoroutineScope
) : ModRepository {
    private val root = File(context.filesDir, "mods").apply { mkdirs() }
    private val presets = PresetAssets(context)
    private val repackEngine = ApkRepackEngine(context, journal)
    private val lock = Mutex()
    private val catalogLock = Mutex()
    private val installed = MutableStateFlow<List<ModPack>>(emptyList())
    private val community = MutableStateFlow<List<CommunityPack>>(emptyList())
    private val activeDownload = MutableStateFlow<ModDownloadState?>(null)
    private val enabled = prefs.observe { it.enabledMods }
    override val downloadState = activeDownload.asStateFlow()
    override val repackState = repackEngine.state
    override val localMods = combine(installed, enabled) { mods, ids -> mods.map { it.copy(enabled = it.id in ids) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    override val catalogMods = combine(community, installed) { all, mods ->
        val local = mods.associateBy { it.id }
        all.map { (item) ->
            val current = local[item.id]
            item.copy(installed = current != null, hasUpdate = current != null && current.version != item.version)
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    override val fontConfig = prefs.observe { it.font }
    override val soundPreset = prefs.observe { it.sound }
    override val cursorStyle = prefs.observe { it.cursor }

    init {
        scope.launch { lock.withLock { scan() } }
        scope.launch {
            runCatching {
                repackEngine.inspect(
                    prefs.current.target,
                    prefs.current.experimentalRepackFpsUnlock,
                    prefs.current.coexistRepack
                )
            }
        }
        scope.launch {
            prefs.observe { it.target }.collect { target ->
                runCatching {
                    repackEngine.inspect(
                        target,
                        prefs.current.experimentalRepackFpsUnlock,
                        prefs.current.coexistRepack
                    )
                }
            }
        }
        scope.launch {
            ApkInstallReceiver.events.collect { event ->
                repackEngine.onInstallEvent(event, prefs.current.target)
            }
        }
    }

    override suspend fun refreshRepackState() {
        withContext(Dispatchers.IO) {
            runCatching {
                repackEngine.inspect(
                    prefs.current.target,
                    prefs.current.experimentalRepackFpsUnlock,
                    prefs.current.coexistRepack
                )
            }
        }
    }

    override suspend fun setExperimentalRepackFpsUnlock(enabled: Boolean): OpResult = operation {
        prefs.update { it.copy(experimentalRepackFpsUnlock = enabled) }
        repackEngine.inspect(prefs.current.target, enabled, prefs.current.coexistRepack)
        if (enabled) AppStrings.get(R.string.data_mods_d7d5ff, "已开启实验性 FPS 解除（高封号风险，重打包后生效）") else AppStrings.get(R.string.data_mods_9a6bc0, "已关闭实验性 FPS 解除")
    }

    override suspend fun setCoexistRepack(enabled: Boolean): OpResult = operation {
        prefs.update { it.copy(coexistRepack = enabled) }
        repackEngine.inspect(prefs.current.target, prefs.current.experimentalRepackFpsUnlock, enabled)
        if (enabled) AppStrings.get(R.string.data_mods_ee6cb5, "已开启共存版重打包") else AppStrings.get(R.string.data_mods_b400b9, "已关闭共存版重打包")
    }
    private fun folder(id: String): File {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,100}"))) { AppStrings.get(R.string.data_mods_41754a, "无效的 Mod 标识") }
        return File(root, id)
    }
    private fun scan() {
        root.listFiles().orEmpty().filter { it.name.endsWith(".previous") }.forEach { previous ->
            val dest = folder(previous.name.removeSuffix(".previous"))
            if (!dest.exists()) previous.renameTo(dest) else previous.deleteRecursively()
        }
        installed.value = root.listFiles().orEmpty().mapNotNull { dir ->
            if (!dir.isDirectory || '.' in dir.name) return@mapNotNull null
            runCatching { prettyJson.decodeFromString<ModPack>(File(dir, "pack.json").readText()) }.getOrNull()?.takeIf { it.id == dir.name }
        }.sortedBy { it.name }
    }
    private suspend fun modify(action: suspend () -> String) = operation { lock.withLock { action() } }
    override suspend fun refreshCatalog() = operation {
        catalogLock.withLock {
            community.value = Marketplace.load(context.cacheDir)
            AppStrings.get(R.string.data_mods_d12f42, "已加载 ${community.value.size} 个社区资源包", community.value.size)
        }
    }
    private fun install(pack: ModPack, src: File, ext: String): String {
        val stage = File(root, ".stage-${UUID.randomUUID()}")
        check(stage.mkdir())
        try {
            val count = ModArchive.extract(src, ext, File(stage, "resources"))
            File(stage, "pack.json").writeText(prettyJson.encodeToString(pack))
            val dest = folder(pack.id)
            val old = File(root, "${pack.id}.previous")
            if (dest.exists()) check(dest.renameTo(old)) { AppStrings.get(R.string.data_mods_5cd3b7, "无法保留旧资源包") }
            if (!stage.renameTo(dest)) {
                old.renameTo(dest)
                error(AppStrings.get(R.string.data_mods_ac822d, "无法保存资源包"))
            }
            scan()
            return AppStrings.get(R.string.data_mods_bf5ff2, "已导入 ${pack.name}，共 $count 个资源文件", pack.name, count)
        } finally { stage.deleteRecursively() }
    }
    override suspend fun downloadCatalogMod(modId: String) = modify {
        val pack = community.value.singleOrNull { it.item.id == modId } ?: error(AppStrings.get(R.string.data_mods_50c05b, "请刷新社区清单"))
        val item = pack.item
        val temp = File.createTempFile("community", ".part", context.cacheDir)
        activeDownload.value = ModDownloadState(
            modId = item.id,
            modName = item.name,
            stage = ModDownloadStage.DOWNLOADING,
            progress = 0f,
            downloadedBytes = 0L,
            totalBytes = pack.length
        )
        try {
            GitHub.download(
                url = pack.url,
                file = temp,
                max = ModArchive.MAX_INPUT,
                expectedSize = pack.length,
                onBytes = { downloaded, total ->
                    val effectiveTotal = if (total > 0) total else pack.length
                    activeDownload.value = ModDownloadState(
                        modId = item.id,
                        modName = item.name,
                        stage = ModDownloadStage.DOWNLOADING,
                        progress = if (effectiveTotal > 0) (downloaded.toFloat() / effectiveTotal).coerceIn(0f, 1f) else null,
                        downloadedBytes = downloaded,
                        totalBytes = effectiveTotal
                    )
                },
                verify = {
                    activeDownload.value = ModDownloadState(
                        modId = item.id,
                        modName = item.name,
                        stage = ModDownloadStage.VERIFYING,
                        progress = null,
                        downloadedBytes = pack.length,
                        totalBytes = pack.length
                    )
                    Marketplace.verifyBlob(it, pack.blob, pack.length)
                }
            )
            activeDownload.value = ModDownloadState(
                modId = item.id,
                modName = item.name,
                stage = ModDownloadStage.EXTRACTING,
                progress = null,
                downloadedBytes = pack.length,
                totalBytes = pack.length
            )
            install(ModPack(item.id, item.name, item.author, item.version, item.category, item.sizeMb, false, item.summary), temp, pack.url.substringAfterLast('.'))
        } finally {
            temp.delete()
            activeDownload.value = null
        }
    }
    override suspend fun importLocalArchive(displayName: String) = modify {
        docs.withFile(displayName, ModArchive.MAX_INPUT) { name, src ->
            val digest = src.sha256()
            install(ModPack("local_${digest.take(32)}", name.substringBeforeLast('.'), AppStrings.get(R.string.data_mods_e8666c, "本地"), digest.take(8), AppStrings.get(R.string.data_mods_e8666c, "本地"),
                src.length() / 1048576.0, false, name), src, name.substringAfterLast('.'))
        }
    }
    override suspend fun toggleLocalMod(modId: String, enabled: Boolean) = modify {
        check(installed.value.any { it.id == modId }) { AppStrings.get(R.string.data_mods_e7402e, "找不到资源包") }
        prefs.update { s ->
            val ids = if (enabled) s.enabledMods + modId else s.enabledMods - modId
            require(ids.size <= 256) { AppStrings.get(R.string.data_mods_a0aac0, "最多启用 256 个 Mod") }
            s.copy(enabledMods = ids)
        }
        if (enabled) AppStrings.get(R.string.data_mods_25d284, "已启用") else AppStrings.get(R.string.data_mods_6c7dcb, "已停用")
    }
    override suspend fun removeLocalMod(modId: String) = modify {
        check(installed.value.any { it.id == modId }) { AppStrings.get(R.string.data_mods_e7402e, "找不到资源包") }
        prefs.update { it.copy(enabledMods = it.enabledMods - modId) }
        check(folder(modId).deleteRecursively()) { AppStrings.get(R.string.data_mods_f1e2ee, "移除失败") }
        scan()
        AppStrings.get(R.string.data_mods_3a4aa5, "已移除本地资源包；已写入游戏的文件需单独还原")
    }
    override suspend fun importFont(document: String) = modify {
        val name = docs.withFile(document, 32L shl 20) { name, src -> presets.importFont(name, src); name }
        prefs.update { it.copy(font = it.font.copy(selectedFont = FontOption.LOCAL_CUSTOM, customFontName = name)) }
        AppStrings.get(R.string.data_mods_6775a6, "已导入 $name", name)
    }
    override suspend fun updateFontConfig(config: GameFontConfig) = modify {
        try {
            presets.font(
                option = config.selectedFont,
                onBytes = { downloaded, total ->
                    activeDownload.value = ModDownloadState(
                        modId = "preset_font_${config.selectedFont.id}",
                        modName = AppStrings.get(R.string.data_mods_46736f, "字体 ${config.selectedFont.label}", config.selectedFont.label),
                        stage = ModDownloadStage.DOWNLOADING,
                        progress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else null,
                        downloadedBytes = downloaded,
                        totalBytes = total.coerceAtLeast(0L)
                    )
                },
                onVerifying = {
                    activeDownload.value = ModDownloadState(
                        modId = "preset_font_${config.selectedFont.id}",
                        modName = AppStrings.get(R.string.data_mods_46736f, "字体 ${config.selectedFont.label}", config.selectedFont.label),
                        stage = ModDownloadStage.VERIFYING,
                        progress = null
                    )
                }
            )
        } finally {
            activeDownload.value = null
        }
        prefs.update { it.copy(font = config) }
        AppStrings.get(R.string.data_mods_957bb8, "已保存字体：${config.selectedFont.label}", config.selectedFont.label)
    }
    override suspend fun updateSoundPreset(preset: SoundPreset) = modify {
        try {
            presets.sound(
                preset = preset,
                onBytes = { downloaded, total ->
                    activeDownload.value = ModDownloadState(
                        modId = "preset_sound_${preset.name}",
                        modName = AppStrings.get(R.string.data_mods_dd86c0, "音效 ${preset.label}", preset.label),
                        stage = ModDownloadStage.DOWNLOADING,
                        progress = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else null,
                        downloadedBytes = downloaded,
                        totalBytes = total.coerceAtLeast(0L)
                    )
                },
                onVerifying = {
                    activeDownload.value = ModDownloadState(
                        modId = "preset_sound_${preset.name}",
                        modName = AppStrings.get(R.string.data_mods_dd86c0, "音效 ${preset.label}", preset.label),
                        stage = ModDownloadStage.VERIFYING,
                        progress = null
                    )
                }
            )
        } finally {
            activeDownload.value = null
        }
        prefs.update { it.copy(sound = preset) }
        AppStrings.get(R.string.data_mods_c6e876, "已选择${preset.label}", preset.label)
    }
    override suspend fun updateCursorStyle(style: CursorStyle) = modify {
        prefs.update { it.copy(cursor = style) }
        AppStrings.get(R.string.data_mods_c6e876, "已选择${style.label}", style.label)
    }
    private suspend fun applyOrRestore(restore: Boolean, uninstallMode: RepackUninstallMode): OpResult {
        val result = modify {
            val snapshot = prefs.current
            if (helper.status.value.mode.canApplyMods) {
                val assets = RootAssets(context, snapshot.target)
                if (restore) assets.restore() else {
                    val packs = snapshot.enabledMods.map { File(folder(it), "resources") }
                    val files = assets.plan(packs, snapshot, presets)
                    check(helper.status.value.mode == PrivilegeMode.ROOT && prefs.current.target == snapshot.target) { AppStrings.get(R.string.data_mods_d20126, "权限或客户端已更改") }
                    assets.apply(files)
                }
            } else {
                if (restore) {
                    repackEngine.prepareRestoreOriginal(snapshot.target, uninstallMode, helper)
                } else {
                    val packs = snapshot.enabledMods.map { File(folder(it), "resources") }
                    repackEngine.buildAndApply(
                        target = snapshot.target,
                        packs = packs,
                        settings = snapshot,
                        presets = presets,
                        uninstallMode = uninstallMode,
                        helper = helper,
                        experimentalFpsUnlock = snapshot.experimentalRepackFpsUnlock,
                        coexistRepack = snapshot.coexistRepack
                    )
                }
            }
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun applyAllToRoblox(uninstallMode: RepackUninstallMode) = applyOrRestore(false, uninstallMode)
    override suspend fun restoreOriginalFiles(uninstallMode: RepackUninstallMode) = applyOrRestore(true, uninstallMode)

    override suspend fun triggerTargetUninstall(mode: RepackUninstallMode): OpResult {
        val result = modify {
            repackEngine.triggerUninstall(prefs.current.target, mode, helper)
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun commitStagedRepackInstall(): OpResult {
        val result = modify {
            val snapshot = prefs.current
            val outputTarget = if (snapshot.coexistRepack || snapshot.target.isCoexist) {
                snapshot.target.coexistTarget
            } else {
                snapshot.target.sourceTarget
            }
            repackEngine.commitStagedInstall(outputTarget)
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun exportRepackedPackage(document: String): OpResult {
        val result = modify {
            val snapshot = prefs.current
            val packs = snapshot.enabledMods.map { File(folder(it), "resources") }
            repackEngine.buildAndExport(
                target = snapshot.target,
                packs = packs,
                settings = snapshot,
                presets = presets,
                document = document,
                docs = docs,
                experimentalFpsUnlock = snapshot.experimentalRepackFpsUnlock,
                coexistRepack = snapshot.coexistRepack
            )
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun clearRepackBackup(): OpResult {
        val result = modify {
            repackEngine.clearBackup(prefs.current.target)
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }
}

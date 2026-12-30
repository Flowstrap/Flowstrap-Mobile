package com.flowstrap.mobile.data.real

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.content.pm.PackageInfoCompat
import com.flowstrap.mobile.domain.model.ModRepackStage
import com.flowstrap.mobile.domain.model.ModRepackState
import com.flowstrap.mobile.domain.model.RepackUninstallMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Non-root Roblox APK repacking engine.
 *
 * - Reads `sourceDir` (`base.apk`) and `splitSourceDirs` (Google Play Split APKs) read-only.
 * - Snapshots pristine official APKs once into `filesDir/repack-backup/<pkg>/` so subsequent
 *   rebuilds and restores always start from a clean base.
 * - Replaces `assets/...` via [ApkAssetPatcher] (stripping old `META-INF/` signatures and
 *   aligning `.so` to 16KB), signs ALL APKs in the set with the same persistent local RSA-2048
 *   identity via [LocalApkSigner], and commits them together via `PackageInstaller.Session`.
 */
internal class ApkRepackEngine(
    private val context: Context,
    private val journal: LaunchJournal
) {

    @Serializable
    private data class BackupManifest(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val minSdkVersion: Int,
        val signerSha256: String,
        val assetApkName: String,
        val apkFiles: List<String>,
        val totalBytes: Long
    )

    @Serializable
    private data class StagedManifest(
        val packageName: String,
        val versionCode: Long,
        val versionName: String,
        val isRestore: Boolean,
        val assetCount: Int,
        val apkFiles: List<String>,
        val bakedFpsCap: Int? = null
    )

    @Serializable
    private data class InstalledRepackMeta(
        val packageName: String,
        val versionCode: Long,
        val bakedFpsCap: Int? = null
    )

    private val signer = LocalApkSigner(File(context.filesDir, "signing"))
    private val backupRoot = File(context.filesDir, "repack-backup").apply { mkdirs() }
    private val stagedRoot = File(context.filesDir, "repack-staged").apply { mkdirs() }
    private val installedMetaRoot = File(context.filesDir, "repack-meta").apply { mkdirs() }
    private val buildRoot = File(context.cacheDir, "repack-work").apply { mkdirs() }

    private val _state = MutableStateFlow(ModRepackState())
    val state = _state.asStateFlow()

    @Volatile
    private var externalHandoffTarget: String? = null
    @Volatile
    private var externalHandoffBaseUpdateTime: Long = -1L

    private fun backupDir(target: RobloxTarget) = File(backupRoot, target.packageName)
    private fun stagedDir(target: RobloxTarget) = File(stagedRoot, target.packageName)
    private fun installedMetaFile(target: RobloxTarget) = File(installedMetaRoot, "${target.packageName}.json")

    private fun readInstalledMeta(target: RobloxTarget): InstalledRepackMeta? {
        val file = installedMetaFile(target)
        if (!file.isFile) return null
        return runCatching {
            val meta = prettyJson.decodeFromString<InstalledRepackMeta>(file.readText())
            meta.takeIf { it.packageName == target.packageName }
        }.getOrNull()
    }

    private fun saveInstalledMeta(target: RobloxTarget, versionCode: Long, bakedFpsCap: Int?) {
        val file = installedMetaFile(target)
        val tmp = File(installedMetaRoot, ".tmp-${target.packageName}.json")
        runCatching {
            tmp.writeText(prettyJson.encodeToString(InstalledRepackMeta(target.packageName, versionCode, bakedFpsCap)))
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }.onFailure { tmp.delete() }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledInfo(pkg: String): PackageInfo? = runCatching {
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        context.packageManager.getPackageInfo(pkg, flags)
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun extractSignerSha256(info: PackageInfo): String? {
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            info.signatures?.firstOrNull()
        } ?: return null
        return MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    private fun readBackupManifest(target: RobloxTarget): BackupManifest? {
        val dir = backupDir(target)
        val file = File(dir, "manifest.json")
        if (!file.isFile) return null
        return runCatching {
            val manifest = prettyJson.decodeFromString<BackupManifest>(file.readText())
            if (manifest.packageName == target.packageName &&
                manifest.apkFiles.isNotEmpty() &&
                manifest.apkFiles.all { File(dir, it).isFile }
            ) manifest else null
        }.getOrNull()
    }

    private fun readStagedManifest(target: RobloxTarget): StagedManifest? {
        val dir = stagedDir(target)
        val file = File(dir, "staged.json")
        if (!file.isFile) return null
        return runCatching {
            val manifest = prettyJson.decodeFromString<StagedManifest>(file.readText())
            if (manifest.packageName == target.packageName &&
                manifest.apkFiles.isNotEmpty() &&
                manifest.apkFiles.all { File(dir, it).isFile }
            ) manifest else null
        }.getOrNull()
    }

    fun inspect(
        target: RobloxTarget,
        experimentalFpsUnlock: Boolean = _state.value.experimentalFpsUnlockEnabled,
        coexistRepack: Boolean = _state.value.coexistRepackEnabled
    ): ModRepackState {
        val effectiveCoexist = coexistRepack || target.isCoexist
        val sourceTarget = target.sourceTarget
        val outputTarget = if (effectiveCoexist) sourceTarget.coexistTarget else sourceTarget
        val installed = getInstalledInfo(outputTarget.packageName)
        val installedSigner = installed?.let(::extractSignerSha256)
        val localSignerSha = runCatching { signer.certSha256() }.getOrNull()
        val usesFlowstrap = installedSigner != null && installedSigner == localSignerSha
        val backup = readBackupManifest(sourceTarget)
        val staged = readStagedManifest(outputTarget)
        val preferredInstaller = PreferredInstaller.resolveInstaller(context)
        val prev = _state.value

        if (staged != null && externalHandoffTarget == outputTarget.packageName) {
            val installedUpdated = installed != null &&
                (externalHandoffBaseUpdateTime < 0L || installed.lastUpdateTime > externalHandoffBaseUpdateTime)
            if (!staged.isRestore && usesFlowstrap && installedUpdated) {
                saveInstalledMeta(outputTarget, staged.versionCode, staged.bakedFpsCap)
                stagedDir(outputTarget).deleteRecursively()
                externalHandoffTarget = null
                externalHandoffBaseUpdateTime = -1L
                val msg = AppStrings.get(R.string.data_apkrepackengine_8e5e90, "已通过 ${preferredInstaller?.label ?: AppStrings.get(R.string.fallback_third_party_installer, "第三方安装器")} 安装完成", preferredInstaller?.label ?: AppStrings.get(R.string.fallback_third_party_installer, "第三方安装器"))
                journal.log(msg, "INFO")
                return ModRepackState(
                    stage = ModRepackStage.SUCCEEDED,
                    progress = null,
                    detail = msg,
                    hasPristineBackup = backup != null,
                    backupVersionName = backup?.versionName,
                    backupSizeBytes = backup?.totalBytes ?: 0L,
                    installedUsesFlowstrapSignature = true,
                    hasStagedInstall = false,
                    experimentalFpsUnlockEnabled = experimentalFpsUnlock,
                    coexistRepackEnabled = effectiveCoexist,
                    preferredInstallerName = preferredInstaller?.label,
                    bakedFpsCap = staged.bakedFpsCap
                ).also { _state.value = it }
            }
            if (staged.isRestore && installed != null && !usesFlowstrap) {
                installedMetaFile(outputTarget).delete()
                stagedDir(outputTarget).deleteRecursively()
                externalHandoffTarget = null
                externalHandoffBaseUpdateTime = -1L
                val msg = AppStrings.get(R.string.data_apkrepackengine_1ba173, "已还原官方原版")
                journal.log(msg, "INFO")
                return ModRepackState(
                    stage = ModRepackStage.SUCCEEDED,
                    progress = null,
                    detail = msg,
                    hasPristineBackup = backup != null,
                    backupVersionName = backup?.versionName,
                    backupSizeBytes = backup?.totalBytes ?: 0L,
                    installedUsesFlowstrapSignature = false,
                    hasStagedInstall = false,
                    experimentalFpsUnlockEnabled = experimentalFpsUnlock,
                    coexistRepackEnabled = effectiveCoexist,
                    preferredInstallerName = preferredInstaller?.label,
                    bakedFpsCap = null
                ).also { _state.value = it }
            }
        }

        val installedBakedFps = if (usesFlowstrap) {
            readInstalledMeta(outputTarget)?.bakedFpsCap
        } else {
            installedMetaFile(outputTarget).delete()
            null
        }

        val nextStage = when {
            prev.isBusy -> prev.stage
            staged != null && installed == null -> ModRepackStage.READY_TO_INSTALL
            staged != null && !staged.isRestore && usesFlowstrap -> ModRepackStage.READY_TO_INSTALL
            staged != null && staged.isRestore && installed != null && !usesFlowstrap -> ModRepackStage.IDLE
            staged != null && (prev.stage == ModRepackStage.AWAITING_UNINSTALL || prev.stage == ModRepackStage.READY_TO_INSTALL) ->
                ModRepackStage.AWAITING_UNINSTALL
            else -> prev.stage.takeIf { it == ModRepackStage.SUCCEEDED || it == ModRepackStage.FAILED }
                ?: ModRepackStage.IDLE
        }

        return ModRepackState(
            stage = nextStage,
            progress = if (prev.isBusy) prev.progress else null,
            detail = when (nextStage) {
                ModRepackStage.READY_TO_INSTALL ->
                    when {
                        staged?.isRestore == true -> AppStrings.get(R.string.data_apkrepackengine_ebc592, "原版安装包已就绪，点击即可装回")
                        usesFlowstrap -> AppStrings.get(R.string.data_apkrepackengine_5ffd3a, "重打包版本已就绪，点击覆盖安装")
                        effectiveCoexist -> AppStrings.get(R.string.data_apkrepackengine_e75da7, "共存版已就绪，点击直接安装")
                        else -> AppStrings.get(R.string.data_apkrepackengine_0a03d7, "已检测到旧版已卸载，点击立即安装")
                    }
                ModRepackStage.AWAITING_UNINSTALL ->
                    if (staged?.isRestore == true) AppStrings.get(R.string.data_apkrepackengine_231954, "请先卸载当前自签名版以还原原版") else AppStrings.get(R.string.data_apkrepackengine_413ef6, "请先卸载原版 Roblox 后返回安装")
                else -> if (prev.isBusy) prev.detail else ""
            },
            hasPristineBackup = backup != null,
            backupVersionName = backup?.versionName,
            backupSizeBytes = backup?.totalBytes ?: 0L,
            installedUsesFlowstrapSignature = usesFlowstrap,
            hasStagedInstall = staged != null,
            stagedIsRestore = staged?.isRestore == true,
            stagedAssetCount = staged?.assetCount ?: 0,
            stagedSplitCount = (staged?.apkFiles?.size ?: backup?.apkFiles?.size ?: 0),
            stagedVersionName = staged?.versionName ?: backup?.versionName,
            experimentalFpsUnlockEnabled = experimentalFpsUnlock,
            coexistRepackEnabled = effectiveCoexist,
            preferredInstallerName = preferredInstaller?.label,
            bakedFpsCap = installedBakedFps
        ).also { _state.value = it }
    }

    fun onInstallEvent(event: ApkInstallReceiver.InstallEvent, target: RobloxTarget) {
        val resolvedTarget = RobloxTarget.entries.firstOrNull { it.packageName == event.targetPackage }
            ?: if (_state.value.coexistRepackEnabled) target.coexistTarget else target
        if (event.targetPackage != null &&
            event.targetPackage != target.packageName &&
            event.targetPackage != target.coexistTarget.packageName &&
            event.targetPackage != target.sourceTarget.packageName
        ) return
        val ok = event.status == PackageInstaller.STATUS_SUCCESS
        if (ok) {
            val staged = readStagedManifest(resolvedTarget)
            val wasRestore = staged?.isRestore == true
            if (staged != null) {
                if (wasRestore) {
                    installedMetaFile(resolvedTarget).delete()
                } else {
                    saveInstalledMeta(resolvedTarget, staged.versionCode, staged.bakedFpsCap)
                }
            }
            stagedDir(resolvedTarget).deleteRecursively()
            if (!wasRestore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    context.packageManager.setApplicationCategoryHint(resolvedTarget.packageName, ApplicationInfo.CATEGORY_GAME)
                }
            }
        }
        val base = inspect(target)
        _state.value = base.copy(
            stage = if (ok) ModRepackStage.SUCCEEDED else ModRepackStage.FAILED,
            progress = null,
            detail = event.message,
            hasStagedInstall = if (ok) false else base.hasStagedInstall
        )
        journal.log(event.message, if (ok) "INFO" else "ERROR")
    }

    private fun ensurePristineBackup(target: RobloxTarget): BackupManifest {
        val pkg = target.packageName
        val installed = getInstalledInfo(pkg)
        val installedSigner = installed?.let(::extractSignerSha256)
        val localSignerSha = signer.certSha256()
        val existing = readBackupManifest(target)

        if (installed == null) {
            return existing ?: error(AppStrings.get(R.string.data_apkrepackengine_a9e809, "未安装 ${target.displayName}，且本地没有原版备份", target.displayName))
        }

        // Reuse pristine backup if the currently installed app already uses Flowstrap's signature.
        if (installedSigner == localSignerSha) {
            return existing ?: error(AppStrings.get(R.string.data_apkrepackengine_f9eb3a, "当前已为本地签名版，但缺少原版备份，请先卸载并重装官方 Roblox"))
        }

        // Reuse backup if official version hasn't changed.
        val installedVersionCode = PackageInfoCompat.getLongVersionCode(installed)
        if (existing != null && existing.versionCode == installedVersionCode && existing.signerSha256 == installedSigner) {
            return existing
        }

        val appInfo = installed.applicationInfo ?: error(AppStrings.get(R.string.data_apkrepackengine_3c1985, "无法读取 ${target.displayName} 安装信息", target.displayName))
        val rawPaths = buildList {
            appInfo.sourceDir?.let(::add)
            appInfo.splitSourceDirs?.forEach(::add)
        }.distinct()
        require(rawPaths.isNotEmpty()) { AppStrings.get(R.string.data_apkrepackengine_05a0a9, "未找到 ${target.displayName} 的 APK 文件", target.displayName) }

        val sourceFiles = rawPaths.map { File(it) }
        sourceFiles.forEach { file ->
            check(file.isFile && file.canRead()) { AppStrings.get(R.string.data_apkrepackengine_b9962a, "无法读取安装包：${file.name}", file.name) }
        }
        val totalBytes = sourceFiles.sumOf { it.length() }
        val requiredSpace = totalBytes * 3L + (64L shl 20)
        check(context.filesDir.usableSpace >= requiredSpace) {
            AppStrings.get(R.string.data_apkrepackengine_fce9e3, "可用空间不足（需约 ${requiredSpace / (1024L * 1024L)} MB 用于备份与重打包）", requiredSpace / (1024L * 1024L))
        }

        _state.update {
            it.copy(
                stage = ModRepackStage.BACKING_UP,
                progress = 0f,
                detail = AppStrings.get(R.string.data_apkrepackengine_5ea915, "正在备份原版 ${target.shortName}（${sourceFiles.size} 个分包）...", target.shortName, sourceFiles.size)
            )
        }

        val tempDir = File(backupRoot, ".tmp-$pkg-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val savedNames = mutableListOf<String>()
            var assetApkName: String? = null
            var copiedBytes = 0L

            sourceFiles.forEachIndexed { index, src ->
                val outName = if (index == 0) "base.apk" else sanitizeSplitFileName(index, src.name)
                val dest = File(tempDir, outName)
                src.inputStream().use { input ->
                    dest.outputStream().use { output ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            copiedBytes += n
                            if (totalBytes > 0) {
                                _state.update { s ->
                                    s.copy(progress = (copiedBytes.toFloat() / totalBytes).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
                if (assetApkName == null && ApkAssetPatcher.containsRobloxAssets(dest)) {
                    assetApkName = outName
                }
                savedNames.add(outName)
            }

            val finalAssetApk = assetApkName ?: savedNames.first()
            val manifest = BackupManifest(
                packageName = pkg,
                versionCode = installedVersionCode,
                versionName = installed.versionName ?: "unknown",
                minSdkVersion = appInfo.minSdkVersion.coerceAtLeast(24),
                signerSha256 = installedSigner.orEmpty(),
                assetApkName = finalAssetApk,
                apkFiles = savedNames,
                totalBytes = totalBytes
            )
            File(tempDir, "manifest.json").writeText(prettyJson.encodeToString(manifest))

            val targetDir = backupDir(target)
            if (targetDir.exists()) targetDir.deleteRecursively()
            check(tempDir.renameTo(targetDir)) { AppStrings.get(R.string.data_apkrepackengine_735583, "无法保存原版备份") }
            return manifest
        } catch (e: Exception) {
            tempDir.deleteRecursively()
            throw e
        }
    }

    private fun sanitizeSplitFileName(index: Int, rawName: String): String {
        val base = rawName.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (base.endsWith(".apk", true) && base != "base.apk") base else "split_$index.apk"
    }

    private fun buildSignedSet(
        target: RobloxTarget,
        packs: List<File>,
        settings: Settings,
        presets: PresetAssets,
        experimentalFpsUnlock: Boolean,
        coexistRepack: Boolean = false
    ): StagedManifest {
        val effectiveCoexist = coexistRepack || target.isCoexist
        val sourceTarget = target.sourceTarget
        val outputTarget = if (effectiveCoexist) sourceTarget.coexistTarget else sourceTarget
        val backup = ensurePristineBackup(sourceTarget)
        val bDir = backupDir(sourceTarget)
        val baseApkName = backup.apkFiles.first()
        val baseApk = File(bDir, baseApkName)
        val assetApk = File(bDir, backup.assetApkName)
        val targetFps = settings.engine.fpsCap
        if (experimentalFpsUnlock && targetFps <= 0) {
            error(AppStrings.get(R.string.data_apkrepackengine_15a5b9, "已开启实验性免 Root 解锁帧率，请先在「引擎」页设置大于 0 的目标帧率"))
        }
        val replacements = AssetPlanBuilder.build(
            baseApk = assetApk,
            packs = packs,
            settings = settings,
            presets = presets,
            allowEmpty = experimentalFpsUnlock || effectiveCoexist
        )

        val workDir = File(buildRoot, "${outputTarget.packageName}-${System.currentTimeMillis()}").apply { mkdirs() }
        val stagedTmp = File(stagedRoot, ".tmp-${outputTarget.packageName}-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val baseHookReplacements = linkedMapOf<String, File>()
            if (effectiveCoexist || experimentalFpsUnlock) {
                var manifestBytes = ApkAssetPatcher.readEntryBytes(baseApk, "AndroidManifest.xml")
                if (effectiveCoexist) {
                    manifestBytes = AxmlManifestPatcher.rewritePackageForCoexistence(
                        axml = manifestBytes,
                        oldPackage = sourceTarget.packageName,
                        newPackage = outputTarget.packageName,
                        newAppLabel = sourceTarget.coexistAppLabel
                    )
                }
                if (experimentalFpsUnlock) {
                    manifestBytes = AxmlManifestPatcher.injectFpsHookProvider(manifestBytes, outputTarget.packageName)
                    val hookDexFile = File(workDir, "fps_hook.dex")
                    context.assets.open("fps_hook.dex").use { input ->
                        hookDexFile.outputStream().use { input.copyTo(it) }
                    }
                    val nextDexName = ApkAssetPatcher.nextDexEntryName(baseApk)
                    val fpsConfigFile = File(workDir, "flowstrap_fps_cap.txt").apply {
                        writeText(targetFps.toString(), Charsets.UTF_8)
                    }
                    baseHookReplacements[nextDexName] = hookDexFile
                    baseHookReplacements["assets/flowstrap_fps_cap.txt"] = fpsConfigFile
                    if (settings.overlay.robloxBuiltInPerfStats) {
                        val perfStatsFile = File(workDir, "flowstrap_perf_stats.txt").apply {
                            writeText("1", Charsets.UTF_8)
                        }
                        baseHookReplacements["assets/flowstrap_perf_stats.txt"] = perfStatsFile
                    }
                }
                val manifestFile = File(workDir, "AndroidManifest.xml").apply { writeBytes(manifestBytes) }
                baseHookReplacements["AndroidManifest.xml"] = manifestFile
            }

            val patchedFiles = mutableMapOf<String, File>()
            var patchedCount = 0

            if (backup.assetApkName == baseApkName) {
                val merged = linkedMapOf<String, File>().apply {
                    putAll(replacements)
                    putAll(baseHookReplacements)
                }
                _state.update {
                    it.copy(
                        stage = ModRepackStage.PATCHING,
                        progress = 0f,
                        detail = when {
                            effectiveCoexist && experimentalFpsUnlock ->
                                AppStrings.get(R.string.data_apkrepackengine_cd9d7c, "正在打包共存版（${replacements.size} 个资源 + FPS 注入）...", replacements.size)
                            effectiveCoexist ->
                                AppStrings.get(R.string.data_apkrepackengine_9a0eef, "正在改写共存包名并写入 ${replacements.size} 个资源...", replacements.size)
                            experimentalFpsUnlock ->
                                AppStrings.get(R.string.data_apkrepackengine_75f9fe, "正在写入 ${replacements.size} 个资源与实验性 FPS 注入...", replacements.size)
                            else ->
                                AppStrings.get(R.string.data_apkrepackengine_01b80b, "正在写入 ${replacements.size} 个资源到 $baseApkName...", replacements.size, baseApkName)
                        }
                    )
                }
                val patchedBase = File(workDir, baseApkName)
                patchedCount = ApkAssetPatcher.patch(
                    baseApk = baseApk,
                    outApk = patchedBase,
                    replacements = merged,
                    stripSignatureEntries = true,
                    onProgress = { p -> _state.update { s -> s.copy(progress = p) } }
                )
                patchedFiles[baseApkName] = patchedBase
            } else {
                if (replacements.isNotEmpty() || effectiveCoexist) {
                    val assetReplacements = linkedMapOf<String, File>().apply {
                        putAll(replacements)
                        if (effectiveCoexist) {
                            val splitManifest = ApkAssetPatcher.readEntryBytes(assetApk, "AndroidManifest.xml")
                            val rewritten = AxmlManifestPatcher.rewritePackageForCoexistence(
                                axml = splitManifest,
                                oldPackage = sourceTarget.packageName,
                                newPackage = outputTarget.packageName,
                                newAppLabel = null
                            )
                            val mf = File(workDir, "manifest-${backup.assetApkName}.xml").apply { writeBytes(rewritten) }
                            put("AndroidManifest.xml", mf)
                        }
                    }
                    _state.update {
                        it.copy(
                            stage = ModRepackStage.PATCHING,
                            progress = 0f,
                            detail = AppStrings.get(R.string.data_apkrepackengine_01b80b, "正在写入 ${replacements.size} 个资源到 ${backup.assetApkName}...", replacements.size, backup.assetApkName)
                        )
                    }
                    val patchedAsset = File(workDir, backup.assetApkName)
                    patchedCount += ApkAssetPatcher.patch(
                        baseApk = assetApk,
                        outApk = patchedAsset,
                        replacements = assetReplacements,
                        stripSignatureEntries = true,
                        onProgress = { p ->
                            val scaled = if (baseHookReplacements.isNotEmpty()) p * 0.5f else p
                            _state.update { s -> s.copy(progress = scaled) }
                        }
                    )
                    patchedFiles[backup.assetApkName] = patchedAsset
                }
                if (baseHookReplacements.isNotEmpty()) {
                    _state.update {
                        it.copy(
                            stage = ModRepackStage.PATCHING,
                            progress = 0.5f,
                            detail = if (effectiveCoexist) {
                                AppStrings.get(R.string.data_apkrepackengine_7cf2dc, "正在改写 $baseApkName 为共存版...", baseApkName)
                            } else {
                                AppStrings.get(R.string.data_apkrepackengine_b1f8e7, "正在注入实验性 FPS 解锁模块到 $baseApkName...", baseApkName)
                            }
                        )
                    }
                    val patchedBase = File(workDir, baseApkName)
                    patchedCount += ApkAssetPatcher.patch(
                        baseApk = baseApk,
                        outApk = patchedBase,
                        replacements = baseHookReplacements,
                        stripSignatureEntries = true,
                        onProgress = { p ->
                            val scaled = if (replacements.isNotEmpty()) 0.5f + p * 0.5f else p
                            _state.update { s -> s.copy(progress = scaled) }
                        }
                    )
                    patchedFiles[baseApkName] = patchedBase
                }
            }

            // Every split APK in a coexistence split set must declare the exact same new package name.
            if (effectiveCoexist) {
                val extraSplits = backup.apkFiles.filter { it != baseApkName && it != backup.assetApkName }
                extraSplits.forEachIndexed { idx, splitName ->
                    val splitSrc = File(bDir, splitName)
                    val origSplitManifest = ApkAssetPatcher.readEntryBytes(splitSrc, "AndroidManifest.xml")
                    val rewrittenSplit = AxmlManifestPatcher.rewritePackageForCoexistence(
                        axml = origSplitManifest,
                        oldPackage = sourceTarget.packageName,
                        newPackage = outputTarget.packageName,
                        newAppLabel = null
                    )
                    val splitManifestFile = File(workDir, "manifest-$splitName.xml").apply { writeBytes(rewrittenSplit) }
                    val patchedSplit = File(workDir, splitName)
                    _state.update {
                        it.copy(
                            stage = ModRepackStage.PATCHING,
                            progress = (idx + 1).toFloat() / extraSplits.size.coerceAtLeast(1),
                            detail = AppStrings.get(R.string.data_apkrepackengine_6a4465, "正在改写共存分包清单：$splitName", splitName)
                        )
                    }
                    ApkAssetPatcher.patch(
                        baseApk = splitSrc,
                        outApk = patchedSplit,
                        replacements = mapOf("AndroidManifest.xml" to splitManifestFile),
                        stripSignatureEntries = true
                    )
                    patchedFiles[splitName] = patchedSplit
                }
            }

            val total = backup.apkFiles.size.coerceAtLeast(1)
            backup.apkFiles.forEachIndexed { index, name ->
                _state.update {
                    it.copy(
                        stage = ModRepackStage.SIGNING,
                        progress = index.toFloat() / total,
                        detail = AppStrings.get(R.string.data_apkrepackengine_eca9a7, "正在签名分包 (${index + 1}/$total)：$name", index + 1, total, name)
                    )
                }
                val inputApk = patchedFiles[name] ?: File(bDir, name)
                val outputApk = File(stagedTmp, name)
                signer.signApk(inputApk, outputApk, backup.minSdkVersion)
            }

            val manifest = StagedManifest(
                packageName = outputTarget.packageName,
                versionCode = backup.versionCode,
                versionName = backup.versionName,
                isRestore = false,
                assetCount = patchedCount,
                apkFiles = backup.apkFiles,
                bakedFpsCap = if (experimentalFpsUnlock) targetFps else null
            )
            File(stagedTmp, "staged.json").writeText(prettyJson.encodeToString(manifest))

            val dest = stagedDir(outputTarget)
            if (dest.exists()) dest.deleteRecursively()
            check(stagedTmp.renameTo(dest)) { AppStrings.get(R.string.data_apkrepackengine_c070d6, "无法暂存签名后的安装包") }
            return manifest
        } catch (e: Exception) {
            stagedTmp.deleteRecursively()
            throw e
        } finally {
            workDir.deleteRecursively()
        }
    }

    suspend fun buildAndApply(
        target: RobloxTarget,
        packs: List<File>,
        settings: Settings,
        presets: PresetAssets,
        uninstallMode: RepackUninstallMode,
        helper: AndroidHelper,
        experimentalFpsUnlock: Boolean = false,
        coexistRepack: Boolean = false
    ): String {
        val effectiveCoexist = coexistRepack || target.isCoexist
        val outputTarget = if (effectiveCoexist) target.coexistTarget else target.sourceTarget
        return try {
            val staged = buildSignedSet(target, packs, settings, presets, experimentalFpsUnlock, effectiveCoexist)
            val installed = getInstalledInfo(outputTarget.packageName)
            val usesFlowstrap = installed?.let(::extractSignerSha256) == signer.certSha256()

            if (installed == null || usesFlowstrap) {
                commitStagedInstall(outputTarget)
            } else {
                handleUninstallStep(
                    target = outputTarget,
                    mode = uninstallMode,
                    helper = helper,
                    readyDetail = AppStrings.get(R.string.data_apkrepackengine_14ebbe, "已重打包 ${staged.assetCount} 个资源并签名完成", staged.assetCount)
                )
            }
        } catch (e: Exception) {
            val msg = e.message?.take(220) ?: AppStrings.get(R.string.data_apkrepackengine_6afe33, "重打包失败")
            _state.value = inspect(target).copy(stage = ModRepackStage.FAILED, progress = null, detail = msg)
            throw e
        }
    }

    suspend fun prepareRestoreOriginal(
        target: RobloxTarget,
        uninstallMode: RepackUninstallMode,
        helper: AndroidHelper
    ): String {
        val backup = readBackupManifest(target)
            ?: error(AppStrings.get(R.string.data_apkrepackengine_9f220e, "没有找到 ${target.shortName} 的原版备份", target.shortName))
        val bDir = backupDir(target)
        val installed = getInstalledInfo(target.packageName)
        val usesFlowstrap = installed?.let(::extractSignerSha256) == signer.certSha256()

        val stagedTmp = File(stagedRoot, ".tmp-${target.packageName}-${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            _state.update {
                it.copy(
                    stage = ModRepackStage.BACKING_UP,
                    progress = 0f,
                    detail = AppStrings.get(R.string.data_apkrepackengine_a6883b, "正在准备原始安装包...")
                )
            }
            backup.apkFiles.forEachIndexed { index, name ->
                File(bDir, name).copyTo(File(stagedTmp, name), overwrite = true)
                _state.update { s ->
                    s.copy(progress = (index + 1).toFloat() / backup.apkFiles.size.coerceAtLeast(1))
                }
            }
            val manifest = StagedManifest(
                packageName = target.packageName,
                versionCode = backup.versionCode,
                versionName = backup.versionName,
                isRestore = true,
                assetCount = 0,
                apkFiles = backup.apkFiles
            )
            File(stagedTmp, "staged.json").writeText(prettyJson.encodeToString(manifest))
            val dest = stagedDir(target)
            if (dest.exists()) dest.deleteRecursively()
            check(stagedTmp.renameTo(dest)) { AppStrings.get(R.string.data_apkrepackengine_c719e4, "无法暂存原始安装包") }
        } catch (e: Exception) {
            stagedTmp.deleteRecursively()
            throw e
        }

        return if (installed == null || !usesFlowstrap) {
            commitStagedInstall(target)
        } else {
            handleUninstallStep(
                target = target,
                mode = uninstallMode,
                helper = helper,
                readyDetail = AppStrings.get(R.string.data_apkrepackengine_4ab8d8, "原始安装包已就绪")
            )
        }
    }

    suspend fun triggerUninstall(
        target: RobloxTarget,
        mode: RepackUninstallMode,
        helper: AndroidHelper
    ): String = handleUninstallStep(
        target = target,
        mode = mode,
        helper = helper,
        readyDetail = AppStrings.get(R.string.data_apkrepackengine_57353d, "待安装安装包已就绪")
    )

    private suspend fun handleUninstallStep(
        target: RobloxTarget,
        mode: RepackUninstallMode,
        helper: AndroidHelper,
        readyDetail: String
    ): String {
        val pkg = target.packageName
        if (getInstalledInfo(pkg) == null) {
            return commitStagedInstall(target)
        }
        return when (mode) {
            RepackUninstallMode.AUTO_SILENT -> {
                _state.value = inspect(target).copy(
                    stage = ModRepackStage.UNINSTALLING,
                    progress = null,
                    detail = AppStrings.get(R.string.data_apkrepackengine_22d684, "正在通过助手自动卸载旧版 ${target.shortName}...", target.shortName)
                )
                val uninstallResult = helper.uninstallTarget(target)
                if (!uninstallResult.success) {
                    _state.value = inspect(target).copy(
                        stage = ModRepackStage.AWAITING_UNINSTALL,
                        progress = null,
                        detail = AppStrings.get(R.string.data_apkrepackengine_728f81, "自动卸载失败：${uninstallResult.message}，请改用系统卸载", uninstallResult.message)
                    )
                    return AppStrings.get(R.string.data_apkrepackengine_9c360b, "自动卸载失败（${uninstallResult.message}），请点「卸载原版」手动确认", uninstallResult.message)
                }
                repeat(10) {
                    if (getInstalledInfo(pkg) == null) return@repeat
                    delay(200)
                }
                if (getInstalledInfo(pkg) == null) {
                    commitStagedInstall(target)
                } else {
                    _state.value = inspect(target).copy(
                        stage = ModRepackStage.AWAITING_UNINSTALL,
                        progress = null,
                        detail = AppStrings.get(R.string.data_apkrepackengine_871596, "等待系统完成卸载...")
                    )
                    AppStrings.get(R.string.data_apkrepackengine_0ee1e9, "卸载请求已发出，请确认卸载完成后点「立即安装」")
                }
            }
            RepackUninstallMode.SYSTEM_PROMPT -> {
                _state.value = inspect(target).copy(
                    stage = ModRepackStage.AWAITING_UNINSTALL,
                    progress = null,
                    detail = AppStrings.get(R.string.data_apkrepackengine_ce6c9d, "$readyDetail，请先卸载旧版 ${target.shortName}", readyDetail, target.shortName)
                )
                withContext(Dispatchers.Main) {
                    val uninstaller = PreferredInstaller.resolveUninstaller(context)
                    val preferredIntent = PreferredInstaller.buildUninstallIntent(pkg, uninstaller)
                    runCatching { context.startActivity(preferredIntent) }.onFailure {
                        val fallback = Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(fallback)
                    }
                }
                AppStrings.get(R.string.data_apkrepackengine_368d4e, "$readyDetail，卸载旧版后返回点「立即安装」", readyDetail)
            }
            RepackUninstallMode.MANUAL -> {
                _state.value = inspect(target).copy(
                    stage = ModRepackStage.AWAITING_UNINSTALL,
                    progress = null,
                    detail = AppStrings.get(R.string.data_apkrepackengine_4bf18e, "$readyDetail，可先导出安装包或自行卸载旧版", readyDetail)
                )
                AppStrings.get(R.string.data_apkrepackengine_5f1820, "$readyDetail，请自行卸载旧版后点「立即安装」，或直接导出", readyDetail)
            }
        }
    }

    suspend fun commitStagedInstall(target: RobloxTarget): String {
        val staged = readStagedManifest(target)
            ?: error(AppStrings.get(R.string.data_apkrepackengine_11999b, "没有待安装的重打包，请先执行打包"))
        val sDir = stagedDir(target)
        val apkFiles = staged.apkFiles.map { File(sDir, it) }

        val preferredInstaller = PreferredInstaller.resolveInstaller(context)
        if (preferredInstaller != null) {
            externalHandoffTarget = target.packageName
            externalHandoffBaseUpdateTime = getInstalledInfo(target.packageName)?.lastUpdateTime ?: -1L
            val handoffFile: File
            val mimeType: String
            if (apkFiles.size == 1) {
                handoffFile = apkFiles.first()
                mimeType = "application/vnd.android.package-archive"
            } else {
                val handoffDir = File(context.cacheDir, "repack-handoff").apply { mkdirs() }
                handoffFile = File(handoffDir, "${target.packageName}.apks")
                val buf = ByteArray(128 * 1024)
                ZipOutputStream(handoffFile.outputStream()).use { zos ->
                    apkFiles.forEach { file ->
                        val crc = CRC32()
                        file.inputStream().use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                crc.update(buf, 0, n)
                            }
                        }
                        val entry = ZipEntry(file.name).apply {
                            method = ZipEntry.STORED
                            size = file.length()
                            compressedSize = file.length()
                            this.crc = crc.value
                        }
                        zos.putNextEntry(entry)
                        file.inputStream().use { it.copyTo(zos, 128 * 1024) }
                        zos.closeEntry()
                    }
                }
                mimeType = "application/octet-stream"
            }
            val handedOff = runCatching {
                val intent = PreferredInstaller.buildInstallIntent(context, handoffFile, mimeType, preferredInstaller)
                withContext(Dispatchers.Main) { context.startActivity(intent) }
            }.isSuccess
            if (handedOff) {
                val msg = AppStrings.get(R.string.data_apkrepackengine_7cbfe6, "已调用 ${preferredInstaller.label} 安装 ${target.shortName}", preferredInstaller.label, target.shortName)
                _state.value = inspect(target).copy(
                    stage = ModRepackStage.READY_TO_INSTALL,
                    progress = null,
                    detail = AppStrings.get(R.string.data_apkrepackengine_aac14a, "已移交 ${preferredInstaller.label} 安装，完成后返回 Flowstrap", preferredInstaller.label)
                )
                journal.log(msg, "INFO")
                return msg
            } else {
                externalHandoffTarget = null
                externalHandoffBaseUpdateTime = -1L
            }
        }

        val needPermission = Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()
        if (needPermission) {
            _state.value = inspect(target).copy(
                stage = ModRepackStage.READY_TO_INSTALL,
                progress = null,
                detail = AppStrings.get(R.string.data_apkrepackengine_a79b76, "请先允许「安装未知应用」权限后重试")
            )
            withContext(Dispatchers.Main) {
                val intent = Intent(
                    AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            return AppStrings.get(R.string.data_apkrepackengine_ce3227, "请开启「允许安装未知应用」权限后返回点「立即安装」")
        }

        val totalBytes = apkFiles.sumOf { it.length() }
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(target.packageName)
            if (totalBytes > 0) setSize(totalBytes)
        }

        _state.value = inspect(target).copy(
            stage = ModRepackStage.INSTALLING,
            progress = 0f,
            detail = AppStrings.get(R.string.data_apkrepackengine_e9cf64, "正在提交系统安装会话（${apkFiles.size} 个分包）...", apkFiles.size)
        )

        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            var written = 0L
            apkFiles.forEachIndexed { index, apk ->
                val splitName = if (index == 0) "base.apk" else apk.name
                session.openWrite(splitName, 0, apk.length()).use { out ->
                    apk.inputStream().use { input ->
                        val buf = ByteArray(128 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                            if (totalBytes > 0) {
                                _state.update { s ->
                                    s.copy(progress = (written.toFloat() / totalBytes).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                    session.fsync(out)
                }
            }
            val callbackIntent = Intent(context, ApkInstallReceiver::class.java).apply {
                action = ApkInstallReceiver.ACTION_INSTALL_COMMIT
                putExtra(ApkInstallReceiver.EXTRA_TARGET_PKG, target.packageName)
            }
            val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(context, sessionId, callbackIntent, piFlags)
            session.commit(pendingIntent.intentSender)
        } catch (e: Exception) {
            runCatching { session.abandon() }
            _state.value = inspect(target).copy(
                stage = ModRepackStage.FAILED,
                progress = null,
                detail = e.message?.take(180) ?: AppStrings.get(R.string.data_apkrepackengine_2100ce, "提交安装会话失败")
            )
            throw e
        } finally {
            session.close()
        }

        return if (staged.isRestore) {
            AppStrings.get(R.string.data_apkrepackengine_4ac79f, "已拉起系统安装器，请确认还原原版 ${target.shortName}", target.shortName)
        } else {
            AppStrings.get(R.string.data_apkrepackengine_e4d70e, "已拉起系统安装器，请确认安装重打包的 ${target.shortName}", target.shortName)
        }
    }

    fun buildAndExport(
        target: RobloxTarget,
        packs: List<File>,
        settings: Settings,
        presets: PresetAssets,
        document: String,
        docs: Documents,
        experimentalFpsUnlock: Boolean = false,
        coexistRepack: Boolean = false
    ): String {
        val effectiveCoexist = coexistRepack || target.isCoexist
        val outputTarget = if (effectiveCoexist) target.coexistTarget else target.sourceTarget
        val staged = buildSignedSet(target, packs, settings, presets, experimentalFpsUnlock, effectiveCoexist)
        val sDir = stagedDir(outputTarget)
        val files = staged.apkFiles.map { File(sDir, it) }

        _state.update {
            it.copy(
                stage = ModRepackStage.SIGNING,
                progress = null,
                detail = AppStrings.get(R.string.data_apkrepackengine_fe98d5, "正在导出安装包到所选位置...")
            )
        }

        try {
            docs.writeStream(document) { out ->
                if (files.size == 1) {
                    files.first().inputStream().use { it.copyTo(out, 128 * 1024) }
                } else {
                    val buf = ByteArray(128 * 1024)
                    ZipOutputStream(out).use { zos ->
                        files.forEach { file ->
                            val crc = CRC32()
                            file.inputStream().use { input ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    crc.update(buf, 0, n)
                                }
                            }
                            val entry = ZipEntry(file.name).apply {
                                method = ZipEntry.STORED
                                size = file.length()
                                compressedSize = file.length()
                                this.crc = crc.value
                            }
                            zos.putNextEntry(entry)
                            file.inputStream().use { it.copyTo(zos, 128 * 1024) }
                            zos.closeEntry()
                        }
                    }
                }
            }
            val kind = if (files.size > 1) AppStrings.get(R.string.data_apkrepackengine_c78f78, ".apks 分包") else ".apk"
            inspect(target)
            return AppStrings.get(R.string.data_apkrepackengine_d40807, "已导出重打包安装包（$kind，${staged.assetCount} 项资源）", kind, staged.assetCount)
        } catch (e: Exception) {
            inspect(target)
            throw e
        }
    }

    fun clearBackup(target: RobloxTarget): String {
        val source = target.sourceTarget
        backupDir(source).deleteRecursively()
        stagedDir(source).deleteRecursively()
        stagedDir(source.coexistTarget).deleteRecursively()
        _state.value = inspect(target).copy(stage = ModRepackStage.IDLE, detail = "")
        return AppStrings.get(R.string.data_apkrepackengine_b435e2, "已清理 ${source.shortName} 的原版备份与暂存文件", source.shortName)
    }
}

package com.flowstrap.mobile.data.real

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.flowstrap.mobile.domain.bridge.RobloxUpdateBridge
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.RobloxUpdateState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.Locale
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal const val ROBLOX_UPDATE_REPO = "Yatmt/CRD-APK"
private const val ROBLOX_APK_MAX_BYTES = 450L shl 20
private val sha256Pattern = Regex("^[0-9a-fA-F]{64}$")
private val numericVersionPattern = Regex("""\d+(?:\.\d+)+""")

internal data class RobloxReleaseAsset(
    val version: String,
    val apkName: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
    val versionCode: Long?
)

internal object RobloxReleaseFeed {
    internal fun compareVersions(candidate: String, installed: String): Int {
        val cMatch = numericVersionPattern.find(candidate)?.value ?: return 0
        val iMatch = numericVersionPattern.find(installed)?.value ?: return 0
        val cParts = cMatch.split('.').map { it.toLongOrNull() ?: 0L }
        val iParts = iMatch.split('.').map { it.toLongOrNull() ?: 0L }
        val len = maxOf(cParts.size, iParts.size)
        for (idx in 0 until len) {
            val a = cParts.getOrElse(idx) { 0L }
            val b = iParts.getOrElse(idx) { 0L }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    private fun parseVersionCodeFromBody(body: String): Long? {
        val m = Regex("""Version Code:\s*`?(\d+)`?""", RegexOption.IGNORE_CASE).find(body)
        return m?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    private fun parseApkShaFromBody(body: String, apkName: String): String? {
        val m = Regex("""APK SHA256:\s*`?([0-9a-fA-F]{64})`?""", RegexOption.IGNORE_CASE).find(body)
        if (m != null) return m.groupValues[1].lowercase(Locale.ROOT)
        val generic = Regex("""${Regex.escape(apkName)}[^\n]*?([0-9a-fA-F]{64})""", RegexOption.IGNORE_CASE).find(body)
        return generic?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)
    }

    fun parseLatest(data: JsonArray): RobloxReleaseAsset? {
        var best: RobloxReleaseAsset? = null
        for (element in data) {
            val release = element.jsonObject
            if (release.string("draft") == "true" || release.string("prerelease") == "true") continue
            val tag = release.string("tag_name").trim()
            if (!numericVersionPattern.containsMatchIn(tag)) continue
            val assets = release.rows("assets")
            val apk = assets.firstOrNull { it.string("name").equals("roblox.apk", ignoreCase = true) }
                ?: assets.firstOrNull { it.string("name").endsWith(".apk", ignoreCase = true) }
                ?: continue
            val apkName = apk.string("name")
            val body = release.string("body")
            val digest = apk.string("digest").removePrefix("sha256:").trim().lowercase(Locale.ROOT)
                .takeIf { sha256Pattern.matches(it) }
                ?: parseApkShaFromBody(body, apkName)
                ?: continue
            val url = apk.string("browser_download_url")
            if (!url.startsWith("https://github.com/$ROBLOX_UPDATE_REPO/releases/download/")) continue
            val size = apk.string("size").toLongOrNull() ?: -1L
            val candidate = RobloxReleaseAsset(
                version = tag,
                apkName = apkName,
                url = url,
                sha256 = digest,
                sizeBytes = size,
                versionCode = parseVersionCodeFromBody(body)
            )
            if (best == null || compareVersions(candidate.version, best.version) > 0) {
                best = candidate
            }
        }
        return best
    }
}

internal class AndroidRobloxUpdates(
    private val context: Context,
    private val targets: AndroidTargets,
    scope: CoroutineScope
) : RobloxUpdateBridge {
    private val apiUrl = "https://api.github.com/repos/$ROBLOX_UPDATE_REPO/releases?per_page=10"
    private val gate = Mutex()
    private val _state = MutableStateFlow(RobloxUpdateState())
    override val state = _state.asStateFlow()
    private var selectedAsset: RobloxReleaseAsset? = null

    init {
        scope.launch {
            targets.selectedTarget.collect { target ->
                if (!gate.isLocked && _state.value.target != target) {
                    val installed = readInstalledGlobalVersion()
                    selectedAsset = null
                    _state.value = RobloxUpdateState(
                        target = target,
                        installedVersion = installed,
                        status = if (target.sourceTarget == RobloxTarget.VNG) {
                            AppStrings.get(R.string.data_robloxupdates_67b3b4, "仅支持国际版")
                        } else {
                            AppStrings.get(R.string.data_robloxupdates_039989, "尚未检查")
                        }
                    )
                }
            }
        }
    }

    private fun readInstalledGlobalVersion(): String? = runCatching {
        val info = context.packageManager.getPackageInfo(RobloxTarget.GLOBAL.packageName, 0)
        info.versionName
    }.getOrNull()

    private fun formatTransferStatus(stats: DownloadTransferStats): String {
        val doneMb = stats.downloadedBytes / (1024.0 * 1024.0)
        val speedText = when {
            stats.bytesPerSecond >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB/s", stats.bytesPerSecond / (1024.0 * 1024.0))
            stats.bytesPerSecond >= 1024L -> String.format(Locale.US, "%.0f KB/s", stats.bytesPerSecond / 1024.0)
            else -> AppStrings.get(R.string.data_robloxupdates_498556, "连接中...")
        }
        val sizeText = if (stats.totalBytes > 0) {
            String.format(Locale.US, "%.1f / %.1f MB", doneMb, stats.totalBytes / (1024.0 * 1024.0))
        } else {
            String.format(Locale.US, "%.1f MB", doneMb)
        }
        val mode = if (stats.threads > 1) AppStrings.get(R.string.data_robloxupdates_818c76, "${stats.threads} 线程", stats.threads) else AppStrings.get(R.string.data_robloxupdates_689073, "单线程")
        return "${stats.routeLabel}，$mode，$sizeText，$speedText"
    }

    override suspend fun check(target: RobloxTarget): RobloxUpdateState = withContext(Dispatchers.IO) {
        gate.withLock {
            val installedVersion = readInstalledGlobalVersion()
            if (target.sourceTarget == RobloxTarget.VNG) {
                selectedAsset = null
                return@withLock RobloxUpdateState(
                    target = target,
                    installedVersion = null,
                    status = AppStrings.get(R.string.data_robloxupdates_67b3b4, "仅支持国际版")
                ).also { _state.value = it }
            }

            _state.value = RobloxUpdateState(
                target = target,
                installedVersion = installedVersion,
                checking = true,
                status = AppStrings.get(R.string.data_robloxupdates_5d4de9, "正在检查更新...")
            )

            try {
                val releases = GitHub.json(apiUrl).jsonArray
                val latest = RobloxReleaseFeed.parseLatest(releases)
                    ?: error(AppStrings.get(R.string.data_robloxupdates_e863a1, "未在 $ROBLOX_UPDATE_REPO 找到可用的 Roblox APK", ROBLOX_UPDATE_REPO))
                selectedAsset = latest
                val hasUpdate = installedVersion == null ||
                    RobloxReleaseFeed.compareVersions(latest.version, installedVersion) > 0
                val statusMsg = when {
                    installedVersion == null -> AppStrings.get(R.string.data_robloxupdates_ad0454, "最新 ${latest.version}（未安装）", latest.version)
                    hasUpdate && target.isCoexist -> AppStrings.get(R.string.data_robloxupdates_8b2f7f, "发现 ${latest.version}（安装后需重打包）", latest.version)
                    hasUpdate -> AppStrings.get(R.string.data_robloxupdates_9e0cf3, "发现新版本 ${latest.version}", latest.version)
                    else -> AppStrings.get(R.string.data_robloxupdates_ff8786, "已是最新 ($installedVersion)", installedVersion)
                }
                RobloxUpdateState(
                    target = target,
                    installedVersion = installedVersion,
                    latestVersion = latest.version,
                    hasUpdate = hasUpdate,
                    status = statusMsg
                ).also { _state.value = it }
            } catch (e: CancellationException) {
                _state.value = RobloxUpdateState(target = target, installedVersion = installedVersion)
                throw e
            } catch (e: Exception) {
                val msg = e.message?.take(160) ?: AppStrings.get(R.string.data_robloxupdates_a1cf0c, "检查 Roblox 更新失败")
                RobloxUpdateState(
                    target = target,
                    installedVersion = installedVersion,
                    status = msg,
                    failure = msg
                ).also { _state.value = it }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyArchive(apk: File): Long {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            ?: error(AppStrings.get(R.string.data_robloxupdates_13947e, "下载的 Roblox APK 无效"))
        require(info.packageName == RobloxTarget.GLOBAL.packageName) {
            AppStrings.get(R.string.data_robloxupdates_6df4f8, "APK 包名不符（${info.packageName}）", info.packageName)
        }
        return PackageInfoCompat.getLongVersionCode(info)
    }

    private fun cachedApk(asset: RobloxReleaseAsset, folder: File): File? {
        val file = File(folder, "roblox-${asset.sha256}.apk")
        if (!file.isFile) return null
        return runCatching {
            check(file.length() > 0 && file.sha256() == asset.sha256)
            verifyArchive(file)
            file
        }.getOrElse {
            file.delete()
            null
        }
    }

    override suspend fun downloadAndInstall(): OpResult = operation {
        gate.withLock {
            val asset = selectedAsset ?: error(AppStrings.get(R.string.data_robloxupdates_df108b, "请先检查 Roblox 更新"))
            val folder = File(context.cacheDir, "updates").apply { mkdirs() }
            _state.update {
                it.copy(
                    downloading = true,
                    downloadProgress = 0f,
                    downloadStatus = AppStrings.get(R.string.data_robloxupdates_f91929, "正在选择最快下载节点..."),
                    failure = null
                )
            }
            var temp: File? = null
            try {
                val apk = cachedApk(asset, folder) ?: run {
                    val part = File.createTempFile("roblox-", ".part", folder)
                    temp = part
                    GitHub.download(
                        url = asset.url,
                        file = part,
                        max = ROBLOX_APK_MAX_BYTES,
                        expectedSize = asset.sizeBytes,
                        verify = {
                            _state.update { s ->
                                s.copy(downloadProgress = 0.97f, downloadStatus = AppStrings.get(R.string.data_robloxupdates_6e23f8, "正在校验 SHA-256 完整性..."))
                            }
                            check(it.sha256() == asset.sha256) { AppStrings.get(R.string.data_robloxupdates_471300, "SHA-256 校验失败，已拒绝安装") }
                        },
                        onStats = { stats ->
                            _state.update { s -> s.copy(downloadStatus = formatTransferStatus(stats)) }
                        }
                    ) { p ->
                        _state.update { s -> s.copy(downloadProgress = p * 0.95f) }
                    }
                    verifyArchive(part)
                    val dest = File(folder, "roblox-${asset.sha256}.apk")
                    if (dest.exists()) dest.delete()
                    check(part.renameTo(dest)) { AppStrings.get(R.string.data_robloxupdates_bef5d5, "无法保存 Roblox APK") }
                    temp = null
                    dest
                }

                val preferredInstaller = PreferredInstaller.resolveInstaller(context)
                if (preferredInstaller != null) {
                    val launched = runCatching {
                        val intent = PreferredInstaller.buildInstallIntent(
                            context, apk, "application/vnd.android.package-archive", preferredInstaller
                        )
                        withContext(Dispatchers.Main) { context.startActivity(intent) }
                    }.isSuccess
                    if (launched) {
                        val msg = AppStrings.get(R.string.data_robloxupdates_314aef, "已校验 Roblox ${asset.version}，已调用 ${preferredInstaller.label} 安装", asset.version, preferredInstaller.label)
                        _state.update { it.copy(status = msg) }
                        return@operation msg
                    }
                }

                val needPermission = Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()
                val intent = if (needPermission) {
                    Intent(
                        AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    )
                } else {
                    Intent(Intent.ACTION_VIEW).setDataAndType(
                        FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
                        "application/vnd.android.package-archive"
                    ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                val msg = if (needPermission) {
                    AppStrings.get(R.string.data_robloxupdates_6304dd, "已缓存 Roblox ${asset.version}；请允许安装未知应用后再次点击安装", asset.version)
                } else {
                    AppStrings.get(R.string.data_robloxupdates_cf52f7, "已校验 Roblox ${asset.version}，等待系统确认安装", asset.version)
                }
                _state.update { it.copy(status = msg) }
                msg
            } catch (e: Exception) {
                val msg = e.message?.take(160) ?: AppStrings.get(R.string.data_robloxupdates_885449, "下载 Roblox 更新失败")
                _state.update { it.copy(failure = msg, status = msg) }
                throw e
            } finally {
                temp?.delete()
                _state.update { it.copy(downloading = false, downloadStatus = null) }
            }
        }
    }
}

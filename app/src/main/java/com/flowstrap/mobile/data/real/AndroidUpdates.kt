package com.flowstrap.mobile.data.real

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.flowstrap.mobile.BuildConfig
import com.flowstrap.mobile.domain.bridge.AppUpdateBridge
import com.flowstrap.mobile.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import java.io.File
import java.util.zip.ZipFile
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private const val APK_MAX = 200L shl 20
private val hashPattern = Regex("[0-9a-fA-F]{64}")
internal data class UpdateFile(
    val version: String,
    val url: String,
    val digest: String,
    val notes: String,
    val archive: Boolean = false,
    val sizeBytes: Long = -1L
)

internal object ReleaseFeed {
    private val semver = Regex("""(?i)(?:^|[^0-9])v?(\d+)\.(\d+)\.(\d+)(?:[-.](alpha|beta|rc|daily|nightly)(?:[.-]?(\d+))?)?(?:\+daily\.(\d+)(?:\.(\d+))?)?""")
    private fun version(name: String): List<Int> {
        val m = semver.find(name)?.groupValues ?: error(AppStrings.get(R.string.data_updates_359d98, "无法比较版本 $name", name))
        return listOf(1, 2, 3).map { m[it].toInt() } + listOf(when (m[4].lowercase()) {
            "daily", "nightly" -> 0; "alpha" -> 1; "beta" -> 2; "rc" -> 3; else -> 4
        }) + listOf(5, 6, 7).map { m[it].toIntOrNull() ?: 0 }
    }
    fun newer(candidate: String, current: String): Boolean = version(candidate).zip(version(current))
        .firstOrNull { (a, b) -> a != b }?.let { it.first > it.second } ?: false

    fun release(
        data: JsonArray,
        channel: AppUpdateChannel,
        checksums: (String) -> String,
        preferredAbi: String? = null
    ): UpdateFile? {
        fun score(name: String): Int {
            val value = name.lowercase()
            var result = 0
            if ("unsigned" in value || "debug" in value) result -= 1000
            if ("universal" in value || "noarch" in value || "all" in value) result += 100
            if (preferredAbi != null && value.contains(preferredAbi.lowercase())) result += 120
            if ("arm64-v8a" in value || "arm64" in value || "aarch64" in value) result += 30
            if ("armeabi-v7a" in value || "armv7" in value) result += 10
            if ("x86_64" in value || "x64" in value) result += 25
            if ("x86" in value) result += 5
            return result
        }
        for (release in data.map { it.jsonObject }) {
            if (release.string("draft") == "true") continue
            val tag = release.string("tag_name")
            val tier = when {
                tag.contains("daily", true) || tag.contains("nightly", true) -> AppUpdateChannel.DAILY
                tag.contains("alpha", true) || release.string("prerelease") == "true" -> AppUpdateChannel.ALPHA
                else -> AppUpdateChannel.STABLE
            }
            if (tier != channel || !semver.containsMatchIn(tag)) continue
            val assets = release.rows("assets")
            val apk = assets
                .filter { it.string("name").endsWith(".apk", true) && !it.string("name").contains("unsigned", true) }
                .maxWithOrNull(compareBy<JsonObject> { score(it.string("name")) }.thenBy { it.string("name") })
                ?: continue
            val name = apk.string("name")
            var digest = apk.string("digest").removePrefix("sha256:")
            if (!hashPattern.matches(digest)) {
                val sums = assets.firstOrNull { it.string("name").lowercase() in listOf("sha256sums.txt", "sha256sums", "${name.lowercase()}.sha256") }
                    ?: error(AppStrings.get(R.string.data_updates_ff0662, "发布者未提供 APK 的 SHA-256，已拒绝下载"))
                digest = checksums(sums.string("browser_download_url")).lineSequence().map { it.trim().split(Regex("\\s+"), limit = 2) }
                    .firstOrNull { it.getOrNull(1)?.removePrefix("*") == name || (it.size == 1 && sums.string("name") == "$name.sha256") }
                    ?.first().orEmpty()
            }
            require(hashPattern.matches(digest)) { AppStrings.get(R.string.data_updates_9d5225, "缺少有效的 APK SHA-256") }
            val apkSize = apk.string("size").toLongOrNull() ?: -1L
            return UpdateFile(
                version = tag,
                url = apk.string("browser_download_url"),
                digest = digest.lowercase(),
                notes = release.string("body").take(6000),
                archive = false,
                sizeBytes = apkSize
            )
        }
        return null
    }

    fun daily(artifacts: JsonObject, successful: Set<String>, repo: String): UpdateFile? {
        for (item in artifacts.rows("artifacts")) {
            val run = item["workflow_run"] as? JsonObject ?: continue
            val name = item.string("name")
            if (item.string("expired") != "false" || run.string("id") !in successful ||
                !Regex("(?i)(android|mobile|apk)").containsMatchIn(name) || !semver.containsMatchIn(name)) continue
            val id = item.string("id").toLong()
            val digest = item.string("digest").removePrefix("sha256:")
            require(hashPattern.matches(digest)) { AppStrings.get(R.string.data_updates_cad65d, "Actions 构建缺少 SHA-256") }
            val artifactSize = item.string("size_in_bytes").toLongOrNull() ?: -1L
            return UpdateFile(
                version = name.substring(semver.find(name)!!.groups[1]!!.range.first),
                url = "https://nightly.link/$repo/actions/artifacts/$id.zip",
                digest = digest.lowercase(),
                notes = name,
                archive = true,
                sizeBytes = artifactSize
            )
        }
        return null
    }
}

internal class AndroidUpdates(private val context: Context, private val prefs: Preferences, scope: CoroutineScope) : AppUpdateBridge {
    private fun initial(channel: AppUpdateChannel) = AppUpdateState(channel, BuildConfig.VERSION_NAME,
        "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", null, false, releaseNotes = AppStrings.get(R.string.data_updates_b5f84e, "尚未检查此频道"))
    private val state = MutableStateFlow(initial(prefs.current.channel))
    override val updateState = state.asStateFlow()
    private var selected: UpdateFile? = null
    private val gate = Mutex()
    private val repo = BuildConfig.UPDATE_REPO
    private val api = "https://api.github.com/repos/$repo"
    init {
        val channels = prefs.observe { it.channel }
        scope.launch { channels.collect { gate.withLock { change(it) } } }
    }
    private fun change(channel: AppUpdateChannel) {
        if (state.value.channel != channel) {
            selected = null
            state.value = initial(channel)
        }
    }
    override suspend fun setChannel(channel: AppUpdateChannel) = gate.withLock {
        prefs.update { it.copy(channel = channel) }
        change(channel)
    }

    override suspend fun checkForUpdates(): AppUpdateState = withContext(Dispatchers.IO) {
        gate.withLock {
            val base = initial(prefs.current.channel)
            selected = null
            state.value = base.copy(checking = true)
            try {
                val release = ReleaseFeed.release(
                    GitHub.json("$api/releases?per_page=50").jsonArray,
                    base.channel,
                    { GitHub.text(it, 256 * 1024L) },
                    Build.SUPPORTED_ABIS.firstOrNull()
                )
                val item = release ?: if (base.channel == AppUpdateChannel.DAILY) {
                    val runs = GitHub.json("$api/actions/runs?status=success&branch=main&per_page=50").jsonObject
                        .rows("workflow_runs").filter { it.string("event") in setOf("push", "schedule", "workflow_dispatch") }.map { it.string("id") }.toSet()
                    ReleaseFeed.daily(GitHub.json("$api/actions/artifacts?per_page=100").jsonObject, runs, repo)
                } else null
                checkNotNull(item) { AppStrings.get(R.string.data_updates_345e58, "${base.channel.label} 频道暂无可用的 Android 构建", base.channel.label) }
                selected = item
                state.value = base.copy(latestVersion = item.version, hasUpdate = ReleaseFeed.newer(item.version, BuildConfig.VERSION_NAME),
                    releaseNotes = item.notes.ifBlank { AppStrings.get(R.string.data_updates_fdf14d, "发布者未填写说明") })
            } catch (e: CancellationException) { state.value = base; throw e }
            catch (e: Exception) {
                val message = e.message?.take(160) ?: AppStrings.get(R.string.data_updates_9e9358, "更新检查失败")
                state.value = base.copy(failure = message, releaseNotes = message)
            }
            state.value
        }
    }

    @Suppress("DEPRECATION")
    private fun verify(apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: error(AppStrings.get(R.string.data_updates_812c88, "无效的 APK"))
        val installed = pm.getPackageInfo(context.packageName, flags)
        fun signers(p: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners?.toSet() else p.signatures?.toSet()
        require(info.packageName == context.packageName && !signers(info).isNullOrEmpty() && signers(info) == signers(installed)) { AppStrings.get(R.string.data_updates_1b46f1, "APK 包名或签名不匹配") }
        val candidateCode = PackageInfoCompat.getLongVersionCode(info)
        val installedCode = PackageInfoCompat.getLongVersionCode(installed)
        require(candidateCode > installedCode) {
            AppStrings.get(R.string.data_updates_31d5d3, "更新包版本号（$candidateCode）未高于当前版本（$installedCode），无法覆盖安装", candidateCode, installedCode)
        }
    }

    private fun cachedApk(item: UpdateFile, folder: File): File? {
        val candidate = File(folder, "flowstrap-${item.digest}.apk")
        if (!candidate.isFile) return null
        val receipt = File(folder, "flowstrap-${item.digest}.apk.sha256")
        val expectedApkDigest = if (item.archive) {
            runCatching { receipt.takeIf { it.isFile }?.readText()?.trim().orEmpty() }.getOrDefault("")
        } else {
            item.digest
        }
        return runCatching {
            check(candidate.length() > 0 && hashPattern.matches(expectedApkDigest) && candidate.sha256() == expectedApkDigest)
            verify(candidate)
            candidate
        }.getOrElse {
            candidate.delete()
            receipt.delete()
            null
        }
    }

    private fun formatTransferStatus(stats: DownloadTransferStats): String {
        val doneMb = stats.downloadedBytes / (1024.0 * 1024.0)
        val speedText = if (stats.bytesPerSecond >= 1024L * 1024L) {
            String.format("%.1f MB/s", stats.bytesPerSecond / (1024.0 * 1024.0))
        } else if (stats.bytesPerSecond >= 1024L) {
            String.format("%.0f KB/s", stats.bytesPerSecond / 1024.0)
        } else {
            AppStrings.get(R.string.data_robloxupdates_498556, "连接中...")
        }
        val sizeText = if (stats.totalBytes > 0) {
            String.format("%.1f / %.1f MB", doneMb, stats.totalBytes / (1024.0 * 1024.0))
        } else {
            String.format("%.1f MB", doneMb)
        }
        val mode = if (stats.threads > 1) AppStrings.get(R.string.data_robloxupdates_818c76, "${stats.threads} 线程", stats.threads) else AppStrings.get(R.string.data_robloxupdates_689073, "单线程")
        return "${stats.routeLabel}，$mode，$sizeText，$speedText"
    }

    override suspend fun downloadAndInstallUpdate() = operation {
        gate.withLock {
            val item = selected?.takeIf { state.value.hasUpdate } ?: error(AppStrings.get(R.string.data_updates_ad1e70, "请先检查更新"))
            val folder = File(context.cacheDir, "updates").apply { mkdirs() }
            state.update { it.copy(downloading = true, downloadProgress = 0f, downloadStatus = AppStrings.get(R.string.data_robloxupdates_f91929, "正在选择最快下载节点...")) }
            var downloaded: File? = null
            try {
                val apk = cachedApk(item, folder) ?: run {
                    val archive = File.createTempFile("download", ".part", folder)
                    val staged = File.createTempFile("candidate", ".apk", folder)
                    downloaded = archive
                    try {
                        GitHub.download(
                            url = item.url,
                            file = archive,
                            max = APK_MAX,
                            expectedSize = item.sizeBytes,
                            verify = {
                                state.update { s -> s.copy(downloadProgress = 0.96f, downloadStatus = AppStrings.get(R.string.data_robloxupdates_6e23f8, "正在校验 SHA-256 完整性...")) }
                                check(it.sha256() == item.digest) { AppStrings.get(R.string.data_updates_e7da8b, "SHA-256 不匹配，已拒绝安装") }
                            },
                            onStats = { stats ->
                                state.update { s -> s.copy(downloadStatus = formatTransferStatus(stats)) }
                            }
                        ) { progress ->
                            state.update { it.copy(downloadProgress = progress * 0.95f) }
                        }
                        if (item.archive) {
                            state.update { it.copy(downloadProgress = 0.98f, downloadStatus = AppStrings.get(R.string.data_updates_9ee828, "正在解压并校验 APK 签名...")) }
                            ZipFile(archive).use { zip ->
                                val entry = zip.entries().asSequence().singleOrNull {
                                    !it.isDirectory && it.name.endsWith(".apk", true)
                                } ?: error(AppStrings.get(R.string.data_updates_a21933, "构建压缩包必须只包含一个 APK"))
                                zip.getInputStream(entry).use { input ->
                                    staged.outputStream().use { output -> input.copyLimited(output, APK_MAX) }
                                }
                            }
                        } else {
                            check(archive.renameTo(staged)) { AppStrings.get(R.string.data_updates_4019c2, "无法暂存 APK") }
                            downloaded = null
                        }
                        verify(staged)
                        val cached = File(folder, "flowstrap-${item.digest}.apk")
                        val receipt = File(folder, "flowstrap-${item.digest}.apk.sha256")
                        if (cached.exists()) cached.delete()
                        check(staged.renameTo(cached)) { AppStrings.get(R.string.data_updates_dce2fd, "无法保存已校验的 APK") }
                        if (item.archive) {
                            receipt.writeText(cached.sha256())
                        }
                        cached
                    } finally {
                        archive.delete()
                        staged.delete()
                        downloaded = null
                    }
                }
                check(apk.isFile) { AppStrings.get(R.string.data_updates_3352bc, "更新包不存在") }
                val preferredInstaller = PreferredInstaller.resolveInstaller(context)
                if (preferredInstaller != null) {
                    val launched = runCatching {
                        val intent = PreferredInstaller.buildInstallIntent(
                            context, apk, "application/vnd.android.package-archive", preferredInstaller
                        )
                        withContext(Dispatchers.Main) { context.startActivity(intent) }
                    }.isSuccess
                    if (launched) {
                        return@operation AppStrings.get(R.string.data_updates_8c6746, "已校验更新包，已调用 ${preferredInstaller.label} 安装", preferredInstaller.label)
                    }
                }
                val permission = Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()
                val intent = if (permission) {
                    Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                } else Intent(Intent.ACTION_VIEW).setDataAndType(
                    FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
                    "application/vnd.android.package-archive"
                ).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                withContext(Dispatchers.Main) { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                if (permission) AppStrings.get(R.string.data_updates_fc097f, "已缓存并校验更新包；请允许此来源安装应用后再次点击安装") else AppStrings.get(R.string.data_updates_23080c, "已校验完整性、签名和版本，等待系统确认安装")
            } finally {
                downloaded?.delete()
                state.update { it.copy(downloading = false, downloadStatus = null) }
            }
        }
    }

}

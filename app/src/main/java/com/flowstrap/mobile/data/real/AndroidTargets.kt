package com.flowstrap.mobile.data.real

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.flowstrap.mobile.domain.bridge.OverlayBridge
import com.flowstrap.mobile.domain.bridge.RobloxTargetBridge
import com.flowstrap.mobile.domain.model.*
import com.flowstrap.mobile.domain.parsePlaceId
import com.flowstrap.mobile.domain.parseRobloxDeepLink
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipFile

internal class LaunchJournal {
    val entries = MutableStateFlow<List<LaunchLogEntry>>(emptyList())
    fun log(message: String, level: String = "INFO") {
        val entry = LaunchLogEntry(SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()), level, message)
        entries.update { (it + entry).takeLast(100) }
    }
}

internal class AndroidTargets(
    private val context: Context,
    private val prefs: Preferences,
    private val journal: LaunchJournal,
    private val overlay: OverlayBridge? = null
) : RobloxTargetBridge {
    private val pm = context.packageManager
    private val apps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    override val installedApps = apps.asStateFlow()
    override val selectedTarget = prefs.observe { it.target }
    override val recentExperiences = prefs.observe { it.recent }
    override val launchLogs = journal.entries.asStateFlow()

    private fun abi(info: ApplicationInfo): String {
        val dir = info.nativeLibraryDir?.let { File(it).name }
        mapOf("arm64" to "arm64-v8a", "arm" to "armeabi-v7a", "x86" to "x86", "x86_64" to "x86_64")[dir]?.let { return it }
        val paths = info.splitSourceDirs.orEmpty().toList() + info.sourceDir
        return Build.SUPPORTED_ABIS.firstOrNull { abi -> paths.any { path ->
            path.endsWith(".${abi.replace('-', '_')}.apk") || runCatching {
                ZipFile(path).use { zip -> zip.entries().asSequence().any { it.name.startsWith("lib/$abi/") } }
            }.getOrDefault(false)
        } } ?: "未知"
    }

    override suspend fun refreshInstalledApps() = withContext(Dispatchers.IO) {
        RobloxTarget.entries.map { target ->
            try {
                val p = pm.getPackageInfo(target.packageName, 0)
                InstalledAppInfo(target, true, p.versionName, PackageInfoCompat.getLongVersionCode(p), p.applicationInfo?.let(::abi) ?: "未知")
            } catch (_: PackageManager.NameNotFoundException) {
                InstalledAppInfo(target, false, null, null)
            }
        }.also { apps.value = it }
    }

    override suspend fun selectTarget(target: RobloxTarget) = prefs.update { it.copy(target = target) }

    override suspend fun launchRoblox(placeIdOrUrl: String?): LaunchResult {
        val target = selectedTarget.value
        journal.log("检查 ${target.packageName}")
        val result = operation {
            val rawInput = placeIdOrUrl?.trim()?.takeIf { it.isNotEmpty() }
            val place = rawInput?.let(::parsePlaceId)
            val deepLink = if (rawInput != null && place == null) {
                requireNotNull(parseRobloxDeepLink(rawInput)) { "请输入有效的 Place ID、体验链接或 roblox:// 深链" }
            } else null
            val info = refreshInstalledApps().first { it.target == target }
            check(info.installed) { "未安装${target.displayName}" }
            journal.log("${target.shortName} ${info.versionName} · ${info.abi}")
            val intent = when {
                place != null -> Intent(Intent.ACTION_VIEW, Uri.parse("roblox://experiences/start?placeId=$place")).setPackage(target.packageName)
                deepLink != null -> Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).setPackage(target.packageName)
                else -> pm.getLaunchIntentForPackage(target.packageName)
            }
            requireNotNull(intent) { "此客户端没有可用的启动入口" }
            journal.log(when {
                place != null -> "请求体验 $place"
                deepLink != null -> "请求应用内深链 $deepLink"
                else -> "请求主界面"
            })
            withContext(Dispatchers.Main) { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            overlay?.let { ovBridge ->
                val ov = ovBridge.config.value
                if (ov.enabled && ov.autoStartWithRoblox && !ovBridge.runtimeState.value.running && ovBridge.refreshPermission()) {
                    runCatching { ovBridge.startOverlay() }
                }
            }
            if (place != null) {
                prefs.update { settings ->
                    val old = settings.recent.find { it.placeId == place }
                    val item = RecentExperience(place, old?.title ?: "体验 $place", target.shortName,
                        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date()), old?.pinned == true)
                    val recent = listOf(item) + settings.recent.filterNot { it.placeId == place }
                    settings.copy(recent = recent.sortedByDescending { it.pinned }.take(50))
                }
            }
            "已向 ${target.displayName} 发送启动请求"
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return LaunchResult(result.success, result.message, launchLogs.value)
    }

    override suspend fun togglePinExperience(placeId: String) = prefs.update { s ->
        s.copy(recent = s.recent.map { if (it.placeId == placeId) it.copy(pinned = !it.pinned) else it })
    }
    override suspend fun clearRecentExperiences() = prefs.update { s -> s.copy(recent = s.recent.filter { it.pinned }) }
}

package com.flowstrap.mobile.data.real

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.view.Display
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
    private val overlay: OverlayBridge? = null,
    private val helper: AndroidHelper? = null,
    private val scope: CoroutineScope? = null
) : RobloxTargetBridge {
    private val pm = context.packageManager
    private val apps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    @Volatile private var boostJob: Job? = null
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
            journal.log("${target.shortName} ${info.versionName} (${info.abi})")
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
            scheduleHyperOsRefreshBoost(target)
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

    private fun resolveDesiredDisplayHz(fpsCap: Int): Int {
        val requested = if (fpsCap == EngineConfig.UNLIMITED_FPS || fpsCap <= 0) 240 else fpsCap
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val rates = if (Build.VERSION.SDK_INT >= 23 && display != null) {
            display.supportedModes.map { it.refreshRate }.filter { it >= 59f }.distinct().sorted()
        } else emptyList()
        val picked = if (rates.isNotEmpty()) {
            rates.firstOrNull { it >= requested - 0.5f } ?: rates.last()
        } else {
            requested.toFloat()
        }
        return kotlin.math.round(picked).toInt().coerceIn(60, 240)
    }

    internal fun syncHyperOsRefreshGuard(target: RobloxTarget = selectedTarget.value) {
        val activeHelper = helper ?: return
        val activeScope = scope ?: return
        if (activeHelper.status.value.mode == PrivilegeMode.NONE) return
        val engine = prefs.current.engine
        val highFpsEnabled = engine.fpsCap > 60 ||
            engine.fpsCap == EngineConfig.UNLIMITED_FPS ||
            engine.unlockAndroid60HzCap
        val desiredHz = if (highFpsEnabled) resolveDesiredDisplayHz(engine.fpsCap) else 0
        boostJob?.cancel()
        boostJob = activeScope.launch(Dispatchers.IO) {
            val res = activeHelper.boostDisplayRefreshRate(target, desiredHz).trim()
            when {
                desiredHz == 0 -> Unit
                res.startsWith("miui:") ->
                    journal.log("已启用 HyperOS 高刷守护（${res.removePrefix("miui:")}Hz）")
                res.startsWith("ok:") ->
                    journal.log("已启用 HyperOS 高刷守护（当前 ${res.removePrefix("ok:")}Hz）")
                res == "skip:bg" || res == "skip:dead" ->
                    journal.log("已启用 HyperOS 高刷守护（目标 ${desiredHz}Hz，等待 Roblox 前台运行）")
            }
        }
    }

    private fun scheduleHyperOsRefreshBoost(target: RobloxTarget) {
        val activeHelper = helper ?: return
        val activeScope = scope ?: return
        if (activeHelper.status.value.mode == PrivilegeMode.NONE) return
        val engine = prefs.current.engine
        if (engine.fpsCap <= 60 && engine.fpsCap != EngineConfig.UNLIMITED_FPS && !engine.unlockAndroid60HzCap) return
        val desiredHz = resolveDesiredDisplayHz(engine.fpsCap)
        boostJob?.cancel()
        boostJob = activeScope.launch(Dispatchers.IO) {
            delay(1200L)
            val res = activeHelper.boostDisplayRefreshRate(target, desiredHz).trim()
            when {
                res.startsWith("miui:") ->
                    journal.log("已启用 HyperOS 高刷守护（${res.removePrefix("miui:")}Hz）")
                res.startsWith("ok:") ->
                    journal.log("已启用 HyperOS 高刷守护（当前 ${res.removePrefix("ok:")}Hz）")
                res == "skip:bg" || res == "skip:dead" ->
                    journal.log("已启用 HyperOS 高刷守护（目标 ${desiredHz}Hz，等待 Roblox 前台运行）")
            }
        }
    }

    override suspend fun togglePinExperience(placeId: String) = prefs.update { s ->
        s.copy(recent = s.recent.map { if (it.placeId == placeId) it.copy(pinned = !it.pinned) else it })
    }
    override suspend fun clearRecentExperiences() = prefs.update { s -> s.copy(recent = s.recent.filter { it.pinned }) }
}

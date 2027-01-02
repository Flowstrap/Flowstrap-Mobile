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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal object RobloxExperienceLookup {
    private val ALLOWED_HOSTS = setOf(
        "apis.roblox.com",
        "develop.roblox.com",
        "games.roblox.com",
        "economy.roblox.com"
    )
    private const val MAX_BYTES = 256 * 1024
    private const val TIMEOUT_MS = 5000
    private val cache = ConcurrentHashMap<String, String>()
    private val json = Json { ignoreUnknownKeys = true }

    private fun cleanTitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().filter { !it.isISOControl() }.take(96)
        return cleaned.takeIf { it.isNotEmpty() }
    }

    internal fun parseUniverseId(body: String): Long? = runCatching {
        json.parseToJsonElement(body).jsonObject["universeId"]?.jsonPrimitive?.longOrNull?.takeIf { it > 0L }
    }.getOrNull()

    internal fun parseUniverseTitle(body: String, expectedId: Long): String? = runCatching {
        val obj = json.parseToJsonElement(body).jsonObject
        if (obj["id"]?.jsonPrimitive?.longOrNull != expectedId) return null
        cleanTitle(obj["name"]?.jsonPrimitive?.content)
    }.getOrNull()

    internal fun parseGamesTitle(body: String, expectedId: Long): String? = runCatching {
        val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return null
        val item = data.firstOrNull { it.jsonObject["id"]?.jsonPrimitive?.longOrNull == expectedId }?.jsonObject
            ?: return null
        cleanTitle(item["name"]?.jsonPrimitive?.content)
    }.getOrNull()

    internal fun parseAssetTitle(body: String, expectedPlaceId: Long): String? = runCatching {
        val obj = json.parseToJsonElement(body).jsonObject
        if (obj["AssetId"]?.jsonPrimitive?.longOrNull != expectedPlaceId) return null
        if (obj["AssetTypeId"]?.jsonPrimitive?.longOrNull != 9L) return null
        cleanTitle(obj["Name"]?.jsonPrimitive?.content)
    }.getOrNull()

    private fun getJson(urlString: String): String? {
        val url = runCatching { URL(urlString) }.getOrNull() ?: return null
        if (url.protocol != "https" || url.host.lowercase(Locale.ROOT) !in ALLOWED_HOSTS || url.userInfo != null || url.port != -1) {
            return null
        }
        return runCatching {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Flowstrap-Mobile/0.1")
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (out.size() + n > MAX_BYTES) return@runCatching null
                        out.write(buf, 0, n)
                    }
                    out.toString(Charsets.UTF_8.name())
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    suspend fun resolveTitle(placeId: String): String? = withContext(Dispatchers.IO) {
        val placeLong = placeId.toLongOrNull()?.takeIf { it > 0L } ?: return@withContext null
        cache[placeId]?.let { return@withContext it }

        val universeId = getJson("https://apis.roblox.com/universes/v1/places/$placeLong/universe")
            ?.let(::parseUniverseId)
        val title = (if (universeId != null) {
            getJson("https://develop.roblox.com/v1/universes/$universeId")
                ?.let { parseUniverseTitle(it, universeId) }
                ?: getJson("https://games.roblox.com/v1/games?universeIds=$universeId")
                    ?.let { parseGamesTitle(it, universeId) }
        } else null) ?: getJson("https://economy.roblox.com/v2/assets/$placeLong/details")
            ?.let { parseAssetTitle(it, placeLong) }

        if (!title.isNullOrBlank()) {
            cache[placeId] = title
        }
        title
    }
}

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
        } } ?: AppStrings.get(R.string.data_targets_d9c32a, "未知")
    }

    override suspend fun refreshInstalledApps() = withContext(Dispatchers.IO) {
        RobloxTarget.entries.map { target ->
            try {
                val p = pm.getPackageInfo(target.packageName, 0)
                InstalledAppInfo(target, true, p.versionName, PackageInfoCompat.getLongVersionCode(p), p.applicationInfo?.let(::abi) ?: AppStrings.get(R.string.data_targets_d9c32a, "未知"))
            } catch (_: PackageManager.NameNotFoundException) {
                InstalledAppInfo(target, false, null, null)
            }
        }.also { apps.value = it }.also {
            scope?.launch(Dispatchers.IO) { runCatching { syncRecentFromLogs() } }
        }
    }

    private fun formatPlayedTime(timestampMs: Long): String {
        val date = if (timestampMs > 0L) Date(timestampMs) else Date()
        return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(date)
    }

    private fun resolveMissingTitlesAsync(placeIds: List<String>) {
        val activeScope = scope ?: return
        val targets = placeIds.distinct().take(12)
        if (targets.isEmpty()) return
        activeScope.launch(Dispatchers.IO) {
            val resolved = mutableMapOf<String, String>()
            for (placeId in targets) {
                val title = RobloxExperienceLookup.resolveTitle(placeId)
                if (!title.isNullOrBlank()) {
                    resolved[placeId] = title
                }
            }
            if (resolved.isNotEmpty()) {
                prefs.update { settings ->
                    settings.copy(recent = settings.recent.map { item ->
                        val nextTitle = resolved[item.placeId]
                        if (nextTitle != null && item.title == AppStrings.get(R.string.data_targets_099c3e, "体验 ${item.placeId}", item.placeId)) {
                            item.copy(title = nextTitle)
                        } else item
                    })
                }
            }
        }
    }

    internal suspend fun syncRecentFromLogs(target: RobloxTarget = selectedTarget.value) {
        val activeHelper = helper ?: return
        if (!activeHelper.status.value.canPatchAppData) return
        val events = activeHelper.readRecentPlaces(target)
        if (events.isEmpty()) return
        val unresolved = mutableListOf<String>()
        prefs.update { settings ->
            val byId = settings.recent.associateBy { it.placeId }.toMutableMap()
            val merged = mutableListOf<RecentExperience>()
            val seen = mutableSetOf<String>()
            for (ev in events) {
                if (!seen.add(ev.placeId)) continue
                val existing = byId.remove(ev.placeId)
                val title = existing?.title?.takeIf { it.isNotBlank() } ?: AppStrings.get(R.string.data_targets_099c3e, "体验 ${ev.placeId}", ev.placeId)
                if (title == AppStrings.get(R.string.data_targets_099c3e, "体验 ${ev.placeId}", ev.placeId)) unresolved += ev.placeId
                merged += RecentExperience(
                    placeId = ev.placeId,
                    title = title,
                    subtitle = target.shortName,
                    lastPlayed = if (ev.timestampMs > 0L) formatPlayedTime(ev.timestampMs) else existing?.lastPlayed ?: formatPlayedTime(0L),
                    pinned = existing?.pinned == true
                )
            }
            for (rest in settings.recent) {
                if (rest.placeId in byId) {
                    if (rest.title == AppStrings.get(R.string.data_targets_099c3e, "体验 ${rest.placeId}", rest.placeId)) unresolved += rest.placeId
                    merged += rest
                }
            }
            settings.copy(recent = merged.sortedByDescending { it.pinned }.take(50))
        }
        resolveMissingTitlesAsync(unresolved)
    }

    private fun resolveLaunchIntent(target: RobloxTarget, place: String?, deepLink: String?): Intent? {
        if (place != null) {
            val candidates = listOf(
                "roblox://experiences/start?placeId=$place",
                "roblox://placeId=$place",
                "https://www.roblox.com/games/start?placeId=$place"
            )
            for (uri in candidates) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(target.packageName)
                if (intent.resolveActivity(pm) != null) return intent
            }
            return Intent(Intent.ACTION_VIEW, Uri.parse(candidates.first())).setPackage(target.packageName)
        }
        if (deepLink != null) {
            return Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).setPackage(target.packageName)
        }
        return pm.getLaunchIntentForPackage(target.packageName)
    }

    override suspend fun selectTarget(target: RobloxTarget) = prefs.update { it.copy(target = target) }

    override suspend fun launchRoblox(placeIdOrUrl: String?): LaunchResult {
        val target = selectedTarget.value
        journal.log(AppStrings.get(R.string.data_targets_861405, "检查 ${target.packageName}", target.packageName))
        val result = operation {
            val rawInput = placeIdOrUrl?.trim()?.takeIf { it.isNotEmpty() }
            val place = rawInput?.let(::parsePlaceId)
            val deepLink = if (rawInput != null && place == null) {
                requireNotNull(parseRobloxDeepLink(rawInput)) { AppStrings.get(R.string.data_targets_38916c, "请输入有效的 Place ID、体验链接或 roblox:// 深链") }
            } else null
            val info = refreshInstalledApps().first { it.target == target }
            check(info.installed) { AppStrings.get(R.string.data_targets_8a7bb4, "未安装${target.displayName}", target.displayName) }
            journal.log("${target.shortName} ${info.versionName} (${info.abi})")
            val intent = resolveLaunchIntent(target, place, deepLink)
            requireNotNull(intent) { AppStrings.get(R.string.data_targets_23f6ae, "此客户端没有可用的启动入口") }
            journal.log(when {
                place != null -> AppStrings.get(R.string.data_targets_f1efc2, "请求体验 $place", place)
                deepLink != null -> AppStrings.get(R.string.data_targets_ece3bb, "请求应用内深链 $deepLink", deepLink)
                else -> AppStrings.get(R.string.data_targets_e8898b, "请求主界面")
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
                var needsLookup = false
                prefs.update { settings ->
                    val old = settings.recent.find { it.placeId == place }
                    val title = old?.title ?: AppStrings.get(R.string.data_targets_099c3e, "体验 $place", place)
                    needsLookup = title == AppStrings.get(R.string.data_targets_099c3e, "体验 $place", place)
                    val item = RecentExperience(place, title, target.shortName,
                        formatPlayedTime(0L), old?.pinned == true)
                    val recent = listOf(item) + settings.recent.filterNot { it.placeId == place }
                    settings.copy(recent = recent.sortedByDescending { it.pinned }.take(50))
                }
                if (needsLookup) {
                    resolveMissingTitlesAsync(listOf(place))
                }
            }
            AppStrings.get(R.string.data_targets_46b10d, "已向 ${target.displayName} 发送启动请求", target.displayName)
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
                    journal.log(AppStrings.get(R.string.data_targets_3518b9, "已启用 HyperOS 高刷守护（${res.removePrefix("miui:")}Hz）", res.removePrefix("miui:")))
                res.startsWith("vivo:") ->
                    journal.log(AppStrings.get(R.string.data_targets_73e132, "已启用 OriginOS 高刷守护（${res.removePrefix("vivo:")}Hz）", res.removePrefix("vivo:")))
                res.startsWith("nubia:") ->
                    journal.log(AppStrings.get(R.string.data_targets_nubia_guard, "已启用红魔高刷守护（${res.removePrefix("nubia:")}Hz）", res.removePrefix("nubia:")))
                res.startsWith("ok:") ->
                    journal.log(AppStrings.get(R.string.data_targets_d1e261, "已启用系统高刷守护（当前 ${res.removePrefix("ok:")}Hz）", res.removePrefix("ok:")))
                res == "skip:bg" || res == "skip:dead" ->
                    journal.log(AppStrings.get(R.string.data_targets_e42c4b, "已启用系统高刷守护（目标 ${desiredHz}Hz，等待 Roblox 前台运行）", desiredHz))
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
                    journal.log(AppStrings.get(R.string.data_targets_3518b9, "已启用 HyperOS 高刷守护（${res.removePrefix("miui:")}Hz）", res.removePrefix("miui:")))
                res.startsWith("vivo:") ->
                    journal.log(AppStrings.get(R.string.data_targets_73e132, "已启用 OriginOS 高刷守护（${res.removePrefix("vivo:")}Hz）", res.removePrefix("vivo:")))
                res.startsWith("nubia:") ->
                    journal.log(AppStrings.get(R.string.data_targets_nubia_guard, "已启用红魔高刷守护（${res.removePrefix("nubia:")}Hz）", res.removePrefix("nubia:")))
                res.startsWith("ok:") ->
                    journal.log(AppStrings.get(R.string.data_targets_d1e261, "已启用系统高刷守护（当前 ${res.removePrefix("ok:")}Hz）", res.removePrefix("ok:")))
                res == "skip:bg" || res == "skip:dead" ->
                    journal.log(AppStrings.get(R.string.data_targets_e42c4b, "已启用系统高刷守护（目标 ${desiredHz}Hz，等待 Roblox 前台运行）", desiredHz))
            }
        }
    }

    override suspend fun togglePinExperience(placeId: String) = prefs.update { s ->
        val updated = s.recent.map { if (it.placeId == placeId) it.copy(pinned = !it.pinned) else it }
        s.copy(recent = updated.sortedByDescending { it.pinned })
    }
    override suspend fun clearRecentExperiences() = prefs.update { s -> s.copy(recent = s.recent.filter { it.pinned }) }
}

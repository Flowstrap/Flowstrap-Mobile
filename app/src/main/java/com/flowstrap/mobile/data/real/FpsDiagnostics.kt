package com.flowstrap.mobile.data.real

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.core.content.pm.PackageInfoCompat
import com.flowstrap.mobile.BuildConfig
import com.flowstrap.mobile.domain.bridge.FpsDiagnosticsBridge
import com.flowstrap.mobile.domain.bridge.ModRepository
import com.flowstrap.mobile.domain.model.FpsDiagnosticState
import com.flowstrap.mobile.domain.model.LaunchLogEntry
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.formatFpsCapLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal const val ACTION_FPS_DIAG = "com.flowstrap.mobile.ACTION_FPS_DIAG"
private const val HOOK_LOG_FILE = "fps-diag-hook.log"
private const val MAX_HOOK_EVENTS = 120
private const val MAX_DISPLAY_EVENTS = 60
private const val MAX_PRIVILEGED_SNAPSHOTS = 4

internal fun sanitizeDiagField(raw: String?, maxLen: Int): String {
    if (raw.isNullOrBlank()) return ""
    val cleaned = buildString(raw.length.coerceAtMost(maxLen)) {
        for (ch in raw) {
            if (length >= maxLen) break
            when {
                ch == '\n' || ch == '\r' || ch == '\t' -> append(' ')
                ch.isISOControl() -> Unit
                else -> append(ch)
            }
        }
    }
    return cleaned.trim()
}

internal fun formatHookDiagLine(timestamp: String, pkg: String, event: String, detail: String): String =
    "$timestamp [$pkg] $event: $detail"

internal data class FpsDiagnosticReportInput(
    val generatedAt: String,
    val flowstrapVersion: String,
    val flowstrapVersionCode: Int,
    val manufacturer: String,
    val brand: String,
    val model: String,
    val device: String,
    val androidRelease: String,
    val androidSdk: Int,
    val buildDisplay: String,
    val targetPackage: String,
    val targetVersion: String,
    val targetInstaller: String,
    val targetCategory: String,
    val privilegeMode: String,
    val engineFpsCap: Int,
    val unlock60HzCap: Boolean,
    val experimentalRepackFps: Boolean,
    val usesFlowstrapSignature: Boolean,
    val bakedFpsCap: Int?,
    val displaySummary: String,
    val displayTimeline: List<String>,
    val hookEvents: List<String>,
    val privilegedSnapshots: List<Pair<String, String>>,
    val launcherLogs: List<LaunchLogEntry>
)

internal fun formatFpsDiagnosticReport(input: FpsDiagnosticReportInput): String = buildString {
    appendLine("=== Flowstrap Mobile FPS Diagnostic Report ===")
    appendLine("generated_at=${input.generatedAt}")
    appendLine()
    appendLine("[Device & App]")
    appendLine("flowstrap=${input.flowstrapVersion} (code=${input.flowstrapVersionCode})")
    appendLine("device=${input.manufacturer} / ${input.brand} / ${input.model} (${input.device})")
    appendLine("android=${input.androidRelease} (SDK ${input.androidSdk})")
    appendLine("build_display=${input.buildDisplay}")
    appendLine()
    appendLine("[Roblox & Config]")
    appendLine("target=${input.targetPackage} version=${input.targetVersion}")
    appendLine("installer=${input.targetInstaller} category=${input.targetCategory}")
    appendLine("privilege=${input.privilegeMode}")
    appendLine("engine_fps_cap=${input.engineFpsCap} (${formatFpsCapLabel(input.engineFpsCap)}) unlock_60hz=${input.unlock60HzCap}")
    appendLine(
        "repack_signature=${input.usesFlowstrapSignature} exp_fps_unlock=${input.experimentalRepackFps} " +
            "baked_fps_cap=${input.bakedFpsCap?.let { "$it (${formatFpsCapLabel(it)})" } ?: "none"}"
    )
    appendLine()
    appendLine("[DisplayManager]")
    appendLine(input.displaySummary.ifBlank { "(unavailable)" })
    if (input.displayTimeline.isNotEmpty()) {
        appendLine("timeline:")
        input.displayTimeline.forEach { appendLine("  $it") }
    }
    appendLine()
    appendLine("[In-Roblox FpsCapProvider Events (${input.hookEvents.size})]")
    if (input.hookEvents.isEmpty()) {
        appendLine("(none received yet; if using repack FPS unlock, launch repacked Roblox after starting monitor)")
    } else {
        input.hookEvents.forEach { appendLine(it) }
    }
    appendLine()
    appendLine("[Privileged Snapshots (${input.privilegedSnapshots.size})]")
    if (input.privilegedSnapshots.isEmpty()) {
        appendLine("(no Shizuku/ADB/Root snapshot captured; connect Shizuku or ADB for dumpsys display/rms/SurfaceFlinger/logcat)")
    } else {
        input.privilegedSnapshots.forEach { (stamp, body) ->
            appendLine("--- snapshot @ $stamp ---")
            appendLine(body.trim())
        }
    }
    appendLine()
    appendLine("[Recent Launcher Logs]")
    val tailLogs = input.launcherLogs.takeLast(25)
    if (tailLogs.isEmpty()) {
        appendLine("(empty)")
    } else {
        tailLogs.forEach { appendLine("${it.timestamp} [${it.level}] ${it.message}") }
    }
}

internal object FpsDiagStore {
    private val lock = Any()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val events = ArrayDeque<String>(MAX_HOOK_EVENTS)
    @Volatile private var loadedFromDisk = false

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    private fun logFile(context: Context): File = File(context.applicationContext.filesDir, HOOK_LOG_FILE)

    fun loadIfNeeded(context: Context): List<String> = synchronized(lock) {
        if (!loadedFromDisk) {
            loadedFromDisk = true
            val file = logFile(context)
            if (file.isFile) {
                runCatching {
                    file.readLines(Charsets.UTF_8)
                        .filter { it.isNotBlank() }
                        .takeLast(MAX_HOOK_EVENTS)
                        .forEach { events.addLast(it) }
                }
            }
        }
        events.toList()
    }

    fun append(context: Context, line: String) {
        synchronized(lock) {
            if (!loadedFromDisk) loadIfNeeded(context)
            if (events.size >= MAX_HOOK_EVENTS) events.removeFirst()
            events.addLast(line)
            runCatching {
                logFile(context).writeText(events.joinToString("\n"), Charsets.UTF_8)
            }
        }
        listeners.forEach { runCatching { it() } }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            loadedFromDisk = true
            events.clear()
            runCatching { logFile(context).delete() }
        }
        listeners.forEach { runCatching { it() } }
    }

    fun snapshot(context: Context): List<String> = synchronized(lock) {
        if (!loadedFromDisk) loadIfNeeded(context)
        events.toList()
    }
}

/**
 * Receives non-sensitive FPS & display-mode telemetry broadcasts from [com.flowstrap.fpshook.FpsCapProvider]
 * inside repacked Roblox clients. Strictly allowlists Roblox packages and sanitizes all fields.
 */
class FpsDiagReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FPS_DIAG) return
        val pkg = sanitizeDiagField(intent.getStringExtra("pkg"), 64)
        if (RobloxTarget.entries.none { it.packageName == pkg }) return
        if (Build.VERSION.SDK_INT >= 34) {
            val sender = sentFromPackage
            if (!sender.isNullOrBlank() && sender != pkg) return
        }
        val event = sanitizeDiagField(intent.getStringExtra("event"), 48).ifBlank { "event" }
        val detail = sanitizeDiagField(intent.getStringExtra("detail"), 480)
        val tsMs = intent.getLongExtra("ts", System.currentTimeMillis())
        val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date(tsMs))
        val line = formatHookDiagLine(stamp, pkg, event, detail)
        FpsDiagStore.append(context.applicationContext, line)
    }
}

internal class AndroidFpsDiagnostics(
    private val context: Context,
    private val prefs: Preferences,
    private val helper: AndroidHelper,
    private val mods: ModRepository,
    private val journal: LaunchJournal,
    private val scope: CoroutineScope
) : FpsDiagnosticsBridge {
    private val app = context.applicationContext
    private val dm = app.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val displayTimeline = CopyOnWriteArrayList<String>()
    private val privilegedSnapshots = CopyOnWriteArrayList<Pair<String, String>>()
    @Volatile private var monitorJob: Job? = null
    @Volatile private var lastDisplayHz: Float = -1f
    @Volatile private var lastModeId: Int = -1
    @Volatile private var listenerRegistered = false

    private val _state = MutableStateFlow(FpsDiagnosticState())
    override val state: StateFlow<FpsDiagnosticState> = _state.asStateFlow()

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            recordDisplaySample("changed")
        }
    }

    init {
        FpsDiagStore.loadIfNeeded(app)
        FpsDiagStore.addListener {
            scope.launch(Dispatchers.IO) { rebuildReport() }
        }
        scope.launch(Dispatchers.IO) { rebuildReport() }
    }

    private fun nowStamp(): String = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
    private fun fullStamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date())

    private fun recordDisplaySample(tag: String) {
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val hz = display.refreshRate
        val modeId = if (Build.VERSION.SDK_INT >= 23) display.mode?.modeId ?: -1 else -1
        if (tag == "changed" && kotlin.math.abs(hz - lastDisplayHz) < 0.4f && modeId == lastModeId) return
        val prev = lastDisplayHz
        lastDisplayHz = hz
        lastModeId = modeId
        val line = if (prev > 0f && tag == "changed") {
            String.format(Locale.US, "%s [%s] %.1fHz -> %.1fHz (mode=%d)", nowStamp(), tag, prev, hz, modeId)
        } else {
            String.format(Locale.US, "%s [%s] %.1fHz (mode=%d)", nowStamp(), tag, hz, modeId)
        }
        if (displayTimeline.size >= MAX_DISPLAY_EVENTS) {
            runCatching { displayTimeline.removeAt(0) }
        }
        displayTimeline.add(line)
        scope.launch(Dispatchers.IO) { rebuildReport() }
    }

    private fun describeDisplay(): String {
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return "default display unavailable"
        val curHz = String.format(Locale.US, "%.2f", display.refreshRate)
        if (Build.VERSION.SDK_INT < 23) return "currentHz=$curHz"
        val active = display.mode
        val modes = display.supportedModes.orEmpty().joinToString(", ") { m ->
            String.format(Locale.US, "%d:%dx%d@%.1f", m.modeId, m.physicalWidth, m.physicalHeight, m.refreshRate)
        }
        val activeStr = active?.let {
            String.format(Locale.US, "%d:%dx%d@%.1f", it.modeId, it.physicalWidth, it.physicalHeight, it.refreshRate)
        } ?: "unknown"
        return "currentHz=$curHz activeMode=$activeStr\nsupportedModes=[$modes]"
    }

    @Suppress("DEPRECATION")
    private fun inspectTargetMeta(target: RobloxTarget): Triple<String, String, String> {
        val pm = app.packageManager
        val pkgInfo = runCatching { pm.getPackageInfo(target.packageName, 0) }.getOrNull()
            ?: return Triple("not-installed", "none", "none")
        val version = "${pkgInfo.versionName ?: "?"} (${PackageInfoCompat.getLongVersionCode(pkgInfo)})"
        val installer = runCatching {
            if (Build.VERSION.SDK_INT >= 30) {
                pm.getInstallSourceInfo(target.packageName).installingPackageName ?: "unknown"
            } else {
                pm.getInstallerPackageName(target.packageName) ?: "unknown"
            }
        }.getOrDefault("unknown")
        val category = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (pkgInfo.applicationInfo?.category) {
                ApplicationInfo.CATEGORY_GAME -> "GAME(0)"
                ApplicationInfo.CATEGORY_UNDEFINED -> "UNDEFINED(-1)"
                else -> "OTHER(${pkgInfo.applicationInfo?.category})"
            }
        } else "api<26"
        return Triple(version, installer, category)
    }

    private fun rebuildReport() {
        val settings = prefs.current
        val target = settings.target
        val (targetVersion, targetInstaller, targetCategory) = inspectTargetMeta(target)
        val helperStatus = helper.status.value
        val repack = mods.repackState.value
        val hookEvents = FpsDiagStore.snapshot(app)
        val report = formatFpsDiagnosticReport(
            FpsDiagnosticReportInput(
                generatedAt = fullStamp(),
                flowstrapVersion = BuildConfig.VERSION_NAME,
                flowstrapVersionCode = BuildConfig.VERSION_CODE,
                manufacturer = Build.MANUFACTURER.orEmpty(),
                brand = Build.BRAND.orEmpty(),
                model = Build.MODEL.orEmpty(),
                device = Build.DEVICE.orEmpty(),
                androidRelease = Build.VERSION.RELEASE.orEmpty(),
                androidSdk = Build.VERSION.SDK_INT,
                buildDisplay = Build.DISPLAY.orEmpty(),
                targetPackage = target.packageName,
                targetVersion = targetVersion,
                targetInstaller = targetInstaller,
                targetCategory = targetCategory,
                privilegeMode = "${helperStatus.mode.name} (uid=${helperStatus.privilegedUid ?: -1})",
                engineFpsCap = settings.engine.fpsCap,
                unlock60HzCap = settings.engine.unlockAndroid60HzCap,
                experimentalRepackFps = settings.experimentalRepackFpsUnlock,
                usesFlowstrapSignature = repack.installedUsesFlowstrapSignature,
                bakedFpsCap = repack.bakedFpsCap,
                displaySummary = describeDisplay(),
                displayTimeline = displayTimeline.toList(),
                hookEvents = hookEvents,
                privilegedSnapshots = privilegedSnapshots.toList(),
                launcherLogs = journal.entries.value
            )
        )
        _state.update {
            it.copy(
                lastUpdatedAt = nowStamp(),
                hookEventCount = hookEvents.size,
                displayChangeCount = displayTimeline.size,
                snapshotCount = privilegedSnapshots.size,
                reportText = report
            )
        }
    }

    private suspend fun takePrivilegedSnapshot(label: String) {
        if (helper.status.value.mode == PrivilegeMode.NONE) return
        _state.update { it.copy(capturing = true) }
        try {
            val raw = helper.collectFpsDiagnostics(prefs.current.target)
            if (!raw.isNullOrBlank()) {
                if (privilegedSnapshots.size >= MAX_PRIVILEGED_SNAPSHOTS) {
                    runCatching { privilegedSnapshots.removeAt(0) }
                }
                privilegedSnapshots.add("${nowStamp()} ($label)" to raw)
                journal.log(AppStrings.get(R.string.data_fpsdiagnostics_4c28d2, "已采集帧率诊断快照（$label）", label))
            }
        } finally {
            _state.update { it.copy(capturing = false) }
            rebuildReport()
        }
    }

    private fun registerListener() {
        if (listenerRegistered) return
        runCatching {
            dm?.registerDisplayListener(displayListener, mainHandler)
            listenerRegistered = true
        }
    }

    private fun unregisterListener() {
        if (!listenerRegistered) return
        runCatching { dm?.unregisterDisplayListener(displayListener) }
        listenerRegistered = false
    }

    override suspend fun startMonitoring(): OpResult = operation {
        monitorJob?.cancel()
        displayTimeline.clear()
        privilegedSnapshots.clear()
        lastDisplayHz = -1f
        lastModeId = -1
        registerListener()
        val started = nowStamp()
        _state.update { it.copy(monitoring = true, startedAt = started) }
        recordDisplaySample("start")
        journal.log(AppStrings.get(R.string.data_fpsdiagnostics_843825, "已开启帧率诊断监测（90 秒后自动停止）"))

        monitorJob = scope.launch(Dispatchers.IO) {
            try {
                // Sample twice while Roblox is expected to be in foreground
                delay(8_000L)
                recordDisplaySample("t+8s")
                takePrivilegedSnapshot(AppStrings.get(R.string.data_fpsdiagnostics_531c47, "前台 T+8s"))

                delay(14_000L)
                recordDisplaySample("t+22s")
                takePrivilegedSnapshot(AppStrings.get(R.string.data_fpsdiagnostics_6f1e34, "前台 T+22s"))

                delay(68_000L)
                recordDisplaySample("auto_stop")
            } finally {
                unregisterListener()
                _state.update { it.copy(monitoring = false) }
                rebuildReport()
            }
        }
        rebuildReport()
        AppStrings.get(R.string.data_fpsdiagnostics_350c09, "已开启诊断监测，进游戏玩 10 秒后切回导出报告")
    }

    override suspend fun stopMonitoring(): OpResult = operation {
        monitorJob?.cancel()
        monitorJob = null
        unregisterListener()
        recordDisplaySample("stop")
        _state.update { it.copy(monitoring = false) }
        rebuildReport()
        journal.log(AppStrings.get(R.string.data_fpsdiagnostics_735c72, "已停止帧率诊断监测"))
        AppStrings.get(R.string.data_fpsdiagnostics_bcc281, "已停止监测，可复制或导出诊断报告")
    }

    override suspend fun captureNow(): OpResult = operation {
        recordDisplaySample("manual")
        if (helper.status.value.mode != PrivilegeMode.NONE) {
            takePrivilegedSnapshot(AppStrings.get(R.string.data_fpsdiagnostics_b23e23, "手动采样"))
            AppStrings.get(R.string.data_fpsdiagnostics_429073, "已采集完整系统与刷新率快照")
        } else {
            rebuildReport()
            AppStrings.get(R.string.data_fpsdiagnostics_3510e2, "已刷新基础与重打包诊断报告（连接 Shizuku 可采集系统层信息）")
        }
    }

    override suspend fun clear(): OpResult = operation {
        displayTimeline.clear()
        privilegedSnapshots.clear()
        FpsDiagStore.clear(app)
        rebuildReport()
        AppStrings.get(R.string.data_fpsdiagnostics_cefcae, "已清空帧率诊断记录")
    }

    override fun refreshReport() {
        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.IO) { rebuildReport() }
        }
    }
}

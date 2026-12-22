package com.flowstrap.mobile.data.real

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Process
import com.flowstrap.mobile.BuildConfig
import com.flowstrap.mobile.domain.bridge.HelperBridge
import com.flowstrap.mobile.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku

internal class AndroidHelper(
    private val context: Context, private val journal: LaunchJournal, private val scope: CoroutineScope
) : HelperBridge {
    private val lock = Mutex()
    private val helperPrefs = context.getSharedPreferences("helper-v1", Context.MODE_PRIVATE)
    private val adb = "adb shell \"CLASSPATH=${context.applicationInfo.sourceDir} nohup app_process /system/bin " +
        "${AdbSettingsService::class.java.name} ${Process.myUid()} </dev/null >/dev/null 2>&1 &\""
    private val state = MutableStateFlow(HelperStatus(PrivilegeMode.NONE, false, false, false, adbStartCommand = adb))
    override val status = state.asStateFlow()
    private val args = Shizuku.UserServiceArgs(ComponentName(context, SettingsUserService::class.java))
        .daemon(false).processNameSuffix("settings").version(BuildConfig.VERSION_CODE)
    @Volatile private var service: ISettingsHelper? = null
    @Volatile private var pending: CompletableDeferred<ISettingsHelper>? = null
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val remote = ISettingsHelper.Stub.asInterface(binder)
            service = remote
            pending?.complete(remote)
            binder.linkToDeath({ disconnected() }, 0)
        }
        override fun onServiceDisconnected(name: ComponentName) = disconnected()
    }
    private fun disconnected() {
        service = null
        state.update { if (it.mode == PrivilegeMode.SHIZUKU) it.idle() else it }
    }
    private fun HelperStatus.idle() = copy(mode = PrivilegeMode.NONE, helperRunning = false, rootProvider = null, lastSyncedPath = null)
    private fun HelperStatus.connected(mode: PrivilegeMode, provider: String? = null) =
        copy(mode = mode, helperRunning = true, rootProvider = provider, lastSyncedPath = null)
    init {
        Shizuku.addBinderReceivedListenerSticky { scope.launch { refreshStatus() } }
        Shizuku.addBinderDeadListener { disconnected(); scope.launch { refreshStatus() } }
    }
    private fun shizukuState(): HelperStatus {
        val installed = runCatching { context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0) }.isSuccess
        val running = Shizuku.pingBinder()
        val authorized = running && runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
        return state.value.copy(shizukuInstalled = installed, shizukuRunning = running, shizukuAuthorized = authorized)
    }

    private fun probeRootProvider(): String? {
        val probe = runCatching { shell("id -u; su -v 2>/dev/null || true", true) }.getOrNull() ?: return null
        if (probe.lineSequence().firstOrNull()?.trim() != "0") return null
        return when {
            probe.contains("magisk", true) -> "Magisk"
            probe.contains("ksu", true) || probe.contains("kernelsu", true) -> "KernelSU"
            probe.contains("apatch", true) || probe.contains("kernelsu-next-ap", true) -> "APatch"
            else -> "su (UID 0)"
        }
    }

    override suspend fun refreshStatus(): HelperStatus = withContext(Dispatchers.IO) {
        lock.withLock {
            val next = shizukuState()
            val adbRunning = AdbSettingsService.ping()
            val rememberRoot = helperPrefs.getBoolean("use_root", false)
            state.value = when {
                next.mode == PrivilegeMode.ROOT -> next
                rememberRoot -> probeRootProvider()?.let { next.connected(PrivilegeMode.ROOT, it) }
                    ?: run {
                        helperPrefs.edit().putBoolean("use_root", false).apply()
                        next.idle()
                    }
                next.mode == PrivilegeMode.SHIZUKU && next.shizukuAuthorized && service?.asBinder()?.isBinderAlive == true -> next
                adbRunning -> if (next.mode == PrivilegeMode.ADB_HELPER) next else next.connected(PrivilegeMode.ADB_HELPER)
                else -> next.idle()
            }
            state.value
        }
    }

    private suspend fun action(block: suspend () -> String): OpResult {
        val result = operation { lock.withLock { block() } }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun requestShizukuAuthorization() = action {
        state.value = shizukuState()
        check(state.value.shizukuRunning) { if (state.value.shizukuInstalled) "请先启动 Shizuku 服务" else "未检测到 Shizuku，请先安装并启动" }
        if (!state.value.shizukuAuthorized) {
            val granted = CompletableDeferred<Boolean>()
            val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
                if (code == 100) granted.complete(result == PackageManager.PERMISSION_GRANTED)
            }
            Shizuku.addRequestPermissionResultListener(listener)
            try {
                Shizuku.requestPermission(100)
                check(withTimeoutOrNull(60000) { granted.await() } == true) { "未获得 Shizuku 授权" }
            } finally { Shizuku.removeRequestPermissionResultListener(listener) }
            state.value = shizukuState()
        }
        val ready = CompletableDeferred<ISettingsHelper>()
        pending = ready
        try {
            val active = service?.takeIf { it.asBinder().isBinderAlive } ?: run {
                Shizuku.bindUserService(args, connection)
                withTimeoutOrNull(12000) { ready.await() } ?: error("Shizuku 助手启动超时")
            }
            check(active.uid() in setOf(0, 2000)) { "Shizuku 助手权限不足" }
            state.value = state.value.connected(PrivilegeMode.SHIZUKU)
            "Shizuku 用户服务已连接"
        } finally { pending = null }
    }

    override suspend fun verifyAdbHelper() = action {
        check(AdbSettingsService.ping()) { "未连接 ADB 助手，请执行本次安装对应的启动命令" }
        state.value = state.value.connected(PrivilegeMode.ADB_HELPER)
        "已验证 ADB 助手（Shell UID 2000）"
    }

    override suspend fun detectRootAccess() = action {
        val provider = probeRootProvider()
        if (provider == null) {
            helperPrefs.edit().putBoolean("use_root", false).apply()
            if (state.value.mode == PrivilegeMode.ROOT) state.value = state.value.idle()
            error("未获得 Root 授权，请检查 su 和管理器授权记录")
        }
        helperPrefs.edit().putBoolean("use_root", true).apply()
        state.value = state.value.connected(PrivilegeMode.ROOT, provider)
        "Root 已验证：$provider"
    }

    override suspend fun stopHelper() = action {
        helperPrefs.edit().putBoolean("use_root", false).apply()
        if (service != null) {
            Shizuku.unbindUserService(args, connection, true)
            service = null
        }
        if (AdbSettingsService.ping()) check(AdbSettingsService.stop()) { "无法停止 ADB 助手" }
        state.value = state.value.idle()
        "已断开助手，未更改系统的长期授权"
    }

    suspend fun sync(target: RobloxTarget, json: ByteArray, cap: Int, fpsCap: Int = 0): String = lock.withLock {
        val pkg = target.packageName
        context.packageManager.getApplicationInfo(pkg, 0)
        val user = Process.myUid() / 100000
        val rawOutput = when (state.value.mode) {
            PrivilegeMode.ROOT -> writeSettings(pkg, json, cap, user, root = true, fpsCap = fpsCap)
            PrivilegeMode.SHIZUKU -> checkNotNull(service) { "Shizuku 已断开" }.sync(pkg, json, cap, user)
            PrivilegeMode.ADB_HELPER -> AdbSettingsService.sync(pkg, json, cap)
            PrivilegeMode.NONE -> error("权限助手已断开")
        }
        val parts = rawOutput.split('|')
        val outputPath = parts.getOrElse(0) { TMP_FLAGS }
        val fpsStatus = parts.getOrElse(1) { "" }
        val oemHint = parts.getOrElse(2) { "" }
        val appReadable = isTmpFlagsReadableByApps(json)
        state.update { it.copy(lastSyncedPath = outputPath.ifBlank { TMP_FLAGS }) }
        val targetInfo = if (outputPath != TMP_FLAGS && outputPath.isNotBlank()) "$TMP_FLAGS 和 $outputPath" else TMP_FLAGS
        val readNote = if (appReadable) " · SELinux 可读验证通过" else " · 警告：普通应用无法读取 $TMP_FLAGS"
        val fpsNote = when {
            fpsStatus.startsWith("xml:") && fpsStatus != "xml:missing" && fpsStatus != "xml:failed" ->
                " · FramerateCap=${fpsStatus.removePrefix("xml:")}"
            fpsStatus == "xml:missing" -> " · 未找到 GlobalBasicSettings_13.xml（请先进入一次游戏）"
            fpsStatus == "xml:failed" -> " · FramerateCap 写入校验失败"
            else -> ""
        }
        val oemNote = if (oemHint == "miui60") " · 检测到 HyperOS/MIUI 60Hz 刷新率限制" else ""
        journal.log("已同步 $targetInfo$readNote$fpsNote$oemNote" + if (cap >= 0) " · 限帧解锁=${cap == 1}" else "")
        val statusCode = if (!appReadable && state.value.mode != PrivilegeMode.ROOT) "unreadable" else fpsStatus
        return@withLock if (oemHint.isNotBlank()) "$statusCode|$oemHint" else statusCode
    }
}

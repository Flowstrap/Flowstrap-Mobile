package com.flowstrap.mobile.data.real

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.Process
import com.flowstrap.mobile.BuildConfig
import com.flowstrap.mobile.domain.bridge.HelperBridge
import com.flowstrap.mobile.domain.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import java.io.ByteArrayOutputStream
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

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
        .daemon(false)
        .processNameSuffix("settings")
        .version(BuildConfig.VERSION_CODE)
    @Volatile private var service: ISettingsHelper? = null
    @Volatile private var shizukuDirectMode = false
    @Volatile private var shizukuDirectUid: Int? = null
    @Volatile private var pending: CompletableDeferred<ISettingsHelper>? = null
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val remote = ISettingsHelper.Stub.asInterface(binder)
            service = remote
            shizukuDirectMode = false
            pending?.complete(remote)
            binder.linkToDeath({ disconnected() }, 0)
        }
        override fun onServiceDisconnected(name: ComponentName) = disconnected()
    }
    private fun disconnected() {
        HyperOsRefreshGuard.stop()
        service = null
        shizukuDirectMode = false
        shizukuDirectUid = null
        state.update { if (it.mode == PrivilegeMode.SHIZUKU) it.idle() else it }
    }
    private fun HelperStatus.idle() = copy(
        mode = PrivilegeMode.NONE,
        helperRunning = false,
        rootProvider = null,
        lastSyncedPath = null,
        privilegedUid = null
    )
    private fun HelperStatus.connected(mode: PrivilegeMode, provider: String? = null, uid: Int? = null) =
        copy(mode = mode, helperRunning = true, rootProvider = provider, lastSyncedPath = null, privilegedUid = uid)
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
            val autoDisabled = helperPrefs.getBoolean("shizuku_auto_disabled", false)
            state.value = when {
                next.mode == PrivilegeMode.ROOT -> next
                rememberRoot -> probeRootProvider()?.let { next.connected(PrivilegeMode.ROOT, it, uid = 0) }
                    ?: run {
                        helperPrefs.edit().putBoolean("use_root", false).apply()
                        next.idle()
                    }
                next.mode == PrivilegeMode.SHIZUKU && next.shizukuAuthorized &&
                    (service?.asBinder()?.isBinderAlive == true || (shizukuDirectMode && next.shizukuRunning)) -> next
                adbRunning -> if (next.mode == PrivilegeMode.ADB_HELPER) next else next.connected(PrivilegeMode.ADB_HELPER, uid = 2000)
                else -> next.idle()
            }
            if (state.value.mode == PrivilegeMode.NONE && !rememberRoot && !adbRunning &&
                next.shizukuRunning && next.shizukuAuthorized && !autoDisabled
            ) {
                state.value = next
                runCatching { connectShizukuLocked() }.onSuccess { msg ->
                    journal.log(AppStrings.get(R.string.data_helper_9309ac, "自动重连：$msg", msg))
                }.onFailure { err ->
                    state.value = next.idle()
                    journal.log(AppStrings.get(R.string.data_helper_7dcb82, "Shizuku 自动重连失败：${err.message ?: AppStrings.get(R.string.fallback_unknown_reason, "未知原因")}", err.message ?: AppStrings.get(R.string.fallback_unknown_reason, "未知原因")), "ERROR")
                }
            }
            state.value
        }
    }

    private suspend fun action(block: suspend () -> String): OpResult {
        val result = operation { lock.withLock { block() } }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    private fun runViaShizukuDirect(script: String, input: ByteArray, seconds: Long): String {
        val binder = Shizuku.getBinder()?.takeIf { it.isBinderAlive } ?: error(AppStrings.get(R.string.data_helper_0335fe, "Shizuku 服务已断开"))
        val shizuku = IShizukuService.Stub.asInterface(binder)
        val remote = shizuku.newProcess(arrayOf("/system/bin/sh", "-c", script), null, null)
            ?: error(AppStrings.get(R.string.data_helper_607d2f, "Shizuku 直连进程启动失败"))
        val work = FutureTask {
            val outBytes = ByteArrayOutputStream()
            val errBytes = ByteArrayOutputStream()
            val outThread = thread(isDaemon = true, name = "Flowstrap-ShzOut") {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(remote.inputStream).use { it.copyTo(outBytes) }
                }
            }
            val errThread = thread(isDaemon = true, name = "Flowstrap-ShzErr") {
                runCatching {
                    ParcelFileDescriptor.AutoCloseInputStream(remote.errorStream).use { it.copyTo(errBytes) }
                }
            }
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(remote.outputStream).use {
                    if (input.isNotEmpty()) it.write(input)
                }
            }
            val exitCode = remote.waitFor()
            outThread.join(2000L)
            errThread.join(2000L)
            val combined = buildString {
                append(outBytes.toString(Charsets.UTF_8.name()))
                val errText = errBytes.toString(Charsets.UTF_8.name())
                if (errText.isNotBlank()) {
                    if (isNotEmpty()) append('\n')
                    append(errText)
                }
            }.trim()
            check(exitCode == 0) { combined.takeLast(220).ifBlank { AppStrings.get(R.string.data_helper_4102f2, "Shizuku 命令执行失败（$exitCode）", exitCode) } }
            combined
        }
        thread(isDaemon = true, name = "Flowstrap-ShzExec") { work.run() }
        return try {
            work.get(seconds, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            error(AppStrings.get(R.string.data_helper_842cc9, "Shizuku 命令执行超时"))
        } catch (e: java.util.concurrent.ExecutionException) {
            throw IllegalStateException(e.cause?.message, e.cause)
        } finally {
            runCatching { remote.destroy() }
        }
    }

    private suspend fun awaitShizukuBinder(): Boolean {
        if (Shizuku.pingBinder()) return true
        runCatching { ShizukuProvider.requestBinderForNonProviderProcess(context) }
        repeat(10) {
            delay(150L)
            if (Shizuku.pingBinder()) return true
        }
        return false
    }

    override suspend fun requestShizukuAuthorization() = action {
        if (!Shizuku.pingBinder()) {
            awaitShizukuBinder()
        }
        state.value = shizukuState()
        check(state.value.shizukuRunning) {
            if (state.value.shizukuInstalled) AppStrings.get(R.string.data_helper_f9613b, "请先启动 Shizuku 服务") else AppStrings.get(R.string.data_helper_f66a09, "未检测到 Shizuku，请先安装并启动")
        }
        if (!state.value.shizukuAuthorized) {
            val rationale = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
            check(!rationale) {
                AppStrings.get(R.string.data_helper_fadaf3, "Shizuku 授权被拒绝或拦截，请在 Shizuku 中手动开启 Flowstrap")
            }
            val granted = CompletableDeferred<Boolean>()
            val listener = Shizuku.OnRequestPermissionResultListener { code, result ->
                if (code == 100) granted.complete(result == PackageManager.PERMISSION_GRANTED)
            }
            Shizuku.addRequestPermissionResultListener(listener)
            try {
                withContext(Dispatchers.Main) {
                    Shizuku.requestPermission(100)
                }
                val ok = withTimeoutOrNull(20000L) {
                    while (isActive) {
                        if (granted.isCompleted) return@withTimeoutOrNull granted.await()
                        val polled = runCatching {
                            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                        }.getOrDefault(false)
                        if (polled) return@withTimeoutOrNull true
                        delay(500L)
                    }
                    false
                }
                check(ok != null) {
                    AppStrings.get(R.string.data_helper_0831f3, "未弹出授权窗，请手动打开 Shizuku 授权")
                }
                check(ok) { AppStrings.get(R.string.data_helper_c3f0c2, "未获得 Shizuku 授权") }
            } finally { Shizuku.removeRequestPermissionResultListener(listener) }
            state.value = shizukuState()
        }
        connectShizukuLocked()
    }

    private suspend fun connectShizukuLocked(): String {
        val ready = CompletableDeferred<ISettingsHelper>()
        pending = ready
        try {
            val active = service?.takeIf { it.asBinder().isBinderAlive }
            if (active != null) {
                val uid = active.uid()
                check(uid in setOf(0, 2000)) { AppStrings.get(R.string.data_helper_f43e1a, "Shizuku 助手权限不足") }
                shizukuDirectMode = false
                shizukuDirectUid = null
                helperPrefs.edit().putBoolean("shizuku_auto_disabled", false).apply()
                state.value = state.value.connected(PrivilegeMode.SHIZUKU, uid = uid)
                return if (uid == 0) AppStrings.get(R.string.data_helper_697eca, "Shizuku 已连接（Root，UID 0）") else AppStrings.get(R.string.data_helper_5dd005, "Shizuku 已连接（非 Root，UID 2000）")
            }

            runCatching { Shizuku.bindUserService(args, connection) }
            val bound = withTimeoutOrNull(5000L) { ready.await() }
            if (bound != null) {
                val uid = bound.uid()
                check(uid in setOf(0, 2000)) { AppStrings.get(R.string.data_helper_f43e1a, "Shizuku 助手权限不足") }
                shizukuDirectMode = false
                shizukuDirectUid = null
                helperPrefs.edit().putBoolean("shizuku_auto_disabled", false).apply()
                state.value = state.value.connected(PrivilegeMode.SHIZUKU, uid = uid)
                journal.log(AppStrings.get(R.string.data_helper_199533, "Shizuku 已通过 UserService 连接（UID $uid）", uid))
                return if (uid == 0) AppStrings.get(R.string.data_helper_697eca, "Shizuku 已连接（Root，UID 0）") else AppStrings.get(R.string.data_helper_5dd005, "Shizuku 已连接（非 Root，UID 2000）")
            }

            // HyperOS / MIUI compatibility fallback: UserServiceStarter can hang or crash on some OEM builds.
            runCatching { Shizuku.unbindUserService(args, connection, true) }
            val probedUid = runCatching {
                runViaShizukuDirect("id -u", byteArrayOf(), 8L).lineSequence().firstOrNull()?.trim()?.toIntOrNull()
            }.getOrNull()
            check(probedUid in setOf(0, 2000)) {
                AppStrings.get(R.string.data_helper_bba856, "Shizuku 助手启动超时，请在系统设置中允许自启动与无限制省电")
            }
            val uid = probedUid!!
            service = null
            shizukuDirectMode = true
            shizukuDirectUid = uid
            helperPrefs.edit().putBoolean("shizuku_auto_disabled", false).apply()
            state.value = state.value.connected(PrivilegeMode.SHIZUKU, uid = uid)
            journal.log(AppStrings.get(R.string.data_helper_81da93, "Shizuku UserService 超时，已切换直连兼容通道（UID $uid）", uid))
            return if (uid == 0) AppStrings.get(R.string.data_helper_15f42e, "Shizuku 已连接（Root 兼容模式，UID 0）") else AppStrings.get(R.string.data_helper_be48f9, "Shizuku 已连接（非 Root 兼容模式，UID 2000）")
        } finally { pending = null }
    }

    override suspend fun verifyAdbHelper() = action {
        check(AdbSettingsService.ping()) { AppStrings.get(R.string.data_helper_15e455, "未连接 ADB 助手，请执行本次安装对应的启动命令") }
        state.value = state.value.connected(PrivilegeMode.ADB_HELPER, uid = 2000)
        AppStrings.get(R.string.data_helper_3bc52e, "已验证 ADB 助手（Shell UID 2000）")
    }

    override suspend fun detectRootAccess() = action {
        val provider = probeRootProvider()
        if (provider == null) {
            helperPrefs.edit().putBoolean("use_root", false).apply()
            if (state.value.mode == PrivilegeMode.ROOT) state.value = state.value.idle()
            error(AppStrings.get(R.string.data_helper_e0afb4, "未获得 Root 授权，请检查 su 和管理器授权记录"))
        }
        helperPrefs.edit().putBoolean("use_root", true).apply()
        state.value = state.value.connected(PrivilegeMode.ROOT, provider, uid = 0)
        AppStrings.get(R.string.data_helper_be080c, "Root 已验证：$provider", provider)
    }

    override suspend fun stopHelper() = action {
        HyperOsRefreshGuard.stop()
        helperPrefs.edit().putBoolean("use_root", false).putBoolean("shizuku_auto_disabled", true).apply()
        if (service != null) {
            runCatching { Shizuku.unbindUserService(args, connection, true) }
            service = null
        }
        shizukuDirectMode = false
        shizukuDirectUid = null
        if (AdbSettingsService.ping()) check(AdbSettingsService.stop()) { AppStrings.get(R.string.data_helper_5a735e, "无法停止 ADB 助手") }
        state.value = state.value.idle()
        AppStrings.get(R.string.data_helper_8b474e, "已断开助手")
    }

    suspend fun sync(target: RobloxTarget, json: ByteArray, cap: Int, fpsCap: Int = 0, perfStats: Int = -1): String = lock.withLock {
        val pkg = target.packageName
        context.packageManager.getApplicationInfo(pkg, 0)
        val user = Process.myUid() / 100000
        val rawOutput = when (state.value.mode) {
            PrivilegeMode.ROOT -> writeSettings(pkg, json, cap, user, rootFs = true, useSu = true, fpsCap = fpsCap, perfStats = perfStats)
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                val isRoot = shizukuDirectUid == 0
                writeSettings(pkg, json, cap, user, rootFs = isRoot, useSu = false, fpsCap = fpsCap, runner = ::runViaShizukuDirect, perfStats = if (isRoot) perfStats else -1)
            } else {
                val svc = checkNotNull(service) { AppStrings.get(R.string.data_helper_967597, "Shizuku 已断开") }
                svc.sync(pkg, json, cap, user, fpsCap).also {
                    if (perfStats in 0..1 && state.value.canPatchAppData) {
                        runCatching { svc.setRobloxPerfStats(pkg, user, perfStats == 1) }
                    }
                }
            }
            PrivilegeMode.ADB_HELPER -> AdbSettingsService.sync(pkg, json, cap, fpsCap)
            PrivilegeMode.NONE -> error(AppStrings.get(R.string.data_helper_1aef0e, "权限助手已断开"))
        }
        val parts = rawOutput.split('|')
        val outputPath = parts.getOrElse(0) { TMP_FLAGS }
        val fpsStatus = parts.getOrElse(1) { "" }
        val oemHint = parts.getOrElse(2) { "" }
        val appReadable = isTmpFlagsReadableByApps(json)
        state.update { it.copy(lastSyncedPath = outputPath.ifBlank { TMP_FLAGS }) }
        val targetInfo = if (outputPath != TMP_FLAGS && outputPath.isNotBlank()) AppStrings.get(R.string.data_helper_82d1a7, "$TMP_FLAGS 和 $outputPath", TMP_FLAGS, outputPath) else TMP_FLAGS
        val readNote = if (appReadable) AppStrings.get(R.string.data_helper_aea6e5, "，SELinux 可读") else AppStrings.get(R.string.data_helper_8873f8, "，普通应用无法读取 $TMP_FLAGS", TMP_FLAGS)
        val fpsNote = when {
            fpsStatus.startsWith("xml:") && fpsStatus != "xml:missing" && fpsStatus != "xml:failed" ->
                "，FramerateCap=${fpsStatus.removePrefix("xml:")}"
            fpsStatus == "xml:missing" -> AppStrings.get(R.string.data_helper_63857f, "，未找到配置（先打开一次游戏）")
            fpsStatus == "xml:failed" -> AppStrings.get(R.string.data_flags_a21ad2, "，FramerateCap 写入失败")
            fpsStatus.startsWith("shell:fps:") -> AppStrings.get(R.string.data_helper_de529c, "，系统帧率干预=${fpsStatus.removePrefix("shell:fps:")}", fpsStatus.removePrefix("shell:fps:"))
            fpsStatus == "shell:unlock" -> AppStrings.get(R.string.data_helper_28a122, "，已解除系统 60Hz 限帧")
            fpsStatus == "shell:limited" -> AppStrings.get(R.string.data_helper_f54624, "，Shell 无法修改游戏内帧率上限")
            fpsStatus == "shell:reset" -> AppStrings.get(R.string.data_helper_ae846b, "，已恢复系统默认帧率")
            else -> ""
        }
        val oemNote = when (oemHint) {
            "miui60" -> AppStrings.get(R.string.data_helper_535f76, "，检测到 HyperOS 60Hz 限制")
            "vivo_origin" -> AppStrings.get(R.string.data_helper_e05552, "，检测到 OriginOS，请确认系统高刷与游戏魔盒设置")
            else -> ""
        }
        journal.log(AppStrings.get(R.string.data_helper_69cf82, "已同步 $targetInfo$readNote$fpsNote$oemNote", targetInfo, readNote, fpsNote, oemNote) + if (cap >= 0) AppStrings.get(R.string.data_helper_ef03f3, "，限帧解锁=${cap == 1}", cap == 1) else "")
        val statusCode = if (!appReadable && !state.value.canPatchAppData) "unreadable" else fpsStatus
        return@withLock if (oemHint.isNotBlank()) "$statusCode|$oemHint" else statusCode
    }

    suspend fun uninstallTarget(target: RobloxTarget): OpResult = action {
        val pkg = target.packageName
        val user = Process.myUid() / 100000
        when (state.value.mode) {
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                uninstallRobloxPackage(pkg, user, useSu = false, runner = ::runViaShizukuDirect)
            } else {
                checkNotNull(service) { AppStrings.get(R.string.data_helper_967597, "Shizuku 已断开") }.uninstallTarget(pkg, user)
            }
            PrivilegeMode.ADB_HELPER -> AdbSettingsService.uninstallTarget(pkg)
            PrivilegeMode.ROOT -> uninstallRobloxPackage(pkg, user, useSu = true)
            PrivilegeMode.NONE -> error(AppStrings.get(R.string.data_helper_0a8c14, "未连接 Shizuku / ADB 助手"))
        }
        AppStrings.get(R.string.data_helper_8c0509, "已卸载原版 ${target.shortName}", target.shortName)
    }

    @Suppress("DEPRECATION")
    private fun isSelfInstaller(pkg: String): Boolean = runCatching {
        val installer = if (Build.VERSION.SDK_INT >= 30) {
            context.packageManager.getInstallSourceInfo(pkg).installingPackageName
        } else {
            context.packageManager.getInstallerPackageName(pkg)
        }
        installer == context.packageName
    }.getOrDefault(false)

    override suspend fun markTargetAsGame(target: RobloxTarget): OpResult = action {
        val pkg = target.packageName
        context.packageManager.getApplicationInfo(pkg, 0)
        if (isSelfInstaller(pkg)) {
            check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { AppStrings.get(R.string.data_helper_51b093, "系统版本低于 Android 8.0，不支持修改应用分类") }
            context.packageManager.setApplicationCategoryHint(pkg, ApplicationInfo.CATEGORY_GAME)
            return@action AppStrings.get(R.string.data_helper_8ca7f2, "已将 ${target.shortName} 标记为系统游戏分类（免特权直写）", target.shortName)
        }
        val apkPath = context.applicationInfo.sourceDir
        when (state.value.mode) {
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                markRobloxAsGame(pkg, apkPath, useSu = false, isRootProcess = (shizukuDirectUid == 0), runner = ::runViaShizukuDirect)
            } else {
                checkNotNull(service) { AppStrings.get(R.string.data_helper_967597, "Shizuku 已断开") }.markAsGame(pkg, apkPath)
            }
            PrivilegeMode.ADB_HELPER -> AdbSettingsService.markAsGame(pkg, apkPath)
            PrivilegeMode.ROOT -> markRobloxAsGame(pkg, apkPath, useSu = true, isRootProcess = true)
            PrivilegeMode.NONE -> error(AppStrings.get(R.string.data_helper_ef40e4, "此客户端非 Flowstrap 安装，请先连接 Shizuku、ADB 或 Root"))
        }
        AppStrings.get(R.string.data_helper_898afd, "已将 ${target.shortName} 标记为系统游戏分类", target.shortName)
    }

    suspend fun boostDisplayRefreshRate(target: RobloxTarget, targetHz: Int): String = withContext(Dispatchers.IO) {
        val pkg = target.packageName
        when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching { HyperOsRefreshGuard.start(pkg, targetHz, useSu = true, persistent = true) }.getOrElse { "skip:error" }
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                runCatching { HyperOsRefreshGuard.start(pkg, targetHz, useSu = false, runner = ::runViaShizukuDirect, persistent = true) }.getOrElse { "skip:error" }
            } else {
                runCatching { service?.boostDisplayRefreshRate(pkg, targetHz) ?: "none" }.getOrElse { "skip:error" }
            }
            PrivilegeMode.ADB_HELPER -> runCatching { AdbSettingsService.boostDisplayRefreshRate(pkg, targetHz) }.getOrElse { "skip:error" }
            PrivilegeMode.NONE -> "none"
        }
    }

    suspend fun readRecentPlaces(target: RobloxTarget): List<RecentPlaceLogEvent> = withContext(Dispatchers.IO) {
        if (!state.value.canPatchAppData) return@withContext emptyList()
        val pkg = target.packageName
        val user = Process.myUid() / 100000
        val raw = when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching { readRobloxRecentPlaces(pkg, user, useSu = true) }.getOrDefault("")
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode && shizukuDirectUid == 0) {
                runCatching { readRobloxRecentPlaces(pkg, user, useSu = false, runner = ::runViaShizukuDirect) }.getOrDefault("")
            } else {
                runCatching { service?.readRecentPlaces(pkg, user).orEmpty() }.getOrDefault("")
            }
            else -> ""
        }
        if (raw.isBlank()) emptyList() else parseRecentPlacesOutput(raw)
    }

    suspend fun captureScreenshot(fileName: String): String = withContext(Dispatchers.IO) {
        require(SCREENSHOT_FILENAME_REGEX.matches(fileName)) { AppStrings.get(R.string.data_helper_e75ad5, "无效的截图文件名") }
        when (state.value.mode) {
            PrivilegeMode.ROOT -> captureScreenshotViaShell(fileName, useSu = true)
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                captureScreenshotViaShell(fileName, useSu = false, runner = ::runViaShizukuDirect)
            } else {
                checkNotNull(service) { AppStrings.get(R.string.data_helper_967597, "Shizuku 已断开") }.captureScreenshot(fileName)
            }
            PrivilegeMode.ADB_HELPER -> AdbSettingsService.captureScreenshot(fileName)
            PrivilegeMode.NONE -> error(AppStrings.get(R.string.data_helper_ef2edc, "未连接权限助手"))
        }
    }

    suspend fun collectFpsDiagnostics(target: RobloxTarget): String? = withContext(Dispatchers.IO) {
        val pkg = target.packageName
        when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching { collectFpsDiagnosticsViaShell(pkg, useSu = true) }.getOrNull()
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                runCatching { collectFpsDiagnosticsViaShell(pkg, useSu = false, runner = ::runViaShizukuDirect) }.getOrNull()
            } else {
                runCatching { service?.collectFpsDiagnostics(pkg) }.getOrNull()
            }
            PrivilegeMode.ADB_HELPER -> runCatching { AdbSettingsService.collectFpsDiagnostics(pkg) }.getOrNull()
            PrivilegeMode.NONE -> null
        }
    }

    suspend fun sampleOverlayTelemetry(target: RobloxTarget): String? = withContext(Dispatchers.IO) {
        val pkg = target.packageName
        val user = Process.myUid() / 100000
        when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching {
                sampleOverlayTelemetryViaShell(pkg, user, readAppData = true, useSu = true)
            }.getOrNull()
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                runCatching {
                    sampleOverlayTelemetryViaShell(
                        pkg,
                        user,
                        readAppData = (shizukuDirectUid == 0),
                        useSu = false,
                        runner = ::runViaShizukuDirect
                    )
                }.getOrNull()
            } else {
                runCatching { service?.sampleOverlayTelemetry(pkg, user) }.getOrNull()
            }
            PrivilegeMode.ADB_HELPER -> runCatching { AdbSettingsService.sampleOverlayTelemetry(pkg) }.getOrNull()
            PrivilegeMode.NONE -> null
        }
    }

    suspend fun setRobloxPerfStats(target: RobloxTarget, enabled: Boolean): String = withContext(Dispatchers.IO) {
        if (!state.value.canPatchAppData) return@withContext "error:need_root"
        val pkg = target.packageName
        val user = Process.myUid() / 100000
        when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching {
                setRobloxPerfStatsViaShell(pkg, user, enabled, useSu = true)
            }.getOrElse { "error:${it.message?.take(80) ?: "failed"}" }
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                runCatching {
                    setRobloxPerfStatsViaShell(pkg, user, enabled, useSu = false, runner = ::runViaShizukuDirect)
                }.getOrElse { "error:${it.message?.take(80) ?: "failed"}" }
            } else {
                runCatching { service?.setRobloxPerfStats(pkg, user, enabled) ?: "error:disconnected" }
                    .getOrElse { "error:${it.message?.take(80) ?: "failed"}" }
            }
            else -> "error:need_root"
        }
    }

    suspend fun applyResolutionScale(target: RobloxTarget, scalePercent: Int): String = withContext(Dispatchers.IO) {
        require(EngineConfig.isValidResolutionScale(scalePercent))
        val pkg = target.packageName
        context.packageManager.getApplicationInfo(pkg, 0)
        val result = when (state.value.mode) {
            PrivilegeMode.ROOT -> runCatching {
                applyResolutionScaleViaShell(pkg, scalePercent, useSu = true)
            }.getOrElse { "res:error" }
            PrivilegeMode.SHIZUKU -> if (shizukuDirectMode) {
                runCatching {
                    applyResolutionScaleViaShell(pkg, scalePercent, useSu = false, runner = ::runViaShizukuDirect)
                }.getOrElse { "res:error" }
            } else {
                runCatching {
                    service?.applyResolutionScale(pkg, scalePercent) ?: "res:error"
                }.getOrElse {
                    // Fallback to direct shell if an older UserService binder is still bound before restart.
                    runCatching {
                        applyResolutionScaleViaShell(pkg, scalePercent, useSu = false, runner = ::runViaShizukuDirect)
                    }.getOrElse { "res:error" }
                }
            }
            PrivilegeMode.ADB_HELPER -> runCatching {
                AdbSettingsService.applyResolutionScale(pkg, scalePercent)
            }.getOrElse { "res:error" }
            PrivilegeMode.NONE -> "res:none"
        }
        journal.log(
            AppStrings.get(
                R.string.data_helper_res_log,
                "分辨率缩放同步（${target.shortName}，${formatResolutionScaleLabel(scalePercent)}）：$result",
                target.shortName,
                formatResolutionScaleLabel(scalePercent),
                result
            )
        )
        result
    }
}

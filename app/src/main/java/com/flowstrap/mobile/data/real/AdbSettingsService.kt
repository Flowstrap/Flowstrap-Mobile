package com.flowstrap.mobile.data.real

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import com.flowstrap.mobile.domain.ClientSettings
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Android production SELinux policy denies an app connecting to a shell-owned Unix socket.
 * Instead the authorized shell opens two pipes via Android's `content` tool. No network listener,
 * files on shared storage, copied bearer tokens or arbitrary shell commands are needed.
 */
class AdbPipeProvider : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        check(Binder.getCallingUid() == 2000) { AppStrings.get(R.string.data_adbsettingsservice_8276ad, "仅允许 ADB Shell 打开管道") }
        return AdbSettingsService.attach(uri.path, mode)
    }
    override fun getType(uri: Uri): String? = null
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0
}

@Keep
object AdbSettingsService {
    private const val PING = 1
    private const val SYNC = 2
    private const val STOP = 3
    private const val UNINSTALL = 4
    private const val MARK_GAME = 5
    private const val BOOST_HZ = 6
    private const val CAPTURE_SCREENSHOT = 7
    private const val COLLECT_FPS_DIAG = 8
    private const val SAMPLE_OVERLAY = 9
    private const val APPLY_RESOLUTION = 10
    private var request: DataOutputStream? = null
    private var response: DataInputStream? = null

    @Synchronized fun attach(path: String?, mode: String): ParcelFileDescriptor {
        val input = path == "/requests" && mode == "r"
        require(input || (path == "/responses" && mode.startsWith("w")))
        val (read, write) = ParcelFileDescriptor.createPipe()
        if (input) {
            request?.close()
            request = DataOutputStream(ParcelFileDescriptor.AutoCloseOutputStream(write))
            return read
        }
        response?.close()
        response = DataInputStream(ParcelFileDescriptor.AutoCloseInputStream(read))
        return write
    }

    @JvmStatic fun main(args: Array<String>) {
        check(Process.myUid() == 2000)
        val user = args.single().toInt() / 100000
        fun pipe(operation: String, path: String) = ProcessBuilder("/system/bin/content", operation,
            "--user", user.toString(), "--uri", "content://com.flowstrap.mobile.adb/$path")
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val source = pipe("read", "requests")
        val sink = pipe("write", "responses")
        try {
            val input = DataInputStream(source.inputStream.buffered())
            val out = DataOutputStream(sink.outputStream.buffered())
            while (true) {
                val code = input.read()
                when (code) {
                    PING -> out.writeUTF("ready")
                    STOP -> { HyperOsRefreshGuard.stop(); out.writeUTF("stopped"); out.flush(); out.close(); sink.waitFor(); return }
                    SYNC -> {
                        val target = input.readUTF()
                        val cap = input.readInt()
                        val fpsCap = input.readInt()
                        val length = input.readInt()
                        require(length in 2..ClientSettings.MAX_BYTES)
                        val bytes = ByteArray(length).also(input::readFully)
                        try { out.writeUTF(writeSettings(target, bytes, cap, user, rootFs = false, useSu = false, fpsCap = fpsCap)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    UNINSTALL -> {
                        val target = input.readUTF()
                        try { out.writeUTF(uninstallRobloxPackage(target, user, useSu = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    MARK_GAME -> {
                        val target = input.readUTF()
                        val apkPath = input.readUTF()
                        try { out.writeUTF(markRobloxAsGame(target, apkPath, useSu = false, isRootProcess = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    BOOST_HZ -> {
                        val target = input.readUTF()
                        val targetHz = input.readInt()
                        try { out.writeUTF(HyperOsRefreshGuard.start(target, targetHz, useSu = false, persistent = true)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    CAPTURE_SCREENSHOT -> {
                        val fileName = input.readUTF()
                        try { out.writeUTF(captureScreenshotViaShell(fileName, useSu = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    COLLECT_FPS_DIAG -> {
                        val target = input.readUTF()
                        try { out.writeUTF(collectFpsDiagnosticsViaShell(target, useSu = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    SAMPLE_OVERLAY -> {
                        val target = input.readUTF()
                        try { out.writeUTF(sampleOverlayTelemetryViaShell(target, user, readAppData = false, useSu = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    APPLY_RESOLUTION -> {
                        val target = input.readUTF()
                        val scalePercent = input.readInt()
                        try { out.writeUTF(applyResolutionScaleViaShell(target, scalePercent, useSu = false)) }
                        catch (e: Exception) { out.writeUTF("error: ${e.message?.take(180)}") }
                    }
                    else -> return
                }
                out.flush()
            }
        } finally { source.destroy(); sink.destroy() }
    }

    @Synchronized private fun call(code: Int, send: (DataOutputStream) -> Unit = {}): String {
        val out = checkNotNull(request) { AppStrings.get(R.string.data_adbsettingsservice_8af31a, "ADB 请求管道未连接") }
        val input = checkNotNull(response) { AppStrings.get(R.string.data_adbsettingsservice_e507b5, "ADB 响应管道未连接") }
        val task = FutureTask {
            out.writeByte(code)
            send(out)
            out.flush()
            input.readUTF()
        }
        thread(isDaemon = true, name = "Flowstrap-ADB") { task.run() }
        val result = try { task.get(if (code == SYNC || code == UNINSTALL || code == MARK_GAME || code == BOOST_HZ || code == CAPTURE_SCREENSHOT || code == COLLECT_FPS_DIAG || code == APPLY_RESOLUTION) 25L else if (code == SAMPLE_OVERLAY) 5L else 3L, TimeUnit.SECONDS) }
        catch (e: Exception) { disconnect(); error(AppStrings.get(R.string.data_adbsettingsservice_43b2fb, "ADB 助手失去连接，请重新执行启动命令")) }
        if (code == STOP) disconnect()
        check(!result.startsWith("error:")) { result.substringAfter(": ") }
        return result
    }
    private fun disconnect() {
        runCatching { request?.close() }; request = null
        runCatching { response?.close() }; response = null
    }
    fun ping() = runCatching { call(PING) == "ready" }.getOrDefault(false)
    fun stop() = call(STOP) == "stopped"
    fun sync(pkg: String, json: ByteArray, cap: Int, fpsCap: Int = extractTargetFps(json)) = call(SYNC) {
        it.writeUTF(pkg); it.writeInt(cap); it.writeInt(fpsCap); it.writeInt(json.size); it.write(json)
    }
    fun uninstallTarget(pkg: String) = call(UNINSTALL) { it.writeUTF(pkg) }
    fun markAsGame(pkg: String, apkPath: String) = call(MARK_GAME) { it.writeUTF(pkg); it.writeUTF(apkPath) }
    fun boostDisplayRefreshRate(pkg: String, targetHz: Int) = call(BOOST_HZ) { it.writeUTF(pkg); it.writeInt(targetHz) }
    fun captureScreenshot(fileName: String) = call(CAPTURE_SCREENSHOT) { it.writeUTF(fileName) }
    fun collectFpsDiagnostics(pkg: String) = call(COLLECT_FPS_DIAG) { it.writeUTF(pkg) }
    fun sampleOverlayTelemetry(pkg: String) = call(SAMPLE_OVERLAY) { it.writeUTF(pkg) }
    fun applyResolutionScale(pkg: String, scalePercent: Int) = call(APPLY_RESOLUTION) { it.writeUTF(pkg); it.writeInt(scalePercent) }
}

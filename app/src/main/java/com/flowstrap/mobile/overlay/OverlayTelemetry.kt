package com.flowstrap.mobile.overlay

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.MediaScannerConnection
import android.os.BatteryManager
import android.os.Environment
import android.view.Display
import com.flowstrap.mobile.data.real.shell
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.RobloxTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal data class FpsSample(
    val value: Int?,
    val isRealGameFps: Boolean,
    val robloxRunning: Boolean,
    val robloxForeground: Boolean
)

internal data class BatteryStats(
    val tempC: Float?,
    val percent: Int?
)

internal object OverlayTelemetry {
    private val PING_TARGETS = listOf(
        "clientsettings.roblox.com" to 443,
        "www.roblox.com" to 443
    )

    /**
     * Unwraps Android 16/17 `RequestedLayerState{<layerName> parentId=...}` lines to raw layer names.
     */
    internal fun extractSurfaceFlingerLayerName(rawLine: String): String {
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("RequestedLayerState{")) {
            val inner = trimmed.removePrefix("RequestedLayerState{").removeSuffix("}")
            val idx = inner.indexOf(" parentId=")
            return if (idx > 0) inner.substring(0, idx).trim() else inner.trim()
        }
        return trimmed
    }

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>` output into presented FPS.
     */
    internal fun parseSurfaceFlingerLatencyFps(output: String): Int? {
        val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 4) return null
        val presentTimes = mutableListOf<Long>()
        for (i in 1 until lines.size) {
            val cols = lines[i].split(Regex("\\s+"))
            if (cols.size < 3) continue
            val actualPresent = cols[1].toLongOrNull() ?: continue
            if (actualPresent > 0L && actualPresent < Long.MAX_VALUE / 2L) {
                presentTimes += actualPresent
            }
        }
        if (presentTimes.size < 3) return null
        presentTimes.sort()
        val newest = presentTimes.last()
        val windowStart = newest - 1_000_000_000L
        val recent = presentTimes.filter { it >= windowStart }
        if (recent.size >= 2) {
            val spanNs = recent.last() - recent.first()
            if (spanNs >= 120_000_000L) {
                val fps = ((recent.size - 1).toDouble() * 1_000_000_000.0 / spanNs.toDouble()).roundToInt()
                return fps.coerceIn(1, 360)
            }
        }
        return null
    }

    internal fun parseSysfsFps(raw: String): Int? {
        val m = Regex("""(\d+(?:\.\d+)?)""").find(raw) ?: return null
        return m.groupValues[1].toFloatOrNull()?.roundToInt()?.takeIf { it in 1..360 }
    }

    fun readDisplayRefreshRate(context: Context): Int? = runCatching {
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        display?.refreshRate?.roundToInt()?.takeIf { it in 1..360 }
    }.getOrNull()

    fun readBatteryStats(context: Context): BatteryStats = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (rawTemp != Int.MIN_VALUE && rawTemp > 0) rawTemp / 10f else null
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt().coerceIn(0, 100) else null
        BatteryStats(tempC, pct)
    }.getOrDefault(BatteryStats(null, null))

    suspend fun sampleFps(context: Context, target: RobloxTarget, hasRoot: Boolean): FpsSample =
        withContext(Dispatchers.IO) {
            if (hasRoot) {
                val pkg = target.packageName
                val script = """
                    pid=`pidof '$pkg' 2>/dev/null || true`
                    echo "PID:${'$'}pid"
                    fg=`dumpsys activity activities 2>/dev/null | grep -E 'topResumedActivity|mResumedActivity' | head -n 1 || true`
                    echo "FG:${'$'}fg"
                    if [ -n "${'$'}pid" ]; then
                        raw_layer=`dumpsys SurfaceFlinger --list 2>/dev/null | grep -E "SurfaceView\[$pkg/|$pkg/$pkg\.ActivityNativeMain" | tail -n 1 || true`
                        layer=`printf '%s\n' "${'$'}raw_layer" | sed 's/^RequestedLayerState{//; s/ parentId=.*//; s/}$//'`
                        if [ -n "${'$'}layer" ]; then
                            echo "SF_START"
                            dumpsys SurfaceFlinger --latency "${'$'}layer" 2>/dev/null || true
                            echo "SF_END"
                        fi
                    fi
                    for p in /sys/class/drm/sde-crtc-0/measured_fps /sys/class/graphics/fb0/measured_fps /sys/class/mi_display/disp-DSI-0/dynamic_fps; do
                        if [ -r "${'$'}p" ]; then
                            echo "SYSFS:`cat "${'$'}p" 2>/dev/null | head -n 1`"
                            break
                        fi
                    done
                """.trimIndent()
                val out = runCatching { shell(script, root = true, seconds = 3) }.getOrNull()
                if (out != null) {
                    val running = out.lineSequence()
                        .firstOrNull { it.startsWith("PID:") }
                        ?.removePrefix("PID:")
                        ?.trim()
                        ?.isNotEmpty() == true
                    val fgLine = out.lineSequence()
                        .firstOrNull { it.startsWith("FG:") }
                        ?.removePrefix("FG:")
                        .orEmpty()
                    val foreground = fgLine.contains(RobloxTarget.GLOBAL.packageName) ||
                        fgLine.contains(RobloxTarget.VNG.packageName)
                    val sfBlock = out.substringAfter("SF_START\n", "")
                        .substringBefore("\nSF_END", "")
                    val sfFps = if (sfBlock.isNotBlank()) parseSurfaceFlingerLatencyFps(sfBlock) else null
                    if (sfFps != null) {
                        return@withContext FpsSample(sfFps, isRealGameFps = true, robloxRunning = running, robloxForeground = foreground)
                    }
                    val sysfsLine = out.lineSequence().firstOrNull { it.startsWith("SYSFS:") }?.removePrefix("SYSFS:")
                    val sysfsFps = sysfsLine?.let(::parseSysfsFps)
                    if (sysfsFps != null) {
                        return@withContext FpsSample(sysfsFps, isRealGameFps = false, robloxRunning = running, robloxForeground = foreground)
                    }
                    return@withContext FpsSample(readDisplayRefreshRate(context), isRealGameFps = false, robloxRunning = running, robloxForeground = foreground)
                }
            }
            FpsSample(readDisplayRefreshRate(context), isRealGameFps = false, robloxRunning = false, robloxForeground = true)
        }

    suspend fun measureRobloxPingMs(): Int? = withContext(Dispatchers.IO) {
        for ((host, port) in PING_TARGETS) {
            val ms = runCatching {
                Socket().use { socket ->
                    val startNs = System.nanoTime()
                    socket.connect(InetSocketAddress(host, port), 1800)
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).roundToInt()
                    elapsedMs.coerceIn(1, 9999)
                }
            }.getOrNull()
            if (ms != null) return@withContext ms
        }
        null
    }

    suspend fun captureScreenshot(context: Context, hasRoot: Boolean): OpResult = withContext(Dispatchers.IO) {
        if (!hasRoot) {
            return@withContext OpResult(false, "一键截图需要 Root 权限（或使用系统电源+音量减截图）")
        }
        runCatching {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Flowstrap"
            )
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
            val outFile = File(dir, "Flowstrap_$stamp.png")
            val script = """
                mkdir -p '${dir.absolutePath}'
                screencap -p '${outFile.absolutePath}'
                chmod 0644 '${outFile.absolutePath}' 2>/dev/null || true
                [ -s '${outFile.absolutePath}' ]
            """.trimIndent()
            shell(script, root = true, seconds = 10)
            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
            OpResult(true, "已保存至 Pictures/Flowstrap/${outFile.name}")
        }.getOrElse { e ->
            OpResult(false, "截图失败：${e.message?.take(80) ?: "未知错误"}")
        }
    }
}

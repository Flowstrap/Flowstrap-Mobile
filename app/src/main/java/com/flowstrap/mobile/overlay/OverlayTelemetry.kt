package com.flowstrap.mobile.overlay

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.MediaScannerConnection
import android.os.BatteryManager
import android.os.Environment
import android.view.Display
import android.os.Build
import com.flowstrap.mobile.data.real.AndroidHelper
import com.flowstrap.mobile.data.real.shell
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal data class GameLogSnapshot(
    val inGame: Boolean = false,
    val serverIp: String? = null,
    val serverPort: Int? = null,
    val datacenterId: String? = null,
    val logPingMs: Int? = null,
    val logFps: Int? = null
)

internal data class FpsSample(
    val value: Int?,
    val isRealGameFps: Boolean,
    val robloxRunning: Boolean,
    val robloxForeground: Boolean,
    val gameLog: GameLogSnapshot = GameLogSnapshot()
)

internal data class BatteryStats(
    val tempC: Float?,
    val percent: Int?
)

internal object OverlayTelemetry {
    private const val ROBLOX_EDGE_HOST = "roblox.com"
    private const val ROBLOX_EDGE_PORT = 443
    private const val LOG_METRIC_MAX_AGE_MS = 6_000L
    private val rng = SecureRandom()

    private val UDMUX_REGEX = Regex("""UDMUX Address\s*=\s*(\d{1,3}(?:\.\d{1,3}){3})\s*,\s*Port\s*=\s*(\d{1,5})""")
    private val CONN_ACCEPTED_REGEX = Regex("""Connection accepted from\s+(\d{1,3}(?:\.\d{1,3}){3})[|:](\d{1,5})""")
    private val DATACENTER_REGEX = Regex("""DatacenterId=(\d+)""")
    private val LOG_PING_REGEX = Regex(
        """(?i)(?:^|[,;|{])\s*"?(?:(?:network|data)[ _]?)?(?:ping|rtt)(?:"?\s*[:=]\s*(\d{1,4}(?:\.\d+)?)\s*ms\b|(?:[ _]?ms|\s*\(ms\))"?\s*[:=]\s*(\d{1,4}(?:\.\d+)?)(?:\s|[,;|}]|$))"""
    )
    private val LOG_FPS_REGEX = Regex(
        """(?i)(?:^|[,;|])\s*(?:render\s+)?fps\s*[:=]\s*(\d{1,4}(?:\.\d+)?)(?:\s|[,;|]|$)"""
    )
    private val PING_ICMP_RTT_REGEX = Regex("""time=([0-9]+(?:\.[0-9]+)?)\s*ms""")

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
     * Parses `dumpsys SurfaceFlinger --latency <layer>` output into real-time presented FPS
     * within the last 1 second of CLOCK_MONOTONIC time (never returning stale old frames).
     */
    internal fun parseSurfaceFlingerLatencyFps(
        output: String,
        nowMonoNs: Long = System.nanoTime()
    ): Int? {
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
        if (presentTimes.size < 2) return null
        presentTimes.sort()
        val newest = presentTimes.last()
        // Reject stale frame history (e.g. static screen / paused app with no frames in the last 1.5s)
        val referenceNow = if (nowMonoNs >= newest && (nowMonoNs - newest) < 10_000_000_000L) {
            if ((nowMonoNs - newest) > 1_500_000_000L) return null
            nowMonoNs
        } else {
            // Unit tests or devices with clock offset: anchor window to newest presented frame
            newest
        }
        val windowStart = referenceNow - 1_000_000_000L
        val recent = presentTimes.filter { it >= windowStart }
        if (recent.size >= 2) {
            val spanNs = (recent.last() - recent.first()).coerceAtLeast(1L)
            // If we have >= 400ms of real frames in the last 1s window, compute exact frame cadence;
            // if only a few frames occurred in the full 1s window (e.g. very laggy 5-20 FPS game),
            // dividing by the full window span accurately captures low FPS without inflating it.
            val effectiveSpanNs = if (referenceNow == nowMonoNs && spanNs < 600_000_000L) {
                (referenceNow - recent.first()).coerceAtLeast(spanNs)
            } else {
                spanNs
            }
            if (effectiveSpanNs >= 100_000_000L) {
                val fps = ((recent.size - 1).toDouble() * 1_000_000_000.0 / effectiveSpanNs.toDouble()).roundToInt()
                return fps.coerceIn(1, 360)
            }
        }
        return null
    }

    internal fun parseSysfsFps(raw: String): Int? {
        val m = Regex("""(\d+(?:\.\d+)?)""").find(raw) ?: return null
        return m.groupValues[1].toFloatOrNull()?.roundToInt()?.takeIf { it in 1..360 }
    }

    /**
     * Picks the true rendering BLAST SurfaceView layer for Roblox (ignoring `Background for` and `ActivityRecord` wrapper layers).
     */
    internal fun pickRobloxBlastLayer(sfListOutput: String, pkg: String): String? {
        val candidates = sfListOutput.lineSequence()
            .map(::extractSurfaceFlingerLayerName)
            .filter { it.contains(pkg) }
            .toList()
        return candidates.firstOrNull {
            it.contains("SurfaceView[$pkg/") && it.contains("(BLAST)") && !it.startsWith("Background for ")
        } ?: candidates.firstOrNull {
            it.contains("SurfaceView[$pkg/") && !it.startsWith("Background for ")
        }
    }

    /**
     * Parses the tail of Roblox Android's `_Player_*_last.log` to determine active in-game UDMUX server IP,
     * disconnect state, and any fresh in-game performance/network log metrics (aligned with Desktop `activity.rs` + `metrics.rs`).
     */
    internal fun parseRobloxPlayerLog(logText: String, nowMs: Long = System.currentTimeMillis()): GameLogSnapshot {
        var inGame = false
        var serverIp: String? = null
        var serverPort: Int? = null
        var datacenterId: String? = null
        var pendingIp: String? = null
        var pendingPort: Int? = null
        var logPingMs: Int? = null
        var logPingAt = Long.MIN_VALUE
        var logFps: Int? = null
        var logFpsAt = Long.MIN_VALUE

        for (line in logText.lineSequence()) {
            if (line.isBlank()) continue
            DATACENTER_REGEX.find(line)?.let { datacenterId = it.groupValues[1] }

            UDMUX_REGEX.find(line)?.let { m ->
                pendingIp = m.groupValues[1]
                pendingPort = m.groupValues[2].toIntOrNull()
            }

            CONN_ACCEPTED_REGEX.find(line)?.let { m ->
                inGame = true
                serverIp = m.groupValues[1]
                serverPort = m.groupValues[2].toIntOrNull()
                pendingIp = null
                pendingPort = null
            }

            if (line.contains("Client:Disconnect") ||
                line.contains("leaveUGCGameInternal") ||
                line.contains("NetworkClient:Remove")
            ) {
                inGame = false
                serverIp = null
                serverPort = null
                pendingIp = null
                pendingPort = null
                logPingMs = null
                logFps = null
            }

            // Observe fresh engine-reported Ping/FPS channels (never script [FLog::Output])
            val comma = line.indexOf(',')
            val bracketStart = if (comma > 0) line.indexOf('[', comma) else -1
            val bracketEnd = if (bracketStart > 0) line.indexOf(']', bracketStart) else -1
            if (comma > 0 && bracketStart > comma && bracketEnd > bracketStart) {
                val rawChannel = line.substring(bracketStart + 1, bracketEnd)
                val channel = when {
                    rawChannel.startsWith("FLog::") -> rawChannel.removePrefix("FLog::")
                    rawChannel.startsWith("DFLog::") -> rawChannel.removePrefix("DFLog::")
                    else -> null
                }
                if (channel != null) {
                    val perf = channel in setOf("PerformanceStats", "Performance", "Stats")
                    val net = perf || channel in setOf("Network", "NetworkStats", "NetworkClient", "RakNet", "RbxTransport")
                    val render = perf || channel in setOf("Render", "Graphics")
                    if (net || render) {
                        val body = line.substring(bracketEnd + 1).trim()
                        val tsMs = runCatching { Instant.parse(line.substring(0, comma)).toEpochMilli() }.getOrNull()
                        if (tsMs != null && (nowMs - tsMs) in 0..LOG_METRIC_MAX_AGE_MS) {
                            if (net && tsMs >= logPingAt) {
                                LOG_PING_REGEX.find(body)?.let { m ->
                                    val raw = m.groupValues[1].ifBlank { m.groupValues[2] }.toFloatOrNull()
                                    if (raw != null && raw in 0.5f..9999f) {
                                        logPingMs = raw.roundToInt()
                                        logPingAt = tsMs
                                    }
                                }
                            }
                            if (render && tsMs >= logFpsAt) {
                                LOG_FPS_REGEX.find(body)?.let { m ->
                                    val raw = m.groupValues[1].toFloatOrNull()
                                    if (raw != null && raw in 1f..2000f) {
                                        logFps = raw.roundToInt()
                                        logFpsAt = tsMs
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // If UDMUX appeared right before Connection accepted was flushed, expose pending IP only once accepted.
        return GameLogSnapshot(
            inGame = inGame && serverIp != null,
            serverIp = if (inGame) serverIp else null,
            serverPort = if (inGame) serverPort else null,
            datacenterId = if (inGame) datacenterId else null,
            logPingMs = if (inGame) logPingMs else null,
            logFps = if (inGame) logFps else null
        )
    }

    internal fun isPublicIpv4(ip: String): Boolean {
        val parts = ip.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b, c, _) = octets
        if (a == 0 || a == 10 || a == 127 || a >= 224) return false
        if (a == 100 && b in 64..127) return false
        if (a == 169 && b == 254) return false
        if (a == 172 && b in 16..31) return false
        if (a == 192 && (b == 168 || (b == 0 && c == 0) || (b == 88 && c == 99))) return false
        if (a == 198 && b in 18..19) return false
        return true
    }

    /**
     * Roblox AS22697 (128.116.0.0/17) assigns each PoP /24 both UDMUX game relays and a unicast
     * `*.roblox.com` edge VIP at `.3` (same logic as Desktop `src-tauri/src/overlay/latency.rs`).
     */
    internal fun robloxPopEdgeIp(udmuxIp: String): String? {
        val parts = udmuxIp.split('.')
        if (parts.size != 4) return null
        val a = parts[0].toIntOrNull() ?: return null
        val b = parts[1].toIntOrNull() ?: return null
        val c = parts[2].toIntOrNull() ?: return null
        if (a == 128 && b == 116 && c in 0..127) {
            return "128.116.$c.3"
        }
        return null
    }

    private fun buildMinimalTlsClientHello(host: String): ByteArray {
        val hostBytes = host.toByteArray(Charsets.US_ASCII)
        val hostLen = hostBytes.size
        val sniListLen = hostLen + 3
        val sniExtLen = sniListLen + 2

        val exts = ByteArrayOutputStream()
        // server_name (0x0000)
        exts.write(byteArrayOf(0x00, 0x00, (sniExtLen shr 8).toByte(), sniExtLen.toByte()))
        exts.write(byteArrayOf((sniListLen shr 8).toByte(), sniListLen.toByte(), 0x00))
        exts.write(byteArrayOf((hostLen shr 8).toByte(), hostLen.toByte()))
        exts.write(hostBytes)
        // supported_groups (x25519, secp256r1)
        exts.write(byteArrayOf(0x00, 0x0a, 0x00, 0x06, 0x00, 0x04, 0x00, 0x1d, 0x00, 0x17))
        // ec_point_formats (uncompressed)
        exts.write(byteArrayOf(0x00, 0x0b, 0x00, 0x02, 0x01, 0x00))
        // signature_algorithms
        exts.write(byteArrayOf(0x00, 0x0d, 0x00, 0x08, 0x00, 0x06, 0x08, 0x04, 0x04, 0x01, 0x04, 0x03))
        val extBytes = exts.toByteArray()

        val random = ByteArray(32).also { rng.nextBytes(it) }
        val body = ByteArrayOutputStream()
        body.write(byteArrayOf(0x03, 0x03)) // TLS 1.2
        body.write(random)
        body.write(0x00) // session_id len
        // cipher suites
        body.write(byteArrayOf(0x00, 0x06, 0xc0.toByte(), 0x2f, 0xc0.toByte(), 0x2b, 0x00, 0x9c.toByte()))
        body.write(byteArrayOf(0x01, 0x00)) // null compression
        body.write(byteArrayOf((extBytes.size shr 8).toByte(), extBytes.size.toByte()))
        body.write(extBytes)
        val bodyBytes = body.toByteArray()

        val bodyLen = bodyBytes.size
        val recordLen = bodyLen + 4
        val record = ByteArrayOutputStream()
        record.write(byteArrayOf(0x16, 0x03, 0x01, (recordLen shr 8).toByte(), recordLen.toByte()))
        record.write(0x01) // ClientHello
        record.write(byteArrayOf((bodyLen shr 16).toByte(), (bodyLen shr 8).toByte(), bodyLen.toByte()))
        record.write(bodyBytes)
        return record.toByteArray()
    }

    /**
     * Measures true end-to-end TLS ClientHello -> ServerHello RTT (not local TCP connect SYN-ACK),
     * so VPN / Clash TUN adapters cannot fake 1–20ms local handshake times.
     */
    internal fun measureTlsServerHelloRtt(
        address: InetAddress,
        port: Int = ROBLOX_EDGE_PORT,
        sniHost: String = ROBLOX_EDGE_HOST,
        timeoutMs: Int = 1800
    ): Int? = runCatching {
        Socket().use { socket ->
            socket.tcpNoDelay = true
            socket.soTimeout = timeoutMs
            socket.connect(InetSocketAddress(address, port), timeoutMs)
            val hello = buildMinimalTlsClientHello(sniHost)
            val startNs = System.nanoTime()
            socket.getOutputStream().write(hello)
            socket.getOutputStream().flush()
            val head = ByteArray(6)
            DataInputStream(socket.getInputStream()).readFully(head)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000.0).roundToInt()
            // Require TLS Handshake (0x16), TLS 1.x (0x03), ServerHello (0x02)
            if (head[0].toInt() != 0x16 || head[1].toInt() != 0x03 || head[5].toInt() != 0x02) {
                return@runCatching null
            }
            val isPublic = address is Inet4Address && isPublicIpv4(address.hostAddress ?: "")
            if (isPublic && elapsedMs <= 0) return@runCatching null
            elapsedMs.coerceIn(1, 9999)
        }
    }.getOrNull()

    /**
     * Measures live RTT to the active Roblox in-game server (UDMUX IP from live Player log),
     * mirroring Desktop's `latency.rs` strategy:
     * 1. Same-/24 Roblox PoP Edge VIP (`128.116.<c>.3:443`) TLS ClientHello->ServerHello RTT (immune to TUN SYN-ACK faking).
     * 2. Direct ICMP echo (rejecting synthetic 0–1ms TUN replies).
     */
    suspend fun measureInGameServerPingMs(serverIp: String, hasRoot: Boolean): Int? = withContext(Dispatchers.IO) {
        if (!isPublicIpv4(serverIp)) return@withContext null

        // Priority 1: Roblox AS22697 same-/24 PoP Edge VIP TLS ClientHello -> ServerHello RTT
        robloxPopEdgeIp(serverIp)?.let { edgeIp ->
            val edgeAddr = runCatching { InetAddress.getByName(edgeIp) }.getOrNull()
            if (edgeAddr != null) {
                val rtt = measureTlsServerHelloRtt(edgeAddr, ROBLOX_EDGE_PORT, ROBLOX_EDGE_HOST)
                if (rtt != null) return@withContext rtt
            }
        }

        // Priority 2: Direct ICMP ping to game server IP (or PoP edge), rejecting synthetic 0–1ms TUN replies
        if (hasRoot) {
            val targets = listOfNotNull(serverIp, robloxPopEdgeIp(serverIp)).distinct()
            for (ip in targets) {
                val out = runCatching { shell("ping -c 1 -W 1 '$ip' 2>/dev/null || true", root = true, seconds = 2) }.getOrNull()
                val ms = out?.let { PING_ICMP_RTT_REGEX.find(it)?.groupValues?.get(1)?.toFloatOrNull()?.roundToInt() }
                if (ms != null && ms in 2..9999) {
                    return@withContext ms
                }
            }
        }
        null
    }

    /**
     * Non-Root fallback when Roblox Player log cannot be read: measures real end-to-end TLS
     * ClientHello -> ServerHello RTT to roblox.com (still immune to local VPN/TUN SYN-ACK faking).
     */
    suspend fun measureFallbackRobloxTlsPingMs(): Int? = withContext(Dispatchers.IO) {
        val addr = runCatching { InetAddress.getByName(ROBLOX_EDGE_HOST) }.getOrNull() ?: return@withContext null
        measureTlsServerHelloRtt(addr, ROBLOX_EDGE_PORT, ROBLOX_EDGE_HOST)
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
                        raw_layer=`dumpsys SurfaceFlinger --list 2>/dev/null | grep -F "SurfaceView[$pkg/" | grep -F "(BLAST)" | grep -v "Background for " | head -n 1 || true`
                        if [ -z "${'$'}raw_layer" ]; then
                            raw_layer=`dumpsys SurfaceFlinger --list 2>/dev/null | grep -F "SurfaceView[$pkg/" | grep -v "Background for " | head -n 1 || true`
                        fi
                        layer=`printf '%s\n' "${'$'}raw_layer" | sed 's/^RequestedLayerState{//; s/ parentId=.*//; s/}$//'`
                        if [ -n "${'$'}layer" ]; then
                            echo "SF_START"
                            dumpsys SurfaceFlinger --latency "${'$'}layer" 2>/dev/null || true
                            echo "SF_END"
                        fi
                        latest_log=`ls -t /data/user/0/$pkg/files/appData/logs/*_Player_*.log 2>/dev/null | head -n 1 || true`
                        if [ -n "${'$'}latest_log" ] && [ -r "${'$'}latest_log" ]; then
                            echo "LOG_START"
                            tail -c 65536 "${'$'}latest_log" 2>/dev/null | grep -E 'UDMUX Address|Connection accepted|Client:Disconnect|leaveUGCGameInternal|NetworkClient:Remove|DatacenterId=|PerformanceStats|NetworkStats|RbxTransport' | tail -n 40 || true
                            echo "LOG_END"
                        fi
                    fi
                    for p in /sys/class/drm/card0-sde-crtc-0/measured_fps /sys/class/drm/sde-crtc-0/measured_fps /sys/devices/platform/soc/*/drm/card0/card0-sde-crtc-0/measured_fps /sys/class/graphics/fb0/measured_fps; do
                        if [ -r "${'$'}p" ]; then
                            echo "HWFPS:`cat "${'$'}p" 2>/dev/null | head -n 1`"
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
                    val logBlock = out.substringAfter("LOG_START\n", "")
                        .substringBefore("\nLOG_END", "")
                    val gameLog = if (running && logBlock.isNotBlank()) parseRobloxPlayerLog(logBlock) else GameLogSnapshot()
                    val sfBlock = out.substringAfter("SF_START\n", "")
                        .substringBefore("\nSF_END", "")
                    val sfFps = if (sfBlock.isNotBlank()) parseSurfaceFlingerLatencyFps(sfBlock) else null
                    val hwFpsLine = out.lineSequence().firstOrNull { it.startsWith("HWFPS:") }?.removePrefix("HWFPS:")
                    val hwFps = hwFpsLine?.let(::parseSysfsFps)
                    val bestRealFps = sfFps ?: gameLog.logFps ?: hwFps
                    if (bestRealFps != null) {
                        return@withContext FpsSample(bestRealFps, isRealGameFps = true, robloxRunning = running, robloxForeground = foreground, gameLog = gameLog)
                    }
                    return@withContext FpsSample(readDisplayRefreshRate(context), isRealGameFps = false, robloxRunning = running, robloxForeground = foreground, gameLog = gameLog)
                }
            }
            FpsSample(readDisplayRefreshRate(context), isRealGameFps = false, robloxRunning = false, robloxForeground = true)
        }

    suspend fun captureScreenshot(context: Context, helper: AndroidHelper?): OpResult = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val fileName = "Flowstrap_$stamp.png"
        val mode = helper?.status?.value?.mode ?: PrivilegeMode.NONE

        if (helper != null && mode != PrivilegeMode.NONE) {
            val shellAttempt = runCatching {
                helper.captureScreenshot(fileName)
                val outFile = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "Flowstrap/$fileName"
                )
                MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), arrayOf("image/png"), null)
                OpResult(true, "已保存至 Pictures/Flowstrap/$fileName（${mode.shortLabel}）")
            }
            if (shellAttempt.isSuccess) {
                return@withContext shellAttempt.getOrThrow()
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !FlowstrapScreenshotAccessibilityService.isEnabled(context)) {
                val e = shellAttempt.exceptionOrNull()
                return@withContext OpResult(false, "截图失败：${e?.message?.take(80) ?: "未知错误"}")
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && FlowstrapScreenshotAccessibilityService.isEnabled(context)) {
            return@withContext FlowstrapScreenshotAccessibilityService.captureToGallery(context, fileName)
        }

        OpResult(false, "请连接 Shizuku / ADB，或在引擎页叠加层设置中开启免 Root 无障碍截图")
    }
}

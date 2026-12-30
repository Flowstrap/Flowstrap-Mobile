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
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal data class GameLogSnapshot(
    val inGame: Boolean = false,
    val serverIp: String? = null,
    val serverPort: Int? = null,
    val datacenterId: String? = null,
    val logPingMs: Int? = null,
    val logFps: Int? = null
)

internal data class LayerFrameCounter(
    val layerId: String,
    val frameNumber: Long
)

internal data class FpsSample(
    val value: Int?,
    val isRealGameFps: Boolean,
    val robloxRunning: Boolean,
    val robloxForeground: Boolean,
    val gameLog: GameLogSnapshot = GameLogSnapshot(),
    val hasPrivilegedSampler: Boolean = false,
    val layerFrame: LayerFrameCounter? = null,
    val sampledMonoNs: Long = 0L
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

    internal data class ParsedLayerFps(
        val fps: Int,
        val newestNs: Long,
        val sampleCount: Int
    )

    /**
     * Parses `dumpsys SurfaceFlinger --latency <layer>` output into real-time presented FPS
     * within the last 1 second of CLOCK_MONOTONIC time (never returning stale old frames).
     *
     * Handles:
     * - 60 / 90 / 120 / 144 / 240+ FPS (127-frame ring buffer spans only ~525ms at 240 FPS;
     *   never dilutes dense frame bursts with shell round-trip latency).
     * - Predictive future `actualPresentTime` timestamps up to +500ms ahead of `nowMonoNs`.
     * - Drivers/ROMs emitting `0` or `INT64_MAX` in column 1 by falling back to `frameReady`
     *   (column 2) or `desiredPresent` (column 0).
     */
    internal fun parseSurfaceFlingerLatencyDetail(
        output: String,
        nowMonoNs: Long = System.nanoTime()
    ): ParsedLayerFps? {
        val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size < 3) return null
        val col0 = mutableListOf<Long>()
        val col1 = mutableListOf<Long>()
        val col2 = mutableListOf<Long>()
        for (i in 1 until lines.size) {
            val cols = lines[i].split(Regex("\\s+"))
            if (cols.size < 3) continue
            val c0 = cols[0].toLongOrNull() ?: 0L
            val c1 = cols[1].toLongOrNull() ?: 0L
            val c2 = cols[2].toLongOrNull() ?: 0L
            if (c0 > 0L && c0 < Long.MAX_VALUE / 2L) col0 += c0
            if (c1 > 0L && c1 < Long.MAX_VALUE / 2L) col1 += c1
            if (c2 > 0L && c2 < Long.MAX_VALUE / 2L) col2 += c2
        }
        val chosen = when {
            col1.size >= 2 -> col1
            col2.size >= 2 -> col2
            col0.size >= 2 -> col0
            col1.size == 1 -> col1
            col2.size == 1 -> col2
            else -> return null
        }
        val presentTimes = chosen.distinct().sorted()
        if (presentTimes.isEmpty()) return null
        val newest = presentTimes.last()

        // SurfaceFlinger predictive VSync scheduling can place actualPresentTime 10–50ms ahead
        // of CLOCK_MONOTONIC `nowMonoNs`. Only reject genuinely stale frame history (>1.5s old).
        val deltaFromNow = nowMonoNs - newest
        val clockAligned = deltaFromNow in -500_000_000L..10_000_000_000L
        if (clockAligned && deltaFromNow > 1_500_000_000L) return null
        val referenceNow = if (clockAligned && deltaFromNow > 0L) nowMonoNs else newest

        val windowStart = referenceNow - 1_000_000_000L
        val recent = presentTimes.filter { it >= windowStart }
        if (recent.isEmpty()) return null
        if (recent.size == 1) {
            return ParsedLayerFps(fps = 1, newestNs = newest, sampleCount = 1)
        }
        val spanNs = (recent.last() - recent.first()).coerceAtLeast(1L)
        // High-FPS games (120–240+ FPS) fill SurfaceFlinger's 127-frame ring buffer in <1s (525ms at 240 FPS).
        // Only extend the span to `referenceNow` for genuinely low/stalling frame rates (<30 frames in window
        // AND a real >200ms presentation drought since the last frame) so shell latency never depresses 144/240 FPS.
        val effectiveSpanNs = if (clockAligned && recent.size < 30 && deltaFromNow > 200_000_000L) {
            (referenceNow - recent.first()).coerceAtLeast(spanNs)
        } else {
            spanNs
        }
        if (effectiveSpanNs >= 50_000_000L) {
            val fps = ((recent.size - 1).toDouble() * 1_000_000_000.0 / effectiveSpanNs.toDouble()).roundToInt()
            return ParsedLayerFps(
                fps = fps.coerceIn(1, 360),
                newestNs = newest,
                sampleCount = recent.size
            )
        }
        return null
    }

    internal fun parseSurfaceFlingerLatencyFps(
        output: String,
        nowMonoNs: Long = System.nanoTime()
    ): Int? = parseSurfaceFlingerLatencyDetail(output, nowMonoNs)?.fps

    /**
     * Parses multi-layer `SF_LAYER_BEGIN:<layer>` ... `SF_LAYER_END` blocks emitted by
     * `buildSampleOverlayTelemetryScript` and selects the freshest actively rendering layer.
     */
    internal fun parseMultiLayerSurfaceFlingerFps(
        rawOutput: String,
        nowMonoNs: Long = System.nanoTime()
    ): Int? {
        var best: ParsedLayerFps? = null
        var bestIsBlast = false
        val lines = rawOutput.lines()
        var idx = 0
        while (idx < lines.size) {
            val line = lines[idx]
            if (line.startsWith("SF_LAYER_BEGIN:")) {
                val layerName = line.removePrefix("SF_LAYER_BEGIN:")
                val isBlast = layerName.contains("SurfaceView[") && layerName.contains("BLAST")
                val block = StringBuilder()
                idx++
                while (idx < lines.size && lines[idx] != "SF_LAYER_END") {
                    block.appendLine(lines[idx])
                    idx++
                }
                val parsed = parseSurfaceFlingerLatencyDetail(block.toString(), nowMonoNs)
                if (parsed != null) {
                    val better = when {
                        best == null -> true
                        // Prefer clearly fresher presentation (>250ms newer)
                        parsed.newestNs > best.newestNs + 250_000_000L -> true
                        best.newestNs > parsed.newestNs + 250_000_000L -> false
                        // Among equally fresh layers, prefer BLAST SurfaceView then richer frame history
                        isBlast && !bestIsBlast -> true
                        !isBlast && bestIsBlast -> false
                        else -> parsed.sampleCount > best.sampleCount
                    }
                    if (better) {
                        best = parsed
                        bestIsBlast = isBlast
                    }
                }
            }
            idx++
        }
        if (best != null) return best.fps
        // Legacy single-layer block fallback
        val legacy = rawOutput.substringAfter("SF_START\n", "").substringBefore("\nSF_END", "")
        return if (legacy.isNotBlank()) parseSurfaceFlingerLatencyFps(legacy, nowMonoNs) else null
    }

    /**
     * Fallback parser for `dumpsys gfxinfo <pkg> framestats` (`---PROFILEDATA---` CSV).
     * Extracts valid completed frame timestamps (Flags==0, FrameCompleted col 13) in the last 1s.
     */
    internal fun parseGfxInfoFramestatsFps(
        gfxOutput: String,
        nowMonoNs: Long = System.nanoTime()
    ): Int? {
        val completed = mutableListOf<Long>()
        var inData = false
        for (raw in gfxOutput.lineSequence()) {
            val line = raw.trim()
            if (line == "---PROFILEDATA---") {
                inData = !inData
                continue
            }
            if (!inData || line.isEmpty() || line.startsWith("Flags,")) continue
            val cols = line.split(',')
            if (cols.size < 14) continue
            val flags = cols[0].trim().toLongOrNull() ?: continue
            if (flags != 0L) continue
            val frameDone = cols[13].trim().toLongOrNull() ?: continue
            if (frameDone > 0L && frameDone < Long.MAX_VALUE / 2L) {
                completed += frameDone
            }
        }
        if (completed.size < 2) return null
        val sorted = completed.distinct().sorted()
        val newest = sorted.last()
        val deltaFromNow = nowMonoNs - newest
        val clockAligned = deltaFromNow in -500_000_000L..10_000_000_000L
        if (clockAligned && deltaFromNow > 1_500_000_000L) return null
        val referenceNow = if (clockAligned && deltaFromNow > 0L) nowMonoNs else newest
        val recent = sorted.filter { it >= referenceNow - 1_000_000_000L }
        if (recent.size < 2) return if (recent.size == 1) 1 else null
        val spanNs = (recent.last() - recent.first()).coerceAtLeast(1L)
        val effectiveSpanNs = if (clockAligned && recent.size < 30 && deltaFromNow > 200_000_000L) {
            (referenceNow - recent.first()).coerceAtLeast(spanNs)
        } else {
            spanNs
        }
        if (effectiveSpanNs < 50_000_000L) return null
        return ((recent.size - 1).toDouble() * 1_000_000_000.0 / effectiveSpanNs.toDouble())
            .roundToInt()
            .coerceIn(1, 360)
    }

    private val SF_LAYER_ID_REGEX = Regex("""Layer\s+\[(\d+)\]\s+(.+)""")
    private val SF_FRAME_NUM_REGEX = Regex("""\bframe=(\d+)\b""")

    /**
     * Parses `SF_FRAME_START` ... `SF_FRAME_END` output from `dumpsys SurfaceFlinger --layers`
     * to extract the active BLAST SurfaceView's monotonic `frame=<N>` counter.
     * Works across Android 13–17 (including HyperOS / OriginOS where `--latency` can be empty)
     * and scales cleanly to 240–360+ FPS with zero ring-buffer wraparound.
     */
    internal fun parseSurfaceFlingerLayerFrame(rawOutput: String): LayerFrameCounter? {
        val block = rawOutput.substringAfter("SF_FRAME_START\n", "").substringBefore("\nSF_FRAME_END", "")
        if (block.isBlank()) return null
        var currentLayerId: String? = null
        var currentIsBlast = false
        var best: LayerFrameCounter? = null
        var bestIsBlast = false
        var bestVisible = false

        for (rawLine in block.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line == "--") continue
            val layerMatch = SF_LAYER_ID_REGEX.find(line)
            if (layerMatch != null) {
                currentLayerId = layerMatch.groupValues[1]
                val desc = layerMatch.groupValues[2]
                currentIsBlast = desc.contains("BLAST") && !desc.contains("Background for")
                continue
            }
            val id = currentLayerId ?: continue
            val frameNum = SF_FRAME_NUM_REGEX.find(line)?.groupValues?.get(1)?.toLongOrNull() ?: continue
            val visible = line.startsWith("visible")
            val better = when {
                best == null -> true
                currentIsBlast && !bestIsBlast -> true
                !currentIsBlast && bestIsBlast -> false
                visible && !bestVisible -> true
                !visible && bestVisible -> false
                else -> frameNum > best.frameNumber
            }
            if (better) {
                best = LayerFrameCounter(layerId = id, frameNumber = frameNum)
                bestIsBlast = currentIsBlast
                bestVisible = visible
            }
        }
        return best
    }

    internal fun computeFrameCounterFps(
        prev: LayerFrameCounter,
        prevMonoNs: Long,
        curr: LayerFrameCounter,
        currMonoNs: Long
    ): Int? {
        if (prev.layerId != curr.layerId) return null
        val dtNs = currMonoNs - prevMonoNs
        if (dtNs < 200_000_000L || dtNs > 4_000_000_000L) return null
        val dFrames = curr.frameNumber - prev.frameNumber
        if (dFrames <= 0L) return null
        return ((dFrames.toDouble() * 1_000_000_000.0) / dtNs.toDouble())
            .roundToInt()
            .coerceIn(1, 999)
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

    suspend fun sampleFps(context: Context, target: RobloxTarget, helper: AndroidHelper?): FpsSample =
        withContext(Dispatchers.IO) {
            val mode = helper?.status?.value?.mode ?: PrivilegeMode.NONE
            if (helper != null && mode != PrivilegeMode.NONE) {
                val out = runCatching { helper.sampleOverlayTelemetry(target) }.getOrNull()
                if (out != null) {
                    val nowMonoNs = System.nanoTime()
                    val running = out.lineSequence()
                        .firstOrNull { it.startsWith("PID:") }
                        ?.removePrefix("PID:")
                        ?.trim()
                        ?.isNotEmpty() == true
                    val fgBlock = out.substringAfter("FG_START\n", "")
                        .substringBefore("\nFG_END", "")
                        .ifBlank {
                            out.lineSequence().firstOrNull { it.startsWith("FG:") }?.removePrefix("FG:").orEmpty()
                        }
                    val foreground = RobloxTarget.entries.any { fgBlock.contains(it.packageName) }
                    val logBlock = out.substringAfter("LOG_START\n", "")
                        .substringBefore("\nLOG_END", "")
                    val gameLog = if (running && logBlock.isNotBlank()) parseRobloxPlayerLog(logBlock) else GameLogSnapshot()
                    val layerFrame = if (running) parseSurfaceFlingerLayerFrame(out) else null
                    val sfFps = if (running && layerFrame == null) parseMultiLayerSurfaceFlingerFps(out, nowMonoNs) else null
                    val gfxBlock = out.substringAfter("GFX_START\n", "")
                        .substringBefore("\nGFX_END", "")
                    val gfxFps = if (running && layerFrame == null && sfFps == null && gfxBlock.isNotBlank()) {
                        parseGfxInfoFramestatsFps(gfxBlock, nowMonoNs)
                    } else null
                    val bestRealFps = sfFps ?: gameLog.logFps ?: gfxFps
                    if (bestRealFps != null) {
                        return@withContext FpsSample(
                            value = bestRealFps,
                            isRealGameFps = true,
                            robloxRunning = running,
                            robloxForeground = foreground,
                            gameLog = gameLog,
                            hasPrivilegedSampler = true,
                            layerFrame = layerFrame,
                            sampledMonoNs = nowMonoNs
                        )
                    }
                    // Privileged sampler is active: NEVER fabricate panel refresh rate as game FPS.
                    return@withContext FpsSample(
                        value = if (running && foreground) null else readDisplayRefreshRate(context),
                        isRealGameFps = false,
                        robloxRunning = running,
                        robloxForeground = foreground,
                        gameLog = gameLog,
                        hasPrivilegedSampler = true,
                        layerFrame = layerFrame,
                        sampledMonoNs = nowMonoNs
                    )
                }
            }
            FpsSample(
                value = readDisplayRefreshRate(context),
                isRealGameFps = false,
                robloxRunning = false,
                robloxForeground = true,
                hasPrivilegedSampler = false
            )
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
                OpResult(true, AppStrings.get(R.string.ovl_telemetry_f91d01, "已保存至 Pictures/Flowstrap/$fileName（${mode.shortLabel}）", fileName, mode.shortLabel))
            }
            if (shellAttempt.isSuccess) {
                return@withContext shellAttempt.getOrThrow()
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !FlowstrapScreenshotAccessibilityService.isEnabled(context)) {
                val e = shellAttempt.exceptionOrNull()
                return@withContext OpResult(false, AppStrings.get(R.string.ovl_telemetry_71b17d, "截图失败：${e?.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")}", e?.message?.take(80) ?: AppStrings.get(R.string.fallback_unknown_error, "未知错误")))
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && FlowstrapScreenshotAccessibilityService.isEnabled(context)) {
            return@withContext FlowstrapScreenshotAccessibilityService.captureToGallery(context, fileName)
        }

        OpResult(false, AppStrings.get(R.string.ovl_telemetry_ffa467, "请连接 Shizuku / ADB，或在引擎页叠加层设置中开启免 Root 无障碍截图"))
    }
}

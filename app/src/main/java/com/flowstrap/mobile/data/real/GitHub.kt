package com.flowstrap.mobile.data.real

import kotlinx.serialization.json.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HttpsURLConnection
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal fun JsonObject.string(name: String) = (this[name] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content.orEmpty()
internal fun JsonObject.rows(name: String) = (this[name] as? JsonArray).orEmpty().map { it.jsonObject }
internal fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
internal fun File.sha256(): String = inputStream().use { input ->
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(65536)
    while (true) {
        val n = input.read(buffer)
        if (n < 0) break
        hash.update(buffer, 0, n)
    }
    hash.digest().hex()
}

internal data class DownloadTransferStats(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Long,
    val routeLabel: String,
    val threads: Int
)

/**
 * No account, cookies or bearer credentials.
 * Uses vetted HTTPS domestic acceleration mirrors (jsDelivr / gh-proxy) with automatic fallback
 * to GitHub's origin servers, plus 4-stream HTTP Range parallel chunking for large payloads.
 * Every downloaded payload is still verified by Git SHA-1 or SHA-256.
 */
internal object GitHub {
    private val RAW_GITHUB_PATH = Regex("^/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/(.+)$")
    private val GOOGLE_FONTS_PATH = Regex("^/google/fonts/[0-9a-f]{40}/ofl/[^?#]+\\.(?:ttf|otf)$")
    private val NIGHTLY_ARTIFACT_PATH = Regex("^/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/actions/artifacts/([1-9][0-9]*)\\.zip$")
    private val CONTENT_RANGE_PATTERN = Regex("^bytes\\s+(\\d+)-(\\d+)/(\\d+)$", RegexOption.IGNORE_CASE)
    private const val PARALLEL_THRESHOLD_BYTES = 2L shl 20
    private const val PARALLEL_STREAMS = 4

    private fun isOriginHost(host: String): Boolean =
        host == "github.com" ||
            host == "api.github.com" ||
            host == "nightly.link" ||
            host.endsWith(".githubusercontent.com") ||
            host.endsWith(".blob.core.windows.net")

    private fun isMirrorHost(host: String): Boolean =
        host == "dl.flowstrap.app" ||
            host == "fastly.jsdelivr.net" ||
            host == "cdn.jsdelivr.net" ||
            host == "gh-proxy.org" ||
            host == "cdn.gh-proxy.org" ||
            host == "hk.gh-proxy.org"

    private fun isFlowstrapProxyTarget(url: URL): Boolean {
        val host = url.host.lowercase()
        val path = url.path
        return when (host) {
            "github.com" ->
                path.startsWith("/Flowstrap/Flowstrap/releases/download/") ||
                    path.startsWith("/Flowstrap/Flowstrap-Mobile/releases/download/") ||
                    path.startsWith("/Flowstrap/Flowstrap/archive/") ||
                    path.startsWith("/Flowstrap/Flowstrap-Mobile/archive/") ||
                    path.startsWith("/Yatmt/CRD-APK/releases/download/")
            "raw.githubusercontent.com" ->
                path.startsWith("/Flowstrap/Flowstrap/") ||
                    path.startsWith("/Flowstrap/Flowstrap-Mobile/") ||
                    path.startsWith("/klikos-modloader/marketplace/") ||
                    GOOGLE_FONTS_PATH.matches(path)
            "api.github.com" ->
                path.startsWith("/repos/Flowstrap/Flowstrap/releases") ||
                    path.startsWith("/repos/Flowstrap/Flowstrap/actions/") ||
                    path.startsWith("/repos/Flowstrap/Flowstrap-Mobile/releases") ||
                    path.startsWith("/repos/Flowstrap/Flowstrap-Mobile/actions/") ||
                    path.startsWith("/repos/Yatmt/CRD-APK/releases") ||
                    path.startsWith("/repos/klikos-modloader/marketplace/git/trees/") ||
                    path.startsWith("/repos/klikos-modloader/marketplace/contents/")
            else -> false
        }
    }

    internal fun flowstrapProxyUrl(targetUrl: String): String =
        "https://dl.flowstrap.app/api/proxy?url=" + URLEncoder.encode(targetUrl, "UTF-8")

    private fun requireTrustedUrl(url: URL, allowMirrors: Boolean) {
        val host = url.host.lowercase()
        val hostOk = isOriginHost(host) || (allowMirrors && isMirrorHost(host))
        require(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) && hostOk) {
            AppStrings.get(R.string.data_github_2df9f8, "非受信任的 GitHub 下载地址")
        }
    }

    internal fun routeLabel(url: String): String = when (runCatching { URL(url).host.lowercase() }.getOrDefault("")) {
        "dl.flowstrap.app" -> "Flowstrap CDN"
        "cdn.gh-proxy.org" -> "GH Proxy CDN"
        "gh-proxy.org" -> "GH Proxy"
        "hk.gh-proxy.org" -> AppStrings.get(R.string.data_github_d0626a, "GH Proxy 香港")
        "fastly.jsdelivr.net", "cdn.jsdelivr.net" -> "jsDelivr"
        "nightly.link" -> "nightly.link"
        else -> AppStrings.get(R.string.data_github_dfcab0, "GitHub 直连")
    }

    /**
     * Build ordered HTTPS routes preferring Flowstrap's own China-optimized Vercel CDN node first,
     * then vetted domestic mirrors before falling back to GitHub origin.
     * Uses `/api/proxy?url=<encoded>` to avoid an extra Vercel 308 slash-normalization redirect.
     */
    fun candidates(url: String): List<String> {
        val parsed = URL(url)
        requireTrustedUrl(parsed, allowMirrors = false)
        val host = parsed.host.lowercase()
        val routes = LinkedHashSet<String>()
        if (isFlowstrapProxyTarget(parsed)) {
            routes.add(flowstrapProxyUrl(url))
        }
        when (host) {
            "raw.githubusercontent.com" -> {
                val match = if (parsed.query == null) RAW_GITHUB_PATH.matchEntire(parsed.path) else null
                if (match != null) {
                    val (owner, repo, ref, path) = match.destructured
                    routes.add("https://fastly.jsdelivr.net/gh/$owner/$repo@$ref/$path")
                    routes.add("https://gh-proxy.org/$url")
                    routes.add("https://cdn.jsdelivr.net/gh/$owner/$repo@$ref/$path")
                    routes.add("https://cdn.gh-proxy.org/$url")
                } else {
                    routes.add("https://gh-proxy.org/$url")
                    routes.add("https://cdn.gh-proxy.org/$url")
                }
            }
            "api.github.com" -> {
                routes.add("https://gh-proxy.org/$url")
                routes.add("https://hk.gh-proxy.org/$url")
            }
            "github.com" -> {
                routes.add("https://cdn.gh-proxy.org/$url")
                routes.add("https://gh-proxy.org/$url")
                routes.add("https://hk.gh-proxy.org/$url")
            }
            "nightly.link" -> {
                val match = if (parsed.query == null) NIGHTLY_ARTIFACT_PATH.matchEntire(parsed.path) else null
                if (match != null) {
                    val (owner, repo, artifactId) = match.destructured
                    val apiZip = "https://api.github.com/repos/$owner/$repo/actions/artifacts/$artifactId/zip"
                    if ((owner.equals("Flowstrap", ignoreCase = true) && repo.equals("Flowstrap", ignoreCase = true)) ||
                        (owner.equals("Flowstrap", ignoreCase = true) && repo.equals("Flowstrap-Mobile", ignoreCase = true))
                    ) {
                        routes.add(flowstrapProxyUrl(url))
                    }
                    routes.add("https://cdn.gh-proxy.org/$apiZip")
                    routes.add("https://gh-proxy.org/$apiZip")
                    routes.add("https://hk.gh-proxy.org/$apiZip")
                }
            }
        }
        routes.add(url)
        return routes.toList()
    }

    internal fun computeChunkRanges(totalSize: Long, streams: Int = PARALLEL_STREAMS): List<LongRange> {
        require(totalSize > 0 && streams >= 1)
        if (streams == 1 || totalSize < PARALLEL_THRESHOLD_BYTES) return listOf(0L until totalSize)
        val chunkSize = totalSize / streams
        return List(streams) { idx ->
            val start = idx * chunkSize
            val endExclusive = if (idx == streams - 1) totalSize else (idx + 1) * chunkSize
            start until endExclusive
        }
    }

    private data class OpenedStream(
        val connection: HttpsURLConnection,
        val finalUrl: String,
        val status: Int,
        val contentLength: Long,
        val rangeStart: Long,
        val rangeEndInclusive: Long,
        val totalSize: Long
    )

    private fun openConnection(
        url: String,
        limit: Long,
        isMirror: Boolean,
        rangeStart: Long? = null,
        rangeEndInclusive: Long? = null
    ): OpenedStream {
        var current = URL(url)
        repeat(6) {
            requireTrustedUrl(current, allowMirrors = true)
            val connection = current.openConnection() as HttpsURLConnection
            var handoff = false
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = if (isMirror) 6000 else 10000
                connection.readTimeout = if (isMirror) 15000 else 20000
                connection.setRequestProperty("User-Agent", "Flowstrap-Mobile")
                connection.setRequestProperty("Accept-Encoding", "identity")
                if (rangeStart != null && rangeEndInclusive != null) {
                    connection.setRequestProperty("Range", "bytes=$rangeStart-$rangeEndInclusive")
                }
                when (val status = connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        current = URL(current, connection.getHeaderField("Location") ?: error(AppStrings.get(R.string.data_github_21c0c7, "无效的重定向")))
                        return@repeat
                    }
                    200 -> {
                        val size = connection.contentLengthLong
                        require(size <= limit) { AppStrings.get(R.string.data_github_09bf37, "下载文件过大") }
                        handoff = true
                        return OpenedStream(
                            connection = connection,
                            finalUrl = current.toString(),
                            status = 200,
                            contentLength = size,
                            rangeStart = 0L,
                            rangeEndInclusive = if (size > 0) size - 1 else -1L,
                            totalSize = size
                        )
                    }
                    206 -> {
                        val crHeader = connection.getHeaderField("Content-Range").orEmpty().trim()
                        val m = CONTENT_RANGE_PATTERN.matchEntire(crHeader) ?: error(AppStrings.get(R.string.data_github_1b1568, "服务端返回了无效的 Content-Range"))
                        val start = m.groupValues[1].toLong()
                        val end = m.groupValues[2].toLong()
                        val total = m.groupValues[3].toLong()
                        require(total in 1..limit && start <= end && end < total) { AppStrings.get(R.string.data_github_97ec16, "下载分段范围异常") }
                        if (rangeStart != null && rangeEndInclusive != null) {
                            require(start == rangeStart && end == rangeEndInclusive) { AppStrings.get(R.string.data_github_9f5ce9, "服务端返回的分段位置不符") }
                        }
                        val len = connection.contentLengthLong
                        val expectedLen = end - start + 1
                        require(len < 0 || len == expectedLen) { AppStrings.get(R.string.data_github_6dc517, "分段大小不符") }
                        handoff = true
                        return OpenedStream(
                            connection = connection,
                            finalUrl = current.toString(),
                            status = 206,
                            contentLength = expectedLen,
                            rangeStart = start,
                            rangeEndInclusive = end,
                            totalSize = total
                        )
                    }
                    401, 403 -> error(if ("/artifacts/" in url) AppStrings.get(R.string.data_github_b33581, "GitHub 限制匿名下载此 Actions 构建，请使用已发布的 APK") else AppStrings.get(R.string.data_github_4f7152, "GitHub 暂时拒绝访问，请检查网络或稍后重试（$status）", status))
                    else -> error(AppStrings.get(R.string.data_github_4da144, "GitHub 请求失败（HTTP $status）", status))
                }
            } finally {
                if (!handoff) connection.disconnect()
            }
        }
        error(AppStrings.get(R.string.data_github_26b479, "GitHub 重定向次数过多"))
    }

    private fun <T> fetchSingle(url: String, limit: Long, isMirror: Boolean, read: (InputStream, Long) -> T): T {
        val opened = openConnection(url, limit, isMirror)
        return try {
            opened.connection.inputStream.use { read(it, opened.contentLength) }
        } finally {
            opened.connection.disconnect()
        }
    }

    private fun <T> withFallback(url: String, block: (candidate: String, isMirror: Boolean) -> T): T {
        val routes = candidates(url)
        var lastError: Throwable? = null
        for ((index, candidate) in routes.withIndex()) {
            val isMirror = index < routes.lastIndex
            try {
                return block(candidate, isMirror)
            } catch (e: Throwable) {
                if (e is Error) throw e
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException(AppStrings.get(R.string.data_github_03f54b, "GitHub 请求失败"))
    }

    fun text(url: String, limit: Long = 8L shl 20): String = withFallback(url) { candidate, isMirror ->
        fetchSingle(candidate, limit, isMirror) { input, _ ->
            ByteArrayOutputStream().also { input.copyLimited(it, limit) }.toString("UTF-8")
        }
    }

    fun json(url: String): JsonElement = withFallback(url) { candidate, isMirror ->
        val raw = fetchSingle(candidate, 8L shl 20, isMirror) { input, _ ->
            ByteArrayOutputStream().also { input.copyLimited(it, 8L shl 20) }.toString("UTF-8")
        }
        Json.parseToJsonElement(raw)
    }

    fun download(
        url: String,
        file: File,
        max: Long,
        expectedSize: Long = -1L,
        verify: (File) -> Unit = {},
        onBytes: ((downloaded: Long, total: Long) -> Unit)? = null,
        onStats: ((DownloadTransferStats) -> Unit)? = null,
        progress: (Float) -> Unit = {}
    ) = withFallback(url) { candidate, isMirror ->
        val label = routeLabel(candidate)
        val fallbackTotal = if (expectedSize > 0) expectedSize else -1L
        val startNs = System.nanoTime()
        val lastReportNs = AtomicLong(0L)
        progress(0f)
        onBytes?.invoke(0L, fallbackTotal)
        onStats?.invoke(DownloadTransferStats(0L, fallbackTotal, 0L, label, 1))

        fun emitProgress(downloaded: Long, total: Long, threads: Int, force: Boolean = false) {
            val now = System.nanoTime()
            val prev = lastReportNs.get()
            if (!force && now - prev < 100_000_000L) return
            if (!force && !lastReportNs.compareAndSet(prev, now)) return
            if (force) lastReportNs.set(now)
            val elapsedSec = ((now - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
            val speed = (downloaded / elapsedSec).toLong()
            if (total > 0) {
                progress((downloaded.toFloat() / total).coerceIn(0f, 1f))
            }
            onBytes?.invoke(downloaded, total)
            onStats?.invoke(DownloadTransferStats(downloaded, total, speed, label, threads))
        }

        val tryParallel = fallbackTotal >= PARALLEL_THRESHOLD_BYTES
        val firstChunkEnd = if (tryParallel) (fallbackTotal / PARALLEL_STREAMS) - 1L else null
        val opened = if (tryParallel && firstChunkEnd != null && firstChunkEnd >= 0) {
            openConnection(candidate, max, isMirror, rangeStart = 0L, rangeEndInclusive = firstChunkEnd)
        } else {
            openConnection(candidate, max, isMirror)
        }

        if (opened.status == 206 && opened.totalSize >= PARALLEL_THRESHOLD_BYTES &&
            (fallbackTotal <= 0 || opened.totalSize == fallbackTotal)
        ) {
            downloadParallel(opened, file, max, isMirror) { done, total, threads, force ->
                emitProgress(done, total, threads, force)
            }
        } else {
            try {
                val effectiveTotal = if (opened.contentLength > 0) opened.contentLength else fallbackTotal
                opened.connection.inputStream.use { input ->
                    file.outputStream().buffered().use { out ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= max) { AppStrings.get(R.string.data_github_18326a, "下载超过大小限制") }
                            out.write(buffer, 0, n)
                            emitProgress(total, effectiveTotal, 1)
                        }
                        check(total > 0 && (opened.contentLength < 0 || total == opened.contentLength)) { AppStrings.get(R.string.data_github_64a8e3, "文件下载不完整") }
                        emitProgress(total, if (effectiveTotal > 0) effectiveTotal else total, 1, force = true)
                    }
                }
            } finally {
                opened.connection.disconnect()
            }
        }
        verify(file)
    }

    private fun downloadParallel(
        firstStream: OpenedStream,
        file: File,
        max: Long,
        isMirror: Boolean,
        report: (downloaded: Long, total: Long, threads: Int, force: Boolean) -> Unit
    ) {
        val totalSize = firstStream.totalSize
        val firstEndExclusive = firstStream.rangeEndInclusive + 1L
        val remaining = totalSize - firstEndExclusive
        val extraWorkers = PARALLEL_STREAMS - 1
        val ranges = buildList {
            add(0L until firstEndExclusive)
            val chunk = remaining / extraWorkers
            for (i in 0 until extraWorkers) {
                val s = firstEndExclusive + i * chunk
                val e = if (i == extraWorkers - 1) totalSize else s + chunk
                if (s < e) add(s until e)
            }
        }
        val activeThreads = ranges.size
        val partUrl = firstStream.finalUrl
        val downloaded = AtomicLong(0L)
        val aborted = AtomicBoolean(false)

        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(totalSize)
            val channel = raf.channel
            val pool = Executors.newFixedThreadPool(activeThreads)
            try {
                fun runRange(range: LongRange, initial: OpenedStream?) {
                    var offset = range.first
                    val endExclusive = range.last + 1L
                    var pending = initial
                    var attempts = 0
                    val buf = ByteArray(65536)
                    try {
                        while (offset < endExclusive) {
                            if (aborted.get()) return
                            val stream = pending?.also { pending = null }
                                ?: openConnection(partUrl, max, isMirror, rangeStart = offset, rangeEndInclusive = endExclusive - 1L)
                            try {
                                require(stream.status == 206 && stream.rangeStart == offset && stream.rangeEndInclusive == endExclusive - 1L) {
                                    AppStrings.get(R.string.data_github_3bd180, "分段下载响应异常")
                                }
                                stream.connection.inputStream.use { input ->
                                    while (offset < endExclusive && !aborted.get()) {
                                        val want = minOf(buf.size.toLong(), endExclusive - offset).toInt()
                                        val n = input.read(buf, 0, want)
                                        if (n < 0) break
                                        val bb = ByteBuffer.wrap(buf, 0, n)
                                        var pos = offset
                                        while (bb.hasRemaining()) {
                                            pos += channel.write(bb, pos)
                                        }
                                        offset += n
                                        val totalNow = downloaded.addAndGet(n.toLong())
                                        report(totalNow, totalSize, activeThreads, false)
                                    }
                                }
                            } catch (e: Throwable) {
                                if (aborted.get() || attempts >= 2 || offset == range.first) throw e
                                attempts++
                                continue
                            } finally {
                                stream.connection.disconnect()
                            }
                            if (offset < endExclusive && !aborted.get()) {
                                if (attempts >= 2) error(AppStrings.get(R.string.data_github_0c449b, "分段下载不完整"))
                                attempts++
                            }
                        }
                    } finally {
                        pending?.connection?.disconnect()
                    }
                }

                val futures = ranges.mapIndexed { idx, range ->
                    pool.submit(Callable {
                        try {
                            runRange(range, if (idx == 0) firstStream else null)
                        } catch (e: Throwable) {
                            aborted.set(true)
                            throw e
                        }
                    })
                }
                for (future in futures) {
                    try {
                        future.get()
                    } catch (e: java.util.concurrent.ExecutionException) {
                        throw (e.cause ?: e)
                    }
                }
            } finally {
                pool.shutdownNow()
            }
        }
        check(downloaded.get() == totalSize) { AppStrings.get(R.string.data_github_59ea82, "并行下载大小不完整") }
        report(totalSize, totalSize, activeThreads, true)
    }
}

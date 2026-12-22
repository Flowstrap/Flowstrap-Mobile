package com.flowstrap.mobile.data.real

import kotlinx.serialization.json.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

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

/**
 * No account, cookies or bearer credentials.
 * Uses vetted HTTPS domestic acceleration mirrors (jsDelivr / gh-proxy) with automatic fallback
 * to GitHub's origin servers; every downloaded payload is still verified by Git SHA-1 or SHA-256.
 */
internal object GitHub {
    private val RAW_GITHUB_PATH = Regex("^/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+)/(.+)$")

    private fun isOriginHost(host: String): Boolean =
        host == "github.com" ||
            host == "api.github.com" ||
            host == "nightly.link" ||
            host.endsWith(".githubusercontent.com") ||
            host.endsWith(".blob.core.windows.net")

    private fun isMirrorHost(host: String): Boolean =
        host == "fastly.jsdelivr.net" ||
            host == "cdn.jsdelivr.net" ||
            host == "gh-proxy.org" ||
            host == "cdn.gh-proxy.org" ||
            host == "hk.gh-proxy.org"

    private fun requireTrustedUrl(url: URL, allowMirrors: Boolean) {
        val host = url.host.lowercase()
        val hostOk = isOriginHost(host) || (allowMirrors && isMirrorHost(host))
        require(url.protocol == "https" && url.userInfo == null && url.port in listOf(-1, 443) && hostOk) {
            "非受信任的 GitHub 下载地址"
        }
    }

    /**
     * Build ordered HTTPS routes preferring fast domestic China mirrors before falling back to GitHub origin.
     */
    fun candidates(url: String): List<String> {
        val parsed = URL(url)
        requireTrustedUrl(parsed, allowMirrors = false)
        val host = parsed.host.lowercase()
        val routes = LinkedHashSet<String>()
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
                routes.add("https://gh-proxy.org/$url")
                routes.add("https://cdn.gh-proxy.org/$url")
            }
        }
        routes.add(url)
        return routes.toList()
    }

    private fun <T> fetchSingle(url: String, limit: Long, isMirror: Boolean, read: (InputStream, Long) -> T): T {
        var current = URL(url)
        repeat(6) {
            requireTrustedUrl(current, allowMirrors = true)
            val connection = current.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = if (isMirror) 8000 else 12000
                connection.readTimeout = if (isMirror) 20000 else 25000
                connection.setRequestProperty("User-Agent", "Flowstrap-Mobile")
                connection.setRequestProperty("Accept-Encoding", "identity")
                when (val status = connection.responseCode) {
                    301, 302, 303, 307, 308 -> {
                        current = URL(current, connection.getHeaderField("Location") ?: error("无效的重定向"))
                        return@repeat
                    }
                    200 -> Unit
                    401, 403 -> error(if ("/artifacts/" in url) "GitHub 限制匿名下载此 Actions 构建，请使用已发布的 APK" else "GitHub 暂时拒绝访问，请检查网络或稍后重试（$status）")
                    else -> error("GitHub 请求失败（HTTP $status）")
                }
                val size = connection.contentLengthLong
                require(size <= limit) { "下载文件过大" }
                return connection.inputStream.use { read(it, size) }
            } finally { connection.disconnect() }
        }
        error("GitHub 重定向次数过多")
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
        throw lastError ?: IllegalStateException("GitHub 请求失败")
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
        progress: (Float) -> Unit = {}
    ) = withFallback(url) { candidate, isMirror ->
        val fallbackTotal = if (expectedSize > 0) expectedSize else -1L
        progress(0f)
        onBytes?.invoke(0L, fallbackTotal)
        fetchSingle(candidate, max, isMirror) { input, size ->
            val effectiveTotal = if (size > 0) size else fallbackTotal
            file.outputStream().buffered().use { out ->
                val buffer = ByteArray(65536)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= max) { "下载超过大小限制" }
                    out.write(buffer, 0, n)
                    if (effectiveTotal > 0) {
                        progress((total.toFloat() / effectiveTotal).coerceIn(0f, 1f))
                    }
                    onBytes?.invoke(total, effectiveTotal)
                }
                check(total > 0 && (size < 0 || total == size)) { "文件下载不完整" }
                onBytes?.invoke(total, if (effectiveTotal > 0) effectiveTotal else total)
            }
        }
        verify(file)
    }
}

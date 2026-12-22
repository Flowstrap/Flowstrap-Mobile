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

/** No account, cookies or bearer credentials. All requests and redirects stay on GitHub's HTTPS origins. */
internal object GitHub {
    private fun <T> fetch(url: String, limit: Long, read: (InputStream, Long) -> T): T {
        var current = URL(url)
        repeat(6) {
            require(current.protocol == "https" && current.userInfo == null && current.port in listOf(-1, 443) &&
                (current.host == "github.com" || current.host == "api.github.com" || current.host == "nightly.link" ||
                    current.host.endsWith(".githubusercontent.com") || current.host.endsWith(".blob.core.windows.net"))) { "非受信任的 GitHub 下载地址" }
            val connection = current.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 12000
                connection.readTimeout = 25000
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

    fun text(url: String, limit: Long = 8L shl 20) = fetch(url, limit) { input, _ ->
        ByteArrayOutputStream().also { input.copyLimited(it, limit) }.toString("UTF-8")
    }
    fun json(url: String) = Json.parseToJsonElement(text(url))
    fun download(url: String, file: File, max: Long, progress: (Float) -> Unit = {}) = fetch(url, max) { input, size ->
        file.outputStream().buffered().use { out ->
            val buffer = ByteArray(65536)
            var total = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                require(total <= max) { "下载超过大小限制" }
                out.write(buffer, 0, n)
                if (size > 0) progress(total.toFloat() / size)
            }
            check(total > 0 && (size < 0 || total == size)) { "文件下载不完整" }
        }
    }
}

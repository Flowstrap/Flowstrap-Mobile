package com.flowstrap.mobile.data.real

import com.flowstrap.mobile.domain.model.CatalogMod
import kotlinx.serialization.json.*
import java.io.File
import java.security.MessageDigest
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal data class CommunityPack(val item: CatalogMod, val url: String, val blob: String, val length: Long)

internal object Marketplace {
    private const val REPO = "klikos-modloader/marketplace"
    const val RAW = "https://raw.githubusercontent.com/$REPO"
    private val sha = Regex("[a-f0-9]{40}")
    private val archive = Regex("mods/[a-zA-Z0-9_-]+\\.(zip|7z)")

    fun load(cache: File): List<CommunityPack> {
        val tree = GitHub.json("https://api.github.com/repos/$REPO/git/trees/main?recursive=1").jsonObject
        val revision = tree.string("sha")
        require(sha.matches(revision))
        val index = tree.rows("tree").single { it.string("path") == "index.json" }
        val temp = File.createTempFile("index", ".json", cache)
        return try {
            GitHub.download(
                url = "$RAW/$revision/index.json",
                file = temp,
                max = 1L shl 20,
                verify = { verifyBlob(it, index.string("sha"), index.string("size").toLong()) }
            )
            parse(tree, Json.parseToJsonElement(temp.readText()).jsonArray)
        } finally { temp.delete() }
    }

    fun parse(tree: JsonObject, index: JsonArray): List<CommunityPack> {
        val revision = tree.string("sha")
        require(sha.matches(revision))
        val files = tree.rows("tree").associateBy { it.string("path") }
        return index.mapNotNull { el ->
            val mod = el.jsonObject
            val path = mod.string("download").substringAfterLast("/main/")
            val id = mod.string("id")
            if (!archive.matches(path) || !id.matches(Regex("[A-Za-z0-9_-]{1,80}"))) return@mapNotNull null
            val file = files[path] ?: return@mapNotNull null
            val blob = file.string("sha")
            val size = file.string("size").toLongOrNull() ?: return@mapNotNull null
            if (size !in 1..ModArchive.MAX_INPUT || !sha.matches(blob)) return@mapNotNull null
            val item = CatalogMod(id, mod.string("name").take(100), mod.string("author").take(80).ifBlank { AppStrings.get(R.string.data_marketplace_367c1e, "社区") },
                blob.take(8), if ("sound" in id) AppStrings.get(R.string.data_marketplace_505e64, "音效") else AppStrings.get(R.string.data_marketplace_6e81cc, "视觉"), "Kliko's Marketplace", size / 1048576.0, "—", mod.string("description").take(360))
            CommunityPack(item, "$RAW/$revision/$path", blob, size)
        }.distinctBy { it.item.id }.take(250).also { require(it.isNotEmpty()) { AppStrings.get(R.string.data_marketplace_186268, "社区清单中没有兼容资源") } }
    }

    // Compare the downloaded object to the Git tree of the same pinned revision (not a moving branch URL).
    fun verifyBlob(file: File, expected: String, length: Long) {
        require(file.length() == length) { AppStrings.get(R.string.data_marketplace_2e30d1, "社区文件长度不符") }
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob $length\u0000".toByteArray())
        file.inputStream().use { input ->
            val buffer = ByteArray(32768)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        check(digest.digest().hex() == expected) { AppStrings.get(R.string.data_marketplace_2dd11d, "Git 对象校验失败") }
    }
}

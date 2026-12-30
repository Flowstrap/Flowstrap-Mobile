package com.flowstrap.mobile.data.real

import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.*
import java.nio.channels.FileChannel
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipFile
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal object ModArchive {
    const val MAX_INPUT = 64L shl 20
    private const val MAX_UNPACKED = 128L shl 20
    private const val MAX_FILE = 32L shl 20
    private val types = setOf("png", "jpg", "jpeg", "dds", "webp", "tga", "ktx", "ogg", "mp3", "wav", "flac", "ttf", "otf")
    private val roots = listOf("content", "ExtraContent", "PlatformContent")
    private val safeName = Regex("[a-zA-Z0-9 _.,@()+-]{1,160}")

    fun asset(name: String): String? {
        val parts = name.replace('\\', '/').removeSuffix("/").split('/')
        require(name.length <= 512 && parts.size <= 24 && parts.none { it == "." || it == ".." || it.isEmpty() || ':' in it || '\u0000' in it }) { AppStrings.get(R.string.data_modarchive_aa9e39, "资源包含有不安全的路径") }
        val index = parts.indexOfFirst { part -> roots.any { it.equals(part, true) } }
        if (index < 0 || index == parts.lastIndex || parts.last().substringAfterLast('.').lowercase() !in types) return null
        val path = parts.drop(index + 1)
        require(path.all { safeName.matches(it) && !it.startsWith('.') && it == it.trim() }) { AppStrings.get(R.string.data_modarchive_64ec53, "不支持的资源文件名") }
        return roots.first { it.equals(parts[index], true) } + "/" + path.joinToString("/")
    }
    /** Always extract into an empty, private staging directory. No archive metadata or symlinks are restored. */
    fun extract(file: File, extension: String, dest: File): Int {
        require(file.length() in 1..MAX_INPUT && dest.mkdir()) { AppStrings.get(R.string.data_modarchive_6c4e1a, "资源包无效或无法创建解压目录") }
        val files = mutableSetOf<String>()
        var unpacked = 0L
        var count = 0
        fun entry(name: String, directory: Boolean, size: Long, crc: Long?, open: () -> InputStream) {
            require(++count <= 2048) { AppStrings.get(R.string.data_modarchive_9703f4, "资源包条目过多") }
            require(size in 0..MAX_FILE && size <= MAX_UNPACKED - unpacked) { AppStrings.get(R.string.data_modarchive_cd98dd, "资源包展开后过大") }
            unpacked += size
            val relative = asset(name) ?: return
            if (directory) return
            require(files.add(relative.lowercase())) { AppStrings.get(R.string.data_modarchive_49f37e, "存在重名资源：$relative", relative) }
            val target = File(dest, relative)
            require(target.canonicalPath.startsWith(dest.canonicalPath + File.separator)) { AppStrings.get(R.string.data_modarchive_03e32d, "非法资源路径") }
            target.parentFile!!.mkdirs()
            val checksum = CRC32()
            CheckedInputStream(open(), checksum).use { input ->
                target.outputStream().use { require(input.copyLimited(it, size) == size && size > 0) { AppStrings.get(R.string.data_modarchive_2d531d, "文件长度不符") } }
            }
            require(crc == null || crc == checksum.value) { AppStrings.get(R.string.data_modarchive_a386a9, "压缩包 CRC 校验失败") }
        }
        when (extension.lowercase()) {
            "zip" -> ZipFile(file).use { zip ->
                zip.entries().asSequence().forEach { e -> entry(e.name, e.isDirectory, e.size, e.crc) { zip.getInputStream(e) } }
            }
            "7z" -> FileInputStream(file).channel.use { channel: FileChannel ->
                SevenZFile.builder().setSeekableByteChannel(channel).setMaxMemoryLimitKiB(64 * 1024).get().use { archive ->
                    for (e in archive.entries) {
                        require(!e.isAntiItem) { AppStrings.get(R.string.data_modarchive_c22a84, "不支持删除类型的 7z 条目") }
                        entry(e.name, e.isDirectory, e.size, e.crcValue.takeIf { e.hasCrc }) { archive.getInputStream(e) }
                    }
                }
            }
            else -> error(AppStrings.get(R.string.data_modarchive_4e0296, "仅支持 .zip 或 .7z"))
        }
        require(files.isNotEmpty()) { AppStrings.get(R.string.data_modarchive_dbb24d, "未发现 content、ExtraContent 或 PlatformContent 下的纹理、音频或字体") }
        return files.size
    }
}

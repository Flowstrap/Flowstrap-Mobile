package com.flowstrap.mobile.data.real

import java.io.BufferedOutputStream
import java.io.File
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Patches `assets/...` entries inside a copy of an Android APK while preserving
 * ZIP alignment (16384-byte page alignment for `.so`, 4-byte alignment for other
 * `STORED` entries such as `resources.arsc`) so Android's `AssetManager` and
 * `dlopen` accept both bind-mounted and re-signed APKs cleanly (including 16KB
 * page-size devices).
 */
internal object ApkAssetPatcher {

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count += 1
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }

    internal fun isApkSignatureEntry(name: String): Boolean {
        if (!name.startsWith("META-INF/", ignoreCase = true)) return false
        val rel = name.substring("META-INF/".length)
        if (rel.isEmpty() || '/' in rel) return false
        val upper = rel.uppercase()
        return upper == "MANIFEST.MF" ||
            upper.endsWith(".SF") ||
            upper.endsWith(".RSA") ||
            upper.endsWith(".DSA") ||
            upper.endsWith(".EC") ||
            upper.startsWith("SIG-")
    }

    fun listAssetEntries(apk: File): List<String> = ZipFile(apk).use { zip ->
        zip.entries().asSequence()
            .filter { !it.isDirectory && it.name.startsWith("assets/", ignoreCase = true) }
            .map { it.name }
            .toList()
    }

    fun containsRobloxAssets(apk: File): Boolean = runCatching {
        ZipFile(apk).use { zip ->
            zip.entries().asSequence().any {
                !it.isDirectory && it.name.startsWith("assets/content/", ignoreCase = true)
            }
        }
    }.getOrDefault(false)

    fun readEntryBytes(apk: File, entryName: String): ByteArray = ZipFile(apk).use { zip ->
        val entry = zip.getEntry(entryName)
            ?: error(AppStrings.get(R.string.data_apkassetpatcher_1c4697, "安装包中缺少 $entryName", entryName))
        zip.getInputStream(entry).use { it.readBytes() }
    }

    fun nextDexEntryName(apk: File): String = ZipFile(apk).use { zip ->
        val dexRegex = Regex("""^classes(\d*)\.dex$""", RegexOption.IGNORE_CASE)
        var maxIdx = 0
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val match = dexRegex.matchEntire(entries.nextElement().name) ?: continue
            val idx = match.groupValues[1].ifEmpty { "1" }.toIntOrNull() ?: continue
            if (idx > maxIdx) maxIdx = idx
        }
        if (maxIdx <= 0) "classes.dex" else "classes${maxIdx + 1}.dex"
    }

    private fun crc32Of(file: File): Long {
        val crc = CRC32()
        val buf = ByteArray(65536)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                crc.update(buf, 0, n)
            }
        }
        return crc.value
    }

    private fun writeAlignedStored(
        zos: ZipOutputStream,
        counter: CountingOutputStream,
        name: String,
        size: Long,
        crc: Long,
        alignment: Int,
        writeData: (OutputStream) -> Unit
    ) {
        zos.flush()
        val nameBytes = name.toByteArray(Charsets.UTF_8)
        val headerBase = counter.count + 30L + nameBytes.size
        val rem = (headerBase % alignment).toInt()
        val pad = if (rem == 0) 0 else alignment - rem
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            this.size = size
            compressedSize = size
            this.crc = crc
            if (pad > 0) extra = ByteArray(pad)
        }
        zos.putNextEntry(entry)
        writeData(zos)
        zos.closeEntry()
    }

    fun patch(
        baseApk: File,
        outApk: File,
        replacements: Map<String, File>,
        stripSignatureEntries: Boolean = false,
        onProgress: ((Float) -> Unit)? = null
    ): Int {
        require(baseApk.isFile) { AppStrings.get(R.string.data_apkassetpatcher_bbdfc8, "找不到原始 Roblox 安装包") }
        require(replacements.isNotEmpty() || stripSignatureEntries) { AppStrings.get(R.string.data_apkassetpatcher_c2b8f0, "没有需要应用的 Mod 或字体文件") }

        val byLower = replacements.entries.associate { (k, v) -> k.lowercase() to (k to v) }
        val consumed = mutableSetOf<String>()
        val buf = ByteArray(65536)

        ZipFile(baseApk).use { zip ->
            val totalEntries = zip.size().coerceAtLeast(1)
            var processed = 0
            val counter = CountingOutputStream(BufferedOutputStream(outApk.outputStream(), 128 * 1024))
            ZipOutputStream(counter).use { zos ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val orig = entries.nextElement()
                    processed += 1
                    if (onProgress != null && (processed % 32 == 0 || processed == totalEntries)) {
                        onProgress((processed.toFloat() / totalEntries).coerceIn(0f, 1f))
                    }
                    if (stripSignatureEntries && isApkSignatureEntry(orig.name)) {
                        continue
                    }
                    val matched = byLower[orig.name.lowercase()]
                    if (matched != null) {
                        val (_, srcFile) = matched
                        consumed.add(orig.name.lowercase())
                        if (orig.method == ZipEntry.STORED) {
                            val align = if (orig.name.endsWith(".so", ignoreCase = true)) 16384 else 4
                            writeAlignedStored(zos, counter, orig.name, srcFile.length(), crc32Of(srcFile), align) { out ->
                                srcFile.inputStream().use { it.copyTo(out, 65536) }
                            }
                        } else {
                            val next = ZipEntry(orig.name).apply { method = ZipEntry.DEFLATED }
                            zos.putNextEntry(next)
                            srcFile.inputStream().use { it.copyTo(zos, 65536) }
                            zos.closeEntry()
                        }
                    } else if (orig.isDirectory) {
                        zos.putNextEntry(ZipEntry(orig.name))
                        zos.closeEntry()
                    } else if (orig.method == ZipEntry.STORED) {
                        val align = if (orig.name.endsWith(".so", ignoreCase = true)) 16384 else 4
                        writeAlignedStored(zos, counter, orig.name, orig.size, orig.crc, align) { out ->
                            zip.getInputStream(orig).use { input ->
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                    } else {
                        val next = ZipEntry(orig.name).apply { method = ZipEntry.DEFLATED }
                        zos.putNextEntry(next)
                        zip.getInputStream(orig).use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                zos.write(buf, 0, n)
                            }
                        }
                        zos.closeEntry()
                    }
                }

                // Append any newly added asset files that weren't in the base APK.
                for ((lowerKey, pair) in byLower) {
                    if (lowerKey in consumed) continue
                    val (assetPath, srcFile) = pair
                    val next = ZipEntry(assetPath).apply { method = ZipEntry.DEFLATED }
                    zos.putNextEntry(next)
                    srcFile.inputStream().use { it.copyTo(zos, 65536) }
                    zos.closeEntry()
                    consumed.add(lowerKey)
                }
            }
        }
        onProgress?.invoke(1f)
        return consumed.size
    }
}

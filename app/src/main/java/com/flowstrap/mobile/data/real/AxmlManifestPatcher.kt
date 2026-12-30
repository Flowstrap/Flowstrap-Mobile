package com.flowstrap.mobile.data.real

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Minimal RFC-compliant Android binary XML (AXML) patcher that injects a non-exported
 * `ContentProvider` (`com.flowstrap.fpshook.FpsCapProvider`) right before `</application>`.
 *
 * Preserves existing UTF-8 or UTF-16LE string pool encoding, style spans, resource map entries,
 * namespace chunks, and any unknown chunks intact.
 */
internal object AxmlManifestPatcher {

    const val PROVIDER_CLASS = "com.flowstrap.fpshook.FpsCapProvider"
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_NAMESPACE_TYPE = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_XML_CDATA_TYPE = 0x0104

    private const val FLAG_SORTED = 0x0001
    private const val FLAG_UTF8 = 0x0100

    private const val TYPE_STRING = 0x03
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_BOOLEAN = 0x12

    // Android framework attribute resource IDs (strictly ascending)
    private const val RES_ID_LABEL = 0x01010001
    private const val RES_ID_NAME = 0x01010003
    private const val RES_ID_PERMISSION = 0x01010006
    private const val RES_ID_EXPORTED = 0x01010010
    private const val RES_ID_AUTHORITIES = 0x01010018
    private const val RES_ID_INIT_ORDER = 0x0101001A
    private const val RES_ID_TARGET_ACTIVITY = 0x01010402

    private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
    private val COMPONENT_TAGS = setOf(
        "application", "activity", "activity-alias", "service", "receiver", "provider"
    )

    private data class RawChunk(
        val type: Int,
        val headerSize: Int,
        val data: ByteArray
    )

    private class ParsedStringPool(
        val flags: Int,
        val strings: MutableList<String>,
        val styleOffsets: List<Int>,
        val styleData: ByteArray
    ) {
        val isUtf8: Boolean get() = (flags and FLAG_UTF8) != 0
    }

    private fun wrapLe(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    private fun readLen8(buf: ByteBuffer): Int {
        val first = buf.get().toInt() and 0xFF
        return if ((first and 0x80) != 0) {
            ((first and 0x7F) shl 8) or (buf.get().toInt() and 0xFF)
        } else {
            first
        }
    }

    private fun readLen16(buf: ByteBuffer): Int {
        val first = buf.short.toInt() and 0xFFFF
        return if ((first and 0x8000) != 0) {
            ((first and 0x7FFF) shl 16) or (buf.short.toInt() and 0xFFFF)
        } else {
            first
        }
    }

    private fun writeLen8(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write(((len ushr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun writeLen16(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7FFF) {
            val hi = ((len ushr 16) and 0x7FFF) or 0x8000
            val lo = len and 0xFFFF
            out.write(hi and 0xFF)
            out.write((hi ushr 8) and 0xFF)
            out.write(lo and 0xFF)
            out.write((lo ushr 8) and 0xFF)
        } else {
            out.write(len and 0xFF)
            out.write((len ushr 8) and 0xFF)
        }
    }

    private fun parseStringPool(chunk: RawChunk): ParsedStringPool {
        val buf = wrapLe(chunk.data)
        buf.position(8)
        val stringCount = buf.int
        val styleCount = buf.int
        val flags = buf.int
        val stringsStart = buf.int
        val stylesStart = buf.int
        val isUtf8 = (flags and FLAG_UTF8) != 0

        val stringOffsets = IntArray(stringCount) { buf.int }
        val styleOffsets = List(styleCount) { buf.int }

        val strings = MutableList(stringCount) { idx ->
            val pos = stringsStart + stringOffsets[idx]
            val sb = wrapLe(chunk.data)
            sb.position(pos)
            if (isUtf8) {
                readLen8(sb) // utf16 char count (unused for decoding)
                val byteLen = readLen8(sb)
                val bytes = ByteArray(byteLen)
                sb.get(bytes)
                String(bytes, Charsets.UTF_8)
            } else {
                val charLen = readLen16(sb)
                val bytes = ByteArray(charLen * 2)
                sb.get(bytes)
                String(bytes, Charsets.UTF_16LE)
            }
        }

        val styleData = if (styleCount > 0 && stylesStart > 0 && stylesStart < chunk.data.size) {
            chunk.data.copyOfRange(stylesStart, chunk.data.size)
        } else {
            ByteArray(0)
        }
        return ParsedStringPool(flags, strings, styleOffsets, styleData)
    }

    private fun encodeStringPool(pool: ParsedStringPool, remap: (Int) -> Int): ByteArray {
        val strBytes = ByteArrayOutputStream()
        val offsets = IntArray(pool.strings.size)

        pool.strings.forEachIndexed { idx, s ->
            offsets[idx] = strBytes.size()
            if (pool.isUtf8) {
                val utf8 = s.toByteArray(Charsets.UTF_8)
                writeLen8(strBytes, s.length)
                writeLen8(strBytes, utf8.size)
                strBytes.write(utf8)
                strBytes.write(0)
            } else {
                val utf16 = s.toByteArray(Charsets.UTF_16LE)
                writeLen16(strBytes, s.length)
                strBytes.write(utf16)
                strBytes.write(0)
                strBytes.write(0)
            }
        }
        while (strBytes.size() % 4 != 0) strBytes.write(0)

        val remappedStyles = if (pool.styleData.isNotEmpty() && pool.styleOffsets.isNotEmpty()) {
            val copy = pool.styleData.copyOf()
            val sbuf = wrapLe(copy)
            while (sbuf.remaining() >= 4) {
                val nameIdx = sbuf.int
                if (nameIdx == -1) continue
                if (sbuf.remaining() >= 8) {
                    sbuf.putInt(sbuf.position() - 4, remap(nameIdx))
                    sbuf.int // firstChar
                    sbuf.int // lastChar
                }
            }
            copy
        } else {
            ByteArray(0)
        }

        val rawStrData = strBytes.toByteArray()
        val headerSize = 28
        val stringsStart = headerSize + offsets.size * 4 + pool.styleOffsets.size * 4
        val stylesStart = if (pool.styleOffsets.isNotEmpty() && remappedStyles.isNotEmpty()) {
            stringsStart + rawStrData.size
        } else {
            0
        }
        val totalSize = stringsStart + rawStrData.size + remappedStyles.size
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_STRING_POOL_TYPE.toShort())
        out.putShort(headerSize.toShort())
        out.putInt(totalSize)
        out.putInt(pool.strings.size)
        out.putInt(pool.styleOffsets.size)
        out.putInt(pool.flags and FLAG_SORTED.inv())
        out.putInt(stringsStart)
        out.putInt(stylesStart)
        offsets.forEach { out.putInt(it) }
        pool.styleOffsets.forEach { out.putInt(it) }
        out.put(rawStrData)
        out.put(remappedStyles)
        return out.array()
    }

    private fun parseChunks(axml: ByteArray): List<RawChunk> {
        val buf = wrapLe(axml)
        require(axml.size >= 8) { AppStrings.get(R.string.data_axmlmanifestpatcher_4d353d, "AndroidManifest.xml 过短") }
        val rootType = buf.short.toInt() and 0xFFFF
        val rootHeader = buf.short.toInt() and 0xFFFF
        val rootSize = buf.int
        require(rootType == RES_XML_TYPE && rootHeader >= 8 && rootSize <= axml.size) {
            AppStrings.get(R.string.data_axmlmanifestpatcher_05d31b, "无效的二进制 AndroidManifest.xml")
        }

        val chunks = mutableListOf<RawChunk>()
        var pos = rootHeader
        while (pos + 8 <= rootSize) {
            val cb = wrapLe(axml)
            cb.position(pos)
            val type = cb.short.toInt() and 0xFFFF
            val headerSize = cb.short.toInt() and 0xFFFF
            val size = cb.int
            require(size >= 8 && pos + size <= rootSize) { AppStrings.get(R.string.data_axmlmanifestpatcher_2e9062, "AndroidManifest.xml Chunk 长度异常") }
            chunks.add(RawChunk(type, headerSize, axml.copyOfRange(pos, pos + size)))
            pos += size
        }
        return chunks
    }

    private fun remapChunkIndices(chunk: RawChunk, remap: (Int) -> Int): ByteArray {
        val copy = chunk.data.copyOf()
        val buf = wrapLe(copy)
        fun fixInt(offset: Int) {
            val v = buf.getInt(offset)
            if (v >= 0) buf.putInt(offset, remap(v))
        }
        when (chunk.type) {
            RES_XML_START_NAMESPACE_TYPE, RES_XML_END_NAMESPACE_TYPE -> {
                if (copy.size >= 24) {
                    fixInt(12) // comment
                    fixInt(16) // prefix
                    fixInt(20) // uri
                }
            }
            RES_XML_START_ELEMENT_TYPE -> {
                if (copy.size >= 36) {
                    fixInt(12) // comment
                    fixInt(16) // ns
                    fixInt(20) // name
                    val attrStart = buf.getShort(24).toInt() and 0xFFFF
                    val attrSize = buf.getShort(26).toInt() and 0xFFFF
                    val attrCount = buf.getShort(28).toInt() and 0xFFFF
                    val base = 16 + attrStart
                    for (i in 0 until attrCount) {
                        val aOff = base + i * attrSize
                        if (aOff + 20 > copy.size) break
                        fixInt(aOff)     // ns
                        fixInt(aOff + 4) // name
                        fixInt(aOff + 8) // rawValue
                        val dataType = buf.get(aOff + 15).toInt() and 0xFF
                        if (dataType == TYPE_STRING) {
                            fixInt(aOff + 16)
                        }
                    }
                }
            }
            RES_XML_END_ELEMENT_TYPE -> {
                if (copy.size >= 24) {
                    fixInt(12) // comment
                    fixInt(16) // ns
                    fixInt(20) // name
                }
            }
            RES_XML_CDATA_TYPE -> {
                if (copy.size >= 28) {
                    fixInt(12) // comment
                    fixInt(16) // data
                    val dataType = buf.get(23).toInt() and 0xFF
                    if (dataType == TYPE_STRING) {
                        fixInt(24)
                    }
                }
            }
        }
        return copy
    }

    private fun buildStartProviderChunk(
        nsIdx: Int,
        tagIdx: Int,
        nameAttrIdx: Int,
        exportedAttrIdx: Int,
        authoritiesAttrIdx: Int,
        initOrderAttrIdx: Int,
        providerClassIdx: Int,
        authoritiesValIdx: Int
    ): ByteArray {
        val attrCount = 4
        val totalSize = 16 + 20 + attrCount * 20
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        // ResXMLTree_node header (16 bytes)
        out.putShort(RES_XML_START_ELEMENT_TYPE.toShort())
        out.putShort(16.toShort())
        out.putInt(totalSize)
        out.putInt(0)  // lineNumber
        out.putInt(-1) // comment
        // ResXMLTree_attrExt (20 bytes)
        out.putInt(-1)     // ns
        out.putInt(tagIdx) // name ("provider")
        out.putShort(20.toShort()) // attributeStart
        out.putShort(20.toShort()) // attributeSize
        out.putShort(attrCount.toShort())
        out.putShort(0.toShort())  // idIndex
        out.putShort(0.toShort())  // classIndex
        out.putShort(0.toShort())  // styleIndex

        fun putAttr(attrNameIdx: Int, rawValIdx: Int, dataType: Int, data: Int) {
            out.putInt(nsIdx)
            out.putInt(attrNameIdx)
            out.putInt(rawValIdx)
            out.putShort(8.toShort()) // Res_value.size
            out.put(0.toByte())       // Res_value.res0
            out.put(dataType.toByte())
            out.putInt(data)
        }

        // Attributes sorted in strictly ascending Android resource ID order
        putAttr(nameAttrIdx, providerClassIdx, TYPE_STRING, providerClassIdx)
        putAttr(exportedAttrIdx, -1, TYPE_INT_BOOLEAN, 0)
        putAttr(authoritiesAttrIdx, authoritiesValIdx, TYPE_STRING, authoritiesValIdx)
        putAttr(initOrderAttrIdx, -1, TYPE_INT_DEC, Int.MAX_VALUE)
        return out.array()
    }

    private fun buildEndElementChunk(tagIdx: Int): ByteArray {
        val out = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_END_ELEMENT_TYPE.toShort())
        out.putShort(16.toShort())
        out.putInt(24)
        out.putInt(0)  // lineNumber
        out.putInt(-1) // comment
        out.putInt(-1) // ns
        out.putInt(tagIdx)
        return out.array()
    }

    private fun encodeResourceMap(resIds: List<Int>): ByteArray {
        val size = 8 + resIds.size * 4
        val out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_RESOURCE_MAP_TYPE.toShort())
        out.putShort(8.toShort())
        out.putInt(size)
        resIds.forEach { out.putInt(it) }
        return out.array()
    }

    fun containsProvider(axml: ByteArray, className: String = PROVIDER_CLASS): Boolean {
        val chunks = runCatching { parseChunks(axml) }.getOrNull() ?: return false
        val poolChunk = chunks.firstOrNull { it.type == RES_STRING_POOL_TYPE } ?: return false
        val pool = parseStringPool(poolChunk)
        val targetIdx = pool.strings.indexOf(className)
        if (targetIdx < 0) return false
        val providerTagIdx = pool.strings.indexOf("provider")
        if (providerTagIdx < 0) return false

        for (chunk in chunks) {
            if (chunk.type != RES_XML_START_ELEMENT_TYPE || chunk.data.size < 36) continue
            val buf = wrapLe(chunk.data)
            val nameIdx = buf.getInt(20)
            if (nameIdx != providerTagIdx) continue
            val attrStart = buf.getShort(24).toInt() and 0xFFFF
            val attrSize = buf.getShort(26).toInt() and 0xFFFF
            val attrCount = buf.getShort(28).toInt() and 0xFFFF
            val base = 16 + attrStart
            for (i in 0 until attrCount) {
                val aOff = base + i * attrSize
                if (aOff + 20 > chunk.data.size) break
                val dataType = buf.get(aOff + 15).toInt() and 0xFF
                val data = buf.getInt(aOff + 16)
                if (dataType == TYPE_STRING && data == targetIdx) return true
            }
        }
        return false
    }

    fun injectFpsHookProvider(axml: ByteArray, packageName: String): ByteArray {
        if (containsProvider(axml, PROVIDER_CLASS)) return axml

        val chunks = parseChunks(axml)
        val poolPos = chunks.indexOfFirst { it.type == RES_STRING_POOL_TYPE }
        require(poolPos >= 0) { AppStrings.get(R.string.data_axmlmanifestpatcher_5b11dd, "AndroidManifest.xml 缺少字符串池") }
        val pool = parseStringPool(chunks[poolPos])

        val resMapPos = chunks.indexOfFirst { it.type == RES_XML_RESOURCE_MAP_TYPE }
        val oldResIds = if (resMapPos >= 0) {
            val rb = wrapLe(chunks[resMapPos].data)
            rb.position(8)
            val count = (chunks[resMapPos].data.size - 8) / 4
            MutableList(count) { rb.int }
        } else {
            mutableListOf()
        }

        val oldR = oldResIds.size
        val newResIds = oldResIds.toMutableList()
        val requiredAttrs = listOf(
            "name" to RES_ID_NAME,
            "exported" to RES_ID_EXPORTED,
            "authorities" to RES_ID_AUTHORITIES,
            "initOrder" to RES_ID_INIT_ORDER
        )

        val insertedAttrNames = mutableListOf<String>()
        val attrIndices = mutableMapOf<Int, Int>()
        for ((attrName, resId) in requiredAttrs) {
            val existingIdx = newResIds.indexOf(resId)
            if (existingIdx >= 0) {
                attrIndices[resId] = existingIdx
            } else {
                val newIdx = newResIds.size
                newResIds.add(resId)
                insertedAttrNames.add(attrName)
                attrIndices[resId] = newIdx
            }
        }

        val shift = insertedAttrNames.size
        val remap: (Int) -> Int = { oldIdx -> if (oldIdx >= oldR) oldIdx + shift else oldIdx }

        // Insert missing attribute names strictly at index oldR so ResourceMap indices stay aligned.
        if (shift > 0) {
            val safeInsertAt = oldR.coerceAtMost(pool.strings.size)
            pool.strings.addAll(safeInsertAt, insertedAttrNames)
        }

        fun ensurePlainString(text: String): Int {
            // Only reuse indices >= newResIds.size so we never collide with resource-mapped entries.
            for (i in newResIds.size until pool.strings.size) {
                if (pool.strings[i] == text) return i
            }
            pool.strings.add(text)
            return pool.strings.lastIndex
        }

        // Reuse existing android namespace URI string if present anywhere in the pool (usually >= oldR).
        val nsIdx = pool.strings.indexOf(ANDROID_NS).takeIf { it >= newResIds.size }
            ?: ensurePlainString(ANDROID_NS)
        val providerTagIdx = ensurePlainString("provider")
        val providerClassIdx = ensurePlainString(PROVIDER_CLASS)
        val authoritiesValIdx = ensurePlainString("$packageName.flowstrap.fpshook")
        val oldAppTagIdx = run {
            var found = -1
            for (i in 0 until pool.strings.size) {
                if (pool.strings[i] == "application") {
                    found = i
                    break
                }
            }
            found
        }
        require(oldAppTagIdx >= 0) { AppStrings.get(R.string.data_axmlmanifestpatcher_d657d3, "未在 AndroidManifest.xml 中找到 application 标签") }

        val newPoolBytes = encodeStringPool(pool, remap)
        val newResMapBytes = encodeResourceMap(newResIds)

        val bodyChunks = mutableListOf<ByteArray>()
        var injected = false

        for ((idx, chunk) in chunks.withIndex()) {
            if (idx == poolPos || idx == resMapPos) continue
            val remapped = if (shift > 0) remapChunkIndices(chunk, remap) else chunk.data
            if (!injected && chunk.type == RES_XML_END_ELEMENT_TYPE && remapped.size >= 24) {
                val eb = wrapLe(remapped)
                val ns = eb.getInt(16)
                val name = eb.getInt(20)
                if (ns == -1 && name == oldAppTagIdx) {
                    bodyChunks.add(
                        buildStartProviderChunk(
                            nsIdx = nsIdx,
                            tagIdx = providerTagIdx,
                            nameAttrIdx = attrIndices.getValue(RES_ID_NAME),
                            exportedAttrIdx = attrIndices.getValue(RES_ID_EXPORTED),
                            authoritiesAttrIdx = attrIndices.getValue(RES_ID_AUTHORITIES),
                            initOrderAttrIdx = attrIndices.getValue(RES_ID_INIT_ORDER),
                            providerClassIdx = providerClassIdx,
                            authoritiesValIdx = authoritiesValIdx
                        )
                    )
                    bodyChunks.add(buildEndElementChunk(providerTagIdx))
                    injected = true
                }
            }
            bodyChunks.add(remapped)
        }

        check(injected) { AppStrings.get(R.string.data_axmlmanifestpatcher_97e0d0, "未在 AndroidManifest.xml 中找到 </application>") }

        val totalBodySize = newPoolBytes.size + newResMapBytes.size + bodyChunks.sumOf { it.size }
        val totalSize = 8 + totalBodySize
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_TYPE.toShort())
        out.putShort(8.toShort())
        out.putInt(totalSize)
        out.put(newPoolBytes)
        out.put(newResMapBytes)
        bodyChunks.forEach { out.put(it) }
        return out.array()
    }

    fun readManifestPackageName(axml: ByteArray): String? {
        val chunks = runCatching { parseChunks(axml) }.getOrNull() ?: return null
        val poolChunk = chunks.firstOrNull { it.type == RES_STRING_POOL_TYPE } ?: return null
        val pool = parseStringPool(poolChunk)
        for (chunk in chunks) {
            if (chunk.type != RES_XML_START_ELEMENT_TYPE || chunk.data.size < 36) continue
            val buf = wrapLe(chunk.data)
            val tagIdx = buf.getInt(20)
            val tagName = pool.strings.getOrNull(tagIdx) ?: continue
            if (tagName != "manifest") continue
            val attrStart = buf.getShort(24).toInt() and 0xFFFF
            val attrSize = buf.getShort(26).toInt() and 0xFFFF
            val attrCount = buf.getShort(28).toInt() and 0xFFFF
            val base = 16 + attrStart
            for (i in 0 until attrCount) {
                val aOff = base + i * attrSize
                if (aOff + 20 > chunk.data.size) break
                val aNs = buf.getInt(aOff)
                val aNameIdx = buf.getInt(aOff + 4)
                val aType = buf.get(aOff + 15).toInt() and 0xFF
                val aData = buf.getInt(aOff + 16)
                if (aNs == -1 && pool.strings.getOrNull(aNameIdx) == "package" && aType == TYPE_STRING) {
                    return pool.strings.getOrNull(aData)
                }
            }
        }
        return null
    }

    private fun expandComponentClassName(raw: String, oldPackage: String): String = when {
        raw.isEmpty() -> raw
        raw.startsWith(".") -> "$oldPackage$raw"
        '.' !in raw -> "$oldPackage.$raw"
        else -> raw
    }

    private fun rewriteAuthorityList(raw: String, oldPackage: String, newPackage: String): String =
        raw.split(';').joinToString(";") { token ->
            val part = token.trim()
            when {
                part.isEmpty() -> part
                part == oldPackage -> newPackage
                part.startsWith("$oldPackage.") -> "$newPackage.${part.removePrefix("$oldPackage.")}"
                part == newPackage || part.startsWith("$newPackage.") -> part
                else -> "$part.flowstrap"
            }
        }

    private fun rewritePermissionName(raw: String, oldPackage: String, newPackage: String): String = when {
        raw == oldPackage -> newPackage
        raw.startsWith("$oldPackage.") -> "$newPackage.${raw.removePrefix("$oldPackage.")}"
        raw == newPackage || raw.startsWith("$newPackage.") -> raw
        raw.startsWith("android.permission.") || raw.startsWith("com.google.") -> raw
        else -> "$raw.flowstrap"
    }

    /**
     * Rewrites an Android binary manifest (`base.apk` or `split_*.apk`) so the repacked APK
     * installs under [newPackage] alongside official [oldPackage] without provider or permission
     * collisions, while expanding relative component class names back to [oldPackage].
     */
    fun rewritePackageForCoexistence(
        axml: ByteArray,
        oldPackage: String,
        newPackage: String,
        newAppLabel: String? = null
    ): ByteArray {
        require(PACKAGE_NAME_REGEX.matches(oldPackage) && PACKAGE_NAME_REGEX.matches(newPackage)) {
            AppStrings.get(R.string.data_axmlmanifestpatcher_139af8, "无效的共存包名")
        }
        require(oldPackage != newPackage) { AppStrings.get(R.string.data_axmlmanifestpatcher_5c59fa, "共存包名不能与原包名相同") }

        val chunks = parseChunks(axml)
        val poolPos = chunks.indexOfFirst { it.type == RES_STRING_POOL_TYPE }
        require(poolPos >= 0) { AppStrings.get(R.string.data_axmlmanifestpatcher_5b11dd, "AndroidManifest.xml 缺少字符串池") }
        val pool = parseStringPool(chunks[poolPos])

        val resMapPos = chunks.indexOfFirst { it.type == RES_XML_RESOURCE_MAP_TYPE }
        val resIds = if (resMapPos >= 0) {
            val rb = wrapLe(chunks[resMapPos].data)
            rb.position(8)
            val count = (chunks[resMapPos].data.size - 8) / 4
            List(count) { rb.int }
        } else {
            emptyList()
        }

        fun ensurePlainString(text: String): Int {
            for (i in resIds.size until pool.strings.size) {
                if (pool.strings[i] == text) return i
            }
            pool.strings.add(text)
            return pool.strings.lastIndex
        }

        fun isAndroidAttr(nsIdx: Int, attrNameIdx: Int, expectedResId: Int, expectedName: String): Boolean {
            if (nsIdx < 0) return false
            val nsUri = pool.strings.getOrNull(nsIdx) ?: return false
            if (nsUri != ANDROID_NS) return false
            if (attrNameIdx in resIds.indices && resIds[attrNameIdx] == expectedResId) return true
            return pool.strings.getOrNull(attrNameIdx) == expectedName
        }

        // Pass 1: collect custom <permission android:name="..."/> declarations so <uses-permission>
        // and component android:permission attributes stay in sync.
        val declaredPermRemap = mutableMapOf<String, String>()
        for (chunk in chunks) {
            if (chunk.type != RES_XML_START_ELEMENT_TYPE || chunk.data.size < 36) continue
            val buf = wrapLe(chunk.data)
            val tagName = pool.strings.getOrNull(buf.getInt(20)) ?: continue
            if (tagName != "permission") continue
            val attrStart = buf.getShort(24).toInt() and 0xFFFF
            val attrSize = buf.getShort(26).toInt() and 0xFFFF
            val attrCount = buf.getShort(28).toInt() and 0xFFFF
            val base = 16 + attrStart
            for (i in 0 until attrCount) {
                val aOff = base + i * attrSize
                if (aOff + 20 > chunk.data.size) break
                val aNs = buf.getInt(aOff)
                val aNameIdx = buf.getInt(aOff + 4)
                val aType = buf.get(aOff + 15).toInt() and 0xFF
                val aData = buf.getInt(aOff + 16)
                if (aType == TYPE_STRING && isAndroidAttr(aNs, aNameIdx, RES_ID_NAME, "name")) {
                    val origPerm = pool.strings.getOrNull(aData) ?: continue
                    val mapped = rewritePermissionName(origPerm, oldPackage, newPackage)
                    if (mapped != origPerm) declaredPermRemap[origPerm] = mapped
                }
            }
        }

        // Pass 2: rewrite manifest package, component names, authorities, permissions, and app label.
        var manifestPackageRewritten = false
        val bodyChunks = mutableListOf<ByteArray>()
        for ((idx, chunk) in chunks.withIndex()) {
            if (idx == poolPos || idx == resMapPos) continue
            if (chunk.type != RES_XML_START_ELEMENT_TYPE || chunk.data.size < 36) {
                bodyChunks.add(chunk.data)
                continue
            }
            val copy = chunk.data.copyOf()
            val buf = wrapLe(copy)
            val tagName = pool.strings.getOrNull(buf.getInt(20))
            if (tagName != null) {
                val attrStart = buf.getShort(24).toInt() and 0xFFFF
                val attrSize = buf.getShort(26).toInt() and 0xFFFF
                val attrCount = buf.getShort(28).toInt() and 0xFFFF
                val base = 16 + attrStart

                fun setAttrString(aOff: Int, newValue: String) {
                    val newIdx = ensurePlainString(newValue)
                    buf.putInt(aOff + 8, newIdx)
                    buf.put(aOff + 15, TYPE_STRING.toByte())
                    buf.putInt(aOff + 16, newIdx)
                }

                for (i in 0 until attrCount) {
                    val aOff = base + i * attrSize
                    if (aOff + 20 > copy.size) break
                    val aNs = buf.getInt(aOff)
                    val aNameIdx = buf.getInt(aOff + 4)
                    val aType = buf.get(aOff + 15).toInt() and 0xFF
                    val aData = buf.getInt(aOff + 16)

                    if (tagName == "manifest" && aNs == -1 && pool.strings.getOrNull(aNameIdx) == "package" && aType == TYPE_STRING) {
                        val curPkg = pool.strings.getOrNull(aData)
                        if (curPkg == oldPackage || curPkg == newPackage) {
                            setAttrString(aOff, newPackage)
                            manifestPackageRewritten = true
                        }
                        continue
                    }

                    if (tagName == "application" && newAppLabel != null && isAndroidAttr(aNs, aNameIdx, RES_ID_LABEL, "label")) {
                        setAttrString(aOff, newAppLabel)
                        continue
                    }

                    if (aType != TYPE_STRING) continue
                    val curStr = pool.strings.getOrNull(aData) ?: continue

                    if (tagName in COMPONENT_TAGS && isAndroidAttr(aNs, aNameIdx, RES_ID_NAME, "name")) {
                        val expanded = expandComponentClassName(curStr, oldPackage)
                        if (expanded != curStr) setAttrString(aOff, expanded)
                    } else if (tagName == "activity-alias" && isAndroidAttr(aNs, aNameIdx, RES_ID_TARGET_ACTIVITY, "targetActivity")) {
                        val expanded = expandComponentClassName(curStr, oldPackage)
                        if (expanded != curStr) setAttrString(aOff, expanded)
                    } else if (tagName == "provider" && isAndroidAttr(aNs, aNameIdx, RES_ID_AUTHORITIES, "authorities")) {
                        val rewritten = rewriteAuthorityList(curStr, oldPackage, newPackage)
                        if (rewritten != curStr) setAttrString(aOff, rewritten)
                    } else if (tagName == "permission" && isAndroidAttr(aNs, aNameIdx, RES_ID_NAME, "name")) {
                        val rewritten = declaredPermRemap[curStr] ?: rewritePermissionName(curStr, oldPackage, newPackage)
                        if (rewritten != curStr) setAttrString(aOff, rewritten)
                    } else if ((tagName == "uses-permission" || tagName == "uses-permission-sdk-23") &&
                        isAndroidAttr(aNs, aNameIdx, RES_ID_NAME, "name")
                    ) {
                        val rewritten = declaredPermRemap[curStr]
                            ?: if (curStr == oldPackage || curStr.startsWith("$oldPackage.")) {
                                rewritePermissionName(curStr, oldPackage, newPackage)
                            } else curStr
                        if (rewritten != curStr) setAttrString(aOff, rewritten)
                    } else if (isAndroidAttr(aNs, aNameIdx, RES_ID_PERMISSION, "permission")) {
                        val rewritten = declaredPermRemap[curStr]
                            ?: if (curStr == oldPackage || curStr.startsWith("$oldPackage.")) {
                                rewritePermissionName(curStr, oldPackage, newPackage)
                            } else curStr
                        if (rewritten != curStr) setAttrString(aOff, rewritten)
                    }
                }
            }
            bodyChunks.add(copy)
        }

        check(manifestPackageRewritten) { AppStrings.get(R.string.data_axmlmanifestpatcher_1126ca, "未能在 AndroidManifest.xml 中改写包名（期望 $oldPackage）", oldPackage) }

        val newPoolBytes = encodeStringPool(pool) { it }
        val resMapBytes = if (resMapPos >= 0) chunks[resMapPos].data else ByteArray(0)
        val totalBodySize = newPoolBytes.size + resMapBytes.size + bodyChunks.sumOf { it.size }
        val totalSize = 8 + totalBodySize
        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(RES_XML_TYPE.toShort())
        out.putShort(8.toShort())
        out.putInt(totalSize)
        out.put(newPoolBytes)
        if (resMapBytes.isNotEmpty()) out.put(resMapBytes)
        bodyChunks.forEach { out.put(it) }
        return out.array()
    }
}

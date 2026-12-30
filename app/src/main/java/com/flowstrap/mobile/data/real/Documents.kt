package com.flowstrap.mobile.data.real

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.flowstrap.mobile.domain.bridge.DocumentBridge
import java.io.ByteArrayOutputStream
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal class Documents(private val context: Context) : DocumentBridge {
    private val resolver = context.contentResolver
    private fun uri(value: String) = Uri.parse(value).also { require(it.scheme == "content") { AppStrings.get(R.string.data_documents_237273, "请选择系统文件提供方中的文件") } }
    private fun open(value: String) = requireNotNull(resolver.openInputStream(uri(value))) { AppStrings.get(R.string.data_documents_63bda3, "无法打开所选文件") }

    override suspend fun readJson(document: String) = withContext(Dispatchers.IO) {
        val bytes = ByteArrayOutputStream()
        open(document).use { it.copyLimited(bytes, BACKUP_LIMIT.toLong()) }
        bytes.toByteArray().decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF")
    }
    private suspend fun writeUtf8Verified(document: String, content: String, successMessage: String) = operation {
        val target = uri(document)
        val bytes = content.toByteArray(Charsets.UTF_8)
        var lastError: Exception? = null
        // Some Android 15 Downloads providers reject the optional truncate mode ("wt")
        // even though the URI came from ACTION_CREATE_DOCUMENT. Start with the portable
        // write mode and keep a strict read-back check so a provider cannot report a
        // successful export with a stale or partially written file.
        for (mode in listOf("w", "wt")) {
            try {
                val descriptor = resolver.openFileDescriptor(target, mode)
                requireNotNull(descriptor) { AppStrings.get(R.string.data_documents_486fd8, "无法写入目标文件") }
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
                    output.write(bytes)
                    output.flush()
                }
                lastError = null
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        lastError?.let { throw it }
        val readBack = resolver.openInputStream(target)?.use { input ->
            ByteArrayOutputStream().also { input.copyLimited(it, BACKUP_LIMIT.toLong()) }.toByteArray()
        } ?: error(AppStrings.get(R.string.data_documents_1305f0, "无法验证导出的文件"))
        check(readBack.contentEquals(bytes)) { AppStrings.get(R.string.data_documents_5757d6, "文件提供方未完整保存导出内容") }
        successMessage
    }

    override suspend fun writeJson(document: String, json: String) =
        writeUtf8Verified(document, json, AppStrings.get(R.string.data_documents_1a1eee, "JSON 已导出到所选位置"))

    override suspend fun writeText(document: String, text: String) =
        writeUtf8Verified(document, text, AppStrings.get(R.string.data_documents_43eb17, "诊断报告已导出到所选位置"))

    fun writeStream(document: String, writer: (OutputStream) -> Unit) {
        val target = uri(document)
        var lastError: Exception? = null
        for (mode in listOf("w", "wt")) {
            try {
                val descriptor = resolver.openFileDescriptor(target, mode)
                requireNotNull(descriptor) { AppStrings.get(R.string.data_documents_486fd8, "无法写入目标文件") }
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { output ->
                    writer(output)
                    output.flush()
                }
                lastError = null
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        lastError?.let { throw it }
    }

    fun <T> withFile(value: String, limit: Long, action: (String, File) -> T): T {
        val name = resolver.query(uri(value), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.substringAfterLast('/')?.takeLast(150) ?: error(AppStrings.get(R.string.data_documents_1eda91, "无法读取文件名"))
        val file = File.createTempFile("import", ".part", context.cacheDir)
        return try {
            open(value).use { input -> file.outputStream().use { input.copyLimited(it, limit) } }
            action(name, file)
        } finally { file.delete() }
    }
}

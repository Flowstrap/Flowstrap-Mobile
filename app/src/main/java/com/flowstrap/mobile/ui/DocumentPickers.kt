package com.flowstrap.mobile.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.*
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal data class JsonPicker(val open: () -> Unit, val save: () -> Unit)

private fun downloadDirectoryUri(): Uri = DocumentsContract.buildDocumentUri(
    "com.android.externalstorage.documents", "primary:Download"
)

private fun openDocumentIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE)
    .setType("*/*")
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    .apply {
        if (Build.VERSION.SDK_INT >= 26) putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloadDirectoryUri())
    }

private fun createJsonIntent(fileName: String): Intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE)
    .setType("application/json")
    .putExtra(Intent.EXTRA_TITLE, fileName)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
    .apply {
        // MuMu's Downloads provider can create a zero-byte placeholder but refuses a
        // subsequent write. Start in the writable primary-storage provider instead.
        if (Build.VERSION.SDK_INT >= 26) putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloadDirectoryUri())
    }

@Composable
internal fun rememberFilePicker(onSelection: (String) -> Unit): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { onSelection(it.toString()) }
    }
    return { picker.launch(openDocumentIntent()) }
}

@Composable
internal fun rememberRepackExportPicker(
    fileNameProvider: () -> String,
    mimeTypeProvider: () -> String,
    onSelection: (String) -> Unit
): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { onSelection(it.toString()) }
    }
    return {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(mimeTypeProvider())
            .putExtra(Intent.EXTRA_TITLE, fileNameProvider())
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            .apply {
                if (Build.VERSION.SDK_INT >= 26) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloadDirectoryUri())
                }
            }
        picker.launch(intent)
    }
}

@Composable
internal fun rememberTextExportPicker(
    fileNameProvider: () -> String,
    onSelection: (String) -> Unit
): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { onSelection(it.toString()) }
    }
    return {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, fileNameProvider())
            .addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            .apply {
                if (Build.VERSION.SDK_INT >= 26) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, downloadDirectoryUri())
                }
            }
        picker.launch(intent)
    }
}

@Composable
internal fun rememberJsonPicker(vm: FlowstrapViewModel, backup: Boolean): JsonPicker {
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val open = rememberFilePicker { document ->
        if (backup) pending = document else vm.importJson(document, false)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { vm.exportJson(it.toString(), backup) }
    }
    pending?.let { document ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(AppStrings.get(R.string.ui_documentpickers_6cc4d7, "恢复完整备份？")) },
            text = { Text(AppStrings.get(R.string.ui_documentpickers_cd1225, "将覆盖当前本地配置。")) },
            confirmButton = { TextButton(onClick = { pending = null; vm.importJson(document, true) }) { Text(AppStrings.get(R.string.ui_documentpickers_79748c, "恢复")) } },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(AppStrings.get(R.string.cmp_colorpicker_4d0b46, "取消")) } }
        )
    }
    return JsonPicker(open) { save.launch(createJsonIntent(if (backup) "Flowstrap-backup.json" else "ClientAppSettings.json")) }
}

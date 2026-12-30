package com.flowstrap.mobile.data.real

import android.content.Context
import android.graphics.*
import com.flowstrap.mobile.domain.model.*
import java.io.File
import java.util.zip.ZipFile
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal class PresetAssets(private val context: Context) {
    private val folder = File(context.filesDir, "presets").apply { mkdirs() }
    private val fontsCommit = "ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9"
    private val fonts = mapOf(
        FontOption.INTER to ("inter/Inter%5Bopsz%2Cwght%5D.ttf" to "29160a80ff49ddcab2c97711247e08b1fab27a484a329ce8b813d820dc559031"),
        FontOption.JETBRAINS_MONO to ("jetbrainsmono/JetBrainsMono%5Bwght%5D.ttf" to "48715a42ec242c21e9f02692891e147d022299a52e48d5e413e1a942193ffeda"),
        FontOption.NOTO_SANS_SC to ("notosanssc/NotoSansSC%5Bwght%5D.ttf" to "a3041811a78c361b1de50f953c805e0244951c21c5bd412f7232ef0d899af0da")
    )
    private fun fetch(
        name: String,
        url: String,
        digest: String,
        onBytes: ((downloaded: Long, total: Long) -> Unit)? = null,
        onVerifying: (() -> Unit)? = null
    ): File {
        val output = File(folder, name)
        if (output.isFile && output.sha256() == digest) return output
        val temp = File.createTempFile("preset", ".part", folder)
        try {
            GitHub.download(
                url = url,
                file = temp,
                max = 32L shl 20,
                onBytes = onBytes,
                verify = {
                    onVerifying?.invoke()
                    check(it.sha256() == digest) { AppStrings.get(R.string.data_presetassets_792404, "预设文件 SHA-256 不匹配") }
                }
            )
            check(temp.renameTo(output)) { AppStrings.get(R.string.data_presetassets_ad5d00, "无法保存预设") }
            return output
        } finally { temp.delete() }
    }

    private val customFont get() = File(folder, "custom.font")
    fun importFont(name: String, src: File) {
        require(name.substringAfterLast('.').lowercase() in setOf("ttf", "otf")) { AppStrings.get(R.string.data_presetassets_40b676, "请选择 TTF 或 OTF 文件") }
        val bytes = ByteArray(4)
        src.inputStream().use { require(it.read(bytes) == 4) { AppStrings.get(R.string.data_presetassets_8658c6, "字体文件不完整") } }
        require(bytes.contentEquals(byteArrayOf(0, 1, 0, 0)) || bytes.decodeToString() == "OTTO") { AppStrings.get(R.string.data_presetassets_e9a956, "无效的字体文件") }
        Typeface.createFromFile(src)
        val staged = File.createTempFile("custom-font", ".part", folder)
        try {
            src.inputStream().use { input -> staged.outputStream().use { input.copyTo(it) } }
            if (customFont.exists()) customFont.delete()
            check(staged.renameTo(customFont)) { AppStrings.get(R.string.data_presetassets_d2864e, "无法保存字体文件") }
        } finally {
            staged.delete()
        }
    }
    fun font(
        option: FontOption,
        onBytes: ((downloaded: Long, total: Long) -> Unit)? = null,
        onVerifying: (() -> Unit)? = null
    ): File? {
        if (option == FontOption.DEFAULT) return null
        if (option == FontOption.LOCAL_CUSTOM) return customFont.also { require(it.isFile) { AppStrings.get(R.string.data_presetassets_e48389, "请先导入本地字体") } }
        val (path, hash) = fonts.getValue(option)
        return fetch(
            name = "${option.id}.ttf",
            url = "https://raw.githubusercontent.com/google/fonts/$fontsCommit/ofl/$path",
            digest = hash,
            onBytes = onBytes,
            onVerifying = onVerifying
        )
    }
    fun sound(
        preset: SoundPreset,
        onBytes: ((downloaded: Long, total: Long) -> Unit)? = null,
        onVerifying: (() -> Unit)? = null
    ): File? = when (preset) {
        SoundPreset.DEFAULT -> null
        SoundPreset.CLASSIC_OOF -> {
            val file = fetch(
                name = "classic.zip",
                url = "${Marketplace.RAW}/8a9d9f3d0818bf515219db48f1f140ed97cba5d8/mods/old-death-sound.zip",
                digest = "c27172b7a540fe10471d35b7af7fa9d14d5064919d2284e169bd1409fb80d4b1",
                onBytes = onBytes,
                onVerifying = onVerifying
            )
            File(folder, "classic.ogg").also { output ->
                ZipFile(file).use { zip ->
                    zip.getInputStream(zip.getEntry("content/sounds/ouch.ogg")).use { input -> output.outputStream().use { input.copyLimited(it, 1048576) } }
                }
            }
        }
        SoundPreset.CLEAN_UI -> File(folder, "click.ogg").also { out ->
            context.assets.open("click.ogg").use { input -> out.outputStream().use { input.copyTo(it) } }
        }
    }
    fun cursor(style: CursorStyle): File? {
        if (style == CursorStyle.DEFAULT) return null
        val image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
        val path = Path().apply {
            if (style == CursorStyle.MINIMAL_DOT) addCircle(32f, 32f, 3.5f, Path.Direction.CW)
            else {
                moveTo(31f, 30f); lineTo(32f, 53f); lineTo(38f, 47f); lineTo(44f, 58f)
                lineTo(48f, 56f); lineTo(42f, 45f); lineTo(51f, 45f); close()
            }
        }
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f; paint.color = Color.BLACK
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL; paint.color = Color.WHITE
        canvas.drawPath(path, paint)
        return File(folder, "cursor.png").also { file ->
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            image.recycle()
        }
    }
}

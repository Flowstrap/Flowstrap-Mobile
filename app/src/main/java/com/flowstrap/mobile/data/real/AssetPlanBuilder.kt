package com.flowstrap.mobile.data.real

import com.flowstrap.mobile.domain.model.FontScope
import com.flowstrap.mobile.domain.model.SoundPreset
import java.io.File
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Shared asset replacement planner used by both Root bind-mount (`RootAssets`)
 * and non-Root APK repacking (`ApkRepackEngine`).
 */
internal object AssetPlanBuilder {

    fun build(
        baseApk: File,
        packs: List<File>,
        settings: Settings,
        presets: PresetAssets,
        allowEmpty: Boolean = false
    ): Map<String, File> {
        val apkEntries = ApkAssetPatcher.listAssetEntries(baseApk)
        val chosen = linkedMapOf<String, File>()

        fun addAsset(relative: String, file: File) {
            require(ModArchive.asset(relative) == relative && file.isFile) { AppStrings.get(R.string.data_assetplanbuilder_f4a93d, "无效资源：$relative", relative) }
            val apkKey = "assets/$relative"
            require(chosen.put(apkKey, file) == null) { AppStrings.get(R.string.data_assetplanbuilder_c13555, "资源冲突：$relative，请关闭其中一个 Mod 或预设", relative) }
        }

        packs.forEach { pack ->
            require(pack.isDirectory) { AppStrings.get(R.string.data_assetplanbuilder_4d0cec, "缺少已启用的 Mod 目录，请重新导入") }
            pack.walkTopDown().filter { it.isFile }.forEach { file ->
                addAsset(file.relativeTo(pack).invariantSeparatorsPath, file)
            }
        }

        presets.cursor(settings.cursor)?.let { cursor ->
            listOf("ArrowCursor.png", "ArrowFarCursor.png").forEach { name ->
                addAsset("content/textures/Cursors/KeyboardMouse/$name", cursor)
            }
        }

        presets.sound(settings.sound)?.let { sound ->
            val options = if (settings.sound == SoundPreset.CLASSIC_OOF) {
                listOf("oof.ogg", "ouch.ogg")
            } else {
                listOf("button.ogg", "click.ogg", "uiclick.ogg")
            }
            val matched = options.firstOrNull { opt ->
                apkEntries.any { it.equals("assets/content/sounds/$opt", ignoreCase = true) }
            } ?: options.first()
            addAsset("content/sounds/$matched", sound)
        }

        presets.font(settings.font.selectedFont)?.let { font ->
            val fontEntries = apkEntries.filter { entry ->
                val lower = entry.lowercase()
                lower.startsWith("assets/content/fonts/") &&
                    !lower.substringAfter("assets/content/fonts/").contains('/') &&
                    (lower.endsWith(".ttf") || lower.endsWith(".otf")) &&
                    !lower.contains("emoji") &&
                    !lower.contains("icon") &&
                    (settings.font.scope == FontScope.ALL_GAME_TEXT ||
                        entry.substringAfterLast('/').startsWith("BuilderSans", ignoreCase = true) ||
                        entry.substringAfterLast('/').startsWith("SourceSansPro", ignoreCase = true))
            }
            check(fontEntries.isNotEmpty()) { AppStrings.get(R.string.data_assetplanbuilder_b78641, "未在该客户端安装包内发现可替换的游戏字体") }
            fontEntries.forEach { entry ->
                addAsset(entry.removePrefix("assets/"), font)
            }
        }

        if (allowEmpty && chosen.isEmpty()) {
            return chosen
        }
        require(chosen.size in 1..2048 && chosen.values.sumOf { it.length() } <= 512L shl 20) {
            AppStrings.get(R.string.data_assetplanbuilder_96ef97, "请至少启用一个 Mod、音效、光标或字体预设")
        }
        return chosen
    }
}

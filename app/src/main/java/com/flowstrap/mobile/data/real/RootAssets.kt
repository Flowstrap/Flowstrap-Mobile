package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.model.FontScope
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.domain.model.SoundPreset
import java.io.File

internal const val REMOTE_MODS_DIR = "/data/local/tmp/flowstrap_mods"

/**
 * Applies Mods, audio/cursor presets, and game fonts to Roblox Android via a
 * non-destructive Root bind-mount over the installed APK (`assets/content/...`),
 * aligned with Voidstrap Android's `mods/engine.rs`.
 *
 * - Original installed APK under `/data/app/...` is NEVER modified on disk.
 * - Automatically force-stops Roblox when mounting/unmounting so users are never
 *   caught in an "exit Roblox / open Roblox" loop.
 * - Uses `nsenter -t 1 -m --` when available so the mount applies in Android's
 *   global mount namespace (Magisk / KernelSU / APatch compatible).
 */
internal class RootAssets(context: Context, private val target: RobloxTarget) {
    private val pkg = target.packageName
    private val app = context.packageManager.getApplicationInfo(pkg, 0)
    private val cacheDir = File(context.cacheDir, "mod-build").apply { mkdirs() }
    private val targetApk: String = findAssetsApk()

    private fun findAssetsApk(): String {
        val candidates = buildList {
            app.sourceDir?.let(::add)
            app.splitSourceDirs?.forEach(::add)
        }.distinct()
        return candidates.firstOrNull { path ->
            val file = File(path)
            file.isFile && ApkAssetPatcher.containsRobloxAssets(file)
        } ?: app.sourceDir ?: error("未找到 ${target.displayName} 的安装包路径")
    }

    private fun readableBaseApk(): File {
        val orig = File("$REMOTE_MODS_DIR/$pkg.orig.apk")
        val targetFile = File(targetApk)
        return if (isMounted() && orig.isFile && orig.canRead() && orig.length() > 0) orig else targetFile
    }

    private fun isMounted(): Boolean = runCatching {
        val mountInfo = File("/proc/self/mountinfo").readText()
        mountInfo.lineSequence().any { line ->
            line.contains(" $targetApk ") && line.contains("/flowstrap_mods/$pkg.apk")
        }
    }.getOrDefault(false)

    fun plan(packs: List<File>, settings: Settings, presets: PresetAssets): Map<String, File> {
        val baseApk = readableBaseApk()
        val apkEntries = ApkAssetPatcher.listAssetEntries(baseApk)
        val chosen = linkedMapOf<String, File>()

        fun addAsset(relative: String, file: File) {
            require(ModArchive.asset(relative) == relative && file.isFile) { "无效资源：$relative" }
            val apkKey = "assets/$relative"
            require(chosen.put(apkKey, file) == null) { "资源冲突：$relative，请关闭其中一个 Mod 或预设" }
        }

        packs.forEach { pack ->
            require(pack.isDirectory) { "缺少已启用的 Mod 目录，请重新导入" }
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
            check(fontEntries.isNotEmpty()) { "未在该客户端安装包内发现可替换的游戏字体" }
            fontEntries.forEach { entry ->
                addAsset(entry.removePrefix("assets/"), font)
            }
        }

        require(chosen.size in 1..2048 && chosen.values.sumOf { it.length() } <= 512L shl 20) {
            "请至少启用一个 Mod、音效、光标或字体预设"
        }
        return chosen
    }

    fun apply(files: Map<String, File>): String {
        val baseApk = readableBaseApk()
        val stagedApk = File.createTempFile("patched-", ".apk", cacheDir)
        try {
            val patchedCount = ApkAssetPatcher.patch(baseApk, stagedApk, files)
            val script = buildMountScript(pkg, targetApk, stagedApk.absolutePath)
            shell(script, root = true, seconds = 90)
            return "已通过 Root 挂载应用 $patchedCount 个资源文件（未改写原安装包，下次启动即生效）"
        } finally {
            stagedApk.delete()
        }
    }

    fun restore(): String {
        val script = buildRestoreScript(pkg, targetApk)
        shell(script, root = true, seconds = 45)
        return "已卸载 Root 资源挂载并还原 ${target.shortName} 原始安装包"
    }

    companion object {
        private fun quote(value: String): String = "'${value.replace("'", "'\\''")}'"

        private fun commonHeader(pkg: String, targetApk: String): String {
            require(RobloxTarget.entries.any { it.packageName == pkg }) { "不支持的目标包名" }
            require(targetApk.startsWith("/data/app/") && targetApk.endsWith(".apk") && !targetApk.contains("..")) {
                "安装包路径无效"
            }
            return """
                set -e
                [ `id -u` = 0 ] || { echo '未获得 Root 权限'; exit 1; }
                P=${quote(pkg)}
                T=${quote(targetApk)}
                R=${quote(REMOTE_MODS_DIR)}
                D="${'$'}R/${'$'}P.apk"
                O="${'$'}R/${'$'}P.orig.apk"
                NS=''
                if nsenter -t 1 -m -- true 2>/dev/null; then NS='nsenter -t 1 -m --'; fi
                unmount_all() {
                    if [ -r /proc/1/mountinfo ]; then
                        M=`cat /proc/1/mountinfo`
                        echo "${'$'}M" | while read -r a b c r m rest; do
                            case "${'$'}r" in
                                */flowstrap_mods/"${'$'}P".apk) ${'$'}NS umount -l "${'$'}m" 2>/dev/null || true ;;
                            esac
                            if [ "${'$'}m" = "${'$'}T" ] || [ "${'$'}m" = "${'$'}O" ]; then
                                ${'$'}NS umount -l "${'$'}m" 2>/dev/null || true
                            fi
                        done
                    else
                        ${'$'}NS umount -l "${'$'}T" 2>/dev/null || true
                        ${'$'}NS umount -l "${'$'}O" 2>/dev/null || true
                    fi
                }
            """.trimIndent()
        }

        internal fun buildMountScript(pkg: String, targetApk: String, stagedApk: String): String {
            require(stagedApk.startsWith("/") && stagedApk.endsWith(".apk") && !stagedApk.contains("..")) {
                "临时安装包路径无效"
            }
            return """
                ${commonHeader(pkg, targetApk)}
                B=${quote(stagedApk)}
                [ -e "${'$'}T" ] || { echo '未找到目标 Roblox 安装包'; exit 4; }
                [ -f "${'$'}B" ] || { echo '未找到构建好的补丁安装包'; exit 2; }
                if pidof "${'$'}P" >/dev/null 2>&1; then am force-stop "${'$'}P" 2>/dev/null || true; fi
                mkdir -p "${'$'}R" && chmod 755 "${'$'}R"
                unmount_all
                rm -f "${'$'}D" "${'$'}O"
                mv -f "${'$'}B" "${'$'}D" 2>/dev/null || { cp -f "${'$'}B" "${'$'}D" && rm -f "${'$'}B"; }
                if ! ln "${'$'}T" "${'$'}O" 2>/dev/null; then
                    touch "${'$'}O" && chmod 644 "${'$'}O"
                    ${'$'}NS mount -o bind "${'$'}T" "${'$'}O" 2>/dev/null || true
                    ${'$'}NS mount -o private none "${'$'}O" 2>/dev/null || true
                fi
                chown 1000:1000 "${'$'}D" 2>/dev/null || true
                chmod 644 "${'$'}D"
                chcon u:object_r:apk_data_file:s0 "${'$'}D" 2>/dev/null || true
                ${'$'}NS mount -o bind "${'$'}D" "${'$'}T" || { echo 'Root 挂载失败，请检查内核/挂载命名空间权限'; exit 5; }
                if pidof "${'$'}P" >/dev/null 2>&1; then am force-stop "${'$'}P" 2>/dev/null || true; fi
            """.trimIndent()
        }

        internal fun buildRestoreScript(pkg: String, targetApk: String): String = """
            ${commonHeader(pkg, targetApk)}
            if pidof "${'$'}P" >/dev/null 2>&1; then am force-stop "${'$'}P" 2>/dev/null || true; fi
            unmount_all
            rm -f "${'$'}D" "${'$'}O"
        """.trimIndent()
    }
}

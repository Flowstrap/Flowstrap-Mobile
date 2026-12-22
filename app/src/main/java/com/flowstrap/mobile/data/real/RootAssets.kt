package com.flowstrap.mobile.data.real

import android.content.Context
import android.os.Process
import com.flowstrap.mobile.domain.model.*
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
internal data class OverlayEntry(val relative: String, val original: String, val replacement: String)

/** Existing loose resources only. Never rewrite a signed APK or create a guessed asset tree. */
internal class RootAssets(context: Context, private val target: RobloxTarget) {
    private val pkg = target.packageName
    private val app = context.packageManager.getApplicationInfo(pkg, 0)
    private val storage = File(context.noBackupFilesDir, "originals/$pkg")
    private val manifest = File(storage, "backup.json")
    private val user = Process.myUid() / 100000
    private val primaryDir = app.dataDir?.takeIf {
        it.matches(Regex("/data/(?:user/[0-9]{1,3}|data)/${Regex.escape(pkg)}"))
    } ?: "/data/user/$user/$pkg"
    private val fallbackDir = if (user == 0) "/data/data/$pkg" else ""
    private val uid = Process.myUid()
    private val header = """
        set -eu
        [ `id -u` = 0 ] || { echo '未获得 Root 权限'; exit 1; }
        if pidof '$pkg' >/dev/null 2>&1; then echo '请先退出 Roblox，再应用或还原'; exit 1; fi
        data_root=''
        if [ -d '$primaryDir/files' ] && [ ! -L '$primaryDir/files' ]; then
            data_root='$primaryDir/files'
        elif [ -n '$fallbackDir' ] && [ -d '$fallbackDir/files' ] && [ ! -L '$fallbackDir/files' ]; then
            data_root='$fallbackDir/files'
        else
            echo '未找到 Roblox 数据目录，请先打开一次 Roblox'; exit 1
        fi
        [ `stat -c %u "${'$'}data_root"` = '${app.uid}' ] || { echo '目标数据目录属主不匹配'; exit 1; }
        cd "${'$'}data_root"
        if [ -d content ] && [ ! -L content ]; then :
        elif [ -d assets/content ] && [ ! -L assets ] && [ ! -L assets/content ]; then cd assets
        else echo '此客户端没有可覆盖的独立资源目录，未修改 APK'; exit 1; fi
        root=`pwd -P`
    """.trimIndent() + "\n"
    private fun run(commands: String) = shell(header + commands, true, seconds = 90)

    fun plan(packs: List<File>, settings: Settings, presets: PresetAssets): Map<String, File> {
        check(!manifest.exists()) { "已有备份，请先还原原始文件，再应用新方案" }
        val chosen = linkedMapOf<String, File>()
        fun add(key: String, file: File) {
            require(ModArchive.asset(key) == key && file.isFile) { "无效资源：$key" }
            require(chosen.put(key, file) == null) { "资源冲突：$key，请关闭其中一个 Mod 或预设" }
        }
        packs.forEach { pack ->
            require(pack.isDirectory) { "缺少备份中启用的 Mod，请重新导入" }
            pack.walkTopDown().filter { it.isFile }.forEach { add(it.relativeTo(pack).invariantSeparatorsPath, it) }
        }
        presets.cursor(settings.cursor)?.let { cursor ->
            listOf("ArrowCursor.png", "ArrowFarCursor.png").forEach { name -> add("content/textures/Cursors/KeyboardMouse/$name", cursor) }
        }
        presets.sound(settings.sound)?.let { sound ->
            val options = if (settings.sound == SoundPreset.CLASSIC_OOF) listOf("oof.ogg", "ouch.ogg") else listOf("button.ogg", "click.ogg", "uiclick.ogg")
            val name = run(options.joinToString("\n") { "if [ -f 'content/sounds/$it' ]; then echo '$it'; exit 0; fi" })
            check(name in options) { "此版本没有匹配的音效文件" }
            add("content/sounds/$name", sound)
        }
        presets.font(settings.font.selectedFont)?.let { font ->
            val names = run("find content/fonts -maxdepth 1 -type f").lines().filter {
                (it.endsWith(".ttf", true) || it.endsWith(".otf", true)) && !it.contains("emoji", true) && !it.contains("icon", true) &&
                    (settings.font.scope == FontScope.ALL_GAME_TEXT || it.substringAfterLast('/').startsWith("BuilderSans") || it.substringAfterLast('/').startsWith("SourceSansPro"))
            }
            check(names.isNotEmpty()) { "未发现可替换的游戏字体" }
            names.forEach { add(it, font) }
        }
        require(chosen.size in 1..2048 && chosen.values.sumOf { it.length() } <= 512L shl 20) { "没有启用资源或本次替换总量超过 512 MiB" }
        return chosen
    }

    private fun guard(path: String): String {
        require(ModArchive.asset(path) == path)
        return """
            dst='${path}'
            [ -f "${'$'}dst" ] && [ "`readlink -f "${'$'}dst"`" = "${'$'}root/${'$'}dst" ] && [ `stat -c %u "${'$'}dst"` = '${app.uid}' ] || { echo '未找到安全的目标文件：$path'; exit 1; }
        """.trimIndent() + "\n"
    }
    private fun backupFile(i: Int) = File(storage, "$i.bak")
    private fun persist(entries: List<OverlayEntry>) {
        val tmp = File(storage, "backup.part")
        tmp.outputStream().use { it.write(prettyJson.encodeToString(entries).toByteArray()); it.fd.sync() }
        check(tmp.renameTo(manifest)) { "无法建立恢复清单" }
    }

    fun apply(files: Map<String, File>): String {
        check(!manifest.exists()) { "请先还原上次的备份" }
        storage.mkdirs()
        val ordered = files.entries.toList()
        var total = 0L
        val entries = ordered.mapIndexed { i, (relative, src) ->
            val bak = backupFile(i).apply { outputStream().close() }
            val output = run(guard(relative) + """
                [ `stat -c %s "${'$'}dst"` -le ${minOf(32L shl 20, (512L shl 20) - total)} ] || exit 1
                cat "${'$'}dst" > '${bak.absolutePath}'
                cmp "${'$'}dst" '${bak.absolutePath}'
                sha256sum "${'$'}dst" | cut -d ' ' -f 1
            """.trimIndent())
            total += bak.length()
            check(bak.sha256() == output) { "备份校验失败：$relative" }
            OverlayEntry(relative, output, src.sha256())
        }
        persist(entries) // From here on, a killed process can recover with Restore.
        try {
            entries.forEachIndexed { i, entry -> replace(entry.relative, ordered[i].value, entry.original, entry.replacement) }
        } catch (failure: Exception) {
            val rollback = runCatching { restore() }
            error("应用失败，${if (rollback.isSuccess) "已回滚" else "保留备份，请执行还原"}：${failure.message}")
        }
        return "已备份并校验替换 ${entries.size} 个文件，重新启动客户端后检查效果"
    }

    private fun replace(relative: String, src: File, before: String, after: String) {
        require(listOf(before, after).all { it.matches(Regex("[a-f0-9]{64}")) })
        require(src.isFile && src.canonicalPath == src.absolutePath && !src.path.contains('\''))
        run(guard(relative) + """
            now=`sha256sum "${'$'}dst" | cut -d ' ' -f 1`
            if [ "${'$'}now" = '$after' ]; then exit 0; fi
            [ "${'$'}now" = '$before' ] || { echo '目标文件已被其他程序更改，拒绝覆盖'; exit 1; }
            [ `stat -c %u '${src.path}'` = '$uid' ] || exit 1
            tmp=`mktemp "${'$'}dst.flowstrap.XXXXXX"`
            trap 'rm -f "${'$'}tmp"' EXIT
            cat '${src.path}' > "${'$'}tmp"
            [ "`sha256sum "${'$'}tmp" | cut -d ' ' -f 1`" = '$after' ]
            chmod `stat -c %a "${'$'}dst"` "${'$'}tmp"
            chown ${app.uid}:`stat -c %g "${'$'}dst"` "${'$'}tmp"
            restorecon "${'$'}tmp" 2>/dev/null || true
            mv -f "${'$'}tmp" "${'$'}dst"
            cmp '${src.path}' "${'$'}dst"
        """.trimIndent())
    }

    fun restore(): String {
        check(manifest.isFile) { "该客户端没有待还原的备份" }
        val entries = prettyJson.decodeFromString<List<OverlayEntry>>(manifest.readText())
        entries.forEachIndexed { i, entry -> require(backupFile(i).sha256() == entry.original) { "原始备份校验失败，未覆盖文件" } }
        entries.forEachIndexed { i, entry -> replace(entry.relative, backupFile(i), entry.replacement, entry.original) }
        check(manifest.delete()) { "已还原，无法清除恢复清单" }
        entries.indices.forEach { backupFile(it).delete() }
        return "已校验并还原 ${entries.size} 个原始文件"
    }
}

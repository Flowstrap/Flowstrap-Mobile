package com.flowstrap.mobile.data.real

import android.os.Process
import androidx.annotation.Keep
import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.model.RobloxTarget
import java.io.File
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlin.system.exitProcess

internal const val TMP_FLAGS = "/data/local/tmp/ClientAppSettings.json"
private const val CAP = "debug.graphics.game_default_frame_rate.disabled"
private val SU_DIRS = listOf(
    "/system/bin",
    "/system/xbin",
    "/sbin",
    "/debug_ramdisk",
    "/vendor/bin",
    "/su/bin",
    "/data/adb/ksu/bin",
    "/data/adb/ap/bin"
)

internal fun resolveSuBin(): String {
    val pathDirs = System.getenv("PATH")?.split(':')?.filter { it.isNotBlank() }.orEmpty()
    for (dir in pathDirs + SU_DIRS) {
        val candidate = File(dir, "su")
        if (candidate.exists()) return candidate.absolutePath
    }
    return "su"
}

/** Commands are constructed internally. Never interpolate document contents or arbitrary paths. */
internal fun shell(script: String, root: Boolean, input: ByteArray = byteArrayOf(), seconds: Long = 20): String {
    val binary = if (root) resolveSuBin() else "/system/bin/sh"
    val proc = ProcessBuilder(binary, "-c", script).redirectErrorStream(true).start()
    val work = FutureTask {
        proc.outputStream.use { it.write(input) }
        val text = proc.inputStream.bufferedReader().use { it.readText() }.trim()
        check(proc.waitFor() == 0) { text.takeLast(220).ifBlank { "权限不足或命令执行失败" } }
        text
    }
    thread(isDaemon = true, name = "Flowstrap-IO") { work.run() }
    return try { work.get(seconds, TimeUnit.SECONDS) }
    catch (_: TimeoutException) { error("授权或命令执行超时") }
    catch (e: java.util.concurrent.ExecutionException) { throw IllegalStateException(e.cause?.message, e.cause) }
    finally { proc.destroy() }
}

internal fun buildWriteSettingsScript(
    pkg: String,
    byteSize: Int,
    cap: Int,
    user: Int,
    root: Boolean
): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999 && cap in -1..1)
    require(byteSize in 2..ClientSettings.MAX_BYTES)

    val primaryBase = if (root) "/data/user/$user/$pkg" else "/storage/emulated/$user/Android/data/$pkg"
    val fallbackBase = if (root && user == 0) "/data/data/$pkg" else ""
    val capValue = when (cap) {
        1 -> "true"
        0 -> "false"
        else -> ""
    }

    val mirrorBlock = if (root) {
        """
        base=''
        if [ -d '$primaryBase' ] && [ ! -L '$primaryBase' ]; then
            base='$primaryBase'
        elif [ -n '$fallbackBase' ] && [ -d '$fallbackBase' ] && [ ! -L '$fallbackBase' ]; then
            base='$fallbackBase'
        fi
        synced='$TMP_FLAGS'
        if [ -n "${'$'}base" ] && [ ! -L "${'$'}base/files" ] && [ ! -L "${'$'}base/files/ClientSettings" ]; then
            output="${'$'}base/files/ClientSettings/ClientAppSettings.json"
            if [ ! -L "${'$'}output" ] && [ ! -d "${'$'}output" ]; then
                owner=`stat -c %u "${'$'}base" 2>/dev/null || true`
                case "${'$'}owner" in
                    ''|*[!0-9]*|0) ;;
                    *)
                        mkdir -p "${'$'}base/files/ClientSettings"
                        dest=`mktemp "${'$'}base/files/ClientSettings/.flowstrap.XXXXXX"`
                        cat '$TMP_FLAGS' > "${'$'}dest"
                        cmp '$TMP_FLAGS' "${'$'}dest"
                        chown "${'$'}owner:${'$'}owner" "${'$'}base/files" "${'$'}base/files/ClientSettings" "${'$'}dest" 2>/dev/null || true
                        chmod 600 "${'$'}dest"
                        mv -f "${'$'}dest" "${'$'}output"
                        restorecon "${'$'}output" 2>/dev/null || true
                        synced="${'$'}output"
                        ;;
                esac
            fi
        fi
        """.trimIndent()
    } else {
        """
        base='$primaryBase'
        synced='$TMP_FLAGS'
        if [ -d "${'$'}base" ] && [ ! -L "${'$'}base" ] && [ ! -L "${'$'}base/files" ] && [ ! -L "${'$'}base/files/ClientSettings" ]; then
            output="${'$'}base/files/ClientSettings/ClientAppSettings.json"
            if [ ! -L "${'$'}output" ] && [ ! -d "${'$'}output" ]; then
                if mkdir -p "${'$'}base/files/ClientSettings" 2>/dev/null; then
                    dest=`mktemp "${'$'}base/files/ClientSettings/.flowstrap.XXXXXX" 2>/dev/null || true`
                    if [ -n "${'$'}dest" ] && cat '$TMP_FLAGS' > "${'$'}dest" 2>/dev/null && cmp '$TMP_FLAGS' "${'$'}dest" 2>/dev/null; then
                        mv -f "${'$'}dest" "${'$'}output" 2>/dev/null && synced="${'$'}output" || rm -f "${'$'}dest"
                    else
                        rm -f "${'$'}dest" 2>/dev/null || true
                    fi
                fi
            fi
        fi
        """.trimIndent()
    }

    val capBlock = if (capValue.isNotEmpty()) {
        """
        setprop $CAP $capValue 2>/dev/null || true
        """.trimIndent()
    } else {
        ""
    }

    return """
        set -e
        umask 022
        [ ! -L '$TMP_FLAGS' ] && [ ! -d '$TMP_FLAGS' ] || { echo '临时配置路径异常（符号链接或目录）'; exit 1; }
        tmp=`mktemp /data/local/tmp/flowstrap.XXXXXX`
        dest=''
        trap 'rm -f "${'$'}tmp" "${'$'}dest" 2>/dev/null || true' EXIT
        cat > "${'$'}tmp"
        [ `wc -c < "${'$'}tmp"` -eq $byteSize ] || { echo '写入配置字节数校验失败'; exit 1; }
        chmod 0644 "${'$'}tmp"
        chcon u:object_r:shell_data_file:s0 "${'$'}tmp" 2>/dev/null || true
        mv -f "${'$'}tmp" '$TMP_FLAGS'
        tmp=''
        chmod 0644 '$TMP_FLAGS' 2>/dev/null || true
        chcon u:object_r:shell_data_file:s0 '$TMP_FLAGS' 2>/dev/null || true
        [ -r '$TMP_FLAGS' ] || { echo '无法读取写入后的临时配置文件'; exit 1; }
        $mirrorBlock
        $capBlock
        echo "${'$'}synced"
    """.trimIndent()
}

internal fun writeSettings(pkg: String, json: ByteArray, cap: Int, user: Int, root: Boolean): String {
    val script = buildWriteSettingsScript(pkg, json.size, cap, user, root)
    val result = shell(script, root, json)
    return result.lineSequence().lastOrNull { it.startsWith("/") }?.trim() ?: TMP_FLAGS
}

/** Binder only exposes the two fixed settings operations, not a general purpose shell. */
@Keep
class SettingsUserService : ISettingsHelper.Stub() {
    override fun destroy(): Unit = exitProcess(0)
    override fun uid(): Int = Process.myUid()
    override fun sync(target: String, json: ByteArray, cap: Int, userId: Int): String =
        writeSettings(target, json, cap, userId, root = false)
}

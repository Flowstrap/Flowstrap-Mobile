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
private const val CAP_DISABLED = "debug.graphics.game_default_frame_rate.disabled"
private const val CAP_PERSIST_ENABLED = "persist.graphics.game_default_frame_rate.enabled"
private val TARGET_FPS_JSON = Regex(""""DFIntTaskSchedulerTargetFps"\s*:\s*"?(\d{1,3})"?""")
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

internal fun extractTargetFps(json: ByteArray): Int =
    TARGET_FPS_JSON.find(json.decodeToString())
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.takeIf { it in 1..360 }
        ?: 0

internal fun buildWriteSettingsScript(
    pkg: String,
    byteSize: Int,
    cap: Int,
    user: Int,
    root: Boolean,
    fpsCap: Int = 0
): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999 && cap in -1..1)
    require(byteSize in 2..ClientSettings.MAX_BYTES)
    require(fpsCap in 0..360)

    val primaryBase = if (root) "/data/user/$user/$pkg" else "/storage/emulated/$user/Android/data/$pkg"
    val fallbackBase = if (root && user == 0) "/data/data/$pkg" else ""
    val extBase = "/storage/emulated/$user/Android/data/$pkg"
    val effectiveCap = if (cap == 1 || fpsCap > 60) 1 else cap

    val mirrorBlock = if (root) {
        """
        base=''
        if [ -d '$primaryBase' ] && [ ! -L '$primaryBase' ]; then
            base='$primaryBase'
        elif [ -n '$fallbackBase' ] && [ -d '$fallbackBase' ] && [ ! -L '$fallbackBase' ]; then
            base='$fallbackBase'
        fi
        synced='$TMP_FLAGS'
        fps_status='unchanged'
        write_root_json() {
            dir="$1"
            owner="$2"
            mkdir -p "${'$'}dir"
            out="${'$'}dir/ClientAppSettings.json"
            if [ ! -L "${'$'}out" ] && [ ! -d "${'$'}out" ]; then
                dest=`mktemp "${'$'}dir/.flowstrap.XXXXXX"`
                cat '$TMP_FLAGS' > "${'$'}dest"
                cmp '$TMP_FLAGS' "${'$'}dest"
                chown "${'$'}owner:${'$'}owner" "${'$'}dir" "${'$'}dest" 2>/dev/null || true
                chmod 600 "${'$'}dest"
                mv -f "${'$'}dest" "${'$'}out"
                restorecon "${'$'}out" 2>/dev/null || true
                synced="${'$'}out"
            fi
        }
        patch_fps_xml() {
            xml="$1"
            owner="$2"
            req_fps="$3"
            orig_file="$4"
            [ -f "${'$'}xml" ] && [ ! -L "${'$'}xml" ] || return 0
            cur=`grep -o 'name="FramerateCap">[0-9]*<' "${'$'}xml" 2>/dev/null | head -n 1 | sed 's/[^0-9]//g' || true`
            if [ "${'$'}req_fps" -gt 0 ]; then
                if [ ! -f "${'$'}orig_file" ] && [ -n "${'$'}cur" ]; then
                    printf '%s\n' "${'$'}cur" > "${'$'}orig_file"
                    chown "${'$'}owner:${'$'}owner" "${'$'}orig_file" 2>/dev/null || true
                    chmod 600 "${'$'}orig_file" 2>/dev/null || true
                fi
                target_fps="${'$'}req_fps"
            else
                [ -f "${'$'}orig_file" ] || return 0
                target_fps=`cat "${'$'}orig_file" 2>/dev/null | tr -cd '0-9' || true`
                [ -n "${'$'}target_fps" ] || return 0
            fi
            xml_dir=`dirname "${'$'}xml"`
            xml_tmp=`mktemp "${'$'}xml_dir/.flowstrap_xml.XXXXXX"`
            if grep -q 'name="FramerateCap"' "${'$'}xml" 2>/dev/null || grep -q "name='FramerateCap'" "${'$'}xml" 2>/dev/null; then
                sed 's|<int[ 	][ 	]*name="FramerateCap">[0-9]*</int>|<int name="FramerateCap">'"${'$'}target_fps"'</int>|g; s|<int[ 	][ 	]*name='\''FramerateCap'\''>[0-9]*</int>|<int name="FramerateCap">'"${'$'}target_fps"'</int>|g' "${'$'}xml" > "${'$'}xml_tmp"
            else
                inserted=0
                in_ugs=0
                while IFS= read -r line || [ -n "${'$'}line" ]; do
                    printf '%s\n' "${'$'}line"
                    case "${'$'}line" in
                        *'class="UserGameSettings"'*|*"class='UserGameSettings'"*) in_ugs=1 ;;
                    esac
                    if [ "${'$'}in_ugs" -eq 1 ] && [ "${'$'}inserted" -eq 0 ]; then
                        case "${'$'}line" in
                            *'<Properties>'*)
                                printf '\t\t\t<int name="FramerateCap">%s</int>\n' "${'$'}target_fps"
                                inserted=1
                                ;;
                        esac
                    fi
                done < "${'$'}xml" > "${'$'}xml_tmp"
            fi
            if [ -s "${'$'}xml_tmp" ]; then
                chown "${'$'}owner:${'$'}owner" "${'$'}xml_tmp" 2>/dev/null || true
                chmod 600 "${'$'}xml_tmp" 2>/dev/null || true
                mv -f "${'$'}xml_tmp" "${'$'}xml"
                restorecon "${'$'}xml" 2>/dev/null || true
                fps_status="xml:${'$'}target_fps"
                if [ "${'$'}req_fps" -eq 0 ]; then
                    rm -f "${'$'}orig_file" 2>/dev/null || true
                fi
            else
                rm -f "${'$'}xml_tmp" 2>/dev/null || true
            fi
        }
        if [ -n "${'$'}base" ] && [ ! -L "${'$'}base/files" ]; then
            owner=`stat -c %u "${'$'}base" 2>/dev/null || true`
            case "${'$'}owner" in
                ''|*[!0-9]*|0) ;;
                *)
                    # Always stop running Roblox so it cold-starts with fresh ClientAppSettings.json & GlobalBasicSettings_13.xml
                    p=`pidof '$pkg' 2>/dev/null || true`
                    if [ -n "${'$'}p" ]; then
                        am force-stop '$pkg' 2>/dev/null || true
                    fi
                    if [ ! -L "${'$'}base/files/ClientSettings" ]; then
                        write_root_json "${'$'}base/files/ClientSettings" "${'$'}owner"
                    fi
                    if [ ! -L "${'$'}base/files/exe" ] && [ ! -L "${'$'}base/files/exe/ClientSettings" ]; then
                        mkdir -p "${'$'}base/files/exe"
                        chown "${'$'}owner:${'$'}owner" "${'$'}base/files" "${'$'}base/files/exe" 2>/dev/null || true
                        write_root_json "${'$'}base/files/exe/ClientSettings" "${'$'}owner"
                    fi
                    orig_fps="${'$'}base/files/.flowstrap_orig_fps"
                    found_xml=0
                    for candidate in "${'$'}base/files/appData/GlobalBasicSettings_13.xml" "${'$'}base/files/GlobalBasicSettings_13.xml"; do
                        if [ -f "${'$'}candidate" ] && [ ! -L "${'$'}candidate" ]; then
                            patch_fps_xml "${'$'}candidate" "${'$'}owner" "$fpsCap" "${'$'}orig_fps"
                            found_xml=1
                        fi
                    done
                    if [ "${'$'}found_xml" -eq 0 ]; then
                        found_path=`find "${'$'}base" -maxdepth 4 -type f -name 'GlobalBasicSettings_13.xml' 2>/dev/null | head -n 1 || true`
                        if [ -n "${'$'}found_path" ]; then
                            patch_fps_xml "${'$'}found_path" "${'$'}owner" "$fpsCap" "${'$'}orig_fps"
                            found_xml=1
                        fi
                    fi
                    if [ $fpsCap -gt 0 ] && [ "${'$'}found_xml" -eq 0 ]; then
                        fps_status='xml:missing'
                    fi
                    ;;
            esac
        fi
        if [ -d '$extBase' ] && [ ! -L '$extBase' ] && [ ! -L '$extBase/files' ]; then
            for ext_dir in '$extBase/files/exe/ClientSettings' '$extBase/files/ClientSettings'; do
                if mkdir -p "${'$'}ext_dir" 2>/dev/null; then
                    ext_tmp=`mktemp "${'$'}ext_dir/.flowstrap.XXXXXX" 2>/dev/null || true`
                    if [ -n "${'$'}ext_tmp" ] && cat '$TMP_FLAGS' > "${'$'}ext_tmp" 2>/dev/null; then
                        mv -f "${'$'}ext_tmp" "${'$'}ext_dir/ClientAppSettings.json" 2>/dev/null || rm -f "${'$'}ext_tmp"
                    else
                        rm -f "${'$'}ext_tmp" 2>/dev/null || true
                    fi
                fi
            done
        fi
        p=`pidof '$pkg' 2>/dev/null || true`
        if [ -n "${'$'}p" ]; then
            am force-stop '$pkg' 2>/dev/null || true
        fi
        """.trimIndent()
    } else {
        """
        base='$primaryBase'
        synced='$TMP_FLAGS'
        fps_status='shell'
        if [ -d "${'$'}base" ] && [ ! -L "${'$'}base" ] && [ ! -L "${'$'}base/files" ]; then
            for sub in 'files/exe/ClientSettings' 'files/ClientSettings'; do
                dir="${'$'}base/${'$'}sub"
                if [ ! -L "${'$'}dir" ] && mkdir -p "${'$'}dir" 2>/dev/null; then
                    out="${'$'}dir/ClientAppSettings.json"
                    if [ ! -L "${'$'}out" ] && [ ! -d "${'$'}out" ]; then
                        dest=`mktemp "${'$'}dir/.flowstrap.XXXXXX" 2>/dev/null || true`
                        if [ -n "${'$'}dest" ] && cat '$TMP_FLAGS' > "${'$'}dest" 2>/dev/null && cmp '$TMP_FLAGS' "${'$'}dest" 2>/dev/null; then
                            mv -f "${'$'}dest" "${'$'}out" 2>/dev/null && synced="${'$'}out" || rm -f "${'$'}dest"
                        else
                            rm -f "${'$'}dest" 2>/dev/null || true
                        fi
                    fi
                fi
            done
        fi
        p=`pidof '$pkg' 2>/dev/null || true`
        if [ -n "${'$'}p" ]; then
            am force-stop '$pkg' 2>/dev/null || true
        fi
        """.trimIndent()
    }

    val capBlock = when (effectiveCap) {
        1 -> {
            val gameFpsArg = if (fpsCap > 0) "--fps $fpsCap" else "--fps disable"
            """
            setprop $CAP_DISABLED true 2>/dev/null || true
            setprop $CAP_PERSIST_ENABLED false 2>/dev/null || true
            cmd game mode performance '$pkg' 2>/dev/null || true
            cmd game set --mode performance $gameFpsArg '$pkg' 2>/dev/null || true
            """.trimIndent()
        }
        0 -> {
            """
            setprop $CAP_DISABLED false 2>/dev/null || true
            setprop $CAP_PERSIST_ENABLED true 2>/dev/null || true
            cmd game mode standard '$pkg' 2>/dev/null || true
            """.trimIndent()
        }
        else -> ""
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
        chown 2000:2000 "${'$'}tmp" 2>/dev/null || true
        chmod 0644 "${'$'}tmp"
        chcon u:object_r:shell_data_file:s0 "${'$'}tmp" 2>/dev/null || true
        rm -f '$TMP_FLAGS' 2>/dev/null || true
        mv -f "${'$'}tmp" '$TMP_FLAGS'
        tmp=''
        chown 2000:2000 '$TMP_FLAGS' 2>/dev/null || true
        chmod 0644 '$TMP_FLAGS' 2>/dev/null || true
        chcon u:object_r:shell_data_file:s0 '$TMP_FLAGS' 2>/dev/null || true
        [ -r '$TMP_FLAGS' ] || { echo '无法读取写入后的临时配置文件'; exit 1; }
        $mirrorBlock
        $capBlock
        echo "${'$'}synced|${'$'}fps_status"
    """.trimIndent()
}

internal fun isTmpFlagsReadableByApps(expected: ByteArray): Boolean = runCatching {
    val f = File(TMP_FLAGS)
    f.isFile && f.canRead() && f.readBytes().contentEquals(expected)
}.getOrDefault(false)

internal fun writeSettings(pkg: String, json: ByteArray, cap: Int, user: Int, root: Boolean, fpsCap: Int = extractTargetFps(json)): String {
    val script = buildWriteSettingsScript(pkg, json.size, cap, user, root, fpsCap)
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

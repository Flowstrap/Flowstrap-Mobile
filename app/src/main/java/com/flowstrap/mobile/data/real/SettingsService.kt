package com.flowstrap.mobile.data.real

import android.os.IBinder
import android.os.Parcel
import android.os.Process
import androidx.annotation.Keep
import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.model.EngineConfig
import com.flowstrap.mobile.domain.model.RobloxTarget
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.system.exitProcess
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal const val TMP_FLAGS = "/data/local/tmp/ClientAppSettings.json"
private const val CAP_DISABLED = "debug.graphics.game_default_frame_rate.disabled"
private const val CAP_PERSIST_ENABLED = "persist.graphics.game_default_frame_rate.enabled"
private val TARGET_FPS_JSON = Regex(""""DFIntTaskSchedulerTargetFps"\s*:\s*"?(\d{1,4})"?""")
private val MOUNT_MASTER_CACHE = ConcurrentHashMap<String, Boolean>()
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

internal fun buildRootShellCommand(binary: String, script: String, useMountMaster: Boolean): List<String> =
    if (useMountMaster) listOf(binary, "-mm", "-c", script) else listOf(binary, "-c", script)

private fun supportsMountMaster(binary: String): Boolean =
    MOUNT_MASTER_CACHE.computeIfAbsent(binary) { bin ->
        runCatching {
            val proc = ProcessBuilder(bin, "-mm", "-c", "id -u").redirectErrorStream(true).start()
            val work = FutureTask {
                proc.outputStream.close()
                val out = proc.inputStream.bufferedReader().use { it.readText() }.trim()
                proc.waitFor() == 0 && out.lineSequence().firstOrNull()?.trim() == "0"
            }
            thread(isDaemon = true, name = "Flowstrap-SuProbe") { work.run() }
            try { work.get(5, TimeUnit.SECONDS) } finally { proc.destroy() }
        }.getOrDefault(false)
    }

/** Commands are constructed internally. Never interpolate document contents or arbitrary paths. */
internal fun shell(script: String, root: Boolean, input: ByteArray = byteArrayOf(), seconds: Long = 20): String {
    val cmd = if (root) {
        val binary = resolveSuBin()
        buildRootShellCommand(binary, script, supportsMountMaster(binary))
    } else {
        listOf("/system/bin/sh", "-c", script)
    }
    val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
    val work = FutureTask {
        proc.outputStream.use { it.write(input) }
        val text = proc.inputStream.bufferedReader().use { it.readText() }.trim()
        check(proc.waitFor() == 0) { text.takeLast(220).ifBlank { AppStrings.get(R.string.data_settingsservice_189f96, "权限不足或命令执行失败") } }
        text
    }
    thread(isDaemon = true, name = "Flowstrap-IO") { work.run() }
    return try { work.get(seconds, TimeUnit.SECONDS) }
    catch (_: TimeoutException) { error(AppStrings.get(R.string.data_settingsservice_f1621e, "授权或命令执行超时")) }
    catch (e: java.util.concurrent.ExecutionException) { throw IllegalStateException(e.cause?.message, e.cause) }
    finally { proc.destroy() }
}

internal fun extractTargetFps(json: ByteArray): Int =
    TARGET_FPS_JSON.find(json.decodeToString())
        ?.groupValues
        ?.getOrNull(1)
        ?.toIntOrNull()
        ?.takeIf { it in 1..360 || it == EngineConfig.UNLIMITED_FPS }
        ?: 0

internal fun buildWriteSettingsScript(
    pkg: String,
    byteSize: Int,
    cap: Int,
    user: Int,
    root: Boolean,
    fpsCap: Int = 0,
    perfStats: Int = -1
): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999 && cap in -1..1)
    require(byteSize in 2..ClientSettings.MAX_BYTES)
    require(EngineConfig.isValidFpsCap(fpsCap))
    require(perfStats in -1..1)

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
                chmod 755 "${'$'}dir" 2>/dev/null || true
                chmod 600 "${'$'}dest"
                mv -f "${'$'}dest" "${'$'}out"
                restorecon "${'$'}dir" "${'$'}out" 2>/dev/null || true
                synced="${'$'}out"
            fi
        }
        patch_fps_xml() {
            xml="$1"
            owner="$2"
            req_fps="$3"
            orig_file="$4"
            [ -f "${'$'}xml" ] && [ ! -L "${'$'}xml" ] || return 0
            cur=`grep -Eo 'name="FramerateCap">-?[0-9]+<' "${'$'}xml" 2>/dev/null | head -n 1 | sed 's/^[^>]*>//; s/<$//' || true`
            if [ -z "${'$'}cur" ]; then
                cur=`grep -Eo "name='FramerateCap'>-?[0-9]+<" "${'$'}xml" 2>/dev/null | head -n 1 | sed 's/^[^>]*>//; s/<$//' || true`
            fi
            if [ "${'$'}req_fps" -gt 0 ]; then
                if [ ! -f "${'$'}orig_file" ] && [ -n "${'$'}cur" ]; then
                    printf '%s\n' "${'$'}cur" > "${'$'}orig_file"
                    chown "${'$'}owner:${'$'}owner" "${'$'}orig_file" 2>/dev/null || true
                    chmod 600 "${'$'}orig_file" 2>/dev/null || true
                fi
                target_fps="${'$'}req_fps"
            else
                [ -f "${'$'}orig_file" ] || return 0
                target_fps=`cat "${'$'}orig_file" 2>/dev/null | sed 's/[^0-9-]//g' || true`
                [ -n "${'$'}target_fps" ] || return 0
            fi
            xml_dir=`dirname "${'$'}xml"`
            xml_tmp=`mktemp "${'$'}xml_dir/.flowstrap_xml.XXXXXX"`
            if grep -q 'name="FramerateCap"' "${'$'}xml" 2>/dev/null || grep -q "name='FramerateCap'" "${'$'}xml" 2>/dev/null; then
                sed 's|<int[ 	][ 	]*name="FramerateCap">[^<]*</int>|<int name="FramerateCap">'"${'$'}target_fps"'</int>|g; s|<int[ 	][ 	]*name='\''FramerateCap'\''>[^<]*</int>|<int name="FramerateCap">'"${'$'}target_fps"'</int>|g' "${'$'}xml" > "${'$'}xml_tmp"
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
            if [ -s "${'$'}xml_tmp" ] && grep -q "<int name=\"FramerateCap\">${'$'}target_fps</int>" "${'$'}xml_tmp" 2>/dev/null; then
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
                fps_status='xml:failed'
            fi
        }
        [ -n "${'$'}base" ] || { echo '无法访问目标应用私有目录，请确认 Roblox 已安装且 Root 具备全局挂载命名空间权限'; exit 1; }
        if [ ! -L "${'$'}base/files" ]; then
            owner=`stat -c %u "${'$'}base" 2>/dev/null || true`
            case "${'$'}owner" in
                ''|*[!0-9]*|0)
                    echo '无法识别目标应用 UID'
                    exit 1
                    ;;
                *)
                    # Always stop running Roblox so it cold-starts with fresh ClientAppSettings.json & GlobalBasicSettings_13.xml
                    p=`pidof '$pkg' 2>/dev/null || true`
                    if [ -n "${'$'}p" ]; then
                        am force-stop '$pkg' 2>/dev/null || true
                    fi
                    if [ ! -L "${'$'}base/files/ClientSettings" ]; then
                        write_root_json "${'$'}base/files/ClientSettings" "${'$'}owner"
                    fi
                    if [ -d "${'$'}base/files/appData" ] && [ ! -L "${'$'}base/files/appData" ] && [ ! -L "${'$'}base/files/appData/ClientSettings" ]; then
                        write_root_json "${'$'}base/files/appData/ClientSettings" "${'$'}owner"
                    fi
                    if [ ! -L "${'$'}base/files/exe" ] && [ ! -L "${'$'}base/files/exe/ClientSettings" ]; then
                        mkdir -p "${'$'}base/files/exe"
                        chown "${'$'}owner:${'$'}owner" "${'$'}base/files" "${'$'}base/files/exe" 2>/dev/null || true
                        chmod 755 "${'$'}base/files/exe" 2>/dev/null || true
                        restorecon "${'$'}base/files/exe" 2>/dev/null || true
                        write_root_json "${'$'}base/files/exe/ClientSettings" "${'$'}owner"
                    fi
                    [ -s "${'$'}base/files/exe/ClientSettings/ClientAppSettings.json" ] || { echo '写入目标 ClientAppSettings.json 失败'; exit 1; }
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
                    if [ $perfStats -ge 0 ]; then
                        perf_bool='false'
                        [ $perfStats -eq 1 ] && perf_bool='true'
                        for candidate in "${'$'}base/files/appData/GlobalBasicSettings_13.xml" "${'$'}base/files/GlobalBasicSettings_13.xml"; do
                            if [ -f "${'$'}candidate" ] && [ ! -L "${'$'}candidate" ]; then
                                perf_dir=`dirname "${'$'}candidate"`
                                perf_tmp=`mktemp "${'$'}perf_dir/.flowstrap_perf.XXXXXX"`
                                if grep -q 'name="PerformanceStatsVisible"' "${'$'}candidate" 2>/dev/null || grep -q "name='PerformanceStatsVisible'" "${'$'}candidate" 2>/dev/null; then
                                    sed 's|<bool[ 	][ 	]*name="PerformanceStatsVisible">[^<]*</bool>|<bool name="PerformanceStatsVisible">'"${'$'}perf_bool"'</bool>|g; s|<bool[ 	][ 	]*name='\''PerformanceStatsVisible'\''>[^<]*</bool>|<bool name="PerformanceStatsVisible">'"${'$'}perf_bool"'</bool>|g' "${'$'}candidate" > "${'$'}perf_tmp"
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
                                                    printf '\t\t\t<bool name="PerformanceStatsVisible">%s</bool>\n' "${'$'}perf_bool"
                                                    inserted=1
                                                    ;;
                                            esac
                                        fi
                                    done < "${'$'}candidate" > "${'$'}perf_tmp"
                                fi
                                if [ -s "${'$'}perf_tmp" ] && grep -q "<bool name=\"PerformanceStatsVisible\">${'$'}perf_bool</bool>" "${'$'}perf_tmp" 2>/dev/null; then
                                    chown "${'$'}owner:${'$'}owner" "${'$'}perf_tmp" 2>/dev/null || true
                                    chmod 600 "${'$'}perf_tmp" 2>/dev/null || true
                                    mv -f "${'$'}perf_tmp" "${'$'}candidate"
                                    restorecon "${'$'}candidate" 2>/dev/null || true
                                else
                                    rm -f "${'$'}perf_tmp" 2>/dev/null || true
                                fi
                            fi
                        done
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

    val oemCheck = """
        miui_ver=`getprop ro.miui.ui.version.name 2>/dev/null || true`
        if [ -n "${'$'}miui_ver" ]; then
            smart_fps=`settings get system is_smart_fps 2>/dev/null || true`
            miui_hz=`settings get secure miui_refresh_rate 2>/dev/null || true`
            if [ "${'$'}smart_fps" = '1' ] || [ "${'$'}miui_hz" = '60' ]; then
                oem_hint='miui60'
            fi
        else
            vivo_ver=`getprop ro.vivo.os.version 2>/dev/null || true`
            if [ -z "${'$'}vivo_ver" ]; then
                vivo_ver=`getprop ro.vivo.os.build.display.id 2>/dev/null || true`
            fi
            if [ -n "${'$'}vivo_ver" ]; then
                oem_hint='vivo_origin'
            fi
        fi
    """.trimIndent()

    val capBlock = if (root) {
        when (effectiveCap) {
            1 -> {
                """
                setprop $CAP_DISABLED true 2>/dev/null || true
                setprop $CAP_PERSIST_ENABLED false 2>/dev/null || true
                cmd game reset '$pkg' 2>/dev/null || true
                cmd game mode performance '$pkg' 2>/dev/null || true
                $oemCheck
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
    } else {
        when {
            fpsCap in 1..360 -> {
                val unlockProps = if (effectiveCap == 1) {
                    """
                    setprop $CAP_DISABLED true 2>/dev/null || true
                    setprop $CAP_PERSIST_ENABLED false 2>/dev/null || true
                    """.trimIndent()
                } else ""
                val fallbackBlock = if (effectiveCap == 1) {
                    """
                    cmd game mode performance '$pkg' 2>/dev/null || true
                    prop_ok=`getprop $CAP_DISABLED 2>/dev/null || true`
                    if [ "${'$'}prop_ok" = 'true' ]; then
                        fps_status='shell:unlock'
                    else
                        fps_status='shell:limited'
                    fi
                    """.trimIndent()
                } else {
                    "fps_status='shell:limited'"
                }
                """
                $unlockProps
                cmd game reset '$pkg' 2>/dev/null || true
                if cmd game set --fps $fpsCap '$pkg' >/dev/null 2>&1; then
                    fps_status='shell:fps:$fpsCap'
                else
                    $fallbackBlock
                fi
                ${if (effectiveCap == 1) oemCheck else ""}
                """.trimIndent()
            }
            fpsCap == EngineConfig.UNLIMITED_FPS || (fpsCap == 0 && effectiveCap == 1) -> {
                """
                setprop $CAP_DISABLED true 2>/dev/null || true
                setprop $CAP_PERSIST_ENABLED false 2>/dev/null || true
                cmd game set --fps 0 '$pkg' 2>/dev/null || true
                cmd game reset '$pkg' 2>/dev/null || true
                cmd game mode performance '$pkg' 2>/dev/null || true
                prop_ok=`getprop $CAP_DISABLED 2>/dev/null || true`
                if [ "${'$'}prop_ok" = 'true' ]; then
                    fps_status='shell:unlock'
                else
                    fps_status='shell:limited'
                fi
                $oemCheck
                """.trimIndent()
            }
            effectiveCap == 0 -> {
                """
                setprop $CAP_DISABLED false 2>/dev/null || true
                setprop $CAP_PERSIST_ENABLED true 2>/dev/null || true
                cmd game set --fps 0 '$pkg' 2>/dev/null || true
                cmd game reset '$pkg' 2>/dev/null || true
                cmd game mode standard '$pkg' 2>/dev/null || true
                fps_status='shell:reset'
                """.trimIndent()
            }
            else -> ""
        }
    }

    return """
        set -e
        umask 022
        oem_hint=''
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
        echo "${'$'}synced|${'$'}fps_status|${'$'}oem_hint"
    """.trimIndent()
}

internal fun isTmpFlagsReadableByApps(expected: ByteArray): Boolean = runCatching {
    val f = File(TMP_FLAGS)
    f.isFile && f.canRead() && f.readBytes().contentEquals(expected)
}.getOrDefault(false)

internal typealias ShellRunner = (script: String, input: ByteArray, seconds: Long) -> String

internal fun writeSettings(
    pkg: String,
    json: ByteArray,
    cap: Int,
    user: Int,
    rootFs: Boolean,
    useSu: Boolean = rootFs,
    fpsCap: Int = extractTargetFps(json),
    runner: ShellRunner? = null,
    perfStats: Int = -1
): String {
    val script = buildWriteSettingsScript(pkg, json.size, cap, user, rootFs, fpsCap, perfStats)
    val result = runner?.invoke(script, json, 20L) ?: shell(script, root = useSu, input = json)
    return result.lineSequence().lastOrNull { it.startsWith("/") }?.trim() ?: TMP_FLAGS
}

internal fun uninstallRobloxPackage(
    pkg: String,
    user: Int,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999)
    val script = """
        out=`pm uninstall --user $user '$pkg' 2>&1 || true`
        case "${'$'}out" in
            *Success*) echo 'ok'; exit 0 ;;
        esac
        out=`pm uninstall '$pkg' 2>&1 || true`
        case "${'$'}out" in
            *Success*) echo 'ok'; exit 0 ;;
            *) echo "${'$'}out"; exit 1 ;;
        esac
    """.trimIndent()
    return runner?.invoke(script, byteArrayOf(), 25L) ?: shell(script, root = useSu, seconds = 25)
}

internal fun buildMarkAsGameScript(pkg: String, apkPath: String, asShellViaSu: Boolean): String {
    require(RobloxTarget.entries.any { it.packageName == pkg }) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    require(
        apkPath.startsWith("/data/app/") &&
            apkPath.endsWith(".apk") &&
            !apkPath.contains("..") &&
            apkPath.contains("com.flowstrap.mobile") &&
            '\'' !in apkPath &&
            '"' !in apkPath
    ) { AppStrings.get(R.string.data_settingsservice_9b4496, "应用路径无效") }
    val inner = "pm set-installer '$pkg' com.android.shell && CLASSPATH='$apkPath' app_process /system/bin ${GameCategoryHint::class.java.name} 0 '$pkg'"
    return if (asShellViaSu) "su 2000 -c \"$inner\"" else inner
}

internal fun markRobloxAsGame(
    pkg: String,
    apkPath: String,
    useSu: Boolean,
    isRootProcess: Boolean = useSu,
    runner: ShellRunner? = null
): String {
    val script = buildMarkAsGameScript(pkg, apkPath, asShellViaSu = isRootProcess)
    return runner?.invoke(script, byteArrayOf(), 20L) ?: shell(script, root = useSu, seconds = 20)
}

internal fun buildRestoreNubiaRefreshRateScript(inFunction: Boolean = false): String {
    val earlyExit = if (inFunction) "return 0" else "exit 0"
    return """
    state='/data/local/tmp/.flowstrap_hz_restore'
    [ -f "${'$'}state" ] && [ ! -L "${'$'}state" ] || $earlyExit
    restore_key() {
        ns="${'$'}1"
        key="${'$'}2"
        val="${'$'}3"
        if [ "${'$'}val" = 'null' ] || [ -z "${'$'}val" ]; then
            settings delete "${'$'}ns" "${'$'}key" 2>/dev/null || true
        else
            case "${'$'}val" in
                *[!0-9.]*) ;;
                *) settings put "${'$'}ns" "${'$'}key" "${'$'}val" 2>/dev/null || true ;;
            esac
        fi
    }
    while IFS= read -r line || [ -n "${'$'}line" ]; do
        case "${'$'}line" in
            min=*) restore_key system min_refresh_rate "${'$'}{line#min=}" ;;
            peak=*) restore_key system peak_refresh_rate "${'$'}{line#peak=}" ;;
            user=*) restore_key secure user_refresh_rate "${'$'}{line#user=}" ;;
        esac
    done < "${'$'}state"
    rm -f "${'$'}state" 2>/dev/null || true
""".trimIndent()
}

internal fun buildBoostDisplayRefreshRateScript(pkg: String, targetHz: Int): String {
    require(RobloxTarget.entries.any { it.packageName == pkg }) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    require(targetHz in 60..240) { AppStrings.get(R.string.data_settingsservice_1b074a, "无效的刷新率：$targetHz", targetHz) }
    val minActiveHz = targetHz - 2
    val maxActiveHz = targetHz + 2
    val restoreBlock = buildRestoreNubiaRefreshRateScript(inFunction = true).replace("\n", "\n            ")
    return """
        miui_ver=`getprop ro.miui.ui.version.name 2>/dev/null || true`
        vivo_ver=`getprop ro.vivo.os.version 2>/dev/null || true`
        if [ -z "${'$'}vivo_ver" ]; then
            vivo_ver=`getprop ro.vivo.os.build.display.id 2>/dev/null || true`
        fi
        nubia_ver=`getprop ro.build.nubia.rom.name 2>/dev/null || true`
        if [ -z "${'$'}nubia_ver" ]; then
            nubia_ver=`getprop ro.vendor.nubia.version 2>/dev/null || true`
        fi
        if [ -z "${'$'}nubia_ver" ]; then
            oem_mfg=`getprop ro.product.manufacturer 2>/dev/null | tr 'A-Z' 'a-z' || true`
            oem_brd=`getprop ro.product.brand 2>/dev/null | tr 'A-Z' 'a-z' || true`
            case "${'$'}oem_mfg/${'$'}oem_brd" in
                *nubia*|*redmagic*) nubia_ver='nubia' ;;
            esac
        fi
        if [ -z "${'$'}miui_ver" ] && [ -z "${'$'}vivo_ver" ] && [ -z "${'$'}nubia_ver" ]; then
            echo 'skip:non_miui'
            exit 0
        fi
        restore_nubia_hz() {
            $restoreBlock
        }
        active_pkg=''
        fg_win=`dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' || true`
        for cand in '$pkg' 'com.roblox.client' 'com.roblox.client.flowstrap' 'com.roblox.client.vnggames' 'com.roblox.client.vnggames.flowstrap'; do
            if printf '%s\n' "${'$'}fg_win" | grep -F -q "${'$'}cand/"; then
                active_pkg="${'$'}cand"
                break
            fi
        done
        if [ -z "${'$'}active_pkg" ]; then
            [ -n "${'$'}nubia_ver" ] && restore_nubia_hz
            any_pid=''
            for cand in '$pkg' 'com.roblox.client' 'com.roblox.client.flowstrap' 'com.roblox.client.vnggames' 'com.roblox.client.vnggames.flowstrap'; do
                p=`pidof "${'$'}cand" 2>/dev/null || true`
                if [ -n "${'$'}p" ]; then
                    any_pid="${'$'}p"
                    break
                fi
            done
            if [ -z "${'$'}any_pid" ]; then
                echo 'skip:dead'
            else
                echo 'skip:bg'
            fi
            exit 0
        fi
        if [ -n "${'$'}vivo_ver" ]; then
            echo 'vivo:fg:$targetHz'
            exit 0
        fi
        if [ -n "${'$'}nubia_ver" ]; then
            state='/data/local/tmp/.flowstrap_hz_restore'
            if [ ! -f "${'$'}state" ] && [ ! -L "${'$'}state" ]; then
                prev_min=`settings get system min_refresh_rate 2>/dev/null || echo 'null'`
                prev_peak=`settings get system peak_refresh_rate 2>/dev/null || echo 'null'`
                prev_user=`settings get secure user_refresh_rate 2>/dev/null || echo 'null'`
                [ -z "${'$'}prev_min" ] && prev_min='null'
                [ -z "${'$'}prev_peak" ] && prev_peak='null'
                [ -z "${'$'}prev_user" ] && prev_user='null'
                printf 'min=%s\npeak=%s\nuser=%s\n' "${'$'}prev_min" "${'$'}prev_peak" "${'$'}prev_user" > "${'$'}state" 2>/dev/null || true
            fi
            cur_min=`settings get system min_refresh_rate 2>/dev/null || true`
            cur_peak=`settings get system peak_refresh_rate 2>/dev/null || true`
            cur_user=`settings get secure user_refresh_rate 2>/dev/null || true`
            active_hz=`dumpsys display 2>/dev/null | grep 'mOverrideDisplayInfo=' | head -n 1 | sed 's/.*renderFrameRate //; s/[., ].*//' || true`
            if [ -z "${'$'}active_hz" ]; then
                active_hz=`dumpsys display 2>/dev/null | grep 'DisplayDeviceInfo{' | head -n 1 | sed 's/.*renderFrameRate //; s/[., ].*//' || true`
            fi
            game_fps=`dumpsys game 2>/dev/null | grep -A 4 -F "[Name:${'$'}active_pkg" | grep -oE 'Fps:[0-9]+' | head -n 1 || true`
            case "${'$'}active_hz" in
                ''|*[!0-9]*)
                    if [ "${'$'}cur_min" = '$targetHz' ] && [ "${'$'}cur_peak" = '$targetHz' ] && [ "${'$'}game_fps" = 'Fps:$targetHz' ]; then
                        echo 'ok:$targetHz'
                        exit 0
                    fi
                    ;;
                *)
                    if [ "${'$'}active_hz" -ge $minActiveHz ] && [ "${'$'}active_hz" -le $maxActiveHz ] && [ "${'$'}cur_min" = '$targetHz' ] && [ "${'$'}cur_peak" = '$targetHz' ] && [ "${'$'}game_fps" = 'Fps:$targetHz' ]; then
                        echo 'ok:$targetHz'
                        exit 0
                    fi
                    ;;
            esac
            did_apply=0
            if [ "${'$'}game_fps" != 'Fps:$targetHz' ]; then
                cmd game mode performance "${'$'}active_pkg" 2>/dev/null || true
                existing_downscale=`dumpsys game 2>/dev/null | grep -A 4 -F "[Name:${'$'}active_pkg" | grep -oE 'Scaling:[0-9.]+' | head -n 1 | cut -d: -f2 || true`
                if [ -n "${'$'}existing_downscale" ] && [ "${'$'}existing_downscale" != '1.0' ] && [ "${'$'}existing_downscale" != '1' ]; then
                    cmd game set --mode performance --fps $targetHz --downscale "${'$'}existing_downscale" "${'$'}active_pkg" 2>/dev/null || cmd game set --fps $targetHz "${'$'}active_pkg" 2>/dev/null || true
                else
                    cmd game set --fps $targetHz "${'$'}active_pkg" 2>/dev/null || true
                fi
                did_apply=1
            fi
            need_settings=0
            if [ "${'$'}cur_min" != '$targetHz' ] || [ "${'$'}cur_peak" != '$targetHz' ] || [ "${'$'}cur_user" != '$targetHz' ]; then
                need_settings=1
            fi
            case "${'$'}active_hz" in
                ''|*[!0-9]*) ;;
                *) [ "${'$'}active_hz" -lt $minActiveHz ] && need_settings=1 ;;
            esac
            if [ "${'$'}need_settings" -eq 1 ]; then
                settings put secure user_refresh_rate $targetHz 2>/dev/null || true
                settings put system peak_refresh_rate $targetHz 2>/dev/null || true
                if settings put system min_refresh_rate $targetHz 2>/dev/null; then
                    echo 'nubia:$targetHz'
                else
                    echo 'skip:denied'
                fi
            elif [ "${'$'}did_apply" -eq 1 ]; then
                echo 'nubia:$targetHz'
            else
                echo 'ok:$targetHz'
            fi
            exit 0
        fi
        cur_miui=`settings get secure miui_refresh_rate 2>/dev/null || true`
        cur_peak=`settings get system peak_refresh_rate 2>/dev/null || true`
        cur_user=`settings get secure user_refresh_rate 2>/dev/null || true`
        active_hz=`dumpsys display 2>/dev/null | grep 'mOverrideDisplayInfo=' | head -n 1 | sed 's/.*renderFrameRate //; s/[., ].*//' || true`
        if [ -z "${'$'}active_hz" ]; then
            active_hz=`dumpsys display 2>/dev/null | grep 'DisplayDeviceInfo{' | head -n 1 | sed 's/.*renderFrameRate //; s/[., ].*//' || true`
        fi
        case "${'$'}active_hz" in
            ''|*[!0-9]*)
                if [ "${'$'}cur_miui" = '$targetHz' ] && [ "${'$'}cur_peak" = '$targetHz' ]; then
                    echo 'ok:$targetHz'
                    exit 0
                fi
                ;;
            *)
                if [ "${'$'}active_hz" -ge $minActiveHz ] && [ "${'$'}cur_miui" = '$targetHz' ]; then
                    echo 'ok:$targetHz'
                    exit 0
                fi
                ;;
        esac
        cmd game mode performance "${'$'}active_pkg" 2>/dev/null || true
        cmd game set --fps $targetHz "${'$'}active_pkg" 2>/dev/null || true
        settings put system peak_refresh_rate $targetHz 2>/dev/null || true
        settings put secure user_refresh_rate $targetHz 2>/dev/null || true
        if settings put secure miui_refresh_rate $targetHz 2>/dev/null; then
            echo 'miui:$targetHz'
        else
            echo 'skip:denied'
        fi
    """.trimIndent()
}

/**
 * Foreground-only OriginOS / vivo `com.vivo.rms.IRM` refresh-rate voter.
 * Raw Parcel protocol adapted from AndroPlus-org/vivo-HighRefresh-NoRoot (MIT).
 * Uses `priority = -1` and `flags = 14` (USE_PRIVATE_FPS | USE_VSYNC_DFPS | IGNORE_BRIGHTNESS)
 * so 144Hz private panel modes can be selected without disabling DC1P dimming, and always
 * releases the vote as soon as Roblox leaves foreground or exits.
 */
internal object VivoRmsBinder {
    private const val TX_RELEASE = 24
    private const val TX_GET = 26
    private const val TX_ACQUIRE_V2 = 31
    private const val HANDLE_A = 901445L
    private const val HANDLE_B = 901446L
    private const val FLAGS = 14
    private const val PRIORITY = -1

    @Volatile private var activeHandle: Long = 0L
    @Volatile private var activeFps: Int = 0

    private fun getBinder(): IBinder? = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val check = runCatching { sm.getMethod("checkService", String::class.java).invoke(null, "rms") }.getOrNull()
        val raw = check ?: sm.getMethod("getService", String::class.java).invoke(null, "rms")
        raw as? IBinder
    }.getOrNull()

    fun getActiveRate(): Float {
        val rms = getBinder() ?: return -1f
        val d = Parcel.obtain()
        val r = Parcel.obtain()
        return try {
            rms.transact(TX_GET, d, r, 0)
            r.readException()
            r.readFloat()
        } catch (_: Throwable) {
            -1f
        } finally {
            d.recycle()
            r.recycle()
        }
    }

    @Synchronized
    fun vote(targetHz: Int): String {
        val rms = getBinder() ?: return "skip:no_rms"
        val cur = getActiveRate()
        if (activeHandle != 0L && activeFps == targetHz && cur >= targetHz - 2f) {
            return "ok:$targetHz"
        }
        val oldHandle = activeHandle
        val nextHandle = if (oldHandle == HANDLE_A) HANDLE_B else HANDLE_A
        val d = Parcel.obtain()
        val ok = try {
            d.writeLong(nextHandle)
            d.writeString("FixRate")
            d.writeString("FlowstrapGuard")
            d.writeInt(-1)       // reqDisplay: all
            d.writeInt(0)        // reqResolution
            d.writeInt(targetHz) // reqFps
            d.writeInt(0)        // reqDFps
            d.writeInt(0)        // reqConfigBits
            d.writeInt(0)        // reqStates
            d.writeInt(PRIORITY)
            d.writeInt(0)        // duration
            d.writeInt(0)        // caller: system_server
            d.writeInt(0)        // client
            d.writeInt(FLAGS)
            d.writeInt(0)        // arg1
            d.writeInt(0)        // arg2
            rms.transact(TX_ACQUIRE_V2, d, null, IBinder.FLAG_ONEWAY)
        } catch (_: Throwable) {
            false
        } finally {
            d.recycle()
        }
        if (!ok) return "skip:rms_denied"
        activeHandle = nextHandle
        activeFps = targetHz
        if (oldHandle != 0L) releaseHandle(rms, oldHandle)
        return "vivo:$targetHz"
    }

    @Synchronized
    fun release(cleanOrphanAppVotes: Boolean = false) {
        val hadActive = activeHandle != 0L
        activeHandle = 0L
        activeFps = 0
        if (!hadActive && !cleanOrphanAppVotes) return
        val rms = getBinder() ?: return
        if (hadActive) {
            releaseHandle(rms, HANDLE_A)
            releaseHandle(rms, HANDLE_B)
        }
        if (cleanOrphanAppVotes) {
            releaseHandle(rms, 901441L)
            releaseHandle(rms, 901442L)
        }
    }

    private fun releaseHandle(rms: IBinder, handle: Long) {
        val d = Parcel.obtain()
        try {
            d.writeInt(0)
            d.writeLong(handle)
            rms.transact(TX_RELEASE, d, null, IBinder.FLAG_ONEWAY)
        } catch (_: Throwable) {
        } finally {
            d.recycle()
        }
    }
}

internal fun boostRobloxDisplayRefreshRate(
    pkg: String,
    targetHz: Int,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildBoostDisplayRefreshRateScript(pkg, targetHz)
    val raw = (runner?.invoke(script, byteArrayOf(), 10L) ?: shell(script, root = useSu, seconds = 10)).trim()
    return when {
        raw.startsWith("vivo:fg:") -> VivoRmsBinder.vote(targetHz)
        raw == "skip:bg" -> {
            VivoRmsBinder.release(cleanOrphanAppVotes = false)
            raw
        }
        raw == "skip:dead" -> {
            VivoRmsBinder.release(cleanOrphanAppVotes = true)
            raw
        }
        else -> raw
    }
}

/**
 * Self-terminating OEM (HyperOS/MIUI + OriginOS/vivo) foreground refresh-rate guard running
 * inside the privileged helper process (Root / Shizuku / ADB). Overrides late `powerkeeper`
 * resets on HyperOS and votes private-FPS `FixRate` via `com.vivo.rms.IRM` strictly while
 * Roblox is in foreground on OriginOS, releasing automatically when backgrounded or stopped.
 */
internal object HyperOsRefreshGuard {
    private const val TICK_INTERVAL_MS = 2000L
    private const val IDLE_TICK_INTERVAL_MS = 4000L
    private const val MAX_TICKS = 7200 // 4 hours max safety cap
    private const val PERSISTENT_MAX_TICKS = 21600 // 12-24 hours safety cap
    private const val DEAD_STREAK_AFTER_ALIVE = 3
    private const val DEAD_STREAK_BEFORE_ALIVE = 15

    private val currentGen = AtomicInteger(0)
    @Volatile private var lastRestoreAction: (() -> Unit)? = null

    fun stop() {
        currentGen.incrementAndGet()
        VivoRmsBinder.release()
        val restore = lastRestoreAction
        lastRestoreAction = null
        if (restore != null) {
            thread(isDaemon = true, name = "Flowstrap-HzRestore") {
                runCatching { restore() }
            }
        }
    }

    fun start(
        pkg: String,
        targetHz: Int,
        useSu: Boolean,
        runner: ShellRunner? = null,
        persistent: Boolean = false
    ): String {
        require(RobloxTarget.entries.any { it.packageName == pkg }) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
        if (targetHz == 0) {
            stop()
            return "stopped"
        }
        require(targetHz in 60..240) { AppStrings.get(R.string.data_settingsservice_1b074a, "无效的刷新率：$targetHz", targetHz) }
        val gen = currentGen.incrementAndGet()
        val initial = runCatching { boostRobloxDisplayRefreshRate(pkg, targetHz, useSu, runner).trim() }
            .getOrElse { "skip:error" }
        if (initial.startsWith("nubia:")) {
            val restoreScript = buildRestoreNubiaRefreshRateScript()
            lastRestoreAction = {
                runner?.invoke(restoreScript, byteArrayOf(), 8L) ?: shell(restoreScript, root = useSu, seconds = 8)
            }
        }
        if (initial == "skip:non_miui" || initial == "skip:denied" || initial == "skip:no_rms" || initial == "skip:rms_denied") {
            return initial
        }
        val maxTicks = if (persistent) PERSISTENT_MAX_TICKS else MAX_TICKS
        thread(isDaemon = true, name = "Flowstrap-HzGuard") {
            var sawAlive = initial != "skip:dead" && initial != "skip:error"
            var deadStreak = if (initial == "skip:dead") 1 else 0
            var lastRes = initial
            for (tick in 0 until maxTicks) {
                val sleepMs = if (persistent && lastRes == "skip:dead") IDLE_TICK_INTERVAL_MS else TICK_INTERVAL_MS
                try {
                    Thread.sleep(sleepMs)
                } catch (_: InterruptedException) {
                    VivoRmsBinder.release()
                    return@thread
                }
                if (gen != currentGen.get()) return@thread
                val res = runCatching { boostRobloxDisplayRefreshRate(pkg, targetHz, useSu, runner).trim() }
                    .getOrElse { "skip:error" }
                lastRes = res
                if (res.startsWith("nubia:") && lastRestoreAction == null) {
                    val restoreScript = buildRestoreNubiaRefreshRateScript()
                    lastRestoreAction = {
                        runner?.invoke(restoreScript, byteArrayOf(), 8L) ?: shell(restoreScript, root = useSu, seconds = 8)
                    }
                }
                if (res == "skip:non_miui" || res == "skip:denied" || res == "skip:no_rms" || res == "skip:rms_denied") {
                    VivoRmsBinder.release()
                    return@thread
                }
                if (res == "skip:dead") {
                    if (!persistent) {
                        deadStreak++
                        val limit = if (sawAlive) DEAD_STREAK_AFTER_ALIVE else DEAD_STREAK_BEFORE_ALIVE
                        if (deadStreak >= limit) {
                            VivoRmsBinder.release()
                            lastRestoreAction = null
                            return@thread
                        }
                    }
                } else if (res != "skip:error") {
                    sawAlive = true
                    deadStreak = 0
                }
            }
            VivoRmsBinder.release()
            val restore = lastRestoreAction
            lastRestoreAction = null
            if (restore != null) runCatching { restore() }
        }
        return initial
    }
}

internal data class RecentPlaceLogEvent(val placeId: String, val timestampMs: Long)

private val JOINING_PLACE_REGEX = Regex("""\[FLog::Output\]\s*!\s*Joining game '[0-9a-fA-F-]+' place ([1-9][0-9]{0,18})\b""")
private val LOADTIME_PLACE_REGEX = Regex("""placeid:\s*([1-9][0-9]{0,18})\b""", RegexOption.IGNORE_CASE)

internal fun buildReadRecentPlacesScript(pkg: String, user: Int): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    val primaryLogs = "/data/user/$user/$pkg/files/appData/logs"
    val fallbackLogs = if (user == 0) "/data/data/$pkg/files/appData/logs" else ""
    return """
        logs=''
        if [ -d '$primaryLogs' ] && [ ! -L '$primaryLogs' ]; then
            logs='$primaryLogs'
        elif [ -n '$fallbackLogs' ] && [ -d '$fallbackLogs' ] && [ ! -L '$fallbackLogs' ]; then
            logs='$fallbackLogs'
        fi
        [ -n "${'$'}logs" ] || exit 0
        files=`ls -t "${'$'}logs"/*_Player_*.log 2>/dev/null | head -n 3 || true`
        [ -n "${'$'}files" ] || exit 0
        for f in ${'$'}files; do
            if [ -f "${'$'}f" ] && [ ! -L "${'$'}f" ]; then
                grep -E '\[FLog::Output\] ! Joining game |\[FLog::GameJoinLoadTime\] Report game_join_loadtime:' "${'$'}f" 2>/dev/null || true
            fi
        done | tail -n 120
    """.trimIndent()
}

internal fun parseRecentPlacesOutput(raw: String): List<RecentPlaceLogEvent> {
    val latestByPlace = LinkedHashMap<String, Long>()
    for (line in raw.lineSequence()) {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) continue
        val placeId = JOINING_PLACE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?: LOADTIME_PLACE_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?: continue
        if (placeId.toLongOrNull() == null) continue
        val comma = trimmed.indexOf(',')
        val tsMs = if (comma > 0) {
            runCatching { java.time.Instant.parse(trimmed.substring(0, comma)).toEpochMilli() }.getOrDefault(0L)
        } else 0L
        val prev = latestByPlace[placeId]
        if (prev == null || tsMs >= prev) {
            latestByPlace[placeId] = tsMs
        }
    }
    return latestByPlace.entries
        .map { RecentPlaceLogEvent(it.key, it.value) }
        .sortedByDescending { it.timestampMs }
        .take(15)
}

internal fun readRobloxRecentPlaces(
    pkg: String,
    user: Int,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildReadRecentPlacesScript(pkg, user)
    return runner?.invoke(script, byteArrayOf(), 10L) ?: shell(script, root = useSu, seconds = 10)
}

internal val SCREENSHOT_FILENAME_REGEX = Regex("""Flowstrap_\d{8}_\d{6}\.png""")

internal fun buildCaptureScreenshotScript(fileName: String): String {
    require(SCREENSHOT_FILENAME_REGEX.matches(fileName)) { AppStrings.get(R.string.data_helper_e75ad5, "无效的截图文件名") }
    return """
        dir='/sdcard/Pictures/Flowstrap'
        [ ! -L "${'$'}dir" ] || { echo '截图目录异常'; exit 1; }
        mkdir -p "${'$'}dir"
        out="${'$'}dir/$fileName"
        [ ! -L "${'$'}out" ] && [ ! -d "${'$'}out" ] || { echo '截图路径异常'; exit 1; }
        screencap -p "${'$'}out"
        chmod 0644 "${'$'}out" 2>/dev/null || true
        [ -s "${'$'}out" ] || { echo '截图文件为空'; exit 1; }
        echo "${'$'}out"
    """.trimIndent()
}

internal fun captureScreenshotViaShell(
    fileName: String,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildCaptureScreenshotScript(fileName)
    return runner?.invoke(script, byteArrayOf(), 20L) ?: shell(script, root = useSu, seconds = 20)
}

internal const val FPS_DIAG_MAX_CHARS = 24_000

/**
 * Strictly read-only diagnostic script for OEM refresh-rate & FPS troubleshooting
 * (OriginOS / HyperOS / ColorOS / AOSP). Captures display modes, game interventions,
 * vendor RMS refresh votes, SurfaceFlinger latency, and `FlowstrapFps` logcat lines
 * without touching any account, cookie, serial, or personal data.
 */
internal fun buildCollectFpsDiagnosticsScript(pkg: String): String {
    require(RobloxTarget.entries.any { it.packageName == pkg }) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    return """
        echo '[props]'
        for k in ro.product.manufacturer ro.product.brand ro.product.model ro.build.version.release ro.build.version.sdk ro.build.display.id ro.vivo.os.version ro.vivo.os.build.display.id ro.miui.ui.version.name ro.oplus.version.my_product ro.build.nubia.rom.name ro.vendor.nubia.version ro.nubia.soft.version persist.vendor.display.refresh_rate debug.graphics.game_default_frame_rate.disabled persist.graphics.game_default_frame_rate.enabled persist.sys.private_fps; do
            v=`getprop "${'$'}k" 2>/dev/null || true`
            [ -n "${'$'}v" ] && echo "${'$'}k=${'$'}v"
        done
        echo '[settings]'
        for ns in system secure global; do
            settings list "${'$'}ns" 2>/dev/null | grep -iE '^(peak_refresh_rate|min_refresh_rate|user_refresh_rate|miui_refresh_rate|is_smart_fps|vivo_screen_refresh_rate_mode|gamewatch_game_target_fps|sdk_game_target_fps|game_scene_more_fps|is_game_mode|gpu_memc_frame_rate|db_screen_rate|nubia_screen_refresh_rate|screen_refresh_rate_mode|display_refresh_rate|game_space_refresh_rate|refresh_rate_mode|nubia_game_mode)=' | sed "s/^/${'$'}ns:/" || true
        done
        echo '[process]'
        echo "pid=`pidof '$pkg' 2>/dev/null || true`"
        dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 6 || true
        echo '[game]'
        dumpsys game 2>/dev/null | grep -A 8 -F '$pkg' | head -n 16 || true
        echo '[roblox_xml]'
        for xmlp in "/data/user/0/$pkg/files/appData/GlobalBasicSettings_13.xml" "/data/data/$pkg/files/appData/GlobalBasicSettings_13.xml"; do
            if [ -f "${'$'}xmlp" ] && [ ! -L "${'$'}xmlp" ]; then
                echo "xml=${'$'}xmlp"
                grep -oE '<int[[:space:]]+name="FramerateCap">[-0-9]+</int>|<bool[[:space:]]+name="PerformanceStatsVisible">[^<]+</bool>' "${'$'}xmlp" 2>/dev/null || true
                break
            fi
        done
        echo '[rms]'
        service check rms 2>/dev/null || true
        dumpsys rms --display 2>/dev/null | head -n 35 | cut -c 1-240 || true
        dumpsys rms 2>/dev/null | grep -iE 'refresh|fps|rate|vote|scene|limit|policy|roblox|fixrate' | head -n 45 | cut -c 1-240 || true
        echo '[surfaceflinger]'
        dumpsys SurfaceFlinger --display-id 2>/dev/null | head -n 8 || true
        dumpsys SurfaceFlinger 2>/dev/null | grep -iE 'refresh-rate|active-mode|hwc|fps|vrr' | head -n 16 | cut -c 1-240 || true
        layer=`dumpsys SurfaceFlinger --list 2>/dev/null | grep -F '$pkg' | grep -F 'BLAST' | grep -v 'Background for' | head -n 1 || true`
        if [ -n "${'$'}layer" ]; then
            clean_layer=`echo "${'$'}layer" | sed 's/^RequestedLayerState{//; s/ parentId=.*//; s/}$//'`
            echo "layer=${'$'}clean_layer"
            dumpsys SurfaceFlinger --latency "${'$'}clean_layer" 2>/dev/null | head -n 1 || true
            dumpsys SurfaceFlinger --latency "${'$'}clean_layer" 2>/dev/null | tail -n 12 || true
        else
            echo 'layer=none'
        fi
        echo '[display]'
        dumpsys display 2>/dev/null | grep -E 'DisplayDeviceInfo\{|mActiveModeId|renderFrameRate|DesiredDisplayModeSpecs|Vote' | head -n 24 | cut -c 1-240 || true
        echo '[logcat_fpshook]'
        logcat -d -t 80 -s FlowstrapFps:V 2>/dev/null | tail -n 50 || true
    """.trimIndent()
}

internal fun collectFpsDiagnosticsViaShell(
    pkg: String,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildCollectFpsDiagnosticsScript(pkg)
    val raw = runner?.invoke(script, byteArrayOf(), 20L) ?: shell(script, root = useSu, seconds = 20)
    return if (raw.length > FPS_DIAG_MAX_CHARS) raw.take(FPS_DIAG_MAX_CHARS) + "\n...(truncated)" else raw
}

/**
 * Fast, read-only overlay telemetry sampler usable under Root (UID 0), Shizuku (UID 0 or 2000),
 * and ADB Helper (UID 2000). Avoids slow `dumpsys activity activities` and checks all active
 * Roblox SurfaceFlinger layers (prioritizing newest BLAST SurfaceViews) before falling back
 * to `dumpsys gfxinfo framestats`. Never reads display panel CRTC `measured_fps` as game FPS.
 */
internal fun buildSampleOverlayTelemetryScript(
    pkg: String,
    user: Int,
    readAppData: Boolean
): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    val logBlock = if (readAppData) {
        """
        logs_dir=''
        if [ -d "/data/user/$user/${'$'}active_pkg/files/appData/logs" ] && [ ! -L "/data/user/$user/${'$'}active_pkg/files/appData/logs" ]; then
            logs_dir="/data/user/$user/${'$'}active_pkg/files/appData/logs"
        elif [ "$user" -eq 0 ] && [ -d "/data/data/${'$'}active_pkg/files/appData/logs" ] && [ ! -L "/data/data/${'$'}active_pkg/files/appData/logs" ]; then
            logs_dir="/data/data/${'$'}active_pkg/files/appData/logs"
        fi
        if [ -n "${'$'}logs_dir" ]; then
            latest_log=`ls -t "${'$'}logs_dir"/*_Player_*.log 2>/dev/null | head -n 1 || true`
            if [ -n "${'$'}latest_log" ] && [ -r "${'$'}latest_log" ] && [ ! -L "${'$'}latest_log" ]; then
                echo "LOG_START"
                tail -c 65536 "${'$'}latest_log" 2>/dev/null | grep -E 'UDMUX Address|Connection accepted|Client:Disconnect|leaveUGCGameInternal|NetworkClient:Remove|DatacenterId=|PerformanceStats|NetworkStats|RbxTransport' | tail -n 40 || true
                echo "LOG_END"
            fi
        fi
        """.trimIndent()
    } else {
        ""
    }
    return """
        fg=`dumpsys window displays 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 4 || true`
        if [ -z "${'$'}fg" ]; then
            fg=`dumpsys activity top 2>/dev/null | grep -E 'ACTIVITY ' | tail -n 2 || true`
        fi
        active_pkg='$pkg'
        for cand in 'com.roblox.client.flowstrap' 'com.roblox.client.vnggames.flowstrap' 'com.roblox.client' 'com.roblox.client.vnggames'; do
            if printf '%s\n' "${'$'}fg" | grep -F -q "${'$'}cand/"; then
                active_pkg="${'$'}cand"
                break
            fi
        done
        pid=`pidof "${'$'}active_pkg" 2>/dev/null || true`
        echo "PKG:${'$'}active_pkg"
        echo "PID:${'$'}pid"
        echo "FG_START"
        printf '%s\n' "${'$'}fg"
        echo "FG_END"
        if [ -n "${'$'}pid" ]; then
            sf_frame=`dumpsys SurfaceFlinger --layers 2>/dev/null | grep -F -A 1 "SurfaceView[${'$'}active_pkg/" | grep -E 'Layer \[|frame=' | head -n 16 || true`
            if printf '%s\n' "${'$'}sf_frame" | grep -q 'frame='; then
                echo "SF_FRAME_START"
                printf '%s\n' "${'$'}sf_frame"
                echo "SF_FRAME_END"
            else
                sf_list=`dumpsys SurfaceFlinger --list 2>/dev/null | grep -F "${'$'}active_pkg" | grep -v 'Background for ' || true`
                if [ -n "${'$'}sf_list" ]; then
                    blast_layers=`printf '%s\n' "${'$'}sf_list" | grep -F "SurfaceView[${'$'}active_pkg/" | grep -F 'BLAST' | tail -n 4 || true`
                    sv_layers=`printf '%s\n' "${'$'}sf_list" | grep -F "SurfaceView[${'$'}active_pkg/" | grep -v 'BLAST' | tail -n 2 || true`
                    win_layers=`printf '%s\n' "${'$'}sf_list" | grep -v 'SurfaceView\[' | grep -F "${'$'}active_pkg/" | tail -n 2 || true`
                    candidates=`printf '%s\n%s\n%s\n' "${'$'}blast_layers" "${'$'}sv_layers" "${'$'}win_layers" | sed 's/^RequestedLayerState{//; s/ parentId=.*//; s/}$//' | grep -v '^$' || true`
                    emitted=0
                    got_frames=0
                    IFS='
'
                    for layer in ${'$'}candidates; do
                        [ "${'$'}emitted" -ge 5 ] && break
                        lat=`dumpsys SurfaceFlinger --latency "${'$'}layer" 2>/dev/null || true`
                        line_cnt=`printf '%s\n' "${'$'}lat" | grep -c '[0-9]' 2>/dev/null || true`
                        if [ -n "${'$'}line_cnt" ] && [ "${'$'}line_cnt" -ge 3 ] 2>/dev/null; then
                            echo "SF_LAYER_BEGIN:${'$'}layer"
                            printf '%s\n' "${'$'}lat"
                            echo "SF_LAYER_END"
                            got_frames=1
                        fi
                        emitted=`expr "${'$'}emitted" + 1`
                    done
                    unset IFS
                    if [ "${'$'}got_frames" -eq 0 ]; then
                        echo "GFX_START"
                        dumpsys gfxinfo "${'$'}active_pkg" framestats 2>/dev/null | grep -A 130 '---PROFILEDATA---' | head -n 135 || true
                        echo "GFX_END"
                    fi
                else
                    echo "GFX_START"
                    dumpsys gfxinfo "${'$'}active_pkg" framestats 2>/dev/null | grep -A 130 '---PROFILEDATA---' | head -n 135 || true
                    echo "GFX_END"
                fi
            fi
            $logBlock
        fi
    """.trimIndent()
}

internal fun sampleOverlayTelemetryViaShell(
    pkg: String,
    user: Int,
    readAppData: Boolean,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildSampleOverlayTelemetryScript(pkg, user, readAppData)
    return runner?.invoke(script, byteArrayOf(), 4L) ?: shell(script, root = useSu, seconds = 4)
}

internal fun buildSetRobloxPerfStatsScript(pkg: String, user: Int, enabled: Boolean): String {
    require(RobloxTarget.entries.any { it.packageName == pkg } && user in 0..999) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
    val primaryBase = "/data/user/$user/$pkg"
    val fallbackBase = if (user == 0) "/data/data/$pkg" else ""
    val valueStr = if (enabled) "true" else "false"
    return """
        base=''
        if [ -d '$primaryBase' ] && [ ! -L '$primaryBase' ]; then
            base='$primaryBase'
        elif [ -n '$fallbackBase' ] && [ -d '$fallbackBase' ] && [ ! -L '$fallbackBase' ]; then
            base='$fallbackBase'
        fi
        [ -n "${'$'}base" ] || { echo 'missing:base'; exit 0; }
        owner=`stat -c %u "${'$'}base" 2>/dev/null || true`
        case "${'$'}owner" in
            ''|*[!0-9]*|0) echo 'error:uid'; exit 1 ;;
        esac
        running=0
        pid=`pidof '$pkg' 2>/dev/null || true`
        [ -n "${'$'}pid" ] && running=1
        found=0
        patch_one() {
            xml="${'$'}1"
            [ -f "${'$'}xml" ] && [ ! -L "${'$'}xml" ] || return 0
            dir=`dirname "${'$'}xml"`
            tmp=`mktemp "${'$'}dir/.flowstrap_perf.XXXXXX"`
            if grep -q 'name="PerformanceStatsVisible"' "${'$'}xml" 2>/dev/null || grep -q "name='PerformanceStatsVisible'" "${'$'}xml" 2>/dev/null; then
                sed 's|<bool[ 	][ 	]*name="PerformanceStatsVisible">[^<]*</bool>|<bool name="PerformanceStatsVisible">$valueStr</bool>|g; s|<bool[ 	][ 	]*name='\''PerformanceStatsVisible'\''>[^<]*</bool>|<bool name="PerformanceStatsVisible">$valueStr</bool>|g' "${'$'}xml" > "${'$'}tmp"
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
                                printf '\t\t\t<bool name="PerformanceStatsVisible">$valueStr</bool>\n'
                                inserted=1
                                ;;
                        esac
                    fi
                done < "${'$'}xml" > "${'$'}tmp"
            fi
            if [ -s "${'$'}tmp" ] && grep -q '<bool name="PerformanceStatsVisible">$valueStr</bool>' "${'$'}tmp" 2>/dev/null; then
                chown "${'$'}owner:${'$'}owner" "${'$'}tmp" 2>/dev/null || true
                chmod 600 "${'$'}tmp" 2>/dev/null || true
                mv -f "${'$'}tmp" "${'$'}xml"
                restorecon "${'$'}xml" 2>/dev/null || true
                found=1
            else
                rm -f "${'$'}tmp" 2>/dev/null || true
            fi
        }
        for candidate in "${'$'}base/files/appData/GlobalBasicSettings_13.xml" "${'$'}base/files/GlobalBasicSettings_13.xml"; do
            patch_one "${'$'}candidate"
        done
        if [ "${'$'}found" -eq 0 ]; then
            extra=`find "${'$'}base" -maxdepth 4 -type f -name 'GlobalBasicSettings_13.xml' 2>/dev/null | head -n 1 || true`
            [ -n "${'$'}extra" ] && patch_one "${'$'}extra"
        fi
        if [ "${'$'}found" -eq 1 ]; then
            echo "ok:$valueStr|running=${'$'}running"
        else
            echo 'missing:xml'
        fi
    """.trimIndent()
}

internal fun setRobloxPerfStatsViaShell(
    pkg: String,
    user: Int,
    enabled: Boolean,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildSetRobloxPerfStatsScript(pkg, user, enabled)
    return (runner?.invoke(script, byteArrayOf(), 10L) ?: shell(script, root = useSu, seconds = 10)).trim()
}

internal fun formatResolutionDownscaleFactor(scalePercent: Int): String {
    require(scalePercent in EngineConfig.MIN_RESOLUTION_SCALE..EngineConfig.MAX_RESOLUTION_SCALE)
    if (scalePercent >= EngineConfig.MAX_RESOLUTION_SCALE) return "disable"
    val formatted = String.format(java.util.Locale.US, "%.2f", scalePercent / 100.0)
    return formatted.trimEnd('0').trimEnd('.')
}

internal fun buildApplyResolutionScaleScript(pkg: String, scalePercent: Int): String {
    require(RobloxTarget.entries.any { it.packageName == pkg })
    require(EngineConfig.isValidResolutionScale(scalePercent))

    val stopRunning = """
        p=`pidof '$pkg' 2>/dev/null || true`
        if [ -n "${'$'}p" ]; then
            am force-stop '$pkg' 2>/dev/null || true
        fi
    """.trimIndent()

    if (scalePercent == 0) {
        return """
            device_config delete game_overlay '$pkg' >/dev/null 2>&1 || true
            cmd game set --downscale disable '$pkg' >/dev/null 2>&1 || true
            $stopRunning
            echo 'res:reset'
        """.trimIndent()
    }

    val factor = formatResolutionDownscaleFactor(scalePercent)
    val overlayVal = "mode=2,downscaleFactor=$factor:mode=3,downscaleFactor=$factor"
    return """
        ok=0
        if device_config put game_overlay '$pkg' '$overlayVal' >/dev/null 2>&1; then
            ok=1
        fi
        if cmd game set --downscale $factor --mode performance '$pkg' >/dev/null 2>&1 || cmd game set --downscale $factor '$pkg' >/dev/null 2>&1; then
            ok=1
        fi
        if [ "${'$'}ok" -eq 1 ]; then
            cmd game mode performance '$pkg' >/dev/null 2>&1 || true
            $stopRunning
            echo 'res:$scalePercent'
        else
            echo 'res:unsupported'
        fi
    """.trimIndent()
}

internal fun applyResolutionScaleViaShell(
    pkg: String,
    scalePercent: Int,
    useSu: Boolean,
    runner: ShellRunner? = null
): String {
    val script = buildApplyResolutionScaleScript(pkg, scalePercent)
    val raw = runner?.invoke(script, byteArrayOf(), 12L) ?: shell(script, root = useSu, seconds = 12)
    return raw.lineSequence().lastOrNull { it.startsWith("res:") }?.trim() ?: "res:unsupported"
}

/** Binder only exposes the fixed settings, uninstall, game-hint, refresh-rate, recent-place, screenshot, telemetry and perf-stats operations, not a general purpose shell. */
@Keep
class SettingsUserService : ISettingsHelper.Stub() {
    override fun destroy(): Unit {
        HyperOsRefreshGuard.stop()
        exitProcess(0)
    }
    override fun uid(): Int = Process.myUid()
    override fun sync(target: String, json: ByteArray, cap: Int, userId: Int, fpsCap: Int): String {
        val isRoot = Process.myUid() == 0
        return writeSettings(target, json, cap, userId, rootFs = isRoot, useSu = false, fpsCap = fpsCap)
    }
    override fun uninstallTarget(target: String, userId: Int): String =
        uninstallRobloxPackage(target, userId, useSu = false)
    override fun markAsGame(target: String, apkPath: String): String =
        markRobloxAsGame(target, apkPath, useSu = false, isRootProcess = (Process.myUid() == 0))
    override fun boostDisplayRefreshRate(target: String, targetHz: Int): String =
        HyperOsRefreshGuard.start(target, targetHz, useSu = false, persistent = true)
    override fun readRecentPlaces(target: String, userId: Int): String {
        if (Process.myUid() != 0) return ""
        return runCatching { readRobloxRecentPlaces(target, userId, useSu = false) }.getOrDefault("")
    }
    override fun captureScreenshot(fileName: String): String =
        captureScreenshotViaShell(fileName, useSu = false)
    override fun collectFpsDiagnostics(target: String): String =
        collectFpsDiagnosticsViaShell(target, useSu = false)
    override fun sampleOverlayTelemetry(target: String, userId: Int): String =
        sampleOverlayTelemetryViaShell(target, userId, readAppData = (Process.myUid() == 0), useSu = false)
    override fun setRobloxPerfStats(target: String, userId: Int, enabled: Boolean): String {
        if (Process.myUid() != 0) return "error:need_root"
        return setRobloxPerfStatsViaShell(target, userId, enabled, useSu = false)
    }
    override fun applyResolutionScale(target: String, scalePercent: Int): String =
        applyResolutionScaleViaShell(target, scalePercent, useSu = false)
}

package com.flowstrap.mobile.data.real

import android.content.Context
import android.util.AtomicFile
import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.bridge.FlagRepository
import com.flowstrap.mobile.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

internal class AndroidFlags(
    context: Context, private val prefs: Preferences, private val helper: AndroidHelper, private val journal: LaunchJournal
) : FlagRepository {
    override val engineConfig = prefs.observe { it.engine }
    override val profiles = prefs.observe { it.profiles }
    override val activeProfileId = prefs.observe { it.activeProfileId }
    private val file = AtomicFile(File(context.filesDir, "ClientAppSettings.json"))
    private val syncPrefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val lock = Mutex()

    override suspend fun saveEngineAndFlags(engineConfig: EngineConfig, profiles: List<FlagProfile>, activeProfileId: String): OpResult {
        val result = operation {
            lock.withLock {
                val target = prefs.current.target
                val flags = profiles.singleOrNull { it.id == activeProfileId }?.flags ?: error("所选方案不存在")
                val settings = ClientSettings.merge(engineConfig, flags)
                val bytes = settings.toString().toByteArray()
                val excluded = settings.keys.count { !ClientSettings.allowed(it) }
                val hint = if (excluded > 0) " · $excluded 项不在 Allowlist，游戏可能忽略" else ""
                prefs.update { it.copy(engine = engineConfig, profiles = profiles, activeProfileId = activeProfileId).validated() }
                val stream = file.startWrite()
                try { stream.write(bytes); file.finishWrite(stream) }
                catch (e: Exception) { file.failWrite(stream); throw e }
                if (!helper.status.value.mode.canSyncFlags) return@withLock "已保存到本机，连接助手后可同步$hint"
                val unlock = engineConfig.unlockAndroid60HzCap || engineConfig.fpsCap > 60
                val cap = when {
                    unlock -> 1
                    syncPrefs.getBoolean("unlocked", false) -> 0
                    else -> -1 // Do not change an unrelated, pre-existing system setting on a plain Flags save.
                }
                val syncResult = try {
                    helper.sync(target, bytes, cap, fpsCap = engineConfig.fpsCap).also {
                        syncPrefs.edit().putBoolean("unlocked", unlock).apply()
                    }
                } catch (e: Exception) { error("已保存到本机，同步失败：${e.message ?: target.displayName}") }
                val fpsStatus = syncResult.substringBefore('|')
                val oemHint = syncResult.substringAfter('|', "")
                val fpsHint = when {
                    fpsStatus == "unreadable" ->
                        " · 警告：SELinux 限制了普通应用读取 $TMP_FLAGS，请检查 Root/Shizuku 权限"
                    fpsStatus.startsWith("xml:") && fpsStatus != "xml:missing" && fpsStatus != "xml:failed" ->
                        " · 已写入 FramerateCap=${fpsStatus.removePrefix("xml:")} 并重启目标进程"
                    fpsStatus == "xml:failed" ->
                        " · 已写入 ClientAppSettings，但 FramerateCap XML 校验失败"
                    fpsStatus == "xml:missing" && engineConfig.fpsCap > 0 ->
                        " · 已写入 FastFlags 与 VSync 解锁（打开一次 Roblox 后将同步 FramerateCap）"
                    fpsStatus == "shell" && engineConfig.fpsCap > 0 ->
                        " · 已写入 FastFlags 并解锁系统高刷"
                    else -> " · 已重启目标进程以确保生效"
                }
                val miuiHint = if (oemHint == "miui60" && engineConfig.fpsCap > 60) {
                    " · 提示：HyperOS/MIUI 系统可能锁 60Hz，请在「显示与亮度→刷新率→自定义→高刷新率应用」中为 Roblox 开启高刷"
                } else ""
                "已同步至${target.shortName}$fpsHint$miuiHint$hint"
            }
        }
        journal.log(result.message, if (result.success) "INFO" else "ERROR")
        return result
    }

    override suspend fun exportProfileJson(profileId: String) = withContext(Dispatchers.IO) {
        prettyJson.encodeToString(ClientSettings.merge(EngineConfig(), profiles.value.single { it.id == profileId }.flags))
    }

    override suspend fun importProfileJson(profileId: String, rawJson: String) = operation {
        val flags = ClientSettings.parse(rawJson)
        prefs.update { s ->
            require(s.profiles.any { it.id == profileId }) { "方案不存在" }
            s.copy(profiles = s.profiles.map { if (it.id == profileId) it.copy(flags = flags) else it }).validated()
        }
        "已导入 ${flags.size} 条，${flags.count { !it.allowlisted }} 条未列入 Allowlist"
    }
}

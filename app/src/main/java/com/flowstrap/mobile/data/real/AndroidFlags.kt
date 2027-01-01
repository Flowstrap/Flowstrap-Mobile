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
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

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
                val flags = profiles.singleOrNull { it.id == activeProfileId }?.flags ?: error(AppStrings.get(R.string.data_flags_b33b87, "所选方案不存在"))
                val settings = ClientSettings.merge(engineConfig, flags)
                val bytes = settings.toString().toByteArray()
                val excluded = settings.keys.count { !ClientSettings.allowed(it) }
                val hint = if (excluded > 0) AppStrings.get(R.string.data_flags_6c10b7, "，$excluded 项未列入 Allowlist", excluded) else ""
                prefs.update { it.copy(engine = engineConfig, profiles = profiles, activeProfileId = activeProfileId).validated() }
                val stream = file.startWrite()
                try { stream.write(bytes); file.finishWrite(stream) }
                catch (e: Exception) { file.failWrite(stream); throw e }
                if (!helper.status.value.mode.canSyncFlags) return@withLock AppStrings.get(R.string.data_flags_e538dd, "已保存到本机，连接助手后可同步$hint", hint)
                val unlock = engineConfig.unlockAndroid60HzCap || engineConfig.fpsCap > 60
                val cap = when {
                    unlock -> 1
                    syncPrefs.getBoolean("unlocked", false) -> 0
                    else -> -1 // Do not change an unrelated, pre-existing system setting on a plain Flags save.
                }
                val perfStatsFlag = if (prefs.current.overlay.robloxBuiltInPerfStats) 1 else -1
                val syncResult = try {
                    helper.sync(target, bytes, cap, fpsCap = engineConfig.fpsCap, perfStats = perfStatsFlag).also {
                        syncPrefs.edit().putBoolean("unlocked", unlock).apply()
                    }
                } catch (e: Exception) { error(AppStrings.get(R.string.data_flags_af5f14, "已保存到本机，同步失败：${e.message ?: target.displayName}", e.message ?: target.displayName)) }
                val resScale = engineConfig.resolutionScalePercent
                val hadResOverride = syncPrefs.getBoolean("resolution_override", false)
                val resHint = if (resScale != 0 || hadResOverride) {
                    val resStatus = runCatching { helper.applyResolutionScale(target, resScale) }.getOrDefault("res:error")
                    if (resStatus == "res:reset" || resStatus == "res:$resScale") {
                        syncPrefs.edit().putBoolean("resolution_override", resScale != 0).apply()
                    }
                    when {
                        resStatus == "res:100" -> AppStrings.get(R.string.data_flags_res_native, "，分辨率=原生 100%")
                        resStatus.startsWith("res:") && resStatus.removePrefix("res:").toIntOrNull() != null ->
                            AppStrings.get(R.string.data_flags_res_applied, "，分辨率=${resStatus.removePrefix("res:")}%", resStatus.removePrefix("res:"))
                        resStatus == "res:reset" -> AppStrings.get(R.string.data_flags_res_reset, "，已恢复默认分辨率")
                        resStatus == "res:unsupported" -> AppStrings.get(R.string.data_flags_res_unsupported, "，当前系统不支持游戏分辨率缩放")
                        else -> AppStrings.get(R.string.data_flags_res_failed, "，分辨率缩放同步失败")
                    }
                } else ""
                val fpsStatus = syncResult.substringBefore('|')
                val oemHint = syncResult.substringAfter('|', "")
                val repackFpsOn = prefs.current.experimentalRepackFpsUnlock
                val fpsHint = when {
                    fpsStatus == "unreadable" -> AppStrings.get(R.string.data_flags_57077d, "，临时配置不可读，请检查权限")
                    fpsStatus.startsWith("xml:") && fpsStatus != "xml:missing" && fpsStatus != "xml:failed" ->
                        "，FramerateCap=${fpsStatus.removePrefix("xml:")}"
                    fpsStatus == "xml:failed" -> AppStrings.get(R.string.data_flags_a21ad2, "，FramerateCap 写入失败")
                    fpsStatus == "xml:missing" && engineConfig.fpsCap > 0 -> AppStrings.get(R.string.data_flags_bb8c9f, "，先开一次游戏再同步帧率")
                    fpsStatus.startsWith("shell:fps:") || fpsStatus == "shell:unlock" || (fpsStatus == "shell:limited" || fpsStatus == "shell") && engineConfig.fpsCap > 0 ->
                        if (repackFpsOn) AppStrings.get(R.string.data_flags_50b8cb, "，重新打包后生效") else AppStrings.get(R.string.data_flags_e9db61, "，改 FPS 需 Root 或重打包")
                    else -> ""
                }
                val oemMsg = when {
                    oemHint == "miui60" && engineConfig.fpsCap > 60 -> AppStrings.get(R.string.data_flags_0ea850, "，请在系统高刷新率设置里开启 Roblox 高刷")
                    oemHint == "vivo_origin" && engineConfig.fpsCap > 60 -> AppStrings.get(R.string.data_flags_07d80a, "，请在 OriginOS 高刷列表与 Monster 模式中放行 Roblox")
                    else -> ""
                }
                AppStrings.get(R.string.data_flags_0d2b80, "已同步至${target.shortName}$fpsHint$oemMsg$hint", target.shortName, "$fpsHint$resHint", oemMsg, hint)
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
            require(s.profiles.any { it.id == profileId }) { AppStrings.get(R.string.data_flags_0d02cd, "方案不存在") }
            s.copy(profiles = s.profiles.map { if (it.id == profileId) it.copy(flags = flags) else it }).validated()
        }
        AppStrings.get(R.string.data_flags_5d7cd5, "已导入 ${flags.size} 条，${flags.count { !it.allowlisted }} 条未列入 Allowlist", flags.size, flags.count { !it.allowlisted })
    }
}

package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.bridge.*
import com.flowstrap.mobile.domain.model.*
import com.flowstrap.mobile.domain.parsePlaceId
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal val prettyJson = Json { prettyPrint = true; encodeDefaults = true }
internal const val BACKUP_LIMIT = 4 * 1024 * 1024

internal fun InputStream.copyLimited(out: OutputStream, limit: Long): Long {
    val buffer = ByteArray(32768)
    var size = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) return size
        size += count
        require(size <= limit) { AppStrings.get(R.string.data_preferences_f9c82d, "文件超出大小限制") }
        out.write(buffer, 0, count)
    }
}

internal suspend fun operation(block: suspend () -> String): OpResult = try {
    withContext(Dispatchers.IO) { OpResult(true, block()) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    OpResult(false, e.message?.take(180) ?: AppStrings.get(R.string.data_preferences_718c66, "操作失败：${e.javaClass.simpleName}", e.javaClass.simpleName))
}

@Serializable
internal data class Settings(
    val schemaVersion: Int,
    val engine: EngineConfig,
    val profiles: List<FlagProfile>,
    val activeProfileId: String,
    val theme: ThemeConfig,
    val onboarded: Boolean = false,
    val target: RobloxTarget = RobloxTarget.GLOBAL,
    val recent: List<RecentExperience> = emptyList(),
    val channel: AppUpdateChannel = AppUpdateChannel.DAILY,
    val font: GameFontConfig = GameFontConfig(),
    val sound: SoundPreset = SoundPreset.DEFAULT,
    val cursor: CursorStyle = CursorStyle.DEFAULT,
    val enabledMods: Set<String> = emptySet(),
    val overlay: OverlayConfig = OverlayConfig(),
    val friendMonitor: FriendMonitorConfig = FriendMonitorConfig(),
    val experimentalRepackFpsUnlock: Boolean = false,
    val coexistRepack: Boolean = false
) {
    companion object {
        fun defaults() = Settings(1, EngineConfig(), listOf(
            FlagProfile("default", AppStrings.get(R.string.data_preferences_415073, "默认配置"), emptyList()), FlagProfile("custom", AppStrings.get(R.string.data_preferences_c49333, "自定义"), emptyList())
        ), "default", ThemeConfig())
        fun decode(raw: String): Settings {
            require(raw.toByteArray().size <= BACKUP_LIMIT) { AppStrings.get(R.string.data_preferences_553df4, "备份文件超过 4 MiB") }
            val data = try { prettyJson.decodeFromString<Settings>(raw.removePrefix("\uFEFF")) }
            catch (_: IllegalArgumentException) { throw IllegalArgumentException(AppStrings.get(R.string.data_preferences_b24e7a, "备份格式错误或缺少必填项")) }
            return data.validated()
        }
    }

    fun validated(): Settings {
        require(schemaVersion == 1) { AppStrings.get(R.string.data_preferences_675b8d, "不支持的备份版本") }
        require(theme.fixedSeedHex.matches(Regex("#[0-9A-Fa-f]{6}"))) { AppStrings.get(R.string.data_preferences_43719e, "无效的主题颜色") }
        require(recent.size <= 50 && recent.distinctBy { it.placeId }.size == recent.size &&
            recent.all { parsePlaceId(it.placeId) == it.placeId && it.title.length <= 160 }) { AppStrings.get(R.string.data_preferences_e7d545, "最近游玩记录无效") }
        require(enabledMods.size <= 256 && enabledMods.all { it.matches(Regex("[A-Za-z0-9_-]{1,100}")) }) { AppStrings.get(R.string.data_preferences_54bcea, "Mod ID 无效") }
        require(overlay.opacityPercent in 35..100 && overlay.anchorXPercent in 0..100 && overlay.anchorYPercent in 0..100) { AppStrings.get(R.string.data_preferences_e15669, "叠加层参数无效") }
        require(friendMonitor.pollIntervalSeconds in 5..120) { AppStrings.get(R.string.data_preferences_ff6251, "好友监测轮询间隔无效") }
        require(profiles.size in 1..32 && profiles.distinctBy { it.id }.size == profiles.size &&
            profiles.any { it.id == activeProfileId }) { AppStrings.get(R.string.data_preferences_caea45, "配置方案重复或当前方案不存在") }
        return copy(profiles = profiles.map { p ->
            require(p.id.length in 1..100 && p.name.length in 1..80 && p.flags.size <= 2048 &&
                p.flags.distinctBy { it.key.lowercase() }.size == p.flags.size) { AppStrings.get(R.string.data_preferences_e4fbc9, "无效的配置方案或重复的 Flag") }
            ClientSettings.merge(engine, p.flags)
            p.copy(flags = p.flags.map(ClientSettings::validate))
        })
    }
}

/** One commit for the entire snapshot: observers never see a partially imported backup on disk. */
internal class Preferences(context: Context) : ThemePreferencesStore, ConfigBackupBridge {
    private val prefs = context.getSharedPreferences("flowstrap-v1", Context.MODE_PRIVATE)
    private val mutex = Mutex()
    private val observers = mutableListOf<(Settings) -> Unit>()
    @Volatile var current = prefs.getString("config", null)?.let { runCatching { Settings.decode(it) }.getOrNull() } ?: Settings.defaults()
        private set

    fun <T> observe(get: (Settings) -> T): StateFlow<T> {
        val state = MutableStateFlow(get(current))
        observers.add { state.value = get(it) }
        return state.asStateFlow()
    }

    suspend fun update(edit: (Settings) -> Settings) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = edit(current)
            if (next != current) {
                val encoded = prettyJson.encodeToString(next)
                require(encoded.toByteArray().size <= BACKUP_LIMIT) { AppStrings.get(R.string.data_preferences_15d763, "配置总大小不能超过 4 MiB") }
                check(prefs.edit().putString("config", encoded).commit()) { AppStrings.get(R.string.data_preferences_481793, "无法写入本地配置") }
                current = next
                observers.forEach { it(next) }
            }
        }
    }

    override val themeConfig = observe { it.theme }
    override val onboardingCompleted = observe { it.onboarded }
    override suspend fun updateThemeConfig(config: ThemeConfig) = update { it.copy(theme = config) }
    override suspend fun setOnboardingCompleted(completed: Boolean) = update { it.copy(onboarded = completed) }
    override suspend fun exportFullBackupJson() = withContext(Dispatchers.IO) { prettyJson.encodeToString(current) }
    override suspend fun importFullBackupJson(rawJson: String) = operation {
        val data = Settings.decode(rawJson)
        update { data }
        AppStrings.get(R.string.data_preferences_5d710c, "已恢复配置（Mod 与字体需单独导入）")
    }
}

package com.flowstrap.mobile.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.flowstrap.mobile.data.real.AndroidHelper
import com.flowstrap.mobile.data.real.LaunchJournal
import com.flowstrap.mobile.data.real.Preferences
import com.flowstrap.mobile.domain.bridge.OverlayBridge
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayNotice
import com.flowstrap.mobile.domain.model.OverlayRuntimeState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

internal class AndroidOverlay(
    private val context: Context,
    private val prefs: Preferences,
    private val helper: AndroidHelper,
    private val journal: LaunchJournal
) : OverlayBridge {
    private val noticeSeq = AtomicLong(1L)
    override val config: StateFlow<OverlayConfig> = prefs.observe { it.overlay }
    private val runtime = MutableStateFlow(
        OverlayRuntimeState(
            hasPermission = canDrawOverlays(),
            screenshotAccessibilityEnabled = FlowstrapScreenshotAccessibilityService.isEnabled(context)
        )
    )
    override val runtimeState: StateFlow<OverlayRuntimeState> = runtime.asStateFlow()

    private fun canDrawOverlays(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)

    override fun refreshPermission(): Boolean {
        val granted = canDrawOverlays()
        val accEnabled = FlowstrapScreenshotAccessibilityService.isEnabled(context)
        runtime.update {
            it.copy(
                hasPermission = granted,
                screenshotAccessibilityEnabled = accEnabled,
                touchLocked = config.value.touchThroughLocked
            )
        }
        return granted
    }

    override fun openOverlayPermissionSettings(): OpResult {
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            OpResult(true, AppStrings.get(R.string.ovl_android_134c74, "请授予悬浮窗权限"))
        }.getOrElse { e ->
            OpResult(false, AppStrings.get(R.string.ovl_android_1fcad1, "无法打开权限页：${e.message ?: AppStrings.get(R.string.fallback_open_system_settings, "请手动前往系统设置")}", e.message ?: AppStrings.get(R.string.fallback_open_system_settings, "请手动前往系统设置")))
        }
    }

    override suspend fun updateConfig(config: OverlayConfig) {
        val clamped = config.copy(
            opacityPercent = config.opacityPercent.coerceIn(55, 100),
            anchorXPercent = config.anchorXPercent.coerceIn(0, 100),
            anchorYPercent = config.anchorYPercent.coerceIn(0, 100)
        )
        prefs.update { it.copy(overlay = clamped) }
        runtime.update { it.copy(touchLocked = clamped.touchThroughLocked) }
        if (runtime.value.running) {
            GameOverlayService.syncConfig(context)
        }
    }

    override suspend fun startOverlay(): OpResult {
        val granted = refreshPermission()
        if (!granted) {
            openOverlayPermissionSettings()
            return OpResult(false, AppStrings.get(R.string.ovl_android_d638a2, "请先授予悬浮窗权限"))
        }
        // Always start interactive so restarting the overlay never leaves the user trapped in touch-through lock.
        prefs.update { it.copy(overlay = it.overlay.copy(enabled = true, touchThroughLocked = false)) }
        val intent = Intent(context, GameOverlayService::class.java).setAction(GameOverlayService.ACTION_START)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { e ->
            journal.log(AppStrings.get(R.string.ovl_android_04d1f8, "启动叠加层失败：${e.message}", e.message), "ERROR")
            return OpResult(false, AppStrings.get(R.string.ovl_android_c1d9e5, "启动悬浮叠加层失败：${e.message ?: AppStrings.get(R.string.fallback_bg_start_denied, "系统拒绝后台启动")}", e.message ?: AppStrings.get(R.string.fallback_bg_start_denied, "系统拒绝后台启动")))
        }
        runtime.update { it.copy(running = true, hasPermission = true, touchLocked = false) }
        journal.log(AppStrings.get(R.string.ovl_android_e8c1d6, "已启动游戏悬浮叠加层"))
        return OpResult(true, AppStrings.get(R.string.ovl_android_3d8911, "游戏悬浮叠加层已启动"))
    }

    override suspend fun stopOverlay(): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(enabled = false, touchThroughLocked = false)) }
        runCatching {
            context.stopService(Intent(context, GameOverlayService::class.java))
        }
        runtime.update { it.copy(running = false, touchLocked = false, activeNotice = null) }
        journal.log(AppStrings.get(R.string.ovl_android_5e730b, "已关闭游戏悬浮叠加层"))
        return OpResult(true, AppStrings.get(R.string.ovl_android_61baa3, "游戏悬浮叠加层已关闭"))
    }

    override suspend fun setTouchLocked(locked: Boolean): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(touchThroughLocked = locked)) }
        runtime.update { it.copy(touchLocked = locked) }
        if (runtime.value.running) {
            GameOverlayService.syncConfig(context)
            postNotice(
                title = if (locked) AppStrings.get(R.string.ovl_android_3d0cea, "已锁定防误触") else AppStrings.get(R.string.ovl_android_305f3a, "已恢复触控"),
                subtitle = if (locked) AppStrings.get(R.string.ovl_android_35d5ad, "可在通知栏或超级岛解锁") else AppStrings.get(R.string.ovl_android_fef694, "轻触胶囊展开面板"),
                badge = if (locked) AppStrings.get(R.string.ovl_android_965eba, "穿透") else AppStrings.get(R.string.ovl_android_1b2c73, "交互")
            )
        }
        return OpResult(true, if (locked) AppStrings.get(R.string.ovl_android_4b7b88, "已开启防误触锁定") else AppStrings.get(R.string.ovl_android_77cf72, "已解除防误触锁定"))
    }

    override suspend fun setRobloxBuiltInPerfStats(enabled: Boolean): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(robloxBuiltInPerfStats = enabled)) }
        val target = prefs.current.target
        if (!helper.status.value.canPatchAppData) {
            val hint = if (enabled) {
                AppStrings.get(R.string.ovl_android_06754a, "已开启，需 Root 或重打包生效")
            } else {
                AppStrings.get(R.string.ovl_android_f62876, "已关闭")
            }
            journal.log(AppStrings.get(R.string.ovl_android_8afb6f, "Roblox 自带性能统计：$hint", hint))
            return OpResult(true, hint)
        }
        val raw = helper.setRobloxPerfStats(target, enabled)
        val message = when {
            raw.startsWith("ok:") && raw.contains("running=1") ->
                if (enabled) AppStrings.get(R.string.ovl_android_40e3b5, "已开启，重启游戏生效") else AppStrings.get(R.string.ovl_android_01ceff, "已关闭，重启游戏生效")
            raw.startsWith("ok:") ->
                if (enabled) AppStrings.get(R.string.ovl_android_9397f8, "已开启，下次进入生效") else AppStrings.get(R.string.ovl_android_f62876, "已关闭")
            raw == "missing:xml" ->
                AppStrings.get(R.string.ovl_android_2f056f, "已保存，先开一次 ${target.shortName} 后再试", target.shortName)
            else ->
                AppStrings.get(R.string.ovl_android_e37f57, "写入失败：${raw.removePrefix("error:").ifBlank { AppStrings.get(R.string.fallback_cannot_edit_roblox, "无法修改 Roblox 配置") }}", raw.removePrefix("error:").ifBlank { AppStrings.get(R.string.fallback_cannot_edit_roblox, "无法修改 Roblox 配置") })
        }
        val ok = raw.startsWith("ok:") || raw == "missing:xml"
        journal.log(message, if (ok) "INFO" else "ERROR")
        return OpResult(ok, message)
    }

    override fun postNotice(title: String, subtitle: String, badge: String, isAlert: Boolean) {
        if (!config.value.showIslandNotices) return
        val notice = OverlayNotice(
            id = noticeSeq.incrementAndGet(),
            title = title,
            subtitle = subtitle,
            badge = badge,
            isAlert = isAlert
        )
        runtime.update { it.copy(activeNotice = notice) }
    }

    internal fun clearNotice(id: Long) {
        runtime.update { if (it.activeNotice?.id == id) it.copy(activeNotice = null) else it }
    }

    internal fun updateTelemetry(
        fps: Int?,
        fpsIsRealFrameRate: Boolean,
        pingMs: Int?,
        inGameServer: Boolean,
        serverEndpoint: String?,
        batteryTempC: Float?,
        batteryPercent: Int?,
        sessionSeconds: Long,
        robloxRunning: Boolean,
        robloxForeground: Boolean
    ) {
        runtime.update {
            it.copy(
                fps = fps,
                fpsIsRealFrameRate = fpsIsRealFrameRate,
                pingMs = pingMs,
                inGameServer = inGameServer,
                serverEndpoint = serverEndpoint,
                batteryTempC = batteryTempC,
                batteryPercent = batteryPercent,
                sessionSeconds = sessionSeconds,
                robloxRunning = robloxRunning,
                robloxForeground = robloxForeground
            )
        }
    }

    internal fun markServiceRunning(isRunning: Boolean) {
        runtime.update {
            it.copy(
                running = isRunning,
                hasPermission = canDrawOverlays(),
                screenshotAccessibilityEnabled = FlowstrapScreenshotAccessibilityService.isEnabled(context)
            )
        }
    }
}

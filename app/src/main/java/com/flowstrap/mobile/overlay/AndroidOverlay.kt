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
            OpResult(true, "请授予悬浮窗权限")
        }.getOrElse { e ->
            OpResult(false, "无法打开权限页：${e.message ?: "请手动前往系统设置"}")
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
            return OpResult(false, "请先授予悬浮窗权限")
        }
        // Always start interactive so restarting the overlay never leaves the user trapped in touch-through lock.
        prefs.update { it.copy(overlay = it.overlay.copy(enabled = true, touchThroughLocked = false)) }
        val intent = Intent(context, GameOverlayService::class.java).setAction(GameOverlayService.ACTION_START)
        runCatching {
            ContextCompat.startForegroundService(context, intent)
        }.onFailure { e ->
            journal.log("启动叠加层失败：${e.message}", "ERROR")
            return OpResult(false, "启动悬浮叠加层失败：${e.message ?: "系统拒绝后台启动"}")
        }
        runtime.update { it.copy(running = true, hasPermission = true, touchLocked = false) }
        journal.log("已启动游戏悬浮叠加层")
        return OpResult(true, "游戏悬浮叠加层已启动")
    }

    override suspend fun stopOverlay(): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(enabled = false, touchThroughLocked = false)) }
        runCatching {
            context.stopService(Intent(context, GameOverlayService::class.java))
        }
        runtime.update { it.copy(running = false, touchLocked = false, activeNotice = null) }
        journal.log("已关闭游戏悬浮叠加层")
        return OpResult(true, "游戏悬浮叠加层已关闭")
    }

    override suspend fun setTouchLocked(locked: Boolean): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(touchThroughLocked = locked)) }
        runtime.update { it.copy(touchLocked = locked) }
        if (runtime.value.running) {
            GameOverlayService.syncConfig(context)
            postNotice(
                title = if (locked) "已锁定防误触" else "已恢复触控",
                subtitle = if (locked) "可在通知栏或超级岛解锁" else "轻触胶囊展开面板",
                badge = if (locked) "穿透" else "交互"
            )
        }
        return OpResult(true, if (locked) "已开启防误触锁定" else "已解除防误触锁定")
    }

    override suspend fun setRobloxBuiltInPerfStats(enabled: Boolean): OpResult {
        prefs.update { it.copy(overlay = it.overlay.copy(robloxBuiltInPerfStats = enabled)) }
        val target = prefs.current.target
        if (!helper.status.value.canPatchAppData) {
            val hint = if (enabled) {
                "已开启，需 Root 同步，或在 Mods 开启重打包解锁后重新打包生效"
            } else {
                "已关闭（若曾在游戏内开启，可在 Roblox 设置中关闭）"
            }
            journal.log("Roblox 自带性能统计：$hint")
            return OpResult(true, hint)
        }
        val raw = helper.setRobloxPerfStats(target, enabled)
        val message = when {
            raw.startsWith("ok:") && raw.contains("running=1") ->
                if (enabled) "已开启 Roblox 自带性能统计，重启游戏后生效" else "已关闭 Roblox 自带性能统计，重启游戏后生效"
            raw.startsWith("ok:") ->
                if (enabled) "已开启 Roblox 自带性能统计，下次进入游戏生效" else "已关闭 Roblox 自带性能统计"
            raw == "missing:xml" ->
                "已保存，请先打开一次 ${target.shortName} 生成配置后再试"
            else ->
                "写入失败：${raw.removePrefix("error:").ifBlank { "无法修改 Roblox 配置" }}"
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

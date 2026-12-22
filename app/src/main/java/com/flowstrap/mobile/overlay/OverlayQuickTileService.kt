package com.flowstrap.mobile.overlay

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.flowstrap.mobile.di.AppContainer

/**
 * Android Quick Settings Tile ("Flowstrap 叠加层") allowing players to toggle the floating
 * overlay ON or OFF directly from the Control Center / Quick Settings shade without leaving Roblox.
 */
@RequiresApi(Build.VERSION_CODES.N)
class OverlayQuickTileService : TileService() {

    companion object {
        fun requestRefresh(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching {
                    requestListeningState(
                        context,
                        ComponentName(context, OverlayQuickTileService::class.java)
                    )
                }
            }
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        AppContainer.initialize(applicationContext)
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        AppContainer.initialize(applicationContext)
        val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        if (!hasPerm) {
            AppContainer.bridge.overlay.openOverlayPermissionSettings()
            updateTileState()
            return
        }
        val running = AppContainer.bridge.overlay.runtimeState.value.running
        if (running) {
            val stop = Intent(this, GameOverlayService::class.java).setAction(GameOverlayService.ACTION_STOP)
            runCatching { startService(stop) }
        } else {
            val start = Intent(this, GameOverlayService::class.java).setAction(GameOverlayService.ACTION_START)
            runCatching { ContextCompat.startForegroundService(this, start) }
        }
        qsTile?.apply {
            state = if (running) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = if (running) "点击开启" else "运行中"
            }
            updateTile()
        }
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val hasPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        val rt = AppContainer.bridge.overlay.runtimeState.value
        tile.label = "Flowstrap 叠加层"
        when {
            !hasPerm -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "需悬浮权限"
            }
            rt.running -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = if (rt.touchLocked) "已锁定穿透" else "运行中"
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = "已关闭"
            }
        }
        tile.updateTile()
    }
}

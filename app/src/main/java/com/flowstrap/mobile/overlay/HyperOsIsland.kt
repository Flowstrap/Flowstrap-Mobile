package com.flowstrap.mobile.overlay

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import com.flowstrap.mobile.R
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Attaches Xiaomi HyperOS Super Island (`miui.focus.param` / `miui.focus.actions` / `miui.focus.pics`)
 * and Android 16+ Promoted Live Update metadata to the overlay foreground notification so users can
 * unlock touch-through directly from the Super Island / status bar chip.
 */
internal object HyperOsIsland {
    internal const val EXTRA_FOCUS_PARAM = "miui.focus.param"
    internal const val EXTRA_FOCUS_ACTIONS = "miui.focus.actions"
    internal const val EXTRA_FOCUS_PICS = "miui.focus.pics"
    internal const val ACTION_KEY_UNLOCK = "miui.focus.action_unlock"
    internal const val ACTION_KEY_STOP = "miui.focus.action_stop"
    internal const val PIC_KEY_APP = "miui.focus.pic_app"

    internal fun buildFocusParamJson(
        touchLocked: Boolean,
        fpsLabel: String?,
        highlightHex: String = "#00AEC9"
    ): String {
        val statusShort = if (touchLocked) "已锁定" else (fpsLabel ?: "叠加层")
        val contentText = if (touchLocked) {
            "防误触穿透已开启 · 点击解除锁定"
        } else {
            "悬浮叠加层运行中 · 轻触游戏内胶囊展开面板"
        }
        val actionLabel = if (touchLocked) "解除穿透" else "防误触锁定"
        val accent = if (touchLocked) "#FFB74D" else highlightHex

        return buildJsonObject {
            putJsonObject("param_v2") {
                put("protocol", 1)
                put("business", "flowstrap_overlay")
                put("enableFloat", touchLocked)
                put("hideDeco", true)
                put("isShowNotification", true)
                put("islandFirstFloat", touchLocked)
                put("reopen", true)
                put("updatable", true)
                putJsonObject("baseInfo") {
                    put("type", 2)
                    put("title", "Flowstrap 叠加层")
                    put("content", contentText)
                    put("colorTitle", accent)
                }
                putJsonObject("hintInfo") {
                    put("type", 1)
                    put("title", actionLabel)
                    putJsonObject("actionInfo") {
                        put("action", ACTION_KEY_UNLOCK)
                    }
                }
                putJsonObject("param_island") {
                    put("islandProperty", 1)
                    put("highlightColor", accent)
                    put("islandTimeout", 0)
                    putJsonObject("bigIslandArea") {
                        putJsonObject("imageTextInfoLeft") {
                            put("type", 1)
                            putJsonObject("picInfo") {
                                put("type", 1)
                                put("pic", PIC_KEY_APP)
                            }
                        }
                        putJsonObject("imageTextInfoRight") {
                            put("type", 2)
                            putJsonObject("textInfo") {
                                put("title", statusShort)
                                put("showHighlightColor", true)
                            }
                        }
                    }
                    putJsonObject("smallIslandArea") {
                        putJsonObject("imageTextInfoLeft") {
                            put("type", 1)
                            putJsonObject("picInfo") {
                                put("type", 1)
                                put("pic", PIC_KEY_APP)
                            }
                        }
                    }
                }
            }
        }.toString()
    }

    fun applyToNotification(
        context: Context,
        builder: Notification.Builder,
        touchLocked: Boolean,
        fpsLabel: String?,
        toggleLockIntent: PendingIntent,
        stopIntent: PendingIntent,
        highlightHex: String = "#00AEC9"
    ) {
        val extras = Bundle()
        val appIcon = Icon.createWithResource(context, R.mipmap.ic_launcher)

        // Xiaomi HyperOS Super Island (Focus Notification v2 + param_island)
        extras.putString(EXTRA_FOCUS_PARAM, buildFocusParamJson(touchLocked, fpsLabel, highlightHex))

        val pics = Bundle().apply {
            putParcelable(PIC_KEY_APP, appIcon)
        }
        extras.putBundle(EXTRA_FOCUS_PICS, pics)

        val unlockAction = Notification.Action.Builder(
            appIcon,
            if (touchLocked) "解除穿透" else "防误触锁定",
            toggleLockIntent
        ).build()
        val stopAction = Notification.Action.Builder(
            appIcon,
            "关闭叠加层",
            stopIntent
        ).build()
        val actions = Bundle().apply {
            putParcelable(ACTION_KEY_UNLOCK, unlockAction)
            putParcelable(ACTION_KEY_STOP, stopAction)
        }
        extras.putBundle(EXTRA_FOCUS_ACTIONS, actions)

        // Android 16+ (API 36) standard Promoted Live Update support (bridged into Super Island on HyperOS 3/4)
        extras.putBoolean("android.requestPromotedOngoing", true)
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                builder.setShortCriticalText(if (touchLocked) "已锁定" else (fpsLabel ?: "HUD"))
            }
        }

        builder.addExtras(extras)
    }
}

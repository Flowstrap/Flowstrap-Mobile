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
import com.flowstrap.mobile.i18n.AppStrings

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
        highlightHex: String = "#00AEC9",
        hudHidden: Boolean = false
    ): String {
        val statusShort = when {
            hudHidden -> AppStrings.get(R.string.ovl_hyperosisland_5fce4f, "已隐藏")
            touchLocked -> AppStrings.get(R.string.ovl_hyperosisland_3cc7a5, "已锁定")
            else -> fpsLabel ?: AppStrings.get(R.string.ovl_hyperosisland_5dde36, "叠加层")
        }
        val contentText = when {
            hudHidden -> AppStrings.get(R.string.ovl_hyperosisland_039e02, "点击恢复")
            touchLocked -> AppStrings.get(R.string.ovl_hyperosisland_76f18e, "点击解除锁定")
            else -> AppStrings.get(R.string.ovl_hyperosisland_7a0101, "轻触展开面板")
        }
        val actionLabel = when {
            hudHidden -> AppStrings.get(R.string.ovl_gameservice_1152b5, "显示叠加层")
            touchLocked -> AppStrings.get(R.string.ovl_gameservice_60caa7, "解除穿透")
            else -> AppStrings.get(R.string.ovl_gameservice_cb8b6b, "防误触锁定")
        }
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
                    put("title", AppStrings.get(R.string.ovl_gameui_d57909, "Flowstrap 叠加层"))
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
        primaryActionLabel: String,
        primaryActionIntent: PendingIntent,
        stopIntent: PendingIntent,
        highlightHex: String = "#00AEC9",
        hudHidden: Boolean = false
    ) {
        val extras = Bundle()
        val appIcon = Icon.createWithResource(context, R.mipmap.ic_launcher)

        // Xiaomi HyperOS Super Island (Focus Notification v2 + param_island)
        extras.putString(EXTRA_FOCUS_PARAM, buildFocusParamJson(touchLocked, fpsLabel, highlightHex, hudHidden))

        val pics = Bundle().apply {
            putParcelable(PIC_KEY_APP, appIcon)
        }
        extras.putBundle(EXTRA_FOCUS_PICS, pics)

        val primaryAction = Notification.Action.Builder(
            appIcon,
            primaryActionLabel,
            primaryActionIntent
        ).build()
        val stopAction = Notification.Action.Builder(
            appIcon,
            AppStrings.get(R.string.ovl_gameservice_7155f1, "关闭叠加层"),
            stopIntent
        ).build()
        val actions = Bundle().apply {
            putParcelable(ACTION_KEY_UNLOCK, primaryAction)
            putParcelable(ACTION_KEY_STOP, stopAction)
        }
        extras.putBundle(EXTRA_FOCUS_ACTIONS, actions)

        // Android 16+ (API 36) standard Promoted Live Update support (bridged into Super Island on HyperOS 3/4)
        extras.putBoolean("android.requestPromotedOngoing", true)
        if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                val chipText = when {
                    hudHidden -> AppStrings.get(R.string.ovl_hyperosisland_5fce4f, "已隐藏")
                    touchLocked -> AppStrings.get(R.string.ovl_hyperosisland_3cc7a5, "已锁定")
                    else -> fpsLabel ?: "HUD"
                }
                builder.setShortCriticalText(chipText)
            }
        }

        builder.addExtras(extras)
    }

    internal const val ACTION_KEY_FRIEND_ACCEPT = "miui.focus.action_friend_accept"
    internal const val ACTION_KEY_FRIEND_DECLINE = "miui.focus.action_friend_decline"

    internal fun buildFriendRequestFocusParamJson(
        displayName: String,
        username: String,
        autoAccepted: Boolean,
        highlightHex: String = "#00AEC9"
    ): String {
        val title = if (autoAccepted) AppStrings.get(R.string.data_robloxfriendmonitor_25441c, "已自动同意好友") else AppStrings.get(R.string.data_robloxfriendmonitor_fc0d32, "新的好友请求")
        val shortChip = if (autoAccepted) AppStrings.get(R.string.data_friendrequestactionreceiver_fc55f8, "已同意") else AppStrings.get(R.string.ovl_hyperosisland_f3b5f7, "好友请求")
        val content = if (autoAccepted) {
            AppStrings.get(R.string.ovl_hyperosisland_349c2a, "$displayName (@$username) 已成为好友", displayName, username)
        } else {
            AppStrings.get(R.string.ovl_hyperosisland_ea88ab, "$displayName (@$username) 请求加为好友", displayName, username)
        }
        return buildJsonObject {
            putJsonObject("param_v2") {
                put("protocol", 1)
                put("business", "flowstrap_friend_request")
                put("enableFloat", true)
                put("hideDeco", true)
                put("isShowNotification", true)
                put("islandFirstFloat", true)
                put("reopen", true)
                put("updatable", false)
                putJsonObject("baseInfo") {
                    put("type", 2)
                    put("title", title)
                    put("content", content)
                    put("colorTitle", highlightHex)
                }
                if (!autoAccepted) {
                    putJsonObject("hintInfo") {
                        put("type", 1)
                        put("title", AppStrings.get(R.string.data_robloxfriendmonitor_d5f084, "同意"))
                        putJsonObject("actionInfo") {
                            put("action", ACTION_KEY_FRIEND_ACCEPT)
                        }
                    }
                }
                putJsonObject("param_island") {
                    put("islandProperty", 1)
                    put("highlightColor", highlightHex)
                    put("islandTimeout", 6)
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
                                put("title", shortChip)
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

    fun applyFriendRequestToNotification(
        context: Context,
        builder: Notification.Builder,
        displayName: String,
        username: String,
        autoAccepted: Boolean,
        acceptIntent: PendingIntent?,
        declineIntent: PendingIntent?,
        highlightHex: String = "#00AEC9"
    ) {
        val extras = Bundle()
        val appIcon = Icon.createWithResource(context, R.mipmap.ic_launcher)

        extras.putString(
            EXTRA_FOCUS_PARAM,
            buildFriendRequestFocusParamJson(displayName, username, autoAccepted, highlightHex)
        )
        extras.putBundle(EXTRA_FOCUS_PICS, Bundle().apply {
            putParcelable(PIC_KEY_APP, appIcon)
        })
        if (!autoAccepted && acceptIntent != null && declineIntent != null) {
            val actions = Bundle().apply {
                putParcelable(
                    ACTION_KEY_FRIEND_ACCEPT,
                    Notification.Action.Builder(appIcon, AppStrings.get(R.string.data_robloxfriendmonitor_d5f084, "同意"), acceptIntent).build()
                )
                putParcelable(
                    ACTION_KEY_FRIEND_DECLINE,
                    Notification.Action.Builder(appIcon, AppStrings.get(R.string.data_robloxfriendmonitor_03e210, "拒绝"), declineIntent).build()
                )
            }
            extras.putBundle(EXTRA_FOCUS_ACTIONS, actions)
        }
        builder.addExtras(extras)
    }
}

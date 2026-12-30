package com.flowstrap.mobile.data.real

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flowstrap.mobile.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Handles one-tap Accept / Decline actions directly from system notifications and HyperOS Super Island
 * without forcing the player to leave Roblox.
 */
class FriendRequestActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_ACCEPT_FRIEND = "com.flowstrap.mobile.friend.ACCEPT"
        const val ACTION_DECLINE_FRIEND = "com.flowstrap.mobile.friend.DECLINE"
        const val EXTRA_USER_ID = "user_id"
        const val EXTRA_DISPLAY_NAME = "display_name"
        const val EXTRA_USERNAME = "username"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val accept = when (action) {
            ACTION_ACCEPT_FRIEND -> true
            ACTION_DECLINE_FRIEND -> false
            else -> return
        }
        val userId = intent.getLongExtra(EXTRA_USER_ID, -1L)
        if (userId <= 0L) return
        val displayName = intent.getStringExtra(EXTRA_DISPLAY_NAME).orEmpty().ifBlank { AppStrings.get(R.string.data_friendrequestactionreceiver_92b6d3, "用户 #$userId", userId) }
        val username = intent.getStringExtra(EXTRA_USERNAME).orEmpty()
        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, FriendRequestNotifier.notificationIdForUser(userId))

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppContainer.initialize(appContext)
                val bridge = AppContainer.bridge
                val res = if (accept) {
                    bridge.friendMonitor.acceptRequest(userId)
                } else {
                    bridge.friendMonitor.declineRequest(userId)
                }
                val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                runCatching { nm.cancel(notifId) }

                if (bridge.overlay.runtimeState.value.running) {
                    val subtitle = if (username.isNotBlank()) "$displayName (@$username)" else displayName
                    bridge.overlay.postNotice(
                        title = if (res.success) {
                            if (accept) AppStrings.get(R.string.data_friendrequestactionreceiver_430c3d, "已同意好友请求") else AppStrings.get(R.string.data_friendrequestactionreceiver_8c123c, "已拒绝好友请求")
                        } else {
                            AppStrings.get(R.string.data_friendrequestactionreceiver_8b87ca, "好友操作失败")
                        },
                        subtitle = if (res.success) subtitle else res.message,
                        badge = if (res.success) (if (accept) AppStrings.get(R.string.data_friendrequestactionreceiver_fc55f8, "已同意") else AppStrings.get(R.string.data_friendrequestactionreceiver_4c7c52, "已拒绝")) else AppStrings.get(R.string.data_friendrequestactionreceiver_b859c7, "错误"),
                        isAlert = !res.success
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

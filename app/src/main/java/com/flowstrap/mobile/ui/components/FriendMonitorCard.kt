package com.flowstrap.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.domain.model.FriendMonitorConfig
import com.flowstrap.mobile.domain.model.FriendMonitorState
import com.flowstrap.mobile.domain.model.FriendRequestMode
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxFriendRequest
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private val POLL_INTERVAL_OPTIONS = listOf(10, 15, 30, 60)

/**
 * Compact home screen card shown when Friend Monitor is enabled or has pending requests.
 */
@Composable
fun FriendMonitorHomeCard(
    config: FriendMonitorConfig,
    state: FriendMonitorState,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    onRefreshNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pending = state.pendingRequests
    val highlight = pending.isNotEmpty()
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (highlight) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (highlight) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
        } else {
            null
        },
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenSettings),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (highlight) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PersonAdd,
                            contentDescription = null,
                            tint = if (highlight) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = AppStrings.get(R.string.cmp_friendmonitor_cfda5b, "好友请求监测"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        StatusPill(
                            text = when {
                                pending.isNotEmpty() -> AppStrings.get(R.string.cmp_friendmonitor_7f52fe, "${pending.size} 条待处理", pending.size)
                                state.active -> config.mode.label
                                else -> AppStrings.get(R.string.cmp_friendmonitor_b9004e, "未开启")
                            },
                            containerColor = if (highlight) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            contentColor = if (highlight) {
                                MaterialTheme.colorScheme.onSecondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = buildString {
                            state.accountName?.let { append("@$it ") }
                            if (state.autoAcceptedCount > 0) {
                                append(AppStrings.get(R.string.cmp_friendmonitor_8ce488, "已自动同意 ${state.autoAcceptedCount} 人", state.autoAcceptedCount))
                            } else if (state.lastError != null) {
                                append(state.lastError)
                            } else {
                                append(
                                    if (config.mode == FriendRequestMode.AUTO_ACCEPT) {
                                        AppStrings.get(R.string.cmp_friendmonitor_59f095, "新请求自动通过")
                                    } else {
                                        AppStrings.get(R.string.cmp_friendmonitor_8eaaf1, "新请求弹出通知")
                                    }
                                )
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefreshNow,
                    enabled = !state.checking
                ) {
                    if (state.checking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = AppStrings.get(R.string.cmp_friendmonitor_481491, "立即检查好友请求")
                        )
                    }
                }
            }

            if (pending.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pending.take(3).forEach { req ->
                        FriendRequestRow(
                            request = req,
                            onAccept = { onAcceptRequest(req.userId) },
                            onDecline = { onDeclineRequest(req.userId) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full Root-only Friend Request Monitor studio card embedded in EngineScreen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FriendMonitorStudioCard(
    privilegeMode: PrivilegeMode,
    config: FriendMonitorConfig,
    state: FriendMonitorState,
    onOpenHelperSetup: () -> Unit,
    onUpdateConfig: ((FriendMonitorConfig) -> FriendMonitorConfig) -> Unit,
    onRefreshNow: () -> Unit,
    onAcceptRequest: (Long) -> Unit,
    onDeclineRequest: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val isRoot = privilegeMode == PrivilegeMode.ROOT

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = AppStrings.get(R.string.cmp_friendmonitor_d6fac7, "实时好友监测"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        StatusPill(
                            text = when {
                                !isRoot -> AppStrings.get(R.string.cmp_friendmonitor_76ea22, "仅 Root")
                                state.checking -> AppStrings.get(R.string.cmp_friendmonitor_9908c9, "检查中")
                                state.active -> AppStrings.get(R.string.cmp_friendmonitor_f84014, "监测中")
                                else -> AppStrings.get(R.string.cmp_friendmonitor_f2afde, "已就绪")
                            },
                            containerColor = when {
                                !isRoot -> MaterialTheme.colorScheme.surfaceContainerHighest
                                state.active -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            },
                            contentColor = when {
                                !isRoot -> MaterialTheme.colorScheme.onSurfaceVariant
                                state.active -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                    Text(
                        text = AppStrings.get(R.string.cmp_friendmonitor_3b2b30, "仅内存读取，不存凭据"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = isRoot && config.enabled,
                    enabled = isRoot,
                    onCheckedChange = { enabled ->
                        onUpdateConfig { it.copy(enabled = enabled) }
                    }
                )
            }

            if (!isRoot) {
                PrivilegeBanner(
                    mode = privilegeMode,
                    title = AppStrings.get(R.string.cmp_friendmonitor_76ea22, "仅 Root"),
                    subtitle = AppStrings.get(R.string.cmp_friendmonitor_f50a6e, "需 Root"),
                    actionLabel = AppStrings.get(R.string.cmp_friendmonitor_038c50, "配置 Root"),
                    onAction = onOpenHelperSetup
                )
            } else {
                // Account + manual refresh bar
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = when {
                                    state.accountDisplayName != null && state.accountName != null ->
                                        "${state.accountDisplayName} (@${state.accountName})"
                                    config.enabled -> AppStrings.get(R.string.cmp_friendmonitor_cb878d, "正在识别当前账号")
                                    else -> AppStrings.get(R.string.cmp_friendmonitor_d95705, "开启或点击检查以识别账号")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    state.lastCheckedLabel?.let { append(AppStrings.get(R.string.cmp_friendmonitor_9009e7, "上次检查 $it", it)) }
                                        ?: append(AppStrings.get(R.string.data_robloxupdates_039989, "尚未检查"))
                                    if (state.autoAcceptedCount > 0) {
                                        append(AppStrings.get(R.string.cmp_friendmonitor_8f905e, "，已自动同意 ${state.autoAcceptedCount} 人", state.autoAcceptedCount))
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onRefreshNow,
                            enabled = !state.checking,
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            if (state.checking) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(AppStrings.get(R.string.cmp_friendmonitor_72523c, "立即检查"))
                            }
                        }
                    }
                }

                if (!state.lastError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Handling mode selector: Manual vs Auto-accept
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = AppStrings.get(R.string.cmp_friendmonitor_8085eb, "处理方式"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        FriendRequestMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = config.mode == mode,
                                onClick = { onUpdateConfig { it.copy(mode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = FriendRequestMode.entries.size
                                ),
                                label = {
                                    Text(
                                        text = mode.label,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        text = if (config.mode == FriendRequestMode.AUTO_ACCEPT) {
                            AppStrings.get(R.string.cmp_friendmonitor_4c5068, "自动通过新请求")
                        } else {
                            AppStrings.get(R.string.cmp_friendmonitor_3904be, "新请求弹通知")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Poll interval chips
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = AppStrings.get(R.string.cmp_friendmonitor_68f162, "监测频率"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        POLL_INTERVAL_OPTIONS.forEach { sec ->
                            FilterChip(
                                selected = config.pollIntervalSeconds == sec,
                                onClick = { onUpdateConfig { it.copy(pollIntervalSeconds = sec) } },
                                label = { Text(AppStrings.get(R.string.cmp_friendmonitor_1d2382, "每 $sec 秒", sec)) }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Overlay Dynamic Island notice switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onUpdateConfig { it.copy(notifyInOverlay = !it.notifyInOverlay) }
                        }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.get(R.string.cmp_friendmonitor_c00b4a, "灵动岛同步提醒"),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = AppStrings.get(R.string.cmp_friendmonitor_05bb32, "顶部弹出提醒"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.notifyInOverlay,
                        onCheckedChange = { checked ->
                            onUpdateConfig { it.copy(notifyInOverlay = checked) }
                        }
                    )
                }

                // Pending Requests List
                if (state.pendingRequests.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = AppStrings.get(R.string.ovl_gameui_ac3abc, "待处理好友请求 (${state.pendingRequests.size})", state.pendingRequests.size),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        state.pendingRequests.forEach { req ->
                            FriendRequestRow(
                                request = req,
                                onAccept = { onAcceptRequest(req.userId) },
                                onDecline = { onDeclineRequest(req.userId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendRequestRow(
    request: RobloxFriendRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = request.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append("@${request.username}")
                        if (request.originSource.isNotBlank()) {
                            append(" (${request.originSource})")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onAccept,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(AppStrings.get(R.string.data_robloxfriendmonitor_d5f084, "同意"))
            }
            OutlinedButton(
                onClick = onDecline,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = AppStrings.get(R.string.data_robloxfriendmonitor_03e210, "拒绝"),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

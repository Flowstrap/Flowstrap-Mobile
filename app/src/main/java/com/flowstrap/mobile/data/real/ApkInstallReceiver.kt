package com.flowstrap.mobile.data.real

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Receives `PackageInstaller.Session` commit callbacks for repacked single/split APK installs.
 */
class ApkInstallReceiver : BroadcastReceiver() {

    data class InstallEvent(
        val sessionId: Int,
        val targetPackage: String?,
        val status: Int,
        val message: String
    )

    companion object {
        const val ACTION_INSTALL_COMMIT = "com.flowstrap.mobile.ACTION_REPACK_INSTALL_COMMIT"
        const val EXTRA_TARGET_PKG = "target_pkg"
        val events = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 8)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_COMMIT) return
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val targetPkg = intent.getStringExtra(EXTRA_TARGET_PKG)
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }.onFailure {
                        events.tryEmit(
                            InstallEvent(sessionId, targetPkg, PackageInstaller.STATUS_FAILURE, AppStrings.get(R.string.data_apkinstallreceiver_29ca6d, "无法拉起系统安装界面"))
                        )
                    }
                } else {
                    events.tryEmit(
                        InstallEvent(sessionId, targetPkg, PackageInstaller.STATUS_FAILURE, AppStrings.get(R.string.data_apkinstallreceiver_cde636, "系统未返回安装确认入口"))
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                events.tryEmit(InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_055c68, "安装成功")))
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                events.tryEmit(InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_08fc62, "已取消安装")))
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                events.tryEmit(
                    InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_35f6e9, "签名冲突：请先卸载当前不同签名的 Roblox"))
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                events.tryEmit(InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_d477bb, "存储空间不足，无法完成安装")))
            }
            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                events.tryEmit(
                    InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_276a95, "安装被系统或 Play Protect 拦截"))
                )
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                events.tryEmit(
                    InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_ae5b80, "安装包与当前系统或架构不兼容"))
                )
            }
            PackageInstaller.STATUS_FAILURE_INVALID -> {
                events.tryEmit(
                    InstallEvent(sessionId, targetPkg, status, AppStrings.get(R.string.data_apkinstallreceiver_73b0fe, "安装包校验无效（${rawMsg.ifBlank { AppStrings.get(R.string.fallback_retry, "请重试") }}）", rawMsg.ifBlank { AppStrings.get(R.string.fallback_retry, "请重试") }))
                )
            }
            else -> {
                events.tryEmit(
                    InstallEvent(sessionId, targetPkg, status, rawMsg.ifBlank { AppStrings.get(R.string.data_apkinstallreceiver_b7129d, "安装失败（状态码 $status）", status) })
                )
            }
        }
    }
}

package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.bridge.*
import com.flowstrap.mobile.overlay.AndroidOverlay
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class RealFlowstrapBridge(context: Context) : FlowstrapMobileBridge {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = Preferences(app)
    private val journal = LaunchJournal()
    private val files = Documents(app)
    private val privileges = AndroidHelper(app, journal, scope)
    private val overlayImpl = AndroidOverlay(app, prefs, privileges, journal)
    private val targetsImpl = AndroidTargets(app, prefs, journal, overlayImpl, privileges, scope)
    private val modsImpl = AndroidMods(app, prefs, files, privileges, journal, scope)
    override val robloxTarget: RobloxTargetBridge = targetsImpl
    override val helper: HelperBridge = privileges
    override val flags: FlagRepository = AndroidFlags(app, prefs, privileges, journal)
    override val mods: ModRepository = modsImpl
    override val diagnostics: FpsDiagnosticsBridge = AndroidFpsDiagnostics(app, prefs, privileges, modsImpl, journal, scope)
    override val overlay: OverlayBridge = overlayImpl
    override val friendMonitor: FriendMonitorBridge = AndroidFriendMonitor(app, prefs, privileges, overlayImpl, journal, scope)
    override val updates: AppUpdateBridge = AndroidUpdates(app, prefs, scope)
    override val robloxUpdates: RobloxUpdateBridge = AndroidRobloxUpdates(app, targetsImpl, scope)
    override val theme: ThemePreferencesStore = prefs
    override val backup: ConfigBackupBridge = prefs
    override val documents: DocumentBridge = files

    init {
        scope.launch {
            val modeFlow = privileges.status.map { it.mode }.distinctUntilChanged()
            val configFlow = prefs.observe { Triple(it.target, it.engine.fpsCap, it.engine.unlockAndroid60HzCap) }
            combine(modeFlow, configFlow) { mode, (target, _, _) -> mode to target }
                .collect { (mode, target) ->
                    if (mode != com.flowstrap.mobile.domain.model.PrivilegeMode.NONE) {
                        targetsImpl.syncHyperOsRefreshGuard(target)
                    }
                }
        }
        scope.launch {
            privileges.status
                .map { it.canPatchAppData }
                .distinctUntilChanged()
                .collect { canRead ->
                    if (canRead) {
                        runCatching { targetsImpl.syncRecentFromLogs() }
                    }
                }
        }
        scope.launch {
            ApkInstallReceiver.events.collect { event ->
                if (event.status == android.content.pm.PackageInstaller.STATUS_SUCCESS) {
                    runCatching { targetsImpl.refreshInstalledApps() }
                    val installedTarget = com.flowstrap.mobile.domain.model.RobloxTarget.entries
                        .firstOrNull { it.packageName == event.targetPackage }
                    if (installedTarget != null && installedTarget.isCoexist) {
                        runCatching { targetsImpl.selectTarget(installedTarget) }
                    }
                }
            }
        }
    }
}

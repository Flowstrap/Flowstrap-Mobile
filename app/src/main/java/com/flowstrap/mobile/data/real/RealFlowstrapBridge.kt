package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.bridge.*
import com.flowstrap.mobile.overlay.AndroidOverlay
import kotlinx.coroutines.*

class RealFlowstrapBridge(context: Context) : FlowstrapMobileBridge {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = Preferences(app)
    private val journal = LaunchJournal()
    private val files = Documents(app)
    private val privileges = AndroidHelper(app, journal, scope)
    private val overlayImpl = AndroidOverlay(app, prefs, journal)
    override val robloxTarget: RobloxTargetBridge = AndroidTargets(app, prefs, journal, overlayImpl, privileges, scope)
    override val helper: HelperBridge = privileges
    override val flags: FlagRepository = AndroidFlags(app, prefs, privileges, journal)
    override val mods: ModRepository = AndroidMods(app, prefs, files, privileges, journal, scope)
    override val overlay: OverlayBridge = overlayImpl
    override val friendMonitor: FriendMonitorBridge = AndroidFriendMonitor(app, prefs, privileges, overlayImpl, journal, scope)
    override val updates: AppUpdateBridge = AndroidUpdates(app, prefs, scope)
    override val theme: ThemePreferencesStore = prefs
    override val backup: ConfigBackupBridge = prefs
    override val documents: DocumentBridge = files
}

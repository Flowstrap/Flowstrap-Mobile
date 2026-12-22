package com.flowstrap.mobile.data.real

import android.content.Context
import com.flowstrap.mobile.domain.bridge.*
import kotlinx.coroutines.*

class RealFlowstrapBridge(context: Context) : FlowstrapMobileBridge {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs = Preferences(app)
    private val journal = LaunchJournal()
    private val files = Documents(app)
    private val privileges = AndroidHelper(app, journal, scope)
    override val robloxTarget: RobloxTargetBridge = AndroidTargets(app, prefs, journal)
    override val helper: HelperBridge = privileges
    override val flags: FlagRepository = AndroidFlags(app, prefs, privileges, journal)
    override val mods: ModRepository = AndroidMods(app, prefs, files, privileges, journal, scope)
    override val updates: AppUpdateBridge = AndroidUpdates(app, prefs, scope)
    override val theme: ThemePreferencesStore = prefs
    override val backup: ConfigBackupBridge = prefs
    override val documents: DocumentBridge = files
}

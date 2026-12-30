package com.flowstrap.mobile.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.flowstrap.mobile.MainActivity
import com.flowstrap.mobile.R
import com.flowstrap.mobile.di.AppContainer
import com.flowstrap.mobile.domain.model.OverlayConfig
import com.flowstrap.mobile.domain.model.OverlayNotice
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.ui.theme.FlowstrapTheme
import com.flowstrap.mobile.ui.theme.TimePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.flowstrap.mobile.i18n.AppLocales
import com.flowstrap.mobile.i18n.AppStrings

/**
 * Foreground Service hosting the floating M3E Game HUD Pill, pure top-down Dynamic Island notices,
 * and expandable Game Control Panel over Roblox.
 */
class GameOverlayService : Service() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrapContext(newBase))
    }

    companion object {
        const val ACTION_START = "com.flowstrap.mobile.overlay.START"
        const val ACTION_STOP = "com.flowstrap.mobile.overlay.STOP"
        const val ACTION_SYNC = "com.flowstrap.mobile.overlay.SYNC"
        const val ACTION_TOGGLE_LOCK = "com.flowstrap.mobile.overlay.TOGGLE_LOCK"
        const val ACTION_TOGGLE_HIDE = "com.flowstrap.mobile.overlay.TOGGLE_HIDE"
        private const val CHANNEL_ID = "flowstrap_overlay_live_v2"
        private const val NOTIFICATION_ID = 4102
        private const val REOPEN_NOTIFICATION_ID = 4103

        fun syncConfig(context: Context) {
            val intent = Intent(context, GameOverlayService::class.java).setAction(ACTION_SYNC)
            runCatching { context.startService(intent) }
        }
    }

    private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val store = ViewModelStore()
        private val savedState = SavedStateRegistryController.create(this)

        init {
            savedState.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        override val lifecycle: Lifecycle get() = registry
        override val viewModelStore: ViewModelStore get() = store
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

        fun destroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            store.clear()
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var audioManager: AudioManager
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private var hudHost: FrameLayout? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var isDraggingHud = false
    private var lastMeasuredW = 0
    private var lastMeasuredH = 0

    private var islandView: ComposeView? = null
    private var islandDismissJob: Job? = null
    private val islandNoticeState = mutableStateOf<OverlayNotice?>(null)
    private val islandVisibleState = mutableStateOf(false)
    private var lastNoticeId: Long = -1L

    private var drawerView: ComposeView? = null

    private val clockState = mutableStateOf(currentClockLabel())
    private val volumePercentState = mutableIntStateOf(50)
    private val mutedState = mutableStateOf(false)
    private var preMuteVolume: Int = 5
    private var lastAppliedAnchor: Pair<Int, Int>? = null
    private var wasRobloxForeground = false
    private var hudPausedHidden = false
    private var matchSessionStartMs: Long = 0L

    @Volatile private var activeGameServerIp: String? = null
    @Volatile private var activeGameServerLabel: String? = null
    @Volatile private var freshLogPingMs: Int? = null
    @Volatile private var freshLogPingAtMs: Long = 0L
    private var lastRealFpsValue: Int? = null
    private var lastRealFpsAtMs: Long = 0L
    private var prevLayerFrame: LayerFrameCounter? = null
    private var prevLayerFrameMonoNs: Long = 0L

    private fun overlayBridge(): AndroidOverlay? = AppContainer.bridge.overlay as? AndroidOverlay

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppContainer.initialize(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureNotificationChannel()
        cancelReopenNotification()
        startForegroundCompat()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            overlayBridge()?.markServiceRunning(false)
            OverlayQuickTileService.requestRefresh(this)
            stopSelf()
            return
        }

        lifecycleOwner = OverlayLifecycleOwner()
        refreshAudioState()
        attachHudWindow()
        overlayBridge()?.markServiceRunning(true)
        OverlayQuickTileService.requestRefresh(this)
        observeConfigChanges()
        observeNotices()
        startTelemetryLoops()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                hudPausedHidden = false
                cancelReopenNotification()
                updateHudVisibility()
                updateNotification(AppContainer.bridge.overlay.config.value.touchThroughLocked)
            }
            ACTION_STOP -> {
                postReopenNotification()
                scope.launch { overlayBridge()?.stopOverlay() }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_HIDE -> {
                hudPausedHidden = !hudPausedHidden
                val locked = AppContainer.bridge.overlay.config.value.touchThroughLocked
                updateHudVisibility()
                updateNotification(locked)
                if (!hudPausedHidden) {
                    overlayBridge()?.postNotice(
                        title = AppStrings.get(R.string.ovl_gameservice_070c9a, "叠加层已恢复显示"),
                        subtitle = AppStrings.get(R.string.ovl_gameservice_0f375f, "轻触胶囊可展开游戏控制面板"),
                        badge = "HUD"
                    )
                }
            }
            ACTION_TOGGLE_LOCK -> {
                val bridge = overlayBridge()
                if (bridge != null) {
                    scope.launch {
                        bridge.setTouchLocked(!bridge.config.value.touchThroughLocked)
                        applyWindowConfig(bridge.config.value)
                        updateNotification(bridge.config.value.touchThroughLocked)
                        OverlayQuickTileService.requestRefresh(this@GameOverlayService)
                    }
                }
            }
            ACTION_SYNC -> {
                val cfg = AppContainer.bridge.overlay.config.value
                applyWindowConfig(cfg)
                updateHudVisibility()
                updateNotification(cfg.touchThroughLocked)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        islandDismissJob?.cancel()
        detachDrawer()
        detachIslandWindow()
        hudHost?.let { runCatching { windowManager.removeView(it) } }
        hudHost = null
        lifecycleOwner?.destroy()
        lifecycleOwner = null
        scope.cancel()
        overlayBridge()?.markServiceRunning(false)
        OverlayQuickTileService.requestRefresh(this)
        super.onDestroy()
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun attachLifecycle(view: View) {
        val owner = lifecycleOwner ?: return
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeViewModelStoreOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
    }

    private fun statusBarHeightPx(): Int {
        val metrics = resources.displayMetrics
        return resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it > 0 }?.let { resources.getDimensionPixelSize(it) } ?: (28 * metrics.density).roundToInt()
    }

    private fun computePositionPx(anchorXPercent: Int, anchorYPercent: Int, viewW: Int, viewH: Int): Pair<Int, Int> {
        val metrics = resources.displayMetrics
        val marginX = (12 * metrics.density).roundToInt()
        val topMargin = statusBarHeightPx() + (6 * metrics.density).roundToInt()
        val bottomMargin = (20 * metrics.density).roundToInt()
        val estW = if (viewW > 0) viewW else (190 * metrics.density).roundToInt()
        val estH = if (viewH > 0) viewH else (30 * metrics.density).roundToInt()

        val x = when {
            anchorXPercent == 50 -> ((metrics.widthPixels - estW) / 2).coerceAtLeast(0)
            else -> {
                val usableW = (metrics.widthPixels - estW - marginX * 2).coerceAtLeast(0)
                marginX + (usableW * anchorXPercent.coerceIn(0, 100) / 100f).roundToInt()
            }
        }
        val usableH = (metrics.heightPixels - estH - topMargin - bottomMargin).coerceAtLeast(0)
        val y = topMargin + (usableH * anchorYPercent.coerceIn(0, 100) / 100f).roundToInt()
        return x to y
    }

    private fun hudWindowFlags(touchLocked: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        if (touchLocked) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun shouldShowHud(): Boolean {
        if (hudPausedHidden && drawerView == null) return false
        val bridge = AppContainer.bridge
        val cfg = bridge.overlay.config.value
        val rt = bridge.overlay.runtimeState.value
        val hasPrivilegedHelper = bridge.helper.status.value.mode != PrivilegeMode.NONE
        // Yield cleanly to Dynamic Island whenever the HUD pill is positioned in the top-center zone.
        val islandCollision = islandView != null && cfg.anchorYPercent <= 25 && cfg.anchorXPercent in 20..80
        if (islandCollision) return false
        if (drawerView != null) return true
        if (cfg.onlyShowInRoblox && hasPrivilegedHelper) {
            return rt.robloxForeground
        }
        return true
    }

    private fun updateHudVisibility() {
        val host = hudHost ?: return
        val desired = if (shouldShowHud()) View.VISIBLE else View.GONE
        val changed = host.visibility != desired
        if (changed) {
            host.visibility = desired
        }
        if (desired == View.VISIBLE) {
            val lp = hudParams ?: return
            val cfg = AppContainer.bridge.overlay.config.value
            val targetFlags = hudWindowFlags(cfg.touchThroughLocked)
            if (changed || lp.flags != targetFlags) {
                lp.flags = targetFlags
                if (host.width > 0 && host.height > 0) {
                    val (nx, ny) = computePositionPx(cfg.anchorXPercent, cfg.anchorYPercent, host.width, host.height)
                    lp.x = nx
                    lp.y = ny
                }
                runCatching { windowManager.updateViewLayout(host, lp) }
            }
        }
    }

    private fun alignHudToCurrentAnchor(view: View) {
        if (isDraggingHud || view.width <= 0 || view.height <= 0) return
        val lp = hudParams ?: return
        val cfg = AppContainer.bridge.overlay.config.value
        val (nx, ny) = computePositionPx(cfg.anchorXPercent, cfg.anchorYPercent, view.width, view.height)
        if (lp.x != nx || lp.y != ny) {
            lp.x = nx
            lp.y = ny
            runCatching { windowManager.updateViewLayout(view, lp) }
        }
    }

    private fun attachHudWindow() {
        val bridge = AppContainer.bridge
        val cfg = bridge.overlay.config.value
        val (initX, initY) = computePositionPx(cfg.anchorXPercent, cfg.anchorYPercent, 0, 0)
        lastAppliedAnchor = cfg.anchorXPercent to cfg.anchorYPercent
        lastMeasuredW = 0
        lastMeasuredH = 0

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            hudWindowFlags(cfg.touchThroughLocked),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initX
            y = initY
            windowAnimations = 0
        }
        hudParams = params

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        var startRawX = 0f
        var startRawY = 0f
        var startWinX = 0
        var startWinY = 0

        val host = object : FrameLayout(this) {
            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

            override fun onTouchEvent(event: MotionEvent): Boolean {
                val lp = hudParams ?: return false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startRawX = event.rawX
                        startRawY = event.rawY
                        startWinX = lp.x
                        startWinY = lp.y
                        isDraggingHud = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - startRawX
                        val dy = event.rawY - startRawY
                        if (!isDraggingHud && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                            isDraggingHud = true
                        }
                        if (isDraggingHud) {
                            val metrics = resources.displayMetrics
                            val maxX = (metrics.widthPixels - width).coerceAtLeast(0)
                            val maxY = (metrics.heightPixels - height).coerceAtLeast(0)
                            lp.x = (startWinX + dx.roundToInt()).coerceIn(0, maxX)
                            lp.y = (startWinY + dy.roundToInt()).coerceIn(0, maxY)
                            runCatching { windowManager.updateViewLayout(this, lp) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        val wasDragging = isDraggingHud
                        isDraggingHud = false
                        if (wasDragging) {
                            persistDraggedPosition(lp.x, lp.y, width, height)
                        } else {
                            toggleDrawer()
                        }
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        isDraggingHud = false
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        // Continuously keep pixel-perfect centering/anchoring whenever metric text changes pill width!
        host.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.width > 0 && v.height > 0 && (v.width != lastMeasuredW || v.height != lastMeasuredH)) {
                lastMeasuredW = v.width
                lastMeasuredH = v.height
                alignHudToCurrentAnchor(v)
            }
        }

        val compose = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeConfig by bridge.theme.themeConfig.collectAsState()
                val overlayConfig by bridge.overlay.config.collectAsState()
                val runtime by bridge.overlay.runtimeState.collectAsState()
                val friendState by bridge.friendMonitor.state.collectAsState()
                val timeSeed = TimePalette.chooseColor(TimePalette.currentPeriod()).hex
                FlowstrapHudDarkTheme(themeConfig = themeConfig, timeSeedHex = timeSeed) {
                    OverlayHudPill(
                        config = overlayConfig,
                        runtime = runtime,
                        clockText = clockState.value,
                        pendingFriendCount = if (friendState.active) friendState.pendingRequests.size else 0
                    )
                }
            }
        }

        host.addView(compose)
        val hasPrivilegedHelper = bridge.helper.status.value.mode != PrivilegeMode.NONE
        if (cfg.onlyShowInRoblox && hasPrivilegedHelper) {
            host.visibility = View.GONE
        }
        attachLifecycle(host)
        hudHost = host
        runCatching { windowManager.addView(host, params) }
    }

    private fun persistDraggedPosition(pxX: Int, pxY: Int, viewW: Int, viewH: Int) {
        val metrics = resources.displayMetrics
        val marginX = (12 * metrics.density).roundToInt()
        val topMargin = statusBarHeightPx() + (6 * metrics.density).roundToInt()
        val bottomMargin = (20 * metrics.density).roundToInt()
        val usableW = (metrics.widthPixels - viewW - marginX * 2).coerceAtLeast(1)
        val usableH = (metrics.heightPixels - viewH - topMargin - bottomMargin).coerceAtLeast(1)
        val rawPctX = (((pxX - marginX).toFloat() / usableW) * 100f).roundToInt().coerceIn(0, 100)
        // Gently snap to exact horizontal center (50%) when released within +-4% of center.
        val pctX = if (abs(rawPctX - 50) <= 4) 50 else rawPctX
        val pctY = (((pxY - topMargin).toFloat() / usableH) * 100f).roundToInt().coerceIn(0, 100)
        lastAppliedAnchor = pctX to pctY
        scope.launch {
            val cur = AppContainer.bridge.overlay.config.value
            if (cur.anchorXPercent != pctX || cur.anchorYPercent != pctY) {
                AppContainer.bridge.overlay.updateConfig(cur.copy(anchorXPercent = pctX, anchorYPercent = pctY))
            }
        }
    }

    private fun applyWindowConfig(cfg: OverlayConfig) {
        val host = hudHost ?: return
        val lp = hudParams ?: return
        lp.flags = hudWindowFlags(cfg.touchThroughLocked)
        val anchor = cfg.anchorXPercent to cfg.anchorYPercent
        if (lastAppliedAnchor != anchor || (host.width > 0 && host.height > 0)) {
            val (nx, ny) = computePositionPx(cfg.anchorXPercent, cfg.anchorYPercent, host.width, host.height)
            lp.x = nx
            lp.y = ny
            lastAppliedAnchor = anchor
        }
        runCatching { windowManager.updateViewLayout(host, lp) }
        updateHudVisibility()
    }

    /**
     * Mounts a full-width, zero-system-animation top strip so Dynamic Island ALWAYS drops
     * straight down from top-center and retracts straight up (never sliding from the left edge).
     */
    private fun showIslandWindow(notice: OverlayNotice) {
        islandDismissJob?.cancel()
        val bridge = AppContainer.bridge
        islandNoticeState.value = notice
        if (islandView == null) {
            islandVisibleState.value = false
            val metrics = resources.displayMetrics
            val stripHeightPx = statusBarHeightPx() + (92 * metrics.density).roundToInt()
            val topInsetPx = statusBarHeightPx() + (6 * metrics.density).roundToInt()
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                stripHeightPx,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = 0
                windowAnimations = 0
            }

            val view = ComposeView(this).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setContent {
                    val themeConfig by bridge.theme.themeConfig.collectAsState()
                    val timeSeed = TimePalette.chooseColor(TimePalette.currentPeriod()).hex
                    val topPadDp = with(LocalDensity.current) { topInsetPx.toDp() }
                    FlowstrapHudDarkTheme(themeConfig = themeConfig, timeSeedHex = timeSeed) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = topPadDp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            DynamicIslandBanner(
                                notice = islandNoticeState.value,
                                visible = islandVisibleState.value
                            )
                        }
                    }
                }
            }
            attachLifecycle(view)
            islandView = view
            runCatching { windowManager.addView(view, params) }
        }
        updateHudVisibility()

        val id = notice.id
        islandDismissJob = scope.launch {
            // Let frame 0 compose invisible so the top-down spring drop always plays cleanly!
            delay(16L)
            islandVisibleState.value = true
            delay(2350L)
            islandVisibleState.value = false
            delay(260L)
            overlayBridge()?.clearNotice(id)
            if (AppContainer.bridge.overlay.runtimeState.value.activeNotice == null) {
                detachIslandWindow()
                updateHudVisibility()
            }
        }
    }

    private fun detachIslandWindow() {
        islandVisibleState.value = false
        islandNoticeState.value = null
        islandView?.let { runCatching { windowManager.removeView(it) } }
        islandView = null
    }

    private fun observeConfigChanges() {
        val bridge = AppContainer.bridge
        scope.launch {
            bridge.overlay.config.collect { cfg ->
                applyWindowConfig(cfg)
                updateNotification(cfg.touchThroughLocked)
            }
        }
    }

    private fun observeNotices() {
        val overlay = overlayBridge() ?: return
        scope.launch {
            overlay.runtimeState.collect { st ->
                val notice = st.activeNotice
                if (notice != null && notice.id != lastNoticeId) {
                    lastNoticeId = notice.id
                    showIslandWindow(notice)
                }
            }
        }
    }

    private fun toggleDrawer() {
        if (drawerView != null) {
            detachDrawer()
            return
        }
        refreshAudioState()
        val bridge = AppContainer.bridge
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            windowAnimations = 0
        }
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeConfig by bridge.theme.themeConfig.collectAsState()
                val target by bridge.robloxTarget.selectedTarget.collectAsState()
                val engine by bridge.flags.engineConfig.collectAsState()
                val profiles by bridge.flags.profiles.collectAsState()
                val activeProfileId by bridge.flags.activeProfileId.collectAsState()
                val overlayConfig by bridge.overlay.config.collectAsState()
                val runtime by bridge.overlay.runtimeState.collectAsState()
                val helperStatus by bridge.helper.status.collectAsState()
                val friendState by bridge.friendMonitor.state.collectAsState()
                val activeCount = profiles.firstOrNull { it.id == activeProfileId }?.flags?.size ?: 0
                val timeSeed = TimePalette.chooseColor(TimePalette.currentPeriod()).hex

                FlowstrapTheme(themeConfig = themeConfig, timeSeedHex = timeSeed) {
                    OverlayControlPanel(
                        target = target,
                        engine = engine,
                        activeFlagsCount = activeCount,
                        config = overlayConfig,
                        runtime = runtime,
                        volumePercent = volumePercentState.intValue,
                        muted = mutedState.value,
                        hasRoot = helperStatus.mode == PrivilegeMode.ROOT,
                        pendingFriendRequests = if (friendState.active) friendState.pendingRequests else emptyList(),
                        onAcceptFriend = { uid ->
                            scope.launch {
                                val res = bridge.friendMonitor.acceptRequest(uid)
                                bridge.overlay.postNotice(
                                    title = if (res.success) AppStrings.get(R.string.data_friendrequestactionreceiver_430c3d, "已同意好友请求") else AppStrings.get(R.string.ovl_gameservice_09e424, "操作失败"),
                                    subtitle = res.message,
                                    badge = if (res.success) AppStrings.get(R.string.data_friendrequestactionreceiver_fc55f8, "已同意") else AppStrings.get(R.string.data_friendrequestactionreceiver_b859c7, "错误"),
                                    isAlert = !res.success
                                )
                            }
                        },
                        onDeclineFriend = { uid ->
                            scope.launch {
                                val res = bridge.friendMonitor.declineRequest(uid)
                                bridge.overlay.postNotice(
                                    title = if (res.success) AppStrings.get(R.string.data_friendrequestactionreceiver_8c123c, "已拒绝好友请求") else AppStrings.get(R.string.ovl_gameservice_09e424, "操作失败"),
                                    subtitle = res.message,
                                    badge = if (res.success) AppStrings.get(R.string.data_friendrequestactionreceiver_4c7c52, "已拒绝") else AppStrings.get(R.string.data_friendrequestactionreceiver_b859c7, "错误"),
                                    isAlert = !res.success
                                )
                            }
                        },
                        onDismiss = { detachDrawer() },
                        onVolumeChange = { pct -> setMediaVolumePercent(pct) },
                        onToggleMute = { toggleMute() },
                        onScreenshot = {
                            detachDrawer()
                            scope.launch {
                                delay(220)
                                val helper = bridge.helper as? com.flowstrap.mobile.data.real.AndroidHelper
                                val res = OverlayTelemetry.captureScreenshot(this@GameOverlayService, helper)
                                bridge.overlay.postNotice(
                                    title = if (res.success) AppStrings.get(R.string.ovl_gameservice_592b05, "截图已保存") else AppStrings.get(R.string.ovl_gameservice_448536, "无法截图"),
                                    subtitle = res.message,
                                    badge = if (res.success) "PNG" else AppStrings.get(R.string.ovl_gameservice_ab3656, "提示"),
                                    isAlert = !res.success
                                )
                            }
                        },
                        onToggleTouchLock = {
                            detachDrawer()
                            scope.launch {
                                val next = !overlayConfig.touchThroughLocked
                                bridge.overlay.setTouchLocked(next)
                                applyWindowConfig(bridge.overlay.config.value)
                                updateNotification(next)
                            }
                        },
                        onLaunchRoblox = {
                            detachDrawer()
                            scope.launch { bridge.robloxTarget.launchRoblox(null) }
                        },
                        onOpenFlowstrap = {
                            detachDrawer()
                            val open = Intent(this@GameOverlayService, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            startActivity(open)
                        },
                        onUpdateConfig = { next ->
                            scope.launch {
                                bridge.overlay.updateConfig(next)
                                applyWindowConfig(next)
                            }
                        },
                        onHideTemporarily = {
                            detachDrawer()
                            hudPausedHidden = true
                            updateHudVisibility()
                            updateNotification(overlayConfig.touchThroughLocked)
                            bridge.overlay.postNotice(
                                title = AppStrings.get(R.string.ovl_gameservice_f59b74, "已暂时隐藏"),
                                subtitle = AppStrings.get(R.string.ovl_gameservice_2f0c10, "在通知栏或超级岛点「显示叠加层」恢复"),
                                badge = AppStrings.get(R.string.ovl_gameservice_bb0e7e, "隐藏")
                            )
                        },
                        onStopOverlay = {
                            detachDrawer()
                            postReopenNotification()
                            scope.launch { bridge.overlay.stopOverlay() }
                            stopSelf()
                        }
                    )
                }
            }
        }
        attachLifecycle(view)
        drawerView = view
        runCatching { windowManager.addView(view, params) }
        updateHudVisibility()
    }

    private fun detachDrawer() {
        drawerView?.let { runCatching { windowManager.removeView(it) } }
        drawerView = null
        updateHudVisibility()
    }

    private fun refreshAudioState() {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        volumePercentState.intValue = ((cur * 100f) / max).roundToInt().coerceIn(0, 100)
        mutedState.value = cur == 0
    }

    private fun setMediaVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((clamped * max) / 100f).roundToInt().coerceIn(0, max)
        runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        if (target > 0) preMuteVolume = target
        volumePercentState.intValue = clamped
        mutedState.value = target == 0
    }

    private fun toggleMute() {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (cur > 0) {
            preMuteVolume = cur
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0) }
            volumePercentState.intValue = 0
            mutedState.value = true
        } else {
            val restore = preMuteVolume.coerceIn(1, max)
            runCatching { audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0) }
            volumePercentState.intValue = ((restore * 100f) / max).roundToInt()
            mutedState.value = false
        }
    }

    private fun startTelemetryLoops() {
        val bridge = AppContainer.bridge
        val overlay = overlayBridge() ?: return

        // Fast 900ms loop: Foreground check, BLAST/framestats real FPS (Root/Shizuku/ADB), Roblox log (Root/Root-Shizuku), Battery, Clock
        scope.launch {
            while (isActive) {
                clockState.value = currentClockLabel()
                val cfg = bridge.overlay.config.value
                val helperStatus = bridge.helper.status.value
                val canReadLogs = helperStatus.canPatchAppData
                val helper = bridge.helper as? com.flowstrap.mobile.data.real.AndroidHelper
                val target = bridge.robloxTarget.selectedTarget.value

                val sample = OverlayTelemetry.sampleFps(this@GameOverlayService, target, helper)
                val nowMs = System.currentTimeMillis()
                val frameDeltaFps = sample.layerFrame?.let { curr ->
                    val prev = prevLayerFrame
                    val prevNs = prevLayerFrameMonoNs
                    prevLayerFrame = curr
                    prevLayerFrameMonoNs = sample.sampledMonoNs
                    if (prev != null && prevNs > 0L) {
                        OverlayTelemetry.computeFrameCounterFps(prev, prevNs, curr, sample.sampledMonoNs)
                    } else null
                } ?: run {
                    if (!sample.robloxRunning || !sample.robloxForeground) {
                        prevLayerFrame = null
                        prevLayerFrameMonoNs = 0L
                    }
                    null
                }
                val resolvedRealFps = frameDeltaFps ?: if (sample.isRealGameFps) sample.value else null
                val displayFps: Int?
                val displayIsRealFps: Boolean
                if (resolvedRealFps != null) {
                    lastRealFpsValue = resolvedRealFps
                    lastRealFpsAtMs = nowMs
                    displayFps = resolvedRealFps
                    displayIsRealFps = true
                } else if (sample.hasPrivilegedSampler && sample.robloxRunning && sample.robloxForeground) {
                    // Hold last real FPS briefly (1.8s) over static pause/menu frames instead of flashing panel Hz.
                    if (lastRealFpsValue != null && (nowMs - lastRealFpsAtMs) <= 1_800L) {
                        displayFps = lastRealFpsValue
                        displayIsRealFps = true
                    } else {
                        displayFps = null
                        displayIsRealFps = false
                    }
                } else {
                    lastRealFpsValue = null
                    lastRealFpsAtMs = 0L
                    displayFps = sample.value
                    displayIsRealFps = sample.isRealGameFps
                }

                val battery = if (cfg.showBatteryTemp || drawerView != null) {
                    OverlayTelemetry.readBatteryStats(this@GameOverlayService)
                } else {
                    BatteryStats(overlay.runtimeState.value.batteryTempC, overlay.runtimeState.value.batteryPercent)
                }

                val logSnap = sample.gameLog
                val prevServerIp = activeGameServerIp
                activeGameServerIp = if (logSnap.inGame) logSnap.serverIp else null
                activeGameServerLabel = if (logSnap.inGame && logSnap.serverIp != null) {
                    buildString {
                        append(logSnap.serverIp)
                        logSnap.datacenterId?.let { append(" (DC $it)") }
                    }
                } else null

                if (logSnap.logPingMs != null) {
                    freshLogPingMs = logSnap.logPingMs
                    freshLogPingAtMs = nowMs
                } else if (!logSnap.inGame) {
                    freshLogPingMs = null
                    freshLogPingAtMs = 0L
                }

                // Track active match duration when in a game server (or app session if non-root)
                if (logSnap.inGame) {
                    if (matchSessionStartMs == 0L || prevServerIp != activeGameServerIp) {
                        matchSessionStartMs = nowMs
                    }
                } else if (!canReadLogs && sample.robloxRunning) {
                    if (matchSessionStartMs == 0L) matchSessionStartMs = nowMs
                } else {
                    matchSessionStartMs = 0L
                }
                val elapsedSec = if (matchSessionStartMs > 0L) (nowMs - matchSessionStartMs) / 1000L else 0L

                val enteredRoblox = sample.robloxForeground && !wasRobloxForeground
                wasRobloxForeground = sample.robloxForeground

                val currentPing = when {
                    freshLogPingMs != null && (nowMs - freshLogPingAtMs) <= 6_000L -> freshLogPingMs
                    !canReadLogs -> overlay.runtimeState.value.pingMs
                    logSnap.inGame && prevServerIp == activeGameServerIp -> overlay.runtimeState.value.pingMs
                    else -> null
                }

                overlay.updateTelemetry(
                    fps = displayFps,
                    fpsIsRealFrameRate = displayIsRealFps,
                    pingMs = currentPing,
                    inGameServer = logSnap.inGame,
                    serverEndpoint = activeGameServerLabel,
                    batteryTempC = battery.tempC,
                    batteryPercent = battery.percent,
                    sessionSeconds = elapsedSec,
                    robloxRunning = sample.robloxRunning,
                    robloxForeground = sample.robloxForeground
                )
                updateHudVisibility()

                if (enteredRoblox && cfg.showIslandNotices) {
                    overlay.postNotice(
                        title = AppStrings.get(R.string.ovl_gameservice_8f4966, "叠加层已就绪"),
                        subtitle = AppStrings.get(R.string.ovl_gameservice_6cad36, "轻触展开面板，拖动调整位置"),
                        badge = target.shortName
                    )
                }
                delay(900L)
            }
        }

        // Independent 2s loop: Real end-to-end RTT to the live in-game Roblox UDMUX server PoP (Desktop latency.rs port)
        scope.launch {
            while (isActive) {
                val cfg = bridge.overlay.config.value
                val rt = overlay.runtimeState.value
                val canReadLogs = bridge.helper.status.value.canPatchAppData
                val hasRoot = bridge.helper.status.value.mode == PrivilegeMode.ROOT
                val visible = !cfg.onlyShowInRoblox || rt.robloxForeground || drawerView != null
                if (cfg.showPing && visible) {
                    val hasFreshLogPing = freshLogPingMs != null && (System.currentTimeMillis() - freshLogPingAtMs) <= 5_500L
                    if (!hasFreshLogPing) {
                        val ip = activeGameServerIp
                        val measured = when {
                            ip != null -> OverlayTelemetry.measureInGameServerPingMs(ip, hasRoot)
                            !canReadLogs -> OverlayTelemetry.measureFallbackRobloxTlsPingMs()
                            else -> null
                        }
                        val cur = overlay.runtimeState.value
                        if (ip == activeGameServerIp) {
                            overlay.updateTelemetry(
                                fps = cur.fps,
                                fpsIsRealFrameRate = cur.fpsIsRealFrameRate,
                                pingMs = measured,
                                inGameServer = cur.inGameServer,
                                serverEndpoint = cur.serverEndpoint,
                                batteryTempC = cur.batteryTempC,
                                batteryPercent = cur.batteryPercent,
                                sessionSeconds = cur.sessionSeconds,
                                robloxRunning = cur.robloxRunning,
                                robloxForeground = cur.robloxForeground
                            )
                        }
                    }
                }
                delay(2000L)
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Android 16+ Promoted Live Updates & HyperOS Super Island require DEFAULT importance (kept silent).
            val ch = NotificationChannel(
                CHANNEL_ID,
                AppStrings.get(R.string.ovl_gameservice_b44630, "游戏悬浮叠加层（超级岛/实时通知）"),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = AppStrings.get(R.string.ovl_gameservice_57e53f, "悬浮状态胶囊与快捷解锁")
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(touchLocked: Boolean): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val lockPending = PendingIntent.getService(
            this,
            2,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_TOGGLE_LOCK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hidePending = PendingIntent.getService(
            this,
            4,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_TOGGLE_HIDE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPending = PendingIntent.getService(
            this,
            3,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rt = AppContainer.bridge.overlay.runtimeState.value
        val fpsLabel = rt.fps?.let { if (rt.fpsIsRealFrameRate) "${it} FPS" else "${it} Hz" }
        val theme = AppContainer.bridge.theme.themeConfig.value
        val highlight = theme.fixedSeedHex.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#00AEC9"

        val primaryLabel = when {
            hudPausedHidden -> AppStrings.get(R.string.ovl_gameservice_1152b5, "显示叠加层")
            touchLocked -> AppStrings.get(R.string.ovl_gameservice_60caa7, "解除穿透")
            else -> AppStrings.get(R.string.ovl_gameservice_cb8b6b, "防误触锁定")
        }
        val primaryIntent = if (hudPausedHidden) hidePending else lockPending
        val titleText = when {
            hudPausedHidden -> AppStrings.get(R.string.ovl_gameservice_84867a, "叠加层已隐藏")
            touchLocked -> AppStrings.get(R.string.ovl_gameservice_09d284, "叠加层已锁定")
            else -> AppStrings.get(R.string.ovl_gameservice_0143b9, "悬浮叠加层运行中")
        }
        val bodyText = when {
            hudPausedHidden -> AppStrings.get(R.string.ovl_gameservice_f5c490, "点「显示叠加层」恢复")
            touchLocked -> AppStrings.get(R.string.ovl_gameservice_6d8962, "点「解除穿透」恢复触控")
            else -> AppStrings.get(R.string.ovl_gameservice_5c22a8, "进入 Roblox 自动显示")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val primaryAction = Notification.Action.Builder(null, primaryLabel, primaryIntent).build()
            val stopAction = Notification.Action.Builder(null, AppStrings.get(R.string.ovl_gameservice_7155f1, "关闭叠加层"), stopPending).build()
            val builder = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(titleText)
                .setContentText(bodyText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)
                .addAction(primaryAction)
                .addAction(stopAction)
            if (!hudPausedHidden && !touchLocked) {
                builder.addAction(Notification.Action.Builder(null, AppStrings.get(R.string.ovl_gameservice_350e19, "暂时隐藏"), hidePending).build())
            }
            HyperOsIsland.applyToNotification(
                context = this,
                builder = builder,
                touchLocked = touchLocked,
                fpsLabel = fpsLabel,
                primaryActionLabel = primaryLabel,
                primaryActionIntent = primaryIntent,
                stopIntent = stopPending,
                highlightHex = highlight,
                hudHidden = hudPausedHidden
            )
            return builder.build()
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(titleText)
            .setContentText(bodyText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, primaryLabel, primaryIntent)
            .addAction(0, AppStrings.get(R.string.ovl_gameservice_7155f1, "关闭叠加层"), stopPending)
            .build()
    }

    /**
     * Leaves a lightweight, swipe-dismissible notification when the overlay is closed so players
     * can re-open it in one tap from the notification shade without switching back to Flowstrap.
     */
    private fun postReopenNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val reopenIntent = Intent(this, GameOverlayService::class.java).setAction(ACTION_START)
        val reopenPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                5,
                reopenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getService(
                this,
                5,
                reopenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(AppStrings.get(R.string.ovl_gameservice_fbac2e, "叠加层已关闭"))
            .setContentText(AppStrings.get(R.string.ovl_gameservice_315f51, "点击可重新开启，左滑清除"))
            .setOngoing(false)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(reopenPending)
            .addAction(0, AppStrings.get(R.string.ovl_gameservice_74fcda, "重新开启叠加层"), reopenPending)
            .build()
        runCatching { nm.notify(REOPEN_NOTIFICATION_ID, notif) }
    }

    private fun cancelReopenNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(REOPEN_NOTIFICATION_ID) }
    }

    private fun startForegroundCompat() {
        val notification = buildNotification(AppContainer.bridge.overlay.config.value.touchThroughLocked)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(touchLocked: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(touchLocked))
    }
}

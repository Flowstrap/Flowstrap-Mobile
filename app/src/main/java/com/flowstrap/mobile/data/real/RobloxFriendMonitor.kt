package com.flowstrap.mobile.data.real

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.os.Process
import androidx.core.app.NotificationCompat
import com.flowstrap.mobile.MainActivity
import com.flowstrap.mobile.R
import com.flowstrap.mobile.domain.bridge.FriendMonitorBridge
import com.flowstrap.mobile.domain.bridge.HelperBridge
import com.flowstrap.mobile.domain.bridge.OverlayBridge
import com.flowstrap.mobile.domain.model.FriendMonitorConfig
import com.flowstrap.mobile.domain.model.FriendMonitorState
import com.flowstrap.mobile.domain.model.FriendRequestMode
import com.flowstrap.mobile.domain.model.OpResult
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.RobloxFriendRequest
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.overlay.HyperOsIsland
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import com.flowstrap.mobile.i18n.AppStrings

internal data class RobloxAuthenticatedUser(
    val id: Long,
    val name: String,
    val displayName: String
)

internal class SessionExpiredException(message: String = AppStrings.get(R.string.data_robloxfriendmonitor_72c95e, "Roblox 登录会话已过期")) : IllegalStateException(message)
internal class RateLimitException(message: String = AppStrings.get(R.string.data_robloxfriendmonitor_80dbb8, "请求过于频繁，稍后自动重试")) : IllegalStateException(message)
internal class RobloxApiException(val code: Int, message: String) : IllegalStateException(message)

/**
 * Pure Roblox Users & Friends HTTPS API client with strict host allowlist, disabled redirects,
 * and automatic `X-CSRF-TOKEN` 403 handshake. Never logs or persists `.ROBLOSECURITY`.
 */
internal object RobloxFriendsApi {
    private val ALLOWED_HOSTS = setOf("users.roblox.com", "friends.roblox.com")
    private val parser = Json { ignoreUnknownKeys = true }
    private const val MAX_RESPONSE_BYTES = 1024 * 1024

    @Volatile
    private var csrfToken: String? = null

    internal fun clearCsrfToken() {
        csrfToken = null
    }

    internal fun validateUrl(rawUrl: String): URL {
        val url = URL(rawUrl)
        require(url.protocol.equals("https", ignoreCase = true)) { AppStrings.get(R.string.data_robloxfriendmonitor_802dc6, "仅允许 HTTPS 访问 Roblox 官方接口") }
        require(url.host.lowercase(Locale.ROOT) in ALLOWED_HOSTS) { AppStrings.get(R.string.data_robloxfriendmonitor_6fce62, "拒绝访问非 Roblox 官方域名：${url.host}", url.host) }
        return url
    }

    internal fun parseAuthenticatedUser(rawJson: String): RobloxAuthenticatedUser {
        val obj = parser.parseToJsonElement(rawJson).jsonObject
        val id = obj["id"]?.jsonPrimitive?.longOrNull
            ?: throw IllegalArgumentException(AppStrings.get(R.string.data_robloxfriendmonitor_378051, "无法解析 Roblox 账号 ID"))
        val name = obj["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException(AppStrings.get(R.string.data_robloxfriendmonitor_14a3ae, "无法解析 Roblox 用户名"))
        val displayName = obj["displayName"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: name
        return RobloxAuthenticatedUser(id = id, name = name, displayName = displayName)
    }

    internal fun parseFriendRequests(rawJson: String): List<RobloxFriendRequest> {
        val root = parser.parseToJsonElement(rawJson).jsonObject
        val data = root["data"]?.jsonArray ?: return emptyList()
        return data.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val fr = obj["friendRequest"] as? JsonObject
            val id = obj["id"]?.jsonPrimitive?.longOrNull
                ?: fr?.get("senderId")?.jsonPrimitive?.longOrNull
                ?: return@mapNotNull null
            val username = obj["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "user_$id"
            val displayName = obj["displayName"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: username
            val sentAt = fr?.get("sentAt")?.jsonPrimitive?.content.orEmpty()
            val origin = fr?.get("originSourceType")?.jsonPrimitive?.content.orEmpty()
            RobloxFriendRequest(
                userId = id,
                username = username,
                displayName = displayName,
                sentAt = sentAt,
                originSource = origin
            )
        }
    }

    internal data class HttpOutcome(
        val code: Int,
        val body: String,
        val csrfHeader: String?
    )

    internal fun executeWithCsrfRetry(
        initialToken: String?,
        onTokenUpdated: (String) -> Unit,
        request: (token: String?) -> HttpOutcome
    ): HttpOutcome {
        val first = request(initialToken)
        if (first.code == 403 && !first.csrfHeader.isNullOrBlank()) {
            val freshToken = first.csrfHeader.trim()
            onTokenUpdated(freshToken)
            return request(freshToken)
        }
        return first
    }

    private fun performRequest(
        rawUrl: String,
        method: String,
        cookie: String,
        csrf: String? = null,
        jsonBody: String? = null
    ): HttpOutcome {
        val url = validateUrl(rawUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 12_000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "FlowstrapMobile/1.0")
            setRequestProperty("Cookie", ".ROBLOSECURITY=$cookie")
            if (!csrf.isNullOrBlank()) {
                setRequestProperty("X-CSRF-TOKEN", csrf)
            }
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        return try {
            if (jsonBody != null) {
                conn.outputStream.use { out ->
                    out.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                val buf = ByteArray(8192)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_RESPONSE_BYTES) break
                    out.write(buf, 0, n)
                }
                out.toString(Charsets.UTF_8.name())
            }.orEmpty()
            val headerCsrf = conn.getHeaderField("x-csrf-token")
                ?: conn.getHeaderField("X-CSRF-TOKEN")
            HttpOutcome(code = code, body = body, csrfHeader = headerCsrf)
        } finally {
            conn.disconnect()
        }
    }

    internal fun fetchAuthenticatedUser(cookie: String): RobloxAuthenticatedUser {
        val res = performRequest(
            rawUrl = "https://users.roblox.com/v1/users/authenticated",
            method = "GET",
            cookie = cookie
        )
        return when (res.code) {
            200 -> parseAuthenticatedUser(res.body)
            401 -> throw SessionExpiredException()
            403 -> throw RobloxApiException(403, AppStrings.get(R.string.data_robloxfriendmonitor_17210f, "请求被拒绝 (403)，请检查网络或代理"))
            429 -> throw RateLimitException()
            else -> throw RobloxApiException(res.code, AppStrings.get(R.string.data_robloxfriendmonitor_b4fc17, "获取账号失败 (HTTP ${res.code})", res.code))
        }
    }

    internal fun fetchIncomingFriendRequests(cookie: String, limit: Int = 25): List<RobloxFriendRequest> {
        val safeLimit = limit.coerceIn(10, 50)
        val res = performRequest(
            rawUrl = "https://friends.roblox.com/v1/my/friends/requests?sortOrder=Desc&limit=$safeLimit",
            method = "GET",
            cookie = cookie
        )
        return when (res.code) {
            200 -> parseFriendRequests(res.body)
            401 -> throw SessionExpiredException()
            403 -> throw RobloxApiException(403, AppStrings.get(R.string.data_robloxfriendmonitor_17210f, "请求被拒绝 (403)，请检查网络或代理"))
            429 -> throw RateLimitException()
            else -> throw RobloxApiException(res.code, AppStrings.get(R.string.data_robloxfriendmonitor_c7c4cb, "获取好友请求失败 (HTTP ${res.code})", res.code))
        }
    }

    internal fun respondFriendRequest(cookie: String, userId: Long, accept: Boolean) {
        require(userId > 0L) { AppStrings.get(R.string.data_robloxfriendmonitor_8cace1, "无效的 Roblox 用户 ID") }
        val action = if (accept) "accept-friend-request" else "decline-friend-request"
        val endpoint = "https://friends.roblox.com/v1/users/$userId/$action"
        val res = executeWithCsrfRetry(
            initialToken = csrfToken,
            onTokenUpdated = { csrfToken = it }
        ) { token ->
            performRequest(
                rawUrl = endpoint,
                method = "POST",
                cookie = cookie,
                csrf = token,
                jsonBody = "{}"
            )
        }
        when (res.code) {
            in 200..299 -> Unit
            401 -> throw SessionExpiredException()
            429 -> throw RateLimitException()
            400 -> throw RobloxApiException(400, AppStrings.get(R.string.data_robloxfriendmonitor_fe4605, "该好友请求已失效或已被处理"))
            else -> throw RobloxApiException(
                res.code,
                if (accept) AppStrings.get(R.string.data_robloxfriendmonitor_0402e2, "同意好友请求失败 (HTTP ${res.code})", res.code) else AppStrings.get(R.string.data_robloxfriendmonitor_558d32, "拒绝好友请求失败 (HTTP ${res.code})", res.code)
            )
        }
    }
}

/**
 * Extracts `.ROBLOSECURITY` strictly in volatile RAM from Roblox's local WebView `Cookies` SQLite DB
 * using Root (`su -mm`). Temp copy is created inside private cacheDir (`0600`) and unconditionally
 * deleted in `finally`. Cookie is NEVER persisted to disk or logged.
 */
internal object RootRobloxSessionExtractor {
    internal fun buildExtractCookiesScript(
        pkg: String,
        userId: Int,
        tempDirPath: String,
        appUid: Int
    ): String {
        require(RobloxTarget.entries.any { it.packageName == pkg }) { AppStrings.get(R.string.data_robloxfriendmonitor_04dcee, "不支持的目标包名") }
        require(userId in 0..999) { AppStrings.get(R.string.data_robloxfriendmonitor_cec44d, "无效的 Android 用户 ID") }
        require(appUid > 10_000) { AppStrings.get(R.string.data_robloxfriendmonitor_a7d81a, "无效的应用 UID") }
        require(
            tempDirPath.startsWith("/data/") &&
                !tempDirPath.contains("'") &&
                !tempDirPath.contains("..") &&
                !tempDirPath.contains('\n')
        ) { AppStrings.get(R.string.data_robloxfriendmonitor_2ffe92, "临时路径不安全") }

        val primary = "/data/user/$userId/$pkg/app_webview/Default"
        val fallback = if (userId == 0) "/data/data/$pkg/app_webview/Default" else ""
        return """
            set -e
            src=''
            if [ -f '$primary/Cookies' ] && [ ! -L '$primary/Cookies' ]; then
                src='$primary'
            elif [ -n '$fallback' ] && [ -f '$fallback/Cookies' ] && [ ! -L '$fallback/Cookies' ]; then
                src='$fallback'
            fi
            [ -n "${'$'}src" ] || { echo 'MISSING_COOKIES'; exit 0; }
            mkdir -p '$tempDirPath'
            cp -f "${'$'}src/Cookies" '$tempDirPath/Cookies'
            [ -f "${'$'}src/Cookies-wal" ] && cp -f "${'$'}src/Cookies-wal" '$tempDirPath/Cookies-wal' || true
            [ -f "${'$'}src/Cookies-shm" ] && cp -f "${'$'}src/Cookies-shm" '$tempDirPath/Cookies-shm' || true
            chown -R $appUid:$appUid '$tempDirPath'
            chmod 700 '$tempDirPath'
            chmod 600 '$tempDirPath'/Cookies* 2>/dev/null || true
            echo 'OK'
        """.trimIndent()
    }

    internal fun extractSecurityCookie(context: Context, target: RobloxTarget): String? {
        val userId = Process.myUid() / 100_000
        val appUid = Process.myUid()
        val tempDir = File(context.cacheDir, "fs-session-${UUID.randomUUID()}")
        try {
            val script = buildExtractCookiesScript(
                pkg = target.packageName,
                userId = userId,
                tempDirPath = tempDir.absolutePath,
                appUid = appUid
            )
            val output = shell(script, root = true, seconds = 12)
            if (output.contains("MISSING_COOKIES")) return null

            val dbFile = File(tempDir, "Cookies")
            if (!dbFile.isFile || dbFile.length() == 0L) return null

            var db: SQLiteDatabase? = null
            try {
                db = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
                db.rawQuery(
                    """
                    SELECT value FROM cookies
                    WHERE name = '.ROBLOSECURITY'
                      AND host_key LIKE '%roblox.com'
                      AND value IS NOT NULL
                      AND value != ''
                    ORDER BY last_update_utc DESC, last_access_utc DESC
                    LIMIT 1
                    """.trimIndent(),
                    null
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        return cursor.getString(0)?.trim()?.takeIf { it.isNotEmpty() }
                    }
                }
                return null
            } finally {
                runCatching { db?.close() }
            }
        } finally {
            runCatching { tempDir.deleteRecursively() }
        }
    }
}

internal object FriendRequestNotifier {
    private const val CHANNEL_ID = "flowstrap_friend_requests_v1"

    internal fun notificationIdForUser(userId: Long): Int =
        52_000 + ((userId xor (userId ushr 32)).toInt() and 0x1FFF)

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    AppStrings.get(R.string.data_robloxfriendmonitor_40af82, "Roblox 好友请求通知"),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = AppStrings.get(R.string.data_robloxfriendmonitor_03cde3, "实时提醒游戏账号收到的新好友请求，支持快捷同意或拒绝")
                    enableVibration(true)
                    setShowBadge(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    internal fun postManualRequest(
        context: Context,
        request: RobloxFriendRequest,
        highlightHex: String = "#00AEC9"
    ) {
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = notificationIdForUser(request.userId)

        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val acceptPending = PendingIntent.getBroadcast(
            context,
            notifId * 3 + 1,
            Intent(context, FriendRequestActionReceiver::class.java).apply {
                action = FriendRequestActionReceiver.ACTION_ACCEPT_FRIEND
                putExtra(FriendRequestActionReceiver.EXTRA_USER_ID, request.userId)
                putExtra(FriendRequestActionReceiver.EXTRA_DISPLAY_NAME, request.displayName)
                putExtra(FriendRequestActionReceiver.EXTRA_USERNAME, request.username)
                putExtra(FriendRequestActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val declinePending = PendingIntent.getBroadcast(
            context,
            notifId * 3 + 2,
            Intent(context, FriendRequestActionReceiver::class.java).apply {
                action = FriendRequestActionReceiver.ACTION_DECLINE_FRIEND
                putExtra(FriendRequestActionReceiver.EXTRA_USER_ID, request.userId)
                putExtra(FriendRequestActionReceiver.EXTRA_DISPLAY_NAME, request.displayName)
                putExtra(FriendRequestActionReceiver.EXTRA_USERNAME, request.username)
                putExtra(FriendRequestActionReceiver.EXTRA_NOTIFICATION_ID, notifId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = AppStrings.get(R.string.data_robloxfriendmonitor_fc0d32, "新的好友请求")
        val body = AppStrings.get(R.string.data_robloxfriendmonitor_3c6b13, "${request.displayName} (@${request.username}) 请求添加你为好友", request.displayName, request.username)

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)
                .addAction(Notification.Action.Builder(null, AppStrings.get(R.string.data_robloxfriendmonitor_d5f084, "同意"), acceptPending).build())
                .addAction(Notification.Action.Builder(null, AppStrings.get(R.string.data_robloxfriendmonitor_03e210, "拒绝"), declinePending).build())
            HyperOsIsland.applyFriendRequestToNotification(
                context = context,
                builder = builder,
                displayName = request.displayName,
                username = request.username,
                autoAccepted = false,
                acceptIntent = acceptPending,
                declineIntent = declinePending,
                highlightHex = highlightHex
            )
            builder.build()
        } else {
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .addAction(0, AppStrings.get(R.string.data_robloxfriendmonitor_d5f084, "同意"), acceptPending)
                .addAction(0, AppStrings.get(R.string.data_robloxfriendmonitor_03e210, "拒绝"), declinePending)
                .build()
        }
        runCatching { nm.notify(notifId, notification) }
    }

    internal fun postAutoAccepted(
        context: Context,
        request: RobloxFriendRequest,
        highlightHex: String = "#00AEC9"
    ) {
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = notificationIdForUser(request.userId)

        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = AppStrings.get(R.string.data_robloxfriendmonitor_d24c75, "已自动同意好友请求")
        val body = AppStrings.get(R.string.data_robloxfriendmonitor_9ff134, "${request.displayName} (@${request.username}) 已加入你的好友列表", request.displayName, request.username)

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val builder = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)
            HyperOsIsland.applyFriendRequestToNotification(
                context = context,
                builder = builder,
                displayName = request.displayName,
                username = request.username,
                autoAccepted = true,
                acceptIntent = null,
                declineIntent = null,
                highlightHex = highlightHex
            )
            builder.build()
        } else {
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setContentIntent(openPending)
                .build()
        }
        runCatching { nm.notify(notifId, notification) }
    }

    internal fun cancelForUser(context: Context, userId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(notificationIdForUser(userId)) }
    }
}

internal class AndroidFriendMonitor(
    private val context: Context,
    private val prefs: Preferences,
    private val helper: HelperBridge,
    private val overlay: OverlayBridge,
    private val journal: LaunchJournal,
    private val scope: CoroutineScope
) : FriendMonitorBridge {

    override val config: StateFlow<FriendMonitorConfig> = prefs.observe { it.friendMonitor }
    private val _state = MutableStateFlow(FriendMonitorState())
    override val state: StateFlow<FriendMonitorState> = _state.asStateFlow()

    private val pollMutex = Mutex()
    private val knownRequestIds = LinkedHashSet<Long>()

    @Volatile
    private var cachedCookie: String? = null

    @Volatile
    private var cachedTarget: RobloxTarget? = null

    @Volatile
    private var initializedAccountId: Long? = null

    private var pollingJob: Job? = null

    init {
        val targetFlow = prefs.observe { it.target }
        scope.launch {
            combine(config, helper.status, targetFlow) { cfg, helperStatus, target ->
                Triple(cfg, helperStatus.mode == PrivilegeMode.ROOT, target)
            }.collect { (cfg, isRoot, target) ->
                if (cachedTarget != target) {
                    cachedCookie = null
                    cachedTarget = target
                    initializedAccountId = null
                    knownRequestIds.clear()
                    RobloxFriendsApi.clearCsrfToken()
                }
                if (cfg.enabled && isRoot) {
                    startPollingLoop()
                } else {
                    stopPollingLoop(clearAccount = !isRoot)
                }
            }
        }
    }

    private fun nowLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    private fun currentHighlightHex(): String =
        prefs.current.theme.fixedSeedHex.takeIf { it.matches(Regex("#[0-9A-Fa-f]{6}")) } ?: "#00AEC9"

    private fun isRootReady(): Boolean = helper.status.value.mode == PrivilegeMode.ROOT

    private fun startPollingLoop() {
        if (pollingJob?.isActive == true) {
            _state.update { it.copy(active = true, lastError = null) }
            return
        }
        _state.update { it.copy(active = true, lastError = null) }
        journal.log(AppStrings.get(R.string.data_robloxfriendmonitor_5e00cd, "已启动 Roblox 好友通知实时监测（${config.value.mode.label}）", config.value.mode.label))
        pollingJob = scope.launch {
            var backoffMultiplier = 1
            while (isActive && config.value.enabled && isRootReady()) {
                val res = runSinglePoll(forceRefreshCookie = false)
                backoffMultiplier = when {
                    res.rateLimited -> (backoffMultiplier * 2).coerceAtMost(4)
                    res.success -> 1
                    else -> (backoffMultiplier + 1).coerceAtMost(3)
                }
                val baseSec = config.value.pollIntervalSeconds.coerceIn(5, 120)
                delay(baseSec * 1000L * backoffMultiplier)
            }
        }
    }

    private fun stopPollingLoop(clearAccount: Boolean) {
        val wasRunning = pollingJob?.isActive == true
        pollingJob?.cancel()
        pollingJob = null
        cachedCookie = null
        RobloxFriendsApi.clearCsrfToken()
        if (clearAccount) {
            initializedAccountId = null
            knownRequestIds.clear()
        }
        _state.update {
            it.copy(
                active = false,
                checking = false,
                accountUserId = if (clearAccount) null else it.accountUserId,
                accountName = if (clearAccount) null else it.accountName,
                accountDisplayName = if (clearAccount) null else it.accountDisplayName,
                pendingRequests = if (clearAccount) emptyList() else it.pendingRequests
            )
        }
        if (wasRunning) {
            journal.log(AppStrings.get(R.string.data_robloxfriendmonitor_9c4f65, "已停止 Roblox 好友通知监测"))
        }
    }

    override suspend fun updateConfig(config: FriendMonitorConfig): OpResult {
        val clamped = config.copy(pollIntervalSeconds = config.pollIntervalSeconds.coerceIn(5, 120))
        if (clamped.enabled && !isRootReady()) {
            return OpResult(false, AppStrings.get(R.string.data_robloxfriendmonitor_1412d3, "好友监测仅支持 Root 模式"))
        }
        prefs.update { it.copy(friendMonitor = clamped) }
        return OpResult(
            true,
            if (clamped.enabled) AppStrings.get(R.string.data_robloxfriendmonitor_4d7a6f, "已开启好友监测（${clamped.mode.label}）", clamped.mode.label) else AppStrings.get(R.string.data_robloxfriendmonitor_fbf353, "已关闭好友监测")
        )
    }

    override suspend fun refreshNow(): OpResult {
        if (!isRootReady()) {
            return OpResult(false, AppStrings.get(R.string.data_robloxfriendmonitor_c769ba, "需要 Root 权限"))
        }
        val outcome = runSinglePoll(forceRefreshCookie = true)
        return if (outcome.success) {
            val count = _state.value.pendingRequests.size
            val acct = _state.value.accountName?.let { "@$it" } ?: AppStrings.get(R.string.data_robloxfriendmonitor_922c94, "当前账号")
            OpResult(true, AppStrings.get(R.string.data_robloxfriendmonitor_d67ef3, "$acct 有 $count 条待处理请求", acct, count))
        } else {
            OpResult(false, outcome.errorMessage ?: AppStrings.get(R.string.data_robloxfriendmonitor_9fe494, "检查失败"))
        }
    }

    override suspend fun acceptRequest(userId: Long): OpResult = handleRequestAction(userId, accept = true)

    override suspend fun declineRequest(userId: Long): OpResult = handleRequestAction(userId, accept = false)

    private suspend fun handleRequestAction(userId: Long, accept: Boolean): OpResult = withContext(Dispatchers.IO) {
        if (!isRootReady()) {
            return@withContext OpResult(false, AppStrings.get(R.string.data_robloxfriendmonitor_66245a, "处理好友请求需要 Root 权限"))
        }
        pollMutex.withLock {
            val targetReq = _state.value.pendingRequests.firstOrNull { it.userId == userId }
            val label = targetReq?.let { "${it.displayName} (@${it.username})" } ?: AppStrings.get(R.string.data_friendrequestactionreceiver_92b6d3, "用户 #$userId", userId)
            try {
                executeWithValidCookie { cookie ->
                    RobloxFriendsApi.respondFriendRequest(cookie, userId, accept)
                }
                FriendRequestNotifier.cancelForUser(context, userId)
                _state.update { st ->
                    st.copy(
                        pendingRequests = st.pendingRequests.filterNot { it.userId == userId },
                        lastError = null
                    )
                }
                val msg = if (accept) AppStrings.get(R.string.data_robloxfriendmonitor_1c1d03, "已同意 $label 的好友请求", label) else AppStrings.get(R.string.data_robloxfriendmonitor_bf831c, "已拒绝 $label 的好友请求", label)
                journal.log(msg)
                OpResult(true, msg)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.message?.take(160) ?: if (accept) AppStrings.get(R.string.data_robloxfriendmonitor_8c30de, "同意好友请求失败") else AppStrings.get(R.string.data_robloxfriendmonitor_2f4d29, "拒绝好友请求失败")
                _state.update { it.copy(lastError = msg) }
                OpResult(false, msg)
            }
        }
    }

    private data class PollOutcome(
        val success: Boolean,
        val rateLimited: Boolean = false,
        val errorMessage: String? = null
    )

    private suspend fun <T> executeWithValidCookie(block: (String) -> T): T {
        val target = prefs.current.target
        var cookie = cachedCookie ?: RootRobloxSessionExtractor.extractSecurityCookie(context, target)
            ?: throw IllegalStateException(AppStrings.get(R.string.data_robloxfriendmonitor_ca2c67, "未检测到登录会话，请先打开 Roblox 登录"))
        cachedCookie = cookie
        return try {
            block(cookie)
        } catch (_: SessionExpiredException) {
            cachedCookie = null
            RobloxFriendsApi.clearCsrfToken()
            cookie = RootRobloxSessionExtractor.extractSecurityCookie(context, target)
                ?: throw SessionExpiredException(AppStrings.get(R.string.data_robloxfriendmonitor_4e314c, "登录会话已过期，请重新打开 Roblox"))
            cachedCookie = cookie
            block(cookie)
        }
    }

    private suspend fun runSinglePoll(forceRefreshCookie: Boolean): PollOutcome = withContext(Dispatchers.IO) {
        pollMutex.withLock {
            if (!isRootReady()) {
                return@withLock PollOutcome(false, errorMessage = AppStrings.get(R.string.data_robloxfriendmonitor_bf030d, "Root 权限未就绪"))
            }
            _state.update { it.copy(checking = true) }
            try {
                if (forceRefreshCookie) {
                    cachedCookie = null
                }
                val (user, requests) = executeWithValidCookie { cookie ->
                    val authed = RobloxFriendsApi.fetchAuthenticatedUser(cookie)
                    val incoming = RobloxFriendsApi.fetchIncomingFriendRequests(cookie, limit = 25)
                    authed to incoming
                }

                val isFirstFetchForAccount = initializedAccountId != user.id
                if (isFirstFetchForAccount) {
                    initializedAccountId = user.id
                    knownRequestIds.clear()
                    requests.forEach { knownRequestIds.add(it.userId) }
                    journal.log(AppStrings.get(R.string.data_robloxfriendmonitor_4f6e51, "好友监测已关联账号：${user.displayName} (@${user.name})，当前待处理 ${requests.size} 条", user.displayName, user.name, requests.size))
                    _state.update {
                        it.copy(
                            active = config.value.enabled && isRootReady(),
                            checking = false,
                            accountUserId = user.id,
                            accountName = user.name,
                            accountDisplayName = user.displayName,
                            pendingRequests = requests,
                            lastError = null,
                            lastCheckedLabel = nowLabel()
                        )
                    }
                    return@withLock PollOutcome(true)
                }

                val newlyArrived = requests.filter { it.userId !in knownRequestIds }
                val remaining = requests.toMutableList()
                var newlyAutoAccepted = 0
                val cfg = config.value
                val highlight = currentHighlightHex()

                for (req in newlyArrived) {
                    knownRequestIds.add(req.userId)
                    if (cfg.mode == FriendRequestMode.AUTO_ACCEPT) {
                        val accepted = runCatching {
                            executeWithValidCookie { cookie ->
                                RobloxFriendsApi.respondFriendRequest(cookie, req.userId, accept = true)
                            }
                        }.isSuccess
                        if (accepted) {
                            newlyAutoAccepted++
                            remaining.removeAll { it.userId == req.userId }
                            journal.log(AppStrings.get(R.string.data_robloxfriendmonitor_e727d1, "已自动同意好友请求：${req.displayName} (@${req.username})", req.displayName, req.username))
                            FriendRequestNotifier.postAutoAccepted(context, req, highlight)
                            if (cfg.notifyInOverlay && overlay.runtimeState.value.running) {
                                overlay.postNotice(
                                    title = AppStrings.get(R.string.data_robloxfriendmonitor_25441c, "已自动同意好友"),
                                    subtitle = "${req.displayName} (@${req.username})",
                                    badge = AppStrings.get(R.string.data_friendrequestactionreceiver_fc55f8, "已同意")
                                )
                            }
                            continue
                        }
                    }

                    // Manual mode (or fallback when auto-accept failed)
                    journal.log(AppStrings.get(R.string.data_robloxfriendmonitor_d2464f, "收到好友请求：${req.displayName} (@${req.username})", req.displayName, req.username))
                    FriendRequestNotifier.postManualRequest(context, req, highlight)
                    if (cfg.notifyInOverlay && overlay.runtimeState.value.running) {
                        overlay.postNotice(
                            title = AppStrings.get(R.string.data_robloxfriendmonitor_fc0d32, "新的好友请求"),
                            subtitle = "${req.displayName} (@${req.username})",
                            badge = AppStrings.get(R.string.data_robloxfriendmonitor_59a9eb, "待处理")
                        )
                    }
                }

                // Prune IDs that disappeared from pending list so if a user cancels & re-sends later, we notify again!
                val currentPendingIds = requests.map { it.userId }.toSet()
                knownRequestIds.retainAll(currentPendingIds)

                _state.update { st ->
                    st.copy(
                        active = config.value.enabled && isRootReady(),
                        checking = false,
                        accountUserId = user.id,
                        accountName = user.name,
                        accountDisplayName = user.displayName,
                        pendingRequests = remaining,
                        autoAcceptedCount = st.autoAcceptedCount + newlyAutoAccepted,
                        lastError = null,
                        lastCheckedLabel = nowLabel()
                    )
                }
                PollOutcome(true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RateLimitException) {
                val msg = e.message ?: AppStrings.get(R.string.data_robloxfriendmonitor_477019, "请求过于频繁，稍后重试")
                _state.update { it.copy(checking = false, lastError = msg) }
                PollOutcome(false, rateLimited = true, errorMessage = msg)
            } catch (e: Exception) {
                val msg = e.message?.take(160) ?: AppStrings.get(R.string.data_robloxfriendmonitor_6aa3b4, "监测好友请求失败")
                _state.update { it.copy(checking = false, lastError = msg) }
                PollOutcome(false, errorMessage = msg)
            }
        }
    }
}

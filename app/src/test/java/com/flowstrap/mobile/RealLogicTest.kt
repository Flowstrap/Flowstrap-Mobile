package com.flowstrap.mobile

import com.flowstrap.mobile.data.real.ApkAssetPatcher
import com.flowstrap.mobile.data.real.GitHub
import com.flowstrap.mobile.data.real.LocalApkSigner
import com.flowstrap.mobile.data.real.ModArchive
import com.flowstrap.mobile.data.real.ReleaseFeed
import com.flowstrap.mobile.data.real.RootAssets
import com.flowstrap.mobile.data.real.TMP_FLAGS
import com.flowstrap.mobile.data.real.buildWriteSettingsScript
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.RobloxTarget
import com.flowstrap.mobile.ui.components.normalizeHexColor
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RealLogicTest {
    private val digest = "a".repeat(64)

    private fun releaseJson(withDigest: Boolean = true) = buildJsonArray {
        add(buildJsonObject {
            put("draft", false)
            put("prerelease", false)
            put("tag_name", "v0.2.0")
            put("body", "stable")
            put("assets", buildJsonArray {
                add(buildJsonObject {
                    put("name", "flowstrap-x86_64.apk")
                    put("browser_download_url", "https://github.com/a/x86.apk")
                    if (withDigest) put("digest", "sha256:$digest")
                })
                add(buildJsonObject {
                    put("name", "flowstrap-universal.apk")
                    put("browser_download_url", "https://github.com/a/universal.apk")
                    if (withDigest) put("digest", "sha256:$digest")
                })
                if (!withDigest) add(buildJsonObject {
                    put("name", "sha256sums.txt")
                    put("browser_download_url", "https://github.com/a/sums.txt")
                })
            })
        })
    }

    @Test
    fun releaseFeedPrefersUniversalOrMatchingAbiAndComparesChannels() {
        val item = ReleaseFeed.release(releaseJson(), AppUpdateChannel.STABLE, { error("not needed") }, "arm64-v8a")
        assertNotNull(item)
        assertTrue(item!!.url.endsWith("universal.apk"))
        assertFalse(ReleaseFeed.newer("0.2.0", "0.2.0"))
        assertTrue(ReleaseFeed.newer("0.2.0", "0.1.9"))
        assertFalse(ReleaseFeed.newer("0.2.0-alpha.1", "0.2.0"))
    }

    @Test
    fun releaseFeedRequiresChecksumWhenGithubDigestIsMissing() {
        val sums = "$digest  flowstrap-universal.apk\n"
        val item = ReleaseFeed.release(releaseJson(withDigest = false), AppUpdateChannel.STABLE, { sums }, "arm64-v8a")
        assertNotNull(item)
        assertEquals(digest, item!!.digest)
        assertThrows(IllegalArgumentException::class.java) {
            ReleaseFeed.release(releaseJson(withDigest = false), AppUpdateChannel.STABLE, { "" }, "arm64-v8a")
        }
    }

    @Test
    fun modArchiveExtractsAllowedAssetsAndRejectsZipSlip() {
        val root = Files.createTempDirectory("flowstrap-mod-").toFile()
        try {
            val zip = File(root, "valid.zip")
            ZipOutputStream(zip.outputStream()).use { output ->
                output.putNextEntry(ZipEntry("content/ui/click.png"))
                output.write(byteArrayOf(1, 2, 3))
                output.closeEntry()
            }
            assertEquals(1, ModArchive.extract(zip, "zip", File(root, "out")))
            assertTrue(File(root, "out/content/ui/click.png").isFile)

            val slip = File(root, "slip.zip")
            ZipOutputStream(slip.outputStream()).use { output ->
                output.putNextEntry(ZipEntry("../content/escape.png"))
                output.write(1)
                output.closeEntry()
            }
            assertThrows(IllegalArgumentException::class.java) {
                ModArchive.extract(slip, "zip", File(root, "bad"))
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun writeSettingsScriptSyncsTmpFirstAndUsesBooleanFrameRateProp() {
        val rootScript = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = true,
            fpsCap = 144
        )
        assertTrue(rootScript.contains(TMP_FLAGS))
        assertTrue(rootScript.contains("chcon u:object_r:shell_data_file:s0"))
        assertTrue(rootScript.contains("chown 2000:2000"))
        assertTrue(rootScript.contains("setprop debug.graphics.game_default_frame_rate.disabled true"))
        assertTrue(rootScript.contains("setprop persist.graphics.game_default_frame_rate.enabled false"))
        assertTrue(rootScript.contains("cmd game reset 'com.roblox.client'"))
        assertTrue(rootScript.contains("cmd game mode performance 'com.roblox.client'"))
        assertFalse(rootScript.contains("cmd game set --mode performance"))
        assertTrue(rootScript.contains("files/exe/ClientSettings"))
        assertTrue(rootScript.contains("files/appData/ClientSettings"))
        assertTrue(rootScript.contains("GlobalBasicSettings_13.xml"))
        assertTrue(rootScript.contains("FramerateCap"))
        assertTrue(rootScript.contains("[^<]*</int>"))
        assertTrue(rootScript.contains("name=\"FramerateCap\">-?[0-9]+<"))
        assertTrue(rootScript.contains("am force-stop 'com.roblox.client'"))
        assertTrue(rootScript.contains("/data/data/com.roblox.client"))
        assertFalse(rootScript.contains("目标目录不存在或不安全"))
        assertEquals(
            listOf("/system/bin/su", "-mm", "-c", "id"),
            com.flowstrap.mobile.data.real.buildRootShellCommand("/system/bin/su", "id", useMountMaster = true)
        )
        assertEquals(
            listOf("/system/bin/su", "-c", "id"),
            com.flowstrap.mobile.data.real.buildRootShellCommand("/system/bin/su", "id", useMountMaster = false)
        )

        val shellScript = buildWriteSettingsScript(
            pkg = RobloxTarget.VNG.packageName,
            byteSize = 32,
            cap = 0,
            user = 0,
            root = false,
            fpsCap = 0
        )
        assertTrue(shellScript.contains("setprop debug.graphics.game_default_frame_rate.disabled false"))
        assertTrue(shellScript.contains("setprop persist.graphics.game_default_frame_rate.enabled true"))
        assertTrue(shellScript.contains("files/exe/ClientSettings"))
        assertTrue(shellScript.contains("/storage/emulated/0/Android/data/com.roblox.client.vnggames"))

        assertEquals(
            120,
            com.flowstrap.mobile.data.real.extractTargetFps("""{"DFIntTaskSchedulerTargetFps":"120"}""".toByteArray())
        )

        assertThrows(IllegalArgumentException::class.java) {
            buildWriteSettingsScript("com.evil.app", 32, 0, 0, true)
        }
    }

    @Test
    fun dailyFeedUsesNightlyLinkForAnonymousArtifactDownloads() {
        val artifacts = buildJsonObject {
            put("artifacts", buildJsonArray {
                add(buildJsonObject {
                    put("id", 987654L)
                    put("name", "flowstrap-android-v0.2.0-alpha+daily.12.1.2026-12-22")
                    put("expired", false)
                    put("digest", "sha256:$digest")
                    put("workflow_run", buildJsonObject { put("id", 555L) })
                })
            })
        }
        val daily = ReleaseFeed.daily(artifacts, setOf("555"), "Flowstrap/Flowstrap-Mobile")
        assertNotNull(daily)
        assertEquals("https://nightly.link/Flowstrap/Flowstrap-Mobile/actions/artifacts/987654.zip", daily!!.url)
        assertEquals(digest, daily.digest)
    }

    @Test
    fun apkAssetPatcherReplacesAssetsPreservingStoredAlignmentAndScriptsUseBindMount() {
        val root = Files.createTempDirectory("flowstrap-apk-").toFile()
        try {
            val baseApk = File(root, "base.apk")
            val libBytes = ByteArray(128) { 0x5A }
            val arscBytes = ByteArray(64) { 0x33 }
            val oldFont = "OLD_FONT".toByteArray()
            java.util.zip.ZipOutputStream(baseApk.outputStream()).use { zos ->
                val soEntry = ZipEntry("lib/arm64-v8a/libroblox.so").apply {
                    method = ZipEntry.STORED
                    size = libBytes.size.toLong()
                    compressedSize = libBytes.size.toLong()
                    crc = java.util.zip.CRC32().apply { update(libBytes) }.value
                }
                zos.putNextEntry(soEntry); zos.write(libBytes); zos.closeEntry()

                val arscEntry = ZipEntry("resources.arsc").apply {
                    method = ZipEntry.STORED
                    size = arscBytes.size.toLong()
                    compressedSize = arscBytes.size.toLong()
                    crc = java.util.zip.CRC32().apply { update(arscBytes) }.value
                }
                zos.putNextEntry(arscEntry); zos.write(arscBytes); zos.closeEntry()

                zos.putNextEntry(ZipEntry("assets/content/fonts/BuilderSans.ttf"))
                zos.write(oldFont); zos.closeEntry()
            }

            assertTrue(ApkAssetPatcher.containsRobloxAssets(baseApk))
            val newFont = File(root, "custom.ttf").apply { writeBytes("NEW_CUSTOM_FONT_BYTES".toByteArray()) }
            val newCursor = File(root, "cursor.png").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
            val outApk = File(root, "patched.apk")

            val count = ApkAssetPatcher.patch(
                baseApk = baseApk,
                outApk = outApk,
                replacements = mapOf(
                    "assets/content/fonts/BuilderSans.ttf" to newFont,
                    "assets/content/textures/Cursors/KeyboardMouse/ArrowCursor.png" to newCursor
                )
            )
            assertEquals(2, count)

            java.util.zip.ZipFile(outApk).use { zip ->
                assertEquals(ZipEntry.STORED, zip.getEntry("lib/arm64-v8a/libroblox.so").method)
                assertEquals(ZipEntry.STORED, zip.getEntry("resources.arsc").method)
                val fontBytes = zip.getInputStream(zip.getEntry("assets/content/fonts/BuilderSans.ttf")).readBytes()
                assertEquals("NEW_CUSTOM_FONT_BYTES", fontBytes.decodeToString())
                val cursorBytes = zip.getInputStream(zip.getEntry("assets/content/textures/Cursors/KeyboardMouse/ArrowCursor.png")).readBytes()
                assertEquals(4, cursorBytes.size)
            }

            val mountScript = RootAssets.buildMountScript(
                RobloxTarget.GLOBAL.packageName,
                "/data/app/~~abc==/com.roblox.client-xyz==/base.apk",
                "/data/user/0/com.flowstrap.mobile/cache/mod-build/patched.apk"
            )
            assertTrue(mountScript.contains("nsenter -t 1 -m --"))
            assertTrue(mountScript.contains("am force-stop"))
            assertTrue(mountScript.contains("mount -o bind"))
            assertFalse(mountScript.contains("请先退出 Roblox"))
            assertFalse(mountScript.contains("请先打开一次 Roblox"))

            val restoreScript = RootAssets.buildRestoreScript(
                RobloxTarget.GLOBAL.packageName,
                "/data/app/~~abc==/com.roblox.client-xyz==/base.apk"
            )
            assertTrue(restoreScript.contains("unmount_all"))
            assertTrue(restoreScript.contains("am force-stop"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun githubDomesticAccelerationCandidatesAndUntrustedRejection() {
        val rawUrl = "https://raw.githubusercontent.com/klikos-modloader/marketplace/abcdef1234/mods/pack.zip"
        val rawCandidates = GitHub.candidates(rawUrl)
        assertEquals(
            listOf(
                GitHub.flowstrapProxyUrl(rawUrl),
                "https://fastly.jsdelivr.net/gh/klikos-modloader/marketplace@abcdef1234/mods/pack.zip",
                "https://gh-proxy.org/$rawUrl",
                "https://cdn.jsdelivr.net/gh/klikos-modloader/marketplace@abcdef1234/mods/pack.zip",
                "https://cdn.gh-proxy.org/$rawUrl",
                rawUrl
            ),
            rawCandidates
        )

        val apiUrl = "https://api.github.com/repos/klikos-modloader/marketplace/git/trees/main?recursive=1"
        val apiCandidates = GitHub.candidates(apiUrl)
        assertEquals(
            listOf(
                GitHub.flowstrapProxyUrl(apiUrl),
                "https://gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                apiUrl
            ),
            apiCandidates
        )

        val releaseUrl = "https://github.com/Flowstrap/Flowstrap-Mobile/releases/download/v0.2.0/app.apk"
        val releaseCandidates = GitHub.candidates(releaseUrl)
        assertEquals(GitHub.flowstrapProxyUrl(releaseUrl), releaseCandidates.first())
        assertEquals("https://cdn.gh-proxy.org/$releaseUrl", releaseCandidates[1])
        assertEquals(releaseUrl, releaseCandidates.last())

        val dailyUrl = "https://nightly.link/Flowstrap/Flowstrap-Mobile/actions/artifacts/17819970181.zip"
        val dailyApiZip = "https://api.github.com/repos/Flowstrap/Flowstrap-Mobile/actions/artifacts/17819970181/zip"
        val dailyCandidates = GitHub.candidates(dailyUrl)
        assertEquals(GitHub.flowstrapProxyUrl(dailyUrl), dailyCandidates[0])
        assertEquals("https://cdn.gh-proxy.org/$dailyApiZip", dailyCandidates[1])
        assertEquals("https://gh-proxy.org/$dailyApiZip", dailyCandidates[2])
        assertEquals("https://hk.gh-proxy.org/$dailyApiZip", dailyCandidates[3])
        assertEquals(dailyUrl, dailyCandidates.last())

        val googleFontUrl = "https://raw.githubusercontent.com/google/fonts/ba5b6e57f9ba58c967fbe54dafb5eaa12fcc77c9/ofl/inter/Inter%5Bopsz%2Cwght%5D.ttf"
        assertEquals(GitHub.flowstrapProxyUrl(googleFontUrl), GitHub.candidates(googleFontUrl).first())
        val unpinnedFontUrl = "https://raw.githubusercontent.com/google/fonts/main/ofl/inter/Inter.ttf"
        assertFalse(GitHub.candidates(unpinnedFontUrl).any { it.contains("dl.flowstrap.app") })

        val otherRepoRelease = "https://github.com/other/repo/releases/download/v1.0.0/file.zip"
        assertFalse(GitHub.candidates(otherRepoRelease).any { it.contains("dl.flowstrap.app") })
        assertEquals("Flowstrap CDN", GitHub.routeLabel(GitHub.flowstrapProxyUrl(releaseUrl)))

        val crdApkUrl = "https://github.com/Yatmt/CRD-APK/releases/download/2.750.2046/roblox.apk"
        assertEquals(GitHub.flowstrapProxyUrl(crdApkUrl), GitHub.candidates(crdApkUrl).first())
        val crdApiUrl = "https://api.github.com/repos/Yatmt/CRD-APK/releases?per_page=10"
        assertEquals(GitHub.flowstrapProxyUrl(crdApiUrl), GitHub.candidates(crdApiUrl).first())

        val chunks = GitHub.computeChunkRanges(13_554_784L, 4)
        assertEquals(4, chunks.size)
        assertEquals(0L, chunks.first().first)
        assertEquals(13_554_783L, chunks.last().last)
        assertEquals(13_554_784L, chunks.sumOf { it.last - it.first + 1L })

        assertThrows(IllegalArgumentException::class.java) {
            GitHub.candidates("https://evil.example.com/payload.zip")
        }
        assertThrows(IllegalArgumentException::class.java) {
            GitHub.candidates("http://raw.githubusercontent.com/a/b/c/d")
        }
    }

    @Test
    fun customMonetSeedWithSpec2025ExpressivePreservesChosenPrimaryHue() {
        assertEquals("#177C89", normalizeHexColor(" 177c89 "))
        assertEquals("#FF3366", normalizeHexColor("#f36"))
        assertEquals("#E91E63", normalizeHexColor("#FFE91E63"))

        val seed = Color(0xFF177C89)
        val seedHue = Hct.fromInt(seed.toArgb()).hue
        val spec2025 = dynamicColorScheme(
            seedColor = seed,
            isDark = true,
            style = PaletteStyle.Expressive,
            specVersion = ColorSpec.SpecVersion.SPEC_2025
        )
        val primaryHue = Hct.fromInt(spec2025.primary.toArgb()).hue
        val hueDiff = kotlin.math.abs(primaryHue - seedHue).let { kotlin.math.min(it, 360.0 - it) }
        assertTrue("SPEC_2025 Expressive primary hue ($primaryHue) should match chosen seed hue ($seedHue)", hueDiff < 20.0)
    }

    @Test
    fun overlayTelemetryParsesSurfaceFlingerLatencyAndSysfsFps() {
        val base = 100_000_000_000L
        val step120Hz = 8_333_333L
        val sfOut = buildString {
            appendLine(step120Hz.toString())
            for (i in 0..60) {
                val ts = base + i * step120Hz
                appendLine("$ts\t$ts\t${ts + 1000}")
            }
        }
        val fps = com.flowstrap.mobile.overlay.OverlayTelemetry.parseSurfaceFlingerLatencyFps(sfOut, nowMonoNs = base + 60 * step120Hz)
        assertNotNull(fps)
        assertTrue("Expected ~120 FPS, got $fps", fps!! in 118..122)

        // Verify BLAST layer selection ignores `Background for` and picks the active rendering surface
        val sfList = """
            RequestedLayerState{5ae2c51 SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain](BLAST)#37527 parentId=37526}
            RequestedLayerState{5ae2c51 SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain]#37526 parentId=37525}
            RequestedLayerState{Background for 5ae2c51 SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain]#37528 parentId=37526}
        """.trimIndent()
        assertEquals(
            "5ae2c51 SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain](BLAST)#37527",
            com.flowstrap.mobile.overlay.OverlayTelemetry.pickRobloxBlastLayer(sfList, "com.roblox.client")
        )

        val islandJson = com.flowstrap.mobile.overlay.HyperOsIsland.buildFocusParamJson(touchLocked = true, fpsLabel = "47 FPS")
        assertTrue(islandJson.contains("\"param_v2\""))
        assertTrue(islandJson.contains("\"param_island\""))
        assertTrue(islandJson.contains("\"miui.focus.action_unlock\""))
        assertTrue(islandJson.contains("解除穿透"))

        val hiddenIslandJson = com.flowstrap.mobile.overlay.HyperOsIsland.buildFocusParamJson(
            touchLocked = false,
            fpsLabel = "60 FPS",
            hudHidden = true
        )
        assertTrue(hiddenIslandJson.contains("已隐藏"))
        assertTrue(hiddenIslandJson.contains("显示叠加层"))

        assertEquals(144, com.flowstrap.mobile.overlay.OverlayTelemetry.parseSysfsFps("fps: 143.9 duration:1000"))
        assertEquals(60, com.flowstrap.mobile.overlay.OverlayTelemetry.parseSysfsFps("60"))
        assertEquals(
            "3e4bf2e com.roblox.client/com.roblox.client.ActivityNativeMain#36764",
            com.flowstrap.mobile.overlay.OverlayTelemetry.extractSurfaceFlingerLayerName(
                "RequestedLayerState{3e4bf2e com.roblox.client/com.roblox.client.ActivityNativeMain#36764 parentId=36761}"
            )
        )
        assertEquals("05:42", com.flowstrap.mobile.overlay.formatSessionDuration(342))
        assertEquals("1:02:03", com.flowstrap.mobile.overlay.formatSessionDuration(3723))

        val nowMs = java.time.Instant.parse("2026-12-22T18:08:00Z").toEpochMilli()
        val joinedLog = """
            2026-12-22T18:07:55.982Z,5.98,abc,6,Info [DFLog::NetworkClient] Transport selection: DatacenterId=26184
            2026-12-22T18:07:55.982Z,5.98,abc,7 [FLog::Network] UDMUX Address = 128.116.2.33, Port = 55964 | RCC Server Address = 10.37.2.72, Port = 55964
            2026-12-22T18:07:56.785Z,6.78,abc,6,Info [DFLog::NetworkClient] Connection accepted from 128.116.2.33|55964
            2026-12-22T18:07:58.000Z,8.00,abc,6 [DFLog::NetworkClient] Network Ping: 64.4 ms
        """.trimIndent()
        val joined = com.flowstrap.mobile.overlay.OverlayTelemetry.parseRobloxPlayerLog(joinedLog, nowMs)
        assertTrue(joined.inGame)
        assertEquals("128.116.2.33", joined.serverIp)
        assertEquals("26184", joined.datacenterId)
        assertEquals(64, joined.logPingMs)
        assertEquals("128.116.2.3", com.flowstrap.mobile.overlay.OverlayTelemetry.robloxPopEdgeIp("128.116.2.33"))
        assertEquals(null, com.flowstrap.mobile.overlay.OverlayTelemetry.robloxPopEdgeIp("10.0.0.1"))

        val leftLog = joinedLog + "\n2026-12-22T18:08:40.073Z,50.07,abc,6,Info [DFLog::NetworkClient] Client:Disconnect"
        val left = com.flowstrap.mobile.overlay.OverlayTelemetry.parseRobloxPlayerLog(leftLog, nowMs)
        assertFalse(left.inGame)
        assertEquals(null, left.serverIp)
    }

    @Test
    fun friendMonitorParsesRobloxApiEnforcesAllowlistAndHandlesCsrfRetry() {
        // 1. Strict HTTPS host allowlist
        val okUsers = com.flowstrap.mobile.data.real.RobloxFriendsApi.validateUrl(
            "https://users.roblox.com/v1/users/authenticated"
        )
        assertEquals("users.roblox.com", okUsers.host)
        val okFriends = com.flowstrap.mobile.data.real.RobloxFriendsApi.validateUrl(
            "https://friends.roblox.com/v1/my/friends/requests?sortOrder=Desc&limit=25"
        )
        assertEquals("friends.roblox.com", okFriends.host)
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.RobloxFriendsApi.validateUrl("http://friends.roblox.com/v1/my/friends/requests")
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.RobloxFriendsApi.validateUrl("https://evil.roblox.com.attacker.net/v1/users")
        }

        // 2. Parse authenticated user & incoming friend requests
        val authed = com.flowstrap.mobile.data.real.RobloxFriendsApi.parseAuthenticatedUser(
            """{"id":12345678,"name":"Yatmt","displayName":"Yatmt Display"}"""
        )
        assertEquals(12345678L, authed.id)
        assertEquals("Yatmt", authed.name)
        assertEquals("Yatmt Display", authed.displayName)

        val requests = com.flowstrap.mobile.data.real.RobloxFriendsApi.parseFriendRequests(
            """
            {
              "data": [
                {
                  "id": 998877,
                  "name": "PlayerOne",
                  "displayName": "Player One",
                  "friendRequest": {
                    "sentAt": "2026-12-24T05:10:00Z",
                    "senderId": 998877,
                    "originSourceType": "InGame"
                  }
                }
              ]
            }
            """.trimIndent()
        )
        assertEquals(1, requests.size)
        assertEquals(998877L, requests.first().userId)
        assertEquals("PlayerOne", requests.first().username)
        assertEquals("Player One", requests.first().displayName)
        assertEquals("InGame", requests.first().originSource)

        // 3. CSRF 403 retry logic
        var capturedToken: String? = null
        var attempts = 0
        val outcome = com.flowstrap.mobile.data.real.RobloxFriendsApi.executeWithCsrfRetry(
            initialToken = null,
            onTokenUpdated = { capturedToken = it }
        ) { token ->
            attempts++
            if (token == null) {
                com.flowstrap.mobile.data.real.RobloxFriendsApi.HttpOutcome(403, "", "csrf_abc_123")
            } else {
                assertEquals("csrf_abc_123", token)
                com.flowstrap.mobile.data.real.RobloxFriendsApi.HttpOutcome(200, "{}", null)
            }
        }
        assertEquals(2, attempts)
        assertEquals(200, outcome.code)
        assertEquals("csrf_abc_123", capturedToken)

        // 4. Root WebView Cookies extraction script security checks
        val script = com.flowstrap.mobile.data.real.RootRobloxSessionExtractor.buildExtractCookiesScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            userId = 0,
            tempDirPath = "/data/user/0/com.flowstrap.mobile/cache/fs-session-test",
            appUid = 10323
        )
        assertTrue(script.contains("/data/user/0/com.roblox.client/app_webview/Default"))
        assertTrue(script.contains("Cookies-wal"))
        assertTrue(script.contains("chmod 600"))
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.RootRobloxSessionExtractor.buildExtractCookiesScript(
                pkg = "com.evil.client",
                userId = 0,
                tempDirPath = "/data/user/0/com.flowstrap.mobile/cache/x",
                appUid = 10323
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.RootRobloxSessionExtractor.buildExtractCookiesScript(
                pkg = RobloxTarget.GLOBAL.packageName,
                userId = 0,
                tempDirPath = "/sdcard/unsafe",
                appUid = 10323
            )
        }

        // 5. HyperOS Super Island friend request payload
        val manualIsland = com.flowstrap.mobile.overlay.HyperOsIsland.buildFriendRequestFocusParamJson(
            displayName = "Alice",
            username = "alice_rblx",
            autoAccepted = false
        )
        assertTrue(manualIsland.contains("新的好友请求"))
        assertTrue(manualIsland.contains("miui.focus.action_friend_accept"))
        val autoIsland = com.flowstrap.mobile.overlay.HyperOsIsland.buildFriendRequestFocusParamJson(
            displayName = "Alice",
            username = "alice_rblx",
            autoAccepted = true
        )
        assertTrue(autoIsland.contains("已自动同意好友"))
        assertFalse(autoIsland.contains("miui.focus.action_friend_accept"))
    }

    @Test
    fun unlimitedFpsUses9999AcrossEngineMergeFlagsAndRootScript() {
        val unlimited = com.flowstrap.mobile.domain.model.EngineConfig(
            fpsCap = com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS
        )
        val merged = com.flowstrap.mobile.domain.ClientSettings.merge(unlimited, emptyList())
        assertEquals("9999", merged["DFIntTaskSchedulerTargetFps"].toString())
        assertEquals("false", merged["FFlagEnableAndroidVsync"].toString())
        assertEquals("false", merged["FFlagTaskSchedulerLimitTargetFpsTo2402"].toString())

        val syncedFlags = com.flowstrap.mobile.domain.ClientSettings.syncEngineToFlags(unlimited, emptyList())
        val derived = com.flowstrap.mobile.domain.ClientSettings.deriveEngineFromFlags(
            com.flowstrap.mobile.domain.model.EngineConfig(),
            syncedFlags
        )
        assertEquals(9999, derived.fpsCap)
        assertTrue(derived.unlockAndroid60HzCap)

        val bytes = merged.toString().toByteArray()
        assertEquals(9999, com.flowstrap.mobile.data.real.extractTargetFps(bytes))
        val script = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = bytes.size,
            cap = 1,
            user = 0,
            root = true,
            fpsCap = 9999
        )
        assertTrue(script.contains("9999"))

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.domain.ClientSettings.merge(
                com.flowstrap.mobile.domain.model.EngineConfig(fpsCap = 361),
                emptyList()
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            buildWriteSettingsScript(
                pkg = RobloxTarget.GLOBAL.packageName,
                byteSize = bytes.size,
                cap = 1,
                user = 0,
                root = true,
                fpsCap = 10000
            )
        }
    }

    @Test
    fun shellModeFpsScriptUsesGameSetFpsAndVerifiesPropertiesHonesty() {
        val fps120 = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = false,
            fpsCap = 120
        )
        assertTrue(fps120.contains("cmd game set --fps 120 'com.roblox.client'"))
        assertTrue(fps120.contains("setprop debug.graphics.game_default_frame_rate.disabled true"))
        assertTrue(fps120.contains("shell:fps:120"))
        assertTrue(fps120.contains("shell:unlock"))
        assertTrue(fps120.contains("shell:limited"))

        val unlimited = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = false,
            fpsCap = com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS
        )
        assertTrue(unlimited.contains("cmd game set --fps 0 'com.roblox.client'"))
        assertTrue(unlimited.contains("cmd game mode performance 'com.roblox.client'"))
        assertTrue(unlimited.contains("shell:unlock"))
        assertTrue(unlimited.contains("shell:limited"))

        val reset = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 32,
            cap = 0,
            user = 0,
            root = false,
            fpsCap = 0
        )
        assertTrue(reset.contains("cmd game set --fps 0 'com.roblox.client'"))
        assertTrue(reset.contains("cmd game mode standard 'com.roblox.client'"))
        assertTrue(reset.contains("shell:reset"))
    }

    @Test
    fun helperStatusCanPatchAppDataOnlyForRootOrRootShizuku() {
        val base = com.flowstrap.mobile.domain.model.HelperStatus(
            mode = com.flowstrap.mobile.domain.model.PrivilegeMode.NONE,
            helperRunning = false,
            shizukuInstalled = true,
            shizukuRunning = true
        )
        assertFalse(base.canPatchAppData)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ADB_HELPER, privilegedUid = 2000).canPatchAppData)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = 2000).canPatchAppData)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = null).canPatchAppData)
        assertTrue(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = 0).canPatchAppData)
        assertTrue(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ROOT, privilegedUid = 0).canPatchAppData)
        assertTrue(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ROOT, privilegedUid = null).canPatchAppData)

        assertFalse(base.isNonRootShizuku)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ADB_HELPER, privilegedUid = 2000).isNonRootShizuku)
        assertTrue(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = 2000).isNonRootShizuku)
        assertTrue(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = null).isNonRootShizuku)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.SHIZUKU, privilegedUid = 0).isNonRootShizuku)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ROOT, privilegedUid = 0).isNonRootShizuku)
        assertFalse(base.copy(mode = com.flowstrap.mobile.domain.model.PrivilegeMode.ROOT, privilegedUid = null).isNonRootShizuku)
    }

    private fun readZipDataOffset(apk: File, entryName: String): Long {
        val bytes = apk.readBytes()
        fun u16(off: Int) = (bytes[off].toInt() and 0xFF) or ((bytes[off + 1].toInt() and 0xFF) shl 8)
        fun u32(off: Int) = ((bytes[off].toLong() and 0xFF) or
            ((bytes[off + 1].toLong() and 0xFF) shl 8) or
            ((bytes[off + 2].toLong() and 0xFF) shl 16) or
            ((bytes[off + 3].toLong() and 0xFF) shl 24))
        var eocd = -1
        for (i in bytes.size - 22 downTo maxOf(0, bytes.size - 65558)) {
            if (u32(i) == 0x06054b50L) {
                eocd = i
                break
            }
        }
        if (eocd < 0) return -1L
        val cdCount = u16(eocd + 10)
        var pos = u32(eocd + 16).toInt()
        repeat(cdCount) {
            if (pos + 46 > bytes.size || u32(pos) != 0x02014b50L) return -1L
            val nameLen = u16(pos + 28)
            val extraLen = u16(pos + 30)
            val commentLen = u16(pos + 32)
            val localOffset = u32(pos + 42).toInt()
            val name = String(bytes, pos + 46, nameLen, Charsets.UTF_8)
            if (name == entryName) {
                val lfhNameLen = u16(localOffset + 26)
                val lfhExtraLen = u16(localOffset + 28)
                return (localOffset + 30 + lfhNameLen + lfhExtraLen).toLong()
            }
            pos += 46 + nameLen + extraLen + commentLen
        }
        return -1L
    }

    @Test
    fun localApkSignerPersistsCertificateAndVerifiesPatchedSplitApks() {
        val root = Files.createTempDirectory("flowstrap-repack-test").toFile()
        try {
            val signingDir = File(root, "signing")
            val signer1 = LocalApkSigner(signingDir)
            val sha1 = signer1.certSha256()
            val signer2 = LocalApkSigner(signingDir)
            val sha2 = signer2.certSha256()
            assertEquals(64, sha1.length)
            assertEquals(sha1, sha2)

            val baseApk = File(root, "base.apk")
            val splitAbiApk = File(root, "split_config.arm64_v8a.apk")
            val newFont = File(root, "CustomFont.ttf").apply { writeText("FLOWSTRAP_CUSTOM_FONT") }
            val patchedBase = File(root, "base-patched.apk")
            val patchedSplit = File(root, "split-patched.apk")
            val signedBase = File(root, "base-signed.apk")
            val signedSplit = File(root, "split-signed.apk")

            fun writeStored(zos: ZipOutputStream, name: String, data: ByteArray) {
                val crc = java.util.zip.CRC32().apply { update(data) }.value
                zos.putNextEntry(ZipEntry(name).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    compressedSize = data.size.toLong()
                    this.crc = crc
                })
                zos.write(data)
                zos.closeEntry()
            }

            ZipOutputStream(baseApk.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(byteArrayOf(0x03, 0x00, 0x08, 0x00, 0x10, 0x00, 0x00, 0x00))
                zos.closeEntry()
                writeStored(zos, "resources.arsc", ByteArray(64) { 0x22 })
                zos.putNextEntry(ZipEntry("assets/content/fonts/BuilderSans.ttf"))
                zos.write("OLD_FONT".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("META-INF/MANIFEST.MF"))
                zos.write("Manifest-Version: 1.0\r\n".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("META-INF/CERT.SF"))
                zos.write("Signature-Version: 1.0\r\n".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
                zos.write(byteArrayOf(0x30, 0x03, 0x01, 0x01, 0x00))
                zos.closeEntry()
            }

            ZipOutputStream(splitAbiApk.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(byteArrayOf(0x03, 0x00, 0x08, 0x00, 0x10, 0x00, 0x00, 0x00))
                zos.closeEntry()
                writeStored(zos, "lib/arm64-v8a/libroblox.so", ByteArray(128) { 0x7F })
                zos.putNextEntry(ZipEntry("META-INF/CERT.SF"))
                zos.write("old".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("META-INF/CERT.RSA"))
                zos.write(byteArrayOf(0x30, 0x00))
                zos.closeEntry()
            }

            val replaced = ApkAssetPatcher.patch(
                baseApk = baseApk,
                outApk = patchedBase,
                replacements = mapOf("assets/content/fonts/BuilderSans.ttf" to newFont),
                stripSignatureEntries = true
            )
            assertEquals(1, replaced)
            assertEquals(0L, readZipDataOffset(patchedBase, "resources.arsc") % 4L)

            ApkAssetPatcher.patch(
                baseApk = splitAbiApk,
                outApk = patchedSplit,
                replacements = emptyMap(),
                stripSignatureEntries = true
            )
            assertEquals(0L, readZipDataOffset(patchedSplit, "lib/arm64-v8a/libroblox.so") % 16384L)

            signer1.signApk(patchedBase, signedBase, minSdkVersion = 24)
            signer1.signApk(patchedSplit, signedSplit, minSdkVersion = 24)

            java.util.zip.ZipFile(signedBase).use { zip ->
                val fontText = zip.getInputStream(zip.getEntry("assets/content/fonts/BuilderSans.ttf")).readBytes().decodeToString()
                assertEquals("FLOWSTRAP_CUSTOM_FONT", fontText)
                assertEquals(null, zip.getEntry("META-INF/CERT.SF"))
                assertEquals(null, zip.getEntry("META-INF/CERT.RSA"))
            }

            val vBase = com.android.apksig.ApkVerifier.Builder(signedBase).setMinCheckedPlatformVersion(24).build().verify()
            val vSplit = com.android.apksig.ApkVerifier.Builder(signedSplit).setMinCheckedPlatformVersion(24).build().verify()
            assertTrue("base verify failed: ${vBase.errors}", vBase.isVerified)
            assertTrue("split verify failed: ${vSplit.errors}", vSplit.isVerified)
            assertEquals(
                vBase.v2SchemeSigners.first().certificate.encoded.toList(),
                vSplit.v2SchemeSigners.first().certificate.encoded.toList()
            )
            assertEquals(0L, readZipDataOffset(signedSplit, "lib/arm64-v8a/libroblox.so") % 16384L)
        } finally {
            root.deleteRecursively()
        }
    }

    private fun buildMinimalBinaryAxml(pkg: String): ByteArray {
        val strings = listOf(
            "name",
            "http://schemas.android.com/apk/res/android",
            "manifest",
            "package",
            pkg,
            "application"
        )
        val strOut = java.io.ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { i, s ->
            offsets[i] = strOut.size()
            val utf8 = s.toByteArray(Charsets.UTF_8)
            strOut.write(s.length)
            strOut.write(utf8.size)
            strOut.write(utf8)
            strOut.write(0)
        }
        while (strOut.size() % 4 != 0) strOut.write(0)
        val strBytes = strOut.toByteArray()
        val poolHeader = 28
        val stringsStart = poolHeader + offsets.size * 4
        val poolSize = stringsStart + strBytes.size
        val pool = java.nio.ByteBuffer.allocate(poolSize).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001); putShort(28); putInt(poolSize)
            putInt(strings.size); putInt(0); putInt(0x0100); putInt(stringsStart); putInt(0)
            offsets.forEach { putInt(it) }
            put(strBytes)
        }.array()

        val resMap = java.nio.ByteBuffer.allocate(12).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0180); putShort(8); putInt(12)
            putInt(0x01010003) // android:name
        }.array()

        val startNs = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0100); putShort(16); putInt(24); putInt(1); putInt(-1); putInt(-1); putInt(1)
        }.array()
        val startManifest = java.nio.ByteBuffer.allocate(56).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0102); putShort(16); putInt(56); putInt(2); putInt(-1)
            putInt(-1); putInt(2); putShort(20); putShort(20); putShort(1); putShort(0); putShort(0); putShort(0)
            putInt(-1); putInt(3); putInt(4); putShort(8); put(0); put(0x03); putInt(4)
        }.array()
        val startApp = java.nio.ByteBuffer.allocate(36).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0102); putShort(16); putInt(36); putInt(3); putInt(-1)
            putInt(-1); putInt(5); putShort(20); putShort(20); putShort(0); putShort(0); putShort(0); putShort(0)
        }.array()
        val endApp = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0103); putShort(16); putInt(24); putInt(4); putInt(-1); putInt(-1); putInt(5)
        }.array()
        val endManifest = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0103); putShort(16); putInt(24); putInt(5); putInt(-1); putInt(-1); putInt(2)
        }.array()
        val endNs = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0101); putShort(16); putInt(24); putInt(5); putInt(-1); putInt(-1); putInt(1)
        }.array()

        val body = listOf(pool, resMap, startNs, startManifest, startApp, endApp, endManifest, endNs)
        val total = 8 + body.sumOf { it.size }
        return java.nio.ByteBuffer.allocate(total).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0003); putShort(8); putInt(total)
            body.forEach { put(it) }
        }.array()
    }

    @Test
    fun axmlManifestPatcherInjectsProviderAndApkVerifierPassesWithFpsHookDex() {
        val root = Files.createTempDirectory("flowstrap-fpshook-test").toFile()
        try {
            val rawManifest = buildMinimalBinaryAxml(RobloxTarget.GLOBAL.packageName)
            assertFalse(com.flowstrap.mobile.data.real.AxmlManifestPatcher.containsProvider(rawManifest))

            val patched = com.flowstrap.mobile.data.real.AxmlManifestPatcher.injectFpsHookProvider(
                rawManifest,
                RobloxTarget.GLOBAL.packageName
            )
            assertTrue(com.flowstrap.mobile.data.real.AxmlManifestPatcher.containsProvider(patched))

            // Idempotent
            val patchedAgain = com.flowstrap.mobile.data.real.AxmlManifestPatcher.injectFpsHookProvider(
                patched,
                RobloxTarget.GLOBAL.packageName
            )
            assertEquals(patched.size, patchedAgain.size)

            val apkIn = File(root, "in.apk")
            val apkPatched = File(root, "patched.apk")
            val apkSigned = File(root, "signed.apk")
            ZipOutputStream(apkIn.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(rawManifest)
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("classes.dex"))
                zos.write(byteArrayOf(0x64, 0x65, 0x78, 0x0A))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("classes2.dex"))
                zos.write(byteArrayOf(0x64, 0x65, 0x78, 0x0A))
                zos.closeEntry()
            }

            assertEquals("classes3.dex", ApkAssetPatcher.nextDexEntryName(apkIn))
            val manifestFile = File(root, "AndroidManifest.xml").apply { writeBytes(patched) }
            val fakeDex = File(root, "fps_hook.dex").apply { writeBytes(byteArrayOf(0x64, 0x65, 0x78, 0x0A)) }
            val fpsTxt = File(root, "fps.txt").apply { writeText("120") }

            val count = ApkAssetPatcher.patch(
                baseApk = apkIn,
                outApk = apkPatched,
                replacements = mapOf(
                    "AndroidManifest.xml" to manifestFile,
                    "classes3.dex" to fakeDex,
                    "assets/flowstrap_fps_cap.txt" to fpsTxt
                ),
                stripSignatureEntries = true
            )
            assertEquals(3, count)

            val signer = LocalApkSigner(File(root, "signing"))
            signer.signApk(apkPatched, apkSigned, minSdkVersion = 24)

            val verified = com.android.apksig.ApkVerifier.Builder(apkSigned)
                .setMinCheckedPlatformVersion(24)
                .build()
                .verify()
            assertTrue("verify failed: ${verified.errors}", verified.isVerified)

            java.util.zip.ZipFile(apkSigned).use { zip ->
                val outManifest = zip.getInputStream(zip.getEntry("AndroidManifest.xml")).readBytes()
                assertTrue(com.flowstrap.mobile.data.real.AxmlManifestPatcher.containsProvider(outManifest))
                assertNotNull(zip.getEntry("classes3.dex"))
                assertEquals(
                    "120",
                    zip.getInputStream(zip.getEntry("assets/flowstrap_fps_cap.txt")).readBytes().decodeToString()
                )
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun preferredInstallerPrioritizesInstallerXRevivedAndSkipsChineseOemStockInstallers() {
        val miui = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "com.miui.packageinstaller",
            activityName = "com.miui.packageinstaller.InstallStart",
            label = "应用包管理组件",
            isSystemApp = true
        )
        val stock = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "com.android.packageinstaller",
            activityName = "com.android.packageinstaller.InstallStart",
            label = "Package Installer",
            isSystemApp = true
        )
        val installerX = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "com.rosan.installer.x",
            activityName = "com.rosan.installer.ui.activity.InstallerActivity",
            label = "InstallerX"
        )
        val installerXRevived = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "com.rosan.installer.x.revived",
            activityName = "com.rosan.installer.ui.activity.InstallerActivity",
            label = "InstallerX Revived"
        )
        val customFork = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "io.example.myinstaller",
            activityName = "com.rosan.installer.ui.activity.InstallerActivity",
            label = "InstallerX Custom"
        )
        val otherThirdParty = com.flowstrap.mobile.data.real.InstallerCandidate(
            packageName = "com.example.custominstaller",
            activityName = "com.example.custominstaller.InstallActivity",
            label = "Custom Installer"
        )

        assertEquals(
            installerXRevived,
            com.flowstrap.mobile.data.real.PreferredInstaller.selectBestInstaller(
                candidates = listOf(miui, stock, installerX, installerXRevived),
                defaultPackage = "com.miui.packageinstaller",
                isChineseOem = true
            )
        )
        assertEquals(
            installerX,
            com.flowstrap.mobile.data.real.PreferredInstaller.selectBestInstaller(
                candidates = listOf(miui, stock, installerX),
                defaultPackage = "com.miui.packageinstaller",
                isChineseOem = true
            )
        )
        assertEquals(
            customFork,
            com.flowstrap.mobile.data.real.PreferredInstaller.selectBestInstaller(
                candidates = listOf(miui, stock, customFork),
                defaultPackage = "com.miui.packageinstaller",
                isChineseOem = true
            )
        )
        assertEquals(
            null,
            com.flowstrap.mobile.data.real.PreferredInstaller.selectBestInstaller(
                candidates = listOf(miui, stock),
                defaultPackage = "com.miui.packageinstaller",
                isChineseOem = true
            )
        )
        assertEquals(
            otherThirdParty,
            com.flowstrap.mobile.data.real.PreferredInstaller.selectBestInstaller(
                candidates = listOf(miui, stock, otherThirdParty),
                defaultPackage = "com.example.custominstaller",
                isChineseOem = true
            )
        )

        assertTrue(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("Xiaomi", "Redmi") { "" })
        assertTrue(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("OPPO", "OnePlus") { "" })
        assertTrue(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("vivo", "iQOO") { "" })
        assertTrue(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("HUAWEI", "HUAWEI") { "" })
        assertTrue(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("HONOR", "HONOR") { "" })
        assertFalse(com.flowstrap.mobile.data.real.PreferredInstaller.isChineseOemBrand("Google", "google") { "" })
    }

    @Test
    fun buildMarkAsGameScriptValidatesTargetAndWrapsRootWithSu2000() {
        val validApk = "/data/app/~~abc==/com.flowstrap.mobile-xyz==/base.apk"
        val shellScript = com.flowstrap.mobile.data.real.buildMarkAsGameScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            apkPath = validApk,
            asShellViaSu = false
        )
        assertTrue(shellScript.contains("pm set-installer 'com.roblox.client' com.android.shell"))
        assertTrue(shellScript.contains("GameCategoryHint 0 'com.roblox.client'"))
        assertFalse(shellScript.contains("su 2000"))

        val rootScript = com.flowstrap.mobile.data.real.buildMarkAsGameScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            apkPath = validApk,
            asShellViaSu = true
        )
        assertTrue(rootScript.startsWith("su 2000 -c \""))
        assertTrue(rootScript.contains("GameCategoryHint 0 'com.roblox.client'"))

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildMarkAsGameScript(
                pkg = RobloxTarget.GLOBAL.packageName,
                apkPath = "/sdcard/Download/evil.apk",
                asShellViaSu = false
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildMarkAsGameScript(
                pkg = "com.example.other",
                apkPath = validApk,
                asShellViaSu = false
            )
        }
    }

    @Test
    fun buildBoostDisplayRefreshRateScriptValidatesInputsAndGuardsHyperOsForeground() {
        val script = com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            targetHz = 144
        )
        assertTrue(script.contains("ro.miui.ui.version.name"))
        assertTrue(script.contains("pidof"))
        assertTrue(script.contains("skip:dead"))
        assertTrue(script.contains("dumpsys window displays"))
        assertTrue(script.contains("DisplayDeviceInfo{"))
        assertTrue(script.contains("renderFrameRate"))
        assertTrue(script.contains("-ge 142"))
        assertTrue(script.contains("com.roblox.client"))
        assertTrue(script.contains("settings put secure miui_refresh_rate 144"))

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript("com.example.other", 120)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript(RobloxTarget.GLOBAL.packageName, 30)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript(RobloxTarget.GLOBAL.packageName, 999)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript(RobloxTarget.GLOBAL.packageName, 0)
        }
        assertEquals(
            "stopped",
            com.flowstrap.mobile.data.real.HyperOsRefreshGuard.start(
                pkg = RobloxTarget.GLOBAL.packageName,
                targetHz = 0,
                useSu = false,
                runner = { _, _, _ -> error("stop should not invoke runner") },
                persistent = true
            )
        )
    }

    @Test
    fun shellRunnerInjectionPreservesAllowlistAndReturnParsing() {
        val sampleJson = """{"DFIntTaskSchedulerTargetFps":120}""".toByteArray()
        var capturedWriteScript = ""
        val writeResult = com.flowstrap.mobile.data.real.writeSettings(
            pkg = RobloxTarget.GLOBAL.packageName,
            json = sampleJson,
            cap = 1,
            user = 0,
            rootFs = false,
            useSu = false,
            fpsCap = 120,
            runner = { script, input, _ ->
                capturedWriteScript = script
                assertTrue(input.contentEquals(sampleJson))
                "/data/local/tmp/ClientAppSettings.json|shell:fps:120|miui60"
            }
        )
        assertTrue(capturedWriteScript.contains("com.roblox.client"))
        assertEquals("/data/local/tmp/ClientAppSettings.json|shell:fps:120|miui60", writeResult)

        var boostCalled = false
        val boostResult = com.flowstrap.mobile.data.real.boostRobloxDisplayRefreshRate(
            pkg = RobloxTarget.GLOBAL.packageName,
            targetHz = 120,
            useSu = false,
            runner = { script, _, _ ->
                boostCalled = true
                assertTrue(script.contains("settings put secure miui_refresh_rate 120"))
                "miui:120"
            }
        )
        assertTrue(boostCalled)
        assertEquals("miui:120", boostResult)

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.writeSettings(
                pkg = "com.example.other",
                json = sampleJson,
                cap = 1,
                user = 0,
                rootFs = false,
                runner = { _, _, _ -> error("should not invoke runner") }
            )
        }
    }

    @Test
    fun adaptiveLayoutTierMapsCompactMediumAndExpandedWidths() {
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.COMPACT,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(360f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.COMPACT,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(412f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.COMPACT,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(659f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.MEDIUM,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(660f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.MEDIUM,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(696f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.MEDIUM,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(819f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.EXPANDED,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(820f)
        )
        assertEquals(
            com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.EXPANDED,
            com.flowstrap.mobile.ui.components.resolveAdaptiveLayoutTier(1083f)
        )
        assertFalse(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.COMPACT.preferHorizontalRows)
        assertFalse(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.COMPACT.preferTwoColumns)
        assertTrue(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.MEDIUM.preferHorizontalRows)
        assertFalse(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.MEDIUM.preferTwoColumns)
        assertTrue(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.EXPANDED.preferHorizontalRows)
        assertTrue(com.flowstrap.mobile.ui.components.AdaptiveLayoutTier.EXPANDED.preferTwoColumns)
    }

    @Test
    fun parsePlaceIdAndRecentPlacesLogAndReleaseFeedOrdering() {
        assertEquals("6516141723", com.flowstrap.mobile.domain.parsePlaceId("6516141723"))
        assertEquals("6516141723", com.flowstrap.mobile.domain.parsePlaceId("roblox://experiences/start?placeId=6516141723"))
        assertEquals("6516141723", com.flowstrap.mobile.domain.parsePlaceId("roblox://placeId=6516141723"))
        assertEquals(
            "6516141723",
            com.flowstrap.mobile.domain.parsePlaceId("来看看这个游戏 https://www.roblox.com/games/6516141723/Doors。")
        )
        assertEquals(null, com.flowstrap.mobile.domain.parsePlaceId("https://evil.example.com/games/6516141723/Fake"))

        val script = com.flowstrap.mobile.data.real.buildReadRecentPlacesScript(RobloxTarget.GLOBAL.packageName, 0)
        assertTrue(script.contains("/data/user/0/com.roblox.client/files/appData/logs"))
        assertTrue(script.contains("*_Player_*.log"))
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildReadRecentPlacesScript("com.evil.app", 0)
        }

        val logRaw = """
            2026-12-26T10:00:00.000Z,1.0,abc,6 [FLog::Output] ! Joining game '11111111-2222-3333-4444-555555555555' place 189707 at 128.116.1.1
            2026-12-26T10:05:00.000Z,2.0,abc,6 [FLog::GameJoinLoadTime] Report game_join_loadtime: placeid:6516141723, universeid:2440500124
            2026-12-26T10:10:00.000Z,3.0,abc,6 [FLog::Output] ! Joining game 'aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee' place 189707 at 128.116.1.2
        """.trimIndent()
        val parsed = com.flowstrap.mobile.data.real.parseRecentPlacesOutput(logRaw)
        assertEquals(2, parsed.size)
        assertEquals("189707", parsed[0].placeId)
        assertEquals("6516141723", parsed[1].placeId)

        assertEquals(
            2440500124L,
            com.flowstrap.mobile.data.real.RobloxExperienceLookup.parseUniverseId("""{"universeId":2440500124}""")
        )
        assertEquals(
            "DOORS",
            com.flowstrap.mobile.data.real.RobloxExperienceLookup.parseUniverseTitle(
                """{"id":2440500124,"name":"DOORS"}""",
                2440500124L
            )
        )
        assertEquals(
            "DOORS",
            com.flowstrap.mobile.data.real.RobloxExperienceLookup.parseGamesTitle(
                """{"data":[{"id":2440500124,"name":"DOORS"}]}""",
                2440500124L
            )
        )
        assertEquals(
            "Doors Lobby",
            com.flowstrap.mobile.data.real.RobloxExperienceLookup.parseAssetTitle(
                """{"AssetId":6516141723,"AssetTypeId":9,"Name":"Doors Lobby"}""",
                6516141723L
            )
        )

        assertTrue(ReleaseFeed.newer("0.1.2+daily.70.1.2026-12-27", "0.1.2"))
        assertTrue(ReleaseFeed.newer("0.1.2+daily.71.1.2026-12-27", "0.1.2+daily.70.1.2026-12-27"))
        assertTrue(ReleaseFeed.newer("0.1.3", "0.1.2+daily.71.1.2026-12-27"))
        assertFalse(ReleaseFeed.newer("0.1.2", "0.1.2+daily.70.1.2026-12-27"))
    }

    @Test
    fun captureScreenshotScriptValidatesStrictFilenameAllowlist() {
        val script = com.flowstrap.mobile.data.real.buildCaptureScreenshotScript("Flowstrap_20261227_043000.png")
        assertTrue(script.contains("/sdcard/Pictures/Flowstrap"))
        assertTrue(script.contains("screencap -p"))
        assertTrue(script.contains("Flowstrap_20261227_043000.png"))

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildCaptureScreenshotScript("../evil.png")
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildCaptureScreenshotScript("a;rm -rf /")
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildCaptureScreenshotScript("test.png")
        }

        val result = com.flowstrap.mobile.data.real.captureScreenshotViaShell(
            fileName = "Flowstrap_20261227_043000.png",
            useSu = false,
            runner = { captured, _, _ ->
                assertTrue(captured.contains("Flowstrap_20261227_043000.png"))
                "/sdcard/Pictures/Flowstrap/Flowstrap_20261227_043000.png"
            }
        )
        assertEquals("/sdcard/Pictures/Flowstrap/Flowstrap_20261227_043000.png", result)
    }

    @Test
    fun repackFpsStalenessOriginOsDetectionAndRemovedAllowlistNotes() {
        val staleRepack = com.flowstrap.mobile.domain.model.ModRepackState(
            installedUsesFlowstrapSignature = true,
            experimentalFpsUnlockEnabled = true,
            bakedFpsCap = 120
        )
        assertFalse(staleRepack.needsRepackForFps(120))
        assertFalse(staleRepack.needsRepackForFps(0))
        assertTrue(staleRepack.needsRepackForFps(144))
        assertTrue(staleRepack.needsRepackForFps(com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS))
        assertFalse(staleRepack.copy(bakedFpsCap = null).needsRepackForFps(144))
        assertFalse(staleRepack.copy(installedUsesFlowstrapSignature = false).needsRepackForFps(144))

        assertEquals("默认", com.flowstrap.mobile.domain.model.formatFpsCapLabel(0))
        assertEquals("144 FPS", com.flowstrap.mobile.domain.model.formatFpsCapLabel(144))
        assertEquals(
            "无限制",
            com.flowstrap.mobile.domain.model.formatFpsCapLabel(com.flowstrap.mobile.domain.model.EngineConfig.UNLIMITED_FPS)
        )

        assertTrue(com.flowstrap.mobile.domain.isVivoOrIqooDevice("vivo", "iQOO"))
        assertTrue(com.flowstrap.mobile.domain.isVivoOrIqooDevice("vivo", "vivo"))
        assertFalse(com.flowstrap.mobile.domain.isVivoOrIqooDevice("Xiaomi", "Redmi"))
        assertEquals(144, com.flowstrap.mobile.domain.resolveMaxDisplayHz(listOf(60f, 90f, 120f, 143.9f)))
        assertEquals(null, com.flowstrap.mobile.domain.resolveMaxDisplayHz(emptyList()))

        val fpsFlag = com.flowstrap.mobile.domain.ClientSettings.validate(
            com.flowstrap.mobile.domain.model.FastFlagEntry(
                key = "DFIntTaskSchedulerTargetFps",
                value = "240",
                category = com.flowstrap.mobile.domain.model.FlagCategory.RENDER,
                allowlisted = true
            )
        )
        assertFalse(fpsFlag.allowlisted)
        assertTrue(fpsFlag.note.contains("已移出 Roblox 允许列表"))

        val rootScript = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = true,
            fpsCap = 144
        )
        assertTrue(rootScript.contains("ro.vivo.os.version"))
        assertTrue(rootScript.contains("ro.vivo.os.build.display.id"))
        assertTrue(rootScript.contains("oem_hint='vivo_origin'"))
        assertTrue(rootScript.contains("oem_hint='miui60'"))

        val shellScript = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = false,
            fpsCap = 144
        )
        assertTrue(shellScript.contains("oem_hint='vivo_origin'"))
        assertTrue(shellScript.contains("oem_hint='miui60'"))
    }

    @Test
    fun fpsDiagnosticCollectorScriptAndReportFormatting() {
        val script = com.flowstrap.mobile.data.real.buildCollectFpsDiagnosticsScript(RobloxTarget.GLOBAL.packageName)
        assertTrue(script.contains("[props]"))
        assertTrue(script.contains("ro.vivo.os.version"))
        assertTrue(script.contains("[settings]"))
        assertTrue(script.contains("[display]"))
        assertTrue(script.contains("dumpsys display"))
        assertTrue(script.contains("[rms]"))
        assertTrue(script.contains("dumpsys rms"))
        assertTrue(script.contains("persist.sys.private_fps"))
        assertTrue(script.contains("[surfaceflinger]"))
        assertTrue(script.contains("SurfaceFlinger --latency"))
        assertTrue(script.contains("[logcat_fpshook]"))
        assertTrue(script.contains("FlowstrapFps:V"))
        assertTrue("rms section should come before display to avoid truncation", script.indexOf("[rms]") < script.indexOf("[display]"))
        val boostScript = com.flowstrap.mobile.data.real.buildBoostDisplayRefreshRateScript(RobloxTarget.GLOBAL.packageName, 144)
        assertTrue(boostScript.contains("ro.vivo.os.version"))
        assertTrue(boostScript.contains("vivo:fg:144"))
        assertTrue(boostScript.contains("mOverrideDisplayInfo="))
        assertTrue(boostScript.contains("com.roblox.client.flowstrap"))
        assertTrue(boostScript.contains("cmd game set --fps 144"))
        assertTrue(boostScript.contains("settings put system peak_refresh_rate 144"))
        assertTrue(boostScript.contains("settings put system min_refresh_rate 144"))
        assertTrue(boostScript.contains("ro.build.nubia.rom.name"))
        assertTrue(boostScript.contains("nubia:144"))
        assertTrue(boostScript.contains(".flowstrap_hz_restore"))
        assertTrue(boostScript.contains("|| return 0"))
        assertTrue(boostScript.contains("-le 146"))
        assertTrue(boostScript.contains("existing_downscale"))
        assertTrue(boostScript.contains("Fps:144"))
        assertTrue(script.contains("[roblox_xml]"))
        assertTrue(script.contains("FramerateCap"))
        assertTrue(script.contains("db_screen_rate"))
        assertTrue(script.contains("ro.build.nubia.rom.name"))
        assertTrue(com.flowstrap.mobile.domain.isNubiaOrRedMagicDevice("nubia", "nubia", "NX679J"))
        assertTrue(com.flowstrap.mobile.domain.isNubiaOrRedMagicDevice("ZTE", "REDMAGIC", "NX769J"))
        assertFalse(com.flowstrap.mobile.domain.isNubiaOrRedMagicDevice("Xiaomi", "Redmi", "25097RP43C"))
        val restoreScript = com.flowstrap.mobile.data.real.buildRestoreNubiaRefreshRateScript()
        assertTrue(restoreScript.contains("restore_key system min_refresh_rate"))
        assertTrue(restoreScript.contains("restore_key system peak_refresh_rate"))
        assertTrue(restoreScript.contains("restore_key secure user_refresh_rate"))
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildCollectFpsDiagnosticsScript("com.evil.pkg")
        }

        val longOut = "x".repeat(com.flowstrap.mobile.data.real.FPS_DIAG_MAX_CHARS + 500)
        val truncated = com.flowstrap.mobile.data.real.collectFpsDiagnosticsViaShell(
            pkg = RobloxTarget.GLOBAL.packageName,
            useSu = false,
            runner = { _, _, _ -> longOut }
        )
        assertTrue(truncated.endsWith("...(truncated)"))
        assertTrue(truncated.length <= com.flowstrap.mobile.data.real.FPS_DIAG_MAX_CHARS + 32)

        assertEquals(
            "abc def",
            com.flowstrap.mobile.data.real.sanitizeDiagField("  abc\ndef\u0007 ", 64)
        )
        val hookLine = com.flowstrap.mobile.data.real.formatHookDiagLine(
            "16:50:01.123",
            RobloxTarget.GLOBAL.packageName,
            "vsync_probe",
            "samples=300 avgHz=120.0"
        )
        assertEquals("16:50:01.123 [com.roblox.client] vsync_probe: samples=300 avgHz=120.0", hookLine)

        val report = com.flowstrap.mobile.data.real.formatFpsDiagnosticReport(
            com.flowstrap.mobile.data.real.FpsDiagnosticReportInput(
                generatedAt = "2026-12-29 16:50:00 +0800",
                flowstrapVersion = "0.1.3",
                flowstrapVersionCode = 123,
                manufacturer = "vivo",
                brand = "iQOO",
                model = "V2454A",
                device = "PD2454",
                androidRelease = "16",
                androidSdk = 36,
                buildDisplay = "PD2454_A_16.0.1",
                targetPackage = RobloxTarget.GLOBAL.packageName,
                targetVersion = "2.750.0 (100)",
                targetInstaller = "com.flowstrap.mobile",
                targetCategory = "GAME(0)",
                privilegeMode = "SHIZUKU (uid=2000)",
                engineFpsCap = 144,
                unlock60HzCap = true,
                experimentalRepackFps = true,
                usesFlowstrapSignature = true,
                bakedFpsCap = 144,
                displaySummary = "currentHz=120.00 activeMode=1:1440x3168@120.0",
                displayTimeline = listOf("16:50:00 [start] 144.0Hz (mode=2)"),
                hookEvents = listOf(hookLine),
                privilegedSnapshots = listOf("16:50:08 (前台 T+8s)" to "[rms]\nService rms: found"),
                launcherLogs = emptyList()
            )
        )
        assertTrue(report.contains("=== Flowstrap Mobile FPS Diagnostic Report ==="))
        assertTrue(report.contains("vivo / iQOO / V2454A"))
        assertTrue(report.contains("baked_fps_cap=144 (144 FPS)"))
        assertTrue(report.contains("vsync_probe: samples=300 avgHz=120.0"))
        assertTrue(report.contains("--- snapshot @ 16:50:08 (前台 T+8s) ---"))

        val releaseBody = """
            <!-- flowstrap:update-banner -->
            <picture>
              <source media="(prefers-color-scheme: dark)" srcset="https://github.com/Flowstrap/Flowstrap-Mobile/releases/download/v0.1.4/flowstrap-update-dark.png">
              <img alt="Flowstrap Mobile v0.1.4" src="https://github.com/Flowstrap/Flowstrap-Mobile/releases/download/v0.1.4/flowstrap-update-light.png" width="1280">
            </picture>
            <!-- /flowstrap:update-banner -->

            ### 新功能
            * OriginOS 144Hz 适配
        """.trimIndent()
        val blocks = com.flowstrap.mobile.ui.components.parseReleaseNotesMarkdown(releaseBody)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is com.flowstrap.mobile.ui.components.MarkdownBlock.Heading)
        assertTrue(blocks[1] is com.flowstrap.mobile.ui.components.MarkdownBlock.BulletItem)
    }

    @Test
    fun overlayTelemetryHandles240FpsOriginOsLayersFramestatsAndPerfStatsScripts() {
        // 1. 240 FPS fills SurfaceFlinger's 127-frame ring buffer in ~525ms.
        //    Shell round-trip latency (+140ms) MUST NOT dilute 240 FPS down to ~180 FPS.
        val base240 = 500_000_000_000L
        val step240 = 4_166_667L
        val sf240 = buildString {
            appendLine(step240.toString())
            for (i in 0..126) {
                val ts = base240 + i * step240
                appendLine("$ts\t$ts\t${ts + 500}")
            }
        }
        val fps240 = com.flowstrap.mobile.overlay.OverlayTelemetry.parseSurfaceFlingerLatencyFps(
            sf240,
            nowMonoNs = base240 + 126 * step240 + 140_000_000L
        )
        assertNotNull(fps240)
        assertTrue("Expected ~240 FPS without shell-latency dilution, got $fps240", fps240!! in 236..244)

        // 2. Real OriginOS 7 / Android 17 BLAST snapshot (144Hz panel, Roblox dropping to ~111 FPS,
        //    predictive future actualPresent ~25ms ahead of CLOCK_MONOTONIC nowMonoNs)
        val originOsRaw = """
            SF_LAYER_BEGIN:dead SurfaceView[com.roblox.client/com.roblox.client.ActivitySplash](BLAST)#10
            6944444
            100000000000	100006944444	100001000000
            100006944444	100013888888	100007000000
            SF_LAYER_END
            SF_LAYER_BEGIN:980c2c SurfaceView[com.roblox.client/com.roblox.client.ActivityNativeMain](BLAST) 12-29 17:42:31.844#165560
            6944444
            238144854266913	238144861026600	238144854412746
            238144857320663	238144867947434	238144857448423
            238144865953163	238144874868110	238144866162173
            238144874275455	238144881788840	238144874388267
            238144878206288	238144888709516	238144878339153
            238144886553319	238144895629986	238144886716340
            238144895144413	238144902550819	238144895283111
            238144899664361	238144909471339	238144899793684
            238144915188736	238144923312329	238144915317330
            238144924055194	238144930233371	238144924157121
            238144940184569	238144950995298	238144940281653
            SF_LAYER_END
        """.trimIndent()
        val multiFps = com.flowstrap.mobile.overlay.OverlayTelemetry.parseMultiLayerSurfaceFlingerFps(
            originOsRaw,
            nowMonoNs = 238_144_926_000_000L // actualPresent is +25ms ahead of CLOCK_MONOTONIC
        )
        assertNotNull(multiFps)
        assertTrue("Expected ~111 real game FPS on 144Hz panel, got $multiFps", multiFps!! in 108..114)

        // 3. Column 1 = INT64_MAX fallback to column 2 (frameReady)
        val baseFallback = 300_000_000_000L
        val step60 = 16_666_667L
        val col1Sentinel = buildString {
            appendLine(step60.toString())
            for (i in 0..40) {
                val ts = baseFallback + i * step60
                appendLine("$ts\t${Long.MAX_VALUE}\t${ts + 2_000_000L}")
            }
        }
        val fallbackFps = com.flowstrap.mobile.overlay.OverlayTelemetry.parseSurfaceFlingerLatencyFps(
            col1Sentinel,
            nowMonoNs = baseFallback + 40 * step60 + 5_000_000L
        )
        assertNotNull(fallbackFps)
        assertTrue("Expected ~60 FPS via col2 fallback, got $fallbackFps", fallbackFps!! in 58..62)

        // 4. Stale (>1.5s old) SurfaceFlinger history must return null (never stale FPS)
        val staleFps = com.flowstrap.mobile.overlay.OverlayTelemetry.parseSurfaceFlingerLatencyFps(
            col1Sentinel,
            nowMonoNs = baseFallback + 40 * step60 + 2_500_000_000L
        )
        assertEquals(null, staleFps)

        // 5. dumpsys gfxinfo framestats fallback parser
        val baseGfx = 400_000_000_000L
        val step90 = 11_111_111L
        val gfxCsv = buildString {
            appendLine("---PROFILEDATA---")
            appendLine("Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,HandleInputStart,AnimationStart,PerformTraversalsStart,DrawStart,SyncQueued,SyncStart,IssueDrawCommandsStart,SwapBuffers,FrameCompleted,DequeueBufferDuration,QueueBufferDuration,")
            for (i in 0..45) {
                val done = baseGfx + i * step90
                appendLine("0,$done,$done,0,0,$done,$done,$done,$done,$done,$done,$done,$done,$done,0,0,")
            }
            appendLine("---PROFILEDATA---")
        }
        val gfxFps = com.flowstrap.mobile.overlay.OverlayTelemetry.parseGfxInfoFramestatsFps(
            gfxCsv,
            nowMonoNs = baseGfx + 45 * step90 + 10_000_000L
        )
        assertNotNull(gfxFps)
        assertTrue("Expected ~90 FPS from gfxinfo framestats, got $gfxFps", gfxFps!! in 88..92)

        // 6. Telemetry script: fast window displays, BLAST frame counter + multi-layer fallback, NO CRTC measured_fps
        val shellTelemetry = com.flowstrap.mobile.data.real.buildSampleOverlayTelemetryScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            user = 0,
            readAppData = false
        )
        assertTrue(shellTelemetry.contains("dumpsys window displays"))
        assertFalse(shellTelemetry.contains("dumpsys activity activities"))
        assertFalse(shellTelemetry.contains("measured_fps"))
        assertTrue(shellTelemetry.contains("SF_FRAME_START"))
        assertTrue(shellTelemetry.contains("SF_LAYER_BEGIN:"))
        assertTrue(shellTelemetry.contains("dumpsys gfxinfo"))
        assertFalse(shellTelemetry.contains("LOG_START"))

        // 6b. BLAST Layer frame counter parser & delta FPS (HyperOS Android 17 verified format)
        val sfFrameOut = """
            SF_FRAME_START
              Layer [73551] bb199ff SurfaceView[com.roblox.client.flowstrap/com.roblox.client.ActivityNativeMain](BLAST)#73551
                visible reason= buffer=102473624715527 frame=10423 contentDirty
            SF_FRAME_END
        """.trimIndent()
        val f1 = com.flowstrap.mobile.overlay.OverlayTelemetry.parseSurfaceFlingerLayerFrame(sfFrameOut)
        assertNotNull(f1)
        assertEquals("73551", f1!!.layerId)
        assertEquals(10423L, f1.frameNumber)
        val f2 = com.flowstrap.mobile.overlay.LayerFrameCounter("73551", 10578L)
        val deltaFps = com.flowstrap.mobile.overlay.OverlayTelemetry.computeFrameCounterFps(
            f1, 1_000_000_000L, f2, 2_085_293_000L
        )
        assertNotNull(deltaFps)
        assertTrue("Expected ~143 FPS from frame counter delta, got $deltaFps", deltaFps!! in 141..145)

        val rootTelemetry = com.flowstrap.mobile.data.real.buildSampleOverlayTelemetryScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            user = 0,
            readAppData = true
        )
        assertTrue(rootTelemetry.contains("LOG_START"))
        assertFalse(rootTelemetry.contains("measured_fps"))
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildSampleOverlayTelemetryScript("com.evil.pkg", 0, false)
        }

        // 7. Roblox built-in PerformanceStatsVisible patching scripts
        val perfOnScript = com.flowstrap.mobile.data.real.buildSetRobloxPerfStatsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            user = 0,
            enabled = true
        )
        assertTrue(perfOnScript.contains("PerformanceStatsVisible"))
        assertTrue(perfOnScript.contains(">true</bool>"))
        assertTrue(perfOnScript.contains("GlobalBasicSettings_13.xml"))
        assertTrue(perfOnScript.contains("UserGameSettings"))
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildSetRobloxPerfStatsScript("com.evil.pkg", 0, true)
        }

        val syncWithPerfStats = buildWriteSettingsScript(
            pkg = RobloxTarget.GLOBAL.packageName,
            byteSize = 64,
            cap = 1,
            user = 0,
            root = true,
            fpsCap = 240,
            perfStats = 1
        )
        assertTrue(syncWithPerfStats.contains("PerformanceStatsVisible"))
    }

    private fun buildRichCoexistenceAxml(pkg: String): ByteArray {
        val strings = listOf(
            "label",                                                      // 0 -> RES_ID_LABEL
            "name",                                                       // 1 -> RES_ID_NAME
            "authorities",                                                // 2 -> RES_ID_AUTHORITIES
            "http://schemas.android.com/apk/res/android",                 // 3
            "manifest",                                                   // 4
            "package",                                                    // 5
            pkg,                                                          // 6
            "permission",                                                 // 7
            "$pkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",              // 8
            "uses-permission",                                            // 9
            "application",                                                // 10
            ".RobloxApplication",                                         // 11
            "activity",                                                   // 12
            ".ActivityNativeMain",                                        // 13
            "provider",                                                   // 14
            "androidx.startup.InitializationProvider",                    // 15
            "$pkg.androidx-startup;com.thirdparty.CustomProvider"         // 16
        )
        val strOut = java.io.ByteArrayOutputStream()
        val offsets = IntArray(strings.size)
        strings.forEachIndexed { i, s ->
            offsets[i] = strOut.size()
            val utf8 = s.toByteArray(Charsets.UTF_8)
            strOut.write(s.length)
            strOut.write(utf8.size)
            strOut.write(utf8)
            strOut.write(0)
        }
        while (strOut.size() % 4 != 0) strOut.write(0)
        val strBytes = strOut.toByteArray()
        val poolHeader = 28
        val stringsStart = poolHeader + offsets.size * 4
        val poolSize = stringsStart + strBytes.size
        val pool = java.nio.ByteBuffer.allocate(poolSize).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0001); putShort(28); putInt(poolSize)
            putInt(strings.size); putInt(0); putInt(0x0100); putInt(stringsStart); putInt(0)
            offsets.forEach { putInt(it) }
            put(strBytes)
        }.array()

        val resMap = java.nio.ByteBuffer.allocate(20).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0180); putShort(8); putInt(20)
            putInt(0x01010001) // label
            putInt(0x01010003) // name
            putInt(0x01010018) // authorities
        }.array()

        fun startElem(tagIdx: Int, attrs: List<Triple<Int, Int, Triple<Int, Int, Int>>>): ByteArray {
            val size = 36 + attrs.size * 20
            return java.nio.ByteBuffer.allocate(size).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
                putShort(0x0102); putShort(16); putInt(size); putInt(1); putInt(-1)
                putInt(-1); putInt(tagIdx); putShort(20); putShort(20); putShort(attrs.size.toShort())
                putShort(0); putShort(0); putShort(0)
                attrs.forEach { (ns, name, v) ->
                    putInt(ns); putInt(name); putInt(v.first)
                    putShort(8); put(0); put(v.second.toByte()); putInt(v.third)
                }
            }.array()
        }

        fun endElem(tagIdx: Int): ByteArray =
            java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
                putShort(0x0103); putShort(16); putInt(24); putInt(1); putInt(-1); putInt(-1); putInt(tagIdx)
            }.array()

        val startNs = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0100); putShort(16); putInt(24); putInt(1); putInt(-1); putInt(-1); putInt(3)
        }.array()
        val endNs = java.nio.ByteBuffer.allocate(24).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0101); putShort(16); putInt(24); putInt(1); putInt(-1); putInt(-1); putInt(3)
        }.array()

        val body = listOf(
            pool, resMap, startNs,
            startElem(4, listOf(Triple(-1, 5, Triple(6, 0x03, 6)))),
            startElem(7, listOf(Triple(3, 1, Triple(8, 0x03, 8)))),
            endElem(7),
            startElem(9, listOf(Triple(3, 1, Triple(8, 0x03, 8)))),
            endElem(9),
            startElem(10, listOf(
                Triple(3, 0, Triple(-1, 0x01, 0x7f120001)), // @string/app_name
                Triple(3, 1, Triple(11, 0x03, 11))          // .RobloxApplication
            )),
            startElem(12, listOf(Triple(3, 1, Triple(13, 0x03, 13)))),
            endElem(12),
            startElem(14, listOf(
                Triple(3, 1, Triple(15, 0x03, 15)),
                Triple(3, 2, Triple(16, 0x03, 16))
            )),
            endElem(14),
            endElem(10),
            endElem(4),
            endNs
        )
        val total = 8 + body.sumOf { it.size }
        return java.nio.ByteBuffer.allocate(total).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0003); putShort(8); putInt(total)
            body.forEach { put(it) }
        }.array()
    }

    @Test
    fun axmlCoexistenceRewriterRenamesPackageExpandsClassesDeduplicatesProvidersAndChainsFpsHook() {
        val oldPkg = RobloxTarget.GLOBAL.packageName
        val newPkg = RobloxTarget.GLOBAL_COEXIST.packageName
        val orig = buildRichCoexistenceAxml(oldPkg)
        assertEquals(oldPkg, com.flowstrap.mobile.data.real.AxmlManifestPatcher.readManifestPackageName(orig))

        val rewritten = com.flowstrap.mobile.data.real.AxmlManifestPatcher.rewritePackageForCoexistence(
            axml = orig,
            oldPackage = oldPkg,
            newPackage = newPkg,
            newAppLabel = RobloxTarget.GLOBAL.coexistAppLabel
        )
        assertEquals(newPkg, com.flowstrap.mobile.data.real.AxmlManifestPatcher.readManifestPackageName(rewritten))
        val textDump = String(rewritten, Charsets.UTF_8)
        assertTrue(textDump.contains("com.roblox.client.RobloxApplication"))
        assertTrue(textDump.contains("com.roblox.client.ActivityNativeMain"))
        assertTrue(textDump.contains("$newPkg.androidx-startup;com.thirdparty.CustomProvider.flowstrap"))
        assertTrue(textDump.contains("$newPkg.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"))
        assertTrue(textDump.contains("Roblox (Flowstrap)"))

        // Chaining FpsCapProvider injection after coexistence rewrite produces a valid manifest with coexistence authority
        val withHook = com.flowstrap.mobile.data.real.AxmlManifestPatcher.injectFpsHookProvider(rewritten, newPkg)
        assertEquals(newPkg, com.flowstrap.mobile.data.real.AxmlManifestPatcher.readManifestPackageName(withHook))
        assertTrue(com.flowstrap.mobile.data.real.AxmlManifestPatcher.containsProvider(withHook))
        assertTrue(String(withHook, Charsets.UTF_8).contains("$newPkg.flowstrap.fpshook"))

        // Split APK manifest rewrite (newAppLabel = null)
        val splitManifest = buildMinimalBinaryAxml(oldPkg)
        val rewrittenSplit = com.flowstrap.mobile.data.real.AxmlManifestPatcher.rewritePackageForCoexistence(
            axml = splitManifest,
            oldPackage = oldPkg,
            newPackage = newPkg,
            newAppLabel = null
        )
        assertEquals(newPkg, com.flowstrap.mobile.data.real.AxmlManifestPatcher.readManifestPackageName(rewrittenSplit))
    }

    @Test
    fun robloxReleaseFeedParsesCrdApkAndComparesVersions() {
        val sampleDigest = "775287338711fb081e0234c133a0f2eb87c6496e4d4e6005b7e53787ca5f3609"
        val olderDigest = "7a3112c261b60fe425f35dc7825c6404e9d5ed520c2c1333407ae4e559497419"
        val json = buildJsonArray {
            add(buildJsonObject {
                put("tag_name", "2.739.691")
                put("draft", false)
                put("prerelease", false)
                put("body", "- Version Code: `3120`")
                put("assets", buildJsonArray {
                    add(buildJsonObject {
                        put("name", "roblox.apk")
                        put("size", 141235306L)
                        put("digest", "sha256:$olderDigest")
                        put("browser_download_url", "https://github.com/Yatmt/CRD-APK/releases/download/2.739.691/roblox.apk")
                    })
                })
            })
            add(buildJsonObject {
                put("tag_name", "2.750.2046")
                put("draft", false)
                put("prerelease", false)
                put("body", "- Version Code: `25104`")
                put("assets", buildJsonArray {
                    add(buildJsonObject {
                        put("name", "roblox.zapk")
                        put("size", 154656406L)
                        put("digest", "sha256:${"b".repeat(64)}")
                        put("browser_download_url", "https://github.com/Yatmt/CRD-APK/releases/download/2.750.2046/roblox.zapk")
                    })
                    add(buildJsonObject {
                        put("name", "roblox.apk")
                        put("size", 154790623L)
                        put("digest", "sha256:$sampleDigest")
                        put("browser_download_url", "https://github.com/Yatmt/CRD-APK/releases/download/2.750.2046/roblox.apk")
                    })
                })
            })
        }
        val latest = com.flowstrap.mobile.data.real.RobloxReleaseFeed.parseLatest(json)
        assertNotNull(latest)
        assertEquals("2.750.2046", latest!!.version)
        assertEquals("roblox.apk", latest.apkName)
        assertEquals(sampleDigest, latest.sha256)
        assertEquals(154790623L, latest.sizeBytes)
        assertEquals(25104L, latest.versionCode)
        assertTrue(com.flowstrap.mobile.data.real.RobloxReleaseFeed.compareVersions("2.750.2046", "2.739.691") > 0)
        assertTrue(com.flowstrap.mobile.data.real.RobloxReleaseFeed.compareVersions("2.750.2046", "2.750.2046") == 0)
        assertTrue(com.flowstrap.mobile.data.real.RobloxReleaseFeed.compareVersions("2.750.100", "2.750.2046") < 0)
    }

    @Test
    fun resolutionScaleScriptGeneratesSafeShizukuCommandsAndValidatesBounds() {
        assertEquals("disable", com.flowstrap.mobile.data.real.formatResolutionDownscaleFactor(100))
        assertEquals("0.85", com.flowstrap.mobile.data.real.formatResolutionDownscaleFactor(85))
        assertEquals("0.5", com.flowstrap.mobile.data.real.formatResolutionDownscaleFactor(50))
        assertEquals("0.72", com.flowstrap.mobile.data.real.formatResolutionDownscaleFactor(72))

        val nativeScript = com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript(
            RobloxTarget.GLOBAL.packageName, 100
        )
        assertTrue(nativeScript.contains("mode=2,downscaleFactor=disable:mode=3,downscaleFactor=disable"))
        assertTrue(nativeScript.contains("cmd game set --downscale disable"))
        assertTrue(nativeScript.contains("echo 'res:100'"))

        val customScript = com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript(
            RobloxTarget.GLOBAL.packageName, 72
        )
        assertTrue(customScript.contains("mode=2,downscaleFactor=0.72:mode=3,downscaleFactor=0.72"))
        assertTrue(customScript.contains("cmd game set --downscale 0.72"))
        assertTrue(customScript.contains("echo 'res:72'"))

        val resetScript = com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript(
            RobloxTarget.GLOBAL.packageName, 0
        )
        assertTrue(resetScript.contains("device_config delete game_overlay 'com.roblox.client'"))
        assertTrue(resetScript.contains("echo 'res:reset'"))

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript("com.evil.pkg", 85)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript(RobloxTarget.GLOBAL.packageName, 25)
        }
        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.data.real.buildApplyResolutionScaleScript(RobloxTarget.GLOBAL.packageName, 110)
        }
    }

    @Test
    fun clientSettingsRoundTripsDisableDpiScaleAndValidatesResolutionScale() {
        val engine = com.flowstrap.mobile.domain.model.EngineConfig(
            resolutionScalePercent = 85,
            disableDpiScale = true
        )
        val flags = com.flowstrap.mobile.domain.ClientSettings.syncEngineToFlags(engine, emptyList())
        assertTrue(flags.any { it.key == "DFFlagDisableDPIScale" && it.value == "true" && it.allowlisted })

        val derived = com.flowstrap.mobile.domain.ClientSettings.deriveEngineFromFlags(
            com.flowstrap.mobile.domain.model.EngineConfig(), flags
        )
        assertTrue(derived.disableDpiScale)

        val merged = com.flowstrap.mobile.domain.ClientSettings.merge(engine, emptyList())
        assertEquals("true", merged["DFFlagDisableDPIScale"]?.toString())

        assertThrows(IllegalArgumentException::class.java) {
            com.flowstrap.mobile.domain.ClientSettings.merge(
                com.flowstrap.mobile.domain.model.EngineConfig(resolutionScalePercent = 15),
                emptyList()
            )
        }
    }
}





package com.flowstrap.mobile

import com.flowstrap.mobile.data.real.ApkAssetPatcher
import com.flowstrap.mobile.data.real.ModArchive
import com.flowstrap.mobile.data.real.ReleaseFeed
import com.flowstrap.mobile.data.real.RootAssets
import com.flowstrap.mobile.data.real.TMP_FLAGS
import com.flowstrap.mobile.data.real.buildWriteSettingsScript
import com.flowstrap.mobile.domain.model.AppUpdateChannel
import com.flowstrap.mobile.domain.model.RobloxTarget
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
            root = true
        )
        assertTrue(rootScript.contains(TMP_FLAGS))
        assertTrue(rootScript.contains("chcon u:object_r:shell_data_file:s0"))
        assertTrue(rootScript.contains("setprop debug.graphics.game_default_frame_rate.disabled true"))
        assertTrue(rootScript.contains("/data/data/com.roblox.client"))
        assertFalse(rootScript.contains("目标目录不存在或不安全"))

        val shellScript = buildWriteSettingsScript(
            pkg = RobloxTarget.VNG.packageName,
            byteSize = 32,
            cap = 0,
            user = 0,
            root = false
        )
        assertTrue(shellScript.contains("setprop debug.graphics.game_default_frame_rate.disabled false"))
        assertTrue(shellScript.contains("/storage/emulated/0/Android/data/com.roblox.client.vnggames"))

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
}





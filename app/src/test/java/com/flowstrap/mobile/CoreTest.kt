package com.flowstrap.mobile

import com.flowstrap.mobile.data.real.Settings
import com.flowstrap.mobile.domain.ClientSettings
import com.flowstrap.mobile.domain.model.*
import com.flowstrap.mobile.domain.parsePlaceId
import com.flowstrap.mobile.domain.parseRobloxDeepLink
import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun placeLinksAreParsedNotPassedThrough() {
        listOf("123", "https://www.roblox.com/games/123/Foo", "roblox://experiences/start?placeId=123", "https://roblox.com/zh-cn/games/123").forEach {
            assertEquals("123", parsePlaceId(it))
        }
        listOf("0", "-2", "https://notroblox.com/games/123", "https://roblox.com@evil.test/games/123", "roblox://other/start?placeId=123", "abc123", "9999999999999999999").forEach { assertNull(parsePlaceId(it)) }
    }
    @Test fun generalRobloxDeepLinksAreValidatedSafely() {
        assertEquals("roblox://", parseRobloxDeepLink("roblox://"))
        assertEquals("roblox://spotlight/roblox-replay", parseRobloxDeepLink("ROBLOX://spotlight/roblox-replay"))
        assertEquals(
            "roblox://navigation/share_links?code=AbCd123&type=ExperienceDetails",
            parseRobloxDeepLink("roblox://navigation/share_links?code=AbCd123&type=ExperienceDetails")
        )
        listOf(
            "https://roblox.com/spotlight/roblox-replay",
            "roblox://navigation/../etc",
            "roblox://navigation/home?token=abc",
            "roblox://navigation/home?authTicket=xyz",
            "roblox://home\" --evil"
        ).forEach { assertNull(it, parseRobloxDeepLink(it)) }
    }
    @Test fun exactAllowlistAndActiveValuesWin() {
        val flags = ClientSettings.parse("""{"FFlagDebugSkyGray":false,"FIntDebugForceMSAASamples":4,"FFlagDebugSkyGrayOther":"True"}""")
        assertEquals(listOf(true,true,false), flags.map { it.allowlisted })
        val merged = ClientSettings.merge(EngineConfig(fpsCap = 120, greySky = true, msaa = MsaaLevel.OFF, simplifyGrass = true), flags)
        assertEquals("false", merged["FFlagDebugSkyGray"].toString())
        assertEquals("4", merged["FIntDebugForceMSAASamples"].toString())
        assertEquals("true", merged["FFlagDebugSkyGrayOther"].toString())
        assertTrue("FIntFRMMinGrassDistance" in merged)
        assertEquals("120", merged["DFIntTaskSchedulerTargetFps"].toString())
        assertEquals("false", merged["FFlagEnableAndroidVsync"].toString())
        assertEquals("{}", ClientSettings.merge(EngineConfig(), emptyList()).toString())
    }
    @Test fun invalidFlagsFailBeforeSaving() {
        listOf("[]", "{", "{\"x\":[]}", "{\"a\":null}", "{\"FFlagA\":42}", "{\"FIntA\":\"a\"}", "{\"bad name\":1}").forEach {
            assertThrows(IllegalArgumentException::class.java) { ClientSettings.parse(it) }
        }
    }
    @Test fun backupRoundTripRejectsBadData() {
        val s = Settings.defaults().copy(target = RobloxTarget.VNG, onboarded = true, channel = AppUpdateChannel.ALPHA, activeProfileId = "custom")
        val json = com.flowstrap.mobile.data.real.prettyJson.encodeToString(s)
        assertEquals(s, Settings.decode(json))
        listOf("{}", json.replace("\"schemaVersion\": 1", "\"schemaVersion\": 2"), json.replace("#177C89", "no"), json.replace("\"activeProfileId\": \"custom\"", "\"activeProfileId\": \"other\"")).forEach {
            assertThrows(IllegalArgumentException::class.java) { Settings.decode(it) }
        }
    }
}

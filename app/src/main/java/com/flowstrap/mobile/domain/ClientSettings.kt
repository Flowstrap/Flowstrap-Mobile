package com.flowstrap.mobile.domain

import com.flowstrap.mobile.domain.model.*
import kotlinx.serialization.json.*
import java.net.URI
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private val SHARE_LINK_REGEX = Regex("""(https?://[^\s]*roblox\.com[^\s]*|roblox://[^\s]+)""", RegexOption.IGNORE_CASE)

/** Only recognized Roblox game links are converted to a new, package-scoped intent. */
fun parsePlaceId(input: String): String? {
    val text = input.trim()
    fun valid(id: String?) = id?.takeIf { it.matches(Regex("[1-9][0-9]{0,18}")) && it.toLongOrNull() != null }
    fun parseSingle(raw: String): String? {
        valid(raw)?.let { return it }
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        if (uri.userInfo != null || uri.port != -1) return null
        val host = uri.host?.lowercase()
        when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                if (host == null || (host != "roblox.com" && !host.endsWith(".roblox.com"))) return null
                Regex("^/(?:[a-z]{2}(?:-[a-z]{2})?/)?games/([0-9]+)(?:/|$)", RegexOption.IGNORE_CASE)
                    .find(uri.path)?.let { return valid(it.groupValues[1]) }
            }
            "roblox" -> {
                if (host == "experiences" && uri.path == "/start") {
                    return valid(uri.rawQuery?.split('&')?.singleOrNull { it.startsWith("placeId=", true) }?.substringAfter('='))
                }
                val authority = uri.rawAuthority.orEmpty()
                if (authority.startsWith("placeId=", ignoreCase = true)) {
                    val value = authority.substringAfter('=').substringBefore('&').substringBefore('/')
                    return valid(value)
                }
                return null
            }
            else -> return null
        }
        return valid(uri.rawQuery?.split('&')?.singleOrNull { it.startsWith("placeId=", true) }?.substringAfter('='))
    }
    parseSingle(text)?.let { return it }
    if (text.any { it.isWhitespace() }) {
        val candidate = SHARE_LINK_REGEX.find(text)?.value
            ?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '。', '，', '！', '？', '》', '】')
        if (!candidate.isNullOrEmpty() && candidate != text) {
            return parseSingle(candidate)
        }
    }
    return null
}

private val BLOCKED_DEEP_LINK_KEYS = setOf(
    "token", "authticket", "auth_ticket", "ticket", "gameinfo",
    "cookie", "roblosecurity", "csrftoken", "csrf_token",
    "access_token", "auth_token", "session", "password", "secret"
)

/**
 * Validates general `roblox://` in-app deep links (e.g. Spotlight / Replay,
 * navigation routes, share links) while rejecting auth tokens, path traversal,
 * and unsafe characters.
 */
fun parseRobloxDeepLink(input: String): String? {
    val raw = input.trim()
    if (raw.length > 2048 || raw.any { it.code <= 0x20 || it.code >= 0x7f || it in "\"'\\#<>|`" }) {
        return null
    }
    if (!raw.startsWith("roblox://", ignoreCase = true)) return null
    val tail = raw.substring(9)
    if (tail.isEmpty() || tail == "/") return "roblox://"
    val parts = tail.split('?', limit = 2)
    val path = parts[0].trimEnd('/')
    val query = parts.getOrNull(1)
    if (path.isNotEmpty()) {
        val segments = path.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." || !it.matches(Regex("[A-Za-z0-9._~%-]+")) }) {
            return null
        }
    }
    if (query != null && query.isNotEmpty()) {
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) return null
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            if (!key.matches(Regex("[A-Za-z0-9._-]+")) || key.lowercase() in BLOCKED_DEEP_LINK_KEYS) return null
            if (!value.matches(Regex("[A-Za-z0-9._~%:/,;+=@!$()*?-]*"))) return null
        }
    }
    return buildString {
        append("roblox://")
        append(path)
        if (!query.isNullOrEmpty()) {
            append('?')
            append(query)
        }
    }
}

object ClientSettings {
    // Exact keys from Roblox's published local configuration list. This is not a prefix rule.
    private val allowed = setOf(
        "DFIntCSGLevelOfDetailSwitchingDistance", "DFIntCSGLevelOfDetailSwitchingDistanceL12",
        "DFIntCSGLevelOfDetailSwitchingDistanceL23", "DFIntCSGLevelOfDetailSwitchingDistanceL34",
        "FFlagHandleAltEnterFullscreenManually", "DFFlagTextureQualityOverrideEnabled",
        "DFIntTextureQualityOverride", "FIntDebugForceMSAASamples", "DFFlagDisableDPIScale",
        "FFlagDebugGraphicsPreferD3D11", "FFlagDebugSkyGray", "DFFlagDebugPauseVoxelizer",
        "DFIntDebugFRMQualityLevelOverride", "FIntFRMMaxGrassDistance", "FIntFRMMinGrassDistance",
        "FFlagDebugGraphicsPreferVulkan", "FFlagDebugGraphicsPreferOpenGL", "FIntGrassMovementReducedMotionFactor"
    )
    private val removedFpsAllowlistKeys = setOf(
        "dfinttaskschedulertargetfps",
        "fflagenableandroidvsync",
        "fflagtaskschedulerlimittargetfpsto2402"
    )
    private val keyPattern = Regex("[A-Za-z][A-Za-z0-9_]{0,159}")
    const val MAX_BYTES = 256 * 1024
    fun allowed(key: String) = key in allowed

    fun validate(entry: FastFlagEntry): FastFlagEntry {
        val (key, value) = entry
        require(keyPattern.matches(key) && value.length in 1..4096 && '\u0000' !in value) { AppStrings.get(R.string.dom_clientsettings_32844c, "无效的 Flag：${key.take(64)}", key.take(64)) }
        if (key.startsWith("FFlag") || key.startsWith("DFFlag") || key.startsWith("SFFlag")) {
            require(value.lowercase() in setOf("true", "false")) { AppStrings.get(R.string.dom_clientsettings_f74b8b, "$key 需要 True 或 False", key) }
        }
        if (key.startsWith("FInt") || key.startsWith("DFInt") || key.startsWith("SFInt")) {
            require(value.toLongOrNull() != null) { AppStrings.get(R.string.dom_clientsettings_e79486, "$key 需要整数", key) }
        }
        val isAllowed = allowed(key)
        val note = when {
            isAllowed -> AppStrings.get(R.string.dom_clientsettings_c2b84b, "Allowlist 允许项")
            key.lowercase() in removedFpsAllowlistKeys -> AppStrings.get(R.string.dom_clientsettings_f8eef5, "已移出 Roblox 允许列表，需 Root 或重打包")
            else -> AppStrings.get(R.string.dom_clientsettings_9ef30e, "非白名单")
        }
        return entry.copy(allowlisted = isAllowed, note = note)
    }

    private fun JsonObjectBuilder.putTypedFlag(key: String, rawValue: String) {
        val trimmed = rawValue.trim()
        when {
            key.startsWith("FFlag") || key.startsWith("DFFlag") || key.startsWith("SFFlag") ->
                put(key, trimmed.equals("true", ignoreCase = true))
            key.startsWith("FInt") || key.startsWith("DFInt") || key.startsWith("SFInt") ->
                put(key, trimmed.toLong())
            key.startsWith("FString") || key.startsWith("DFString") || key.startsWith("SFString") ->
                put(key, rawValue)
            trimmed.equals("true", ignoreCase = true) -> put(key, true)
            trimmed.equals("false", ignoreCase = true) -> put(key, false)
            trimmed.toLongOrNull() != null -> put(key, trimmed.toLong())
            trimmed.toDoubleOrNull()?.isFinite() == true -> put(key, trimmed.toDouble())
            else -> put(key, rawValue)
        }
    }

    fun parse(text: String): List<FastFlagEntry> {
        require(text.toByteArray().size <= MAX_BYTES) { AppStrings.get(R.string.dom_clientsettings_0943fd, "Flags 超过 256 KiB") }
        val obj = runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")).jsonObject }
            .getOrElse { throw IllegalArgumentException(AppStrings.get(R.string.dom_clientsettings_452ed5, "需要合法的 JSON 对象")) }
        require(obj.size <= 2048) { AppStrings.get(R.string.dom_clientsettings_e6dc32, "最多允许 2048 项") }
        return obj.map { (key, v) ->
            require(v is JsonPrimitive && v !is JsonNull && (v.isString || v.booleanOrNull != null || v.doubleOrNull?.isFinite() == true)) { AppStrings.get(R.string.dom_clientsettings_27367d, "$key 必须是字符串、数字或布尔值", key) }
            validate(FastFlagEntry(key, v.content, FlagCategory.CUSTOM, false))
        }
    }

    private val engineManagedKeys = setOf(
        "DFIntTaskSchedulerTargetFps",
        "FFlagEnableAndroidVsync",
        "FFlagTaskSchedulerLimitTargetFpsTo2402",
        "FFlagDebugGraphicsPreferVulkan",
        "FFlagDebugGraphicsPreferOpenGL",
        "DFFlagDebugRenderForceTechnologyVoxel",
        "DFFlagDebugRenderForceTechnologyShadowMap",
        "DFFlagDebugRenderForceTechnologyFuture",
        "DFFlagTextureQualityOverrideEnabled",
        "DFIntTextureQualityOverride",
        "FIntDebugForceMSAASamples",
        "DFFlagDisableDPIScale",
        "FIntFRMMaxGrassDistance",
        "FIntFRMMinGrassDistance",
        "FFlagDebugSkyGray",
        "DFFlagDebugPauseVoxelizer",
        "FIntRenderShadowmapBias"
    ).map { it.lowercase() }.toSet()

    /**
     * Synchronizes engine toggles/presets into explicit [FastFlagEntry] rows inside the active profile,
     * preserving all unrelated user flags so Engine and Flags stay 100% transparent and consistent.
     */
    fun syncEngineToFlags(engine: EngineConfig, existing: List<FastFlagEntry>): List<FastFlagEntry> {
        val managed = mutableListOf<FastFlagEntry>()
        fun add(key: String, value: String) {
            managed += validate(FastFlagEntry(key, value, FlagCategory.RENDER, allowed(key)))
        }
        if (engine.fpsCap > 0) {
            add("DFIntTaskSchedulerTargetFps", engine.fpsCap.toString())
            if (engine.fpsCap > 60) add("FFlagEnableAndroidVsync", "false")
            if (engine.fpsCap > 240) add("FFlagTaskSchedulerLimitTargetFpsTo2402", "false")
        }
        when (engine.graphicsApi) {
            GraphicsApi.VULKAN -> add("FFlagDebugGraphicsPreferVulkan", "true")
            GraphicsApi.OPENGL_ES -> add("FFlagDebugGraphicsPreferOpenGL", "true")
            GraphicsApi.AUTO -> Unit
        }
        when (engine.lightingTechnology) {
            LightingTechnology.VOXEL -> add("DFFlagDebugRenderForceTechnologyVoxel", "true")
            LightingTechnology.SHADOW_MAP -> add("DFFlagDebugRenderForceTechnologyShadowMap", "true")
            LightingTechnology.FUTURE -> add("DFFlagDebugRenderForceTechnologyFuture", "true")
            LightingTechnology.DEFAULT -> Unit
        }
        if (engine.textureQuality != TextureQuality.DEFAULT) {
            add("DFFlagTextureQualityOverrideEnabled", "true")
            add(
                "DFIntTextureQualityOverride",
                when (engine.textureQuality) {
                    TextureQuality.HIGH -> "3"
                    TextureQuality.MEDIUM -> "2"
                    else -> "0"
                }
            )
        }
        if (engine.msaa != MsaaLevel.AUTO) {
            add("FIntDebugForceMSAASamples", engine.msaa.value.toString())
        }
        if (engine.disableDpiScale) {
            add("DFFlagDisableDPIScale", "true")
        }
        if (engine.simplifyGrass) {
            add("FIntFRMMaxGrassDistance", "0")
            add("FIntFRMMinGrassDistance", "0")
        }
        if (engine.greySky) {
            add("FFlagDebugSkyGray", "true")
        }
        if (engine.disableShadows) {
            add("DFFlagDebugPauseVoxelizer", "true")
            add("FIntRenderShadowmapBias", "-1")
        }
        val preserved = existing.filterNot { it.key.lowercase() in engineManagedKeys }
        return managed + preserved
    }

    /**
     * Reflects edits/removals made in the FastFlags list back into [EngineConfig] controls.
     */
    fun deriveEngineFromFlags(current: EngineConfig, flags: List<FastFlagEntry>): EngineConfig {
        val map = flags.associateBy { it.key.lowercase() }
        fun boolVal(key: String): Boolean = map[key.lowercase()]?.value?.equals("true", ignoreCase = true) == true
        fun intVal(key: String): Int? = map[key.lowercase()]?.value?.trim()?.toIntOrNull()

        val fps = intVal("DFIntTaskSchedulerTargetFps")?.let { raw ->
            if (raw == EngineConfig.UNLIMITED_FPS) EngineConfig.UNLIMITED_FPS else raw.coerceIn(0, 360)
        } ?: 0
        val graphicsApi = when {
            boolVal("FFlagDebugGraphicsPreferVulkan") -> GraphicsApi.VULKAN
            boolVal("FFlagDebugGraphicsPreferOpenGL") -> GraphicsApi.OPENGL_ES
            else -> GraphicsApi.AUTO
        }
        val lighting = when {
            boolVal("DFFlagDebugRenderForceTechnologyVoxel") -> LightingTechnology.VOXEL
            boolVal("DFFlagDebugRenderForceTechnologyShadowMap") -> LightingTechnology.SHADOW_MAP
            boolVal("DFFlagDebugRenderForceTechnologyFuture") -> LightingTechnology.FUTURE
            else -> LightingTechnology.DEFAULT
        }
        val texture = if (boolVal("DFFlagTextureQualityOverrideEnabled")) {
            when (intVal("DFIntTextureQualityOverride")) {
                3 -> TextureQuality.HIGH
                2 -> TextureQuality.MEDIUM
                0, 1 -> TextureQuality.LOW
                else -> TextureQuality.LOW
            }
        } else {
            TextureQuality.DEFAULT
        }
        val msaa = when (intVal("FIntDebugForceMSAASamples")) {
            1 -> MsaaLevel.OFF
            2 -> MsaaLevel.X2
            4 -> MsaaLevel.X4
            else -> MsaaLevel.AUTO
        }
        val disableDpiScale = boolVal("DFFlagDisableDPIScale")
        val simplifyGrass = intVal("FIntFRMMinGrassDistance") == 0 || intVal("FIntFRMMaxGrassDistance") == 0
        val greySky = boolVal("FFlagDebugSkyGray")
        val disableShadows = boolVal("DFFlagDebugPauseVoxelizer") || intVal("FIntRenderShadowmapBias") == -1

        return current.copy(
            fpsCap = fps,
            unlockAndroid60HzCap = if (fps > 60) true else current.unlockAndroid60HzCap,
            disableDpiScale = disableDpiScale,
            graphicsApi = graphicsApi,
            lightingTechnology = lighting,
            textureQuality = texture,
            msaa = msaa,
            simplifyGrass = simplifyGrass,
            greySky = greySky,
            disableShadows = disableShadows
        )
    }

    fun merge(engine: EngineConfig, flags: List<FastFlagEntry>): JsonObject = buildJsonObject {
        require(EngineConfig.isValidFpsCap(engine.fpsCap)) { AppStrings.get(R.string.dom_clientsettings_30cda9, "帧率必须在 0–360 之间，或设为 9999（无限制）") }
        require(EngineConfig.isValidResolutionScale(engine.resolutionScalePercent)) {
            AppStrings.get(R.string.dom_clientsettings_res_invalid, "分辨率缩放必须为 0（跟随系统）或 30%–100%")
        }
        if (engine.fpsCap > 0) {
            put("DFIntTaskSchedulerTargetFps", engine.fpsCap)
            if (engine.fpsCap > 60) put("FFlagEnableAndroidVsync", false)
            if (engine.fpsCap > 240) put("FFlagTaskSchedulerLimitTargetFpsTo2402", false)
        }
        when (engine.graphicsApi) {
            GraphicsApi.VULKAN -> put("FFlagDebugGraphicsPreferVulkan", true)
            GraphicsApi.OPENGL_ES -> put("FFlagDebugGraphicsPreferOpenGL", true)
            GraphicsApi.AUTO -> Unit
        }
        when (engine.lightingTechnology) {
            LightingTechnology.VOXEL -> put("DFFlagDebugRenderForceTechnologyVoxel", true)
            LightingTechnology.SHADOW_MAP -> put("DFFlagDebugRenderForceTechnologyShadowMap", true)
            LightingTechnology.FUTURE -> put("DFFlagDebugRenderForceTechnologyFuture", true)
            LightingTechnology.DEFAULT -> Unit
        }
        if (engine.textureQuality != TextureQuality.DEFAULT) {
            put("DFFlagTextureQualityOverrideEnabled", true)
            put("DFIntTextureQualityOverride", when (engine.textureQuality) {
                TextureQuality.HIGH -> 3
                TextureQuality.MEDIUM -> 2
                else -> 0
            })
        }
        if (engine.msaa != MsaaLevel.AUTO) put("FIntDebugForceMSAASamples", engine.msaa.value)
        if (engine.disableDpiScale) put("DFFlagDisableDPIScale", true)
        if (engine.simplifyGrass) {
            put("FIntFRMMaxGrassDistance", 0)
            put("FIntFRMMinGrassDistance", 0)
        }
        if (engine.greySky) put("FFlagDebugSkyGray", true)
        if (engine.disableShadows) {
            put("DFFlagDebugPauseVoxelizer", true)
            put("FIntRenderShadowmapBias", -1)
        }
        // Explicit values in the selected profile win over engine presets.
        flags.forEach {
            validate(it)
            putTypedFlag(it.key, it.value)
        }
    }.also { require(it.toString().toByteArray().size <= MAX_BYTES) { AppStrings.get(R.string.dom_clientsettings_6c4117, "合并后的设置超过 256 KiB") } }
}

package com.flowstrap.mobile.domain

import com.flowstrap.mobile.domain.model.*
import kotlinx.serialization.json.*
import java.net.URI

/** Only recognized Roblox game links are converted to a new, package-scoped intent. */
fun parsePlaceId(input: String): String? {
    val text = input.trim()
    fun valid(id: String?) = id?.takeIf { it.matches(Regex("[1-9][0-9]{0,18}")) && it.toLongOrNull() != null }
    valid(text)?.let { return it }
    val uri = runCatching { URI(text) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    if (uri.userInfo != null || uri.port != -1) return null
    when (uri.scheme?.lowercase()) {
        "http", "https" -> {
            if (host != "roblox.com" && !host.endsWith(".roblox.com")) return null
            Regex("^/(?:[a-z]{2}(?:-[a-z]{2})?/)?games/([0-9]+)(?:/|$)", RegexOption.IGNORE_CASE)
                .find(uri.path)?.let { return valid(it.groupValues[1]) }
        }
        "roblox" -> if (host != "experiences" || uri.path != "/start") return null
        else -> return null
    }
    return valid(uri.rawQuery?.split('&')?.singleOrNull { it.startsWith("placeId=", true) }?.substringAfter('='))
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
    private val keyPattern = Regex("[A-Za-z][A-Za-z0-9_]{0,159}")
    const val MAX_BYTES = 256 * 1024
    fun allowed(key: String) = key in allowed

    fun validate(entry: FastFlagEntry): FastFlagEntry {
        val (key, value) = entry
        require(keyPattern.matches(key) && value.length in 1..4096 && '\u0000' !in value) { "无效的 Flag：${key.take(64)}" }
        if (key.startsWith("FFlag") || key.startsWith("DFFlag") || key.startsWith("SFFlag")) {
            require(value.lowercase() in setOf("true", "false")) { "$key 需要 True 或 False" }
        }
        if (key.startsWith("FInt") || key.startsWith("DFInt") || key.startsWith("SFInt")) {
            require(value.toLongOrNull() != null) { "$key 需要整数" }
        }
        return entry.copy(allowlisted = allowed(key), note = if (allowed(key)) "Allowlist 允许项" else "不在允许列表中，客户端可能忽略")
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
        require(text.toByteArray().size <= MAX_BYTES) { "Flags 超过 256 KiB" }
        val obj = runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")).jsonObject }
            .getOrElse { throw IllegalArgumentException("需要合法的 JSON 对象") }
        require(obj.size <= 2048) { "最多允许 2048 项" }
        return obj.map { (key, v) ->
            require(v is JsonPrimitive && v !is JsonNull && (v.isString || v.booleanOrNull != null || v.doubleOrNull?.isFinite() == true)) { "$key 必须是字符串、数字或布尔值" }
            validate(FastFlagEntry(key, v.content, FlagCategory.CUSTOM, false))
        }
    }

    fun merge(engine: EngineConfig, flags: List<FastFlagEntry>): JsonObject = buildJsonObject {
        require(engine.fpsCap in 0..360) { "帧率必须在 0–360 之间" }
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
    }.also { require(it.toString().toByteArray().size <= MAX_BYTES) { "合并后的设置超过 256 KiB" } }
}

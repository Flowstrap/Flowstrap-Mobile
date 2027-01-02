package com.flowstrap.mobile.domain

import kotlin.math.roundToInt

fun isVivoOrIqooDevice(manufacturer: String, brand: String): Boolean {
    val m = manufacturer.lowercase()
    val b = brand.lowercase()
    return "vivo" in m || "iqoo" in m || "vivo" in b || "iqoo" in b
}

fun isNubiaOrRedMagicDevice(manufacturer: String, brand: String, model: String = ""): Boolean {
    val m = manufacturer.lowercase()
    val b = brand.lowercase()
    val md = model.lowercase()
    return "nubia" in m || "redmagic" in m || "nubia" in b || "redmagic" in b || "redmagic" in md
}

fun resolveMaxDisplayHz(refreshRates: List<Float>): Int? =
    refreshRates.filter { it >= 50f && it.isFinite() }.maxOrNull()?.roundToInt()

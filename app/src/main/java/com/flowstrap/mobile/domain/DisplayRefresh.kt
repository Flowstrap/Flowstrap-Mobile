package com.flowstrap.mobile.domain

import kotlin.math.roundToInt

fun isVivoOrIqooDevice(manufacturer: String, brand: String): Boolean {
    val m = manufacturer.lowercase()
    val b = brand.lowercase()
    return "vivo" in m || "iqoo" in m || "vivo" in b || "iqoo" in b
}

fun resolveMaxDisplayHz(refreshRates: List<Float>): Int? =
    refreshRates.filter { it >= 50f && it.isFinite() }.maxOrNull()?.roundToInt()

package dev.vespian.ui

import kotlin.math.floor

internal data class NightChartPoint(val actual: Double, val low: Double?, val high: Double?)

internal fun nightChartPoint(actual: Double, low: Double?, high: Double?): NightChartPoint {
    // All nights share a noon-to-noon axis, so 23:50 and 00:10 are nearby.
    // Shift the whole forecast band by the same amount as its observed onset
    // to retain its width, order and hit/miss relationship across midnight.
    val day = floor((actual - 12.0) / 24.0) * 24.0
    return NightChartPoint(actual - day, low?.minus(day), high?.minus(day))
}

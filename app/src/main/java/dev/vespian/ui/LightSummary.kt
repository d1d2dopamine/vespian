package dev.vespian.ui

import dev.vespian.db.LightSample
import dev.vespian.model.Physics

private const val LIGHT_HOURS = 24
private const val LIGHT_HOUR_MS = 60 * 60 * 1000L
internal const val LIGHT_WINDOW_MS = LIGHT_HOURS * LIGHT_HOUR_MS
private const val BRIGHT_LUX = 1000f

internal data class LightSummary(
    val doses: List<Double?>,
    val peakLux: Float,
    val bright: Int,
    val trusted: Int,
    val skipped: Int,
)

internal fun summarizeLight(samples: List<LightSample>, now: Long): LightSummary {
    val from = now - LIGHT_WINDOW_MS
    val sums = DoubleArray(LIGHT_HOURS)
    val counts = IntArray(LIGHT_HOURS)
    var peak = 0f
    var bright = 0
    var trusted = 0
    var skipped = 0
    for (sample in samples) {
        if (sample.at !in from..now) continue
        if (sample.kind != LightSample.KIND_OK || !sample.lux.isFinite() || sample.lux < 0f) {
            skipped++
            continue
        }
        // The inclusive upper bound falls into the last bar.
        val hour = ((sample.at - from) / LIGHT_HOUR_MS).toInt().coerceAtMost(LIGHT_HOURS - 1)
        sums[hour] += Physics.dose(sample.lux.toDouble())
        counts[hour]++
        trusted++
        peak = maxOf(peak, sample.lux)
        if (sample.lux >= BRIGHT_LUX) bright++
    }
    // A real zero is darkness. A missing value is not a measurement.
    val doses = List(LIGHT_HOURS) { hour ->
        if (counts[hour] == 0) null else sums[hour] / counts[hour]
    }
    return LightSummary(doses, peak, bright, trusted, skipped)
}

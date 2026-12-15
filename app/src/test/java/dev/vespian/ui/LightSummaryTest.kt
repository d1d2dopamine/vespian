package dev.vespian.ui

import dev.vespian.db.LightSample
import org.junit.Assert.*
import org.junit.Test

class LightSummaryTest {
    private val now = 1_700_000_000_000L
    private val first = now - 86_400_000L

    private fun sample(at: Long, lux: Float, kind: Int = LightSample.KIND_OK) =
        LightSample(at = at, lux = lux, screenOn = false, kind = kind)

    @Test fun missingAndPocketWindowsDoNotDimARealReading() {
        val summary = summarizeLight(listOf(
            sample(first, 1200f),
            sample(first + 300_000, 0f, LightSample.KIND_GAP),
            sample(first + 600_000, 1f, LightSample.KIND_OCCLUDED),
            sample(first + 3_600_000, 0f),
        ), now)
        println("Data summary: first bar=${summary.doses[0]} peak=${summary.peakLux} bright=${summary.bright} trusted=${summary.trusted} skipped=${summary.skipped}")
        assertEquals(0.8, summary.doses[0]!!, 1e-12)
        assertEquals(0.0, summary.doses[1]!!, 0.0)
        assertNull(summary.doses[2])
        assertEquals(2, summary.trusted)
        assertEquals(2, summary.skipped)
        assertEquals(1, summary.bright)
        assertEquals(1200f, summary.peakLux, 0f)
    }

    @Test fun aDayWithNothingUsableDoesNotClaimDarknessOrBrightness() {
        val summary = summarizeLight(listOf(
            sample(first, 0f, LightSample.KIND_GAP),
            sample(now, 2400f, LightSample.KIND_OCCLUDED),
        ), now)
        assertTrue(summary.doses.all { it == null })
        assertEquals(0, summary.trusted)
        assertEquals(2, summary.skipped)
        assertEquals(0, summary.bright)
        assertEquals(0f, summary.peakLux, 0f)
    }

    @Test fun invalidNumericReadingsAreNotUsedToDrawTheChart() {
        val summary = summarizeLight(listOf(
            sample(first, Float.NaN), sample(first, Float.POSITIVE_INFINITY),
            sample(first, -10f), sample(first, 0f),
        ), now)
        assertEquals(0.0, summary.doses[0]!!, 0.0)
        assertEquals(1, summary.trusted)
        assertEquals(3, summary.skipped)
        assertEquals(0, summary.bright)
    }

    @Test fun requestedWindowHasTwentyFourBarsAndIncludesBothEnds() {
        val summary = summarizeLight(listOf(
            sample(first - 1, 2000f), sample(first, 300f),
            sample(now, 1000f), sample(now + 1, 2000f),
        ), now)
        assertEquals(24, summary.doses.size)
        assertEquals(0.5, summary.doses.first()!!, 0.0)
        assertEquals(1000.0 / 1300.0, summary.doses.last()!!, 1e-12)
        assertEquals(2, summary.trusted)
        assertEquals(0, summary.skipped)
        assertEquals(1000f, summary.peakLux, 0f)
        assertEquals(1, summary.bright)
    }

    @Test fun realReadingsAreStillAveragedInTheSameHour() {
        val summary = summarizeLight(listOf(sample(first, 300f), sample(first, 0f)), now)
        assertEquals(0.25, summary.doses.first()!!, 0.0)
        assertEquals(2, summary.trusted)
        assertEquals(0, summary.skipped)
    }
}

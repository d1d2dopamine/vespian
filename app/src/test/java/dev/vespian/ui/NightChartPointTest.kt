package dev.vespian.ui

import org.junit.Assert.*
import org.junit.Test

class NightChartPointTest {
    private val date = 20_000.0 * 24.0

    @Test fun equalBedtimesOnDifferentDatesHaveTheSameHeight() {
        val first = nightChartPoint(date + 23.5, null, null)
        val later = nightChartPoint(date + 5 * 24 + 23.5, null, null)
        assertEquals(23.5, first.actual, 0.0)
        assertEquals(first, later)
    }

    @Test fun goingThroughMidnightDoesNotIntroduceAFullDayJump() {
        val evening = nightChartPoint(date + 23.75, null, null)
        val morning = nightChartPoint(date + 3 * 24 + 0.25, null, null)
        assertEquals(0.5, morning.actual - evening.actual, 0.0)
    }

    @Test fun bandThatCrossesMidnightStillContainsItsHit() {
        val point = nightChartPoint(date + 24.25, date + 23.5, date + 25.0)
        assertEquals(NightChartPoint(24.25, 23.5, 25.0), point)
        assertTrue(point.actual in point.low!!..point.high!!)
    }

    @Test fun bandAcrossTheAxisSeamIsNotWrappedIndependently() {
        val point = nightChartPoint(date + 12.25, date + 11.5, date + 12.5)
        assertEquals(1.0, point.high!! - point.low!!, 0.0)
        assertTrue(point.actual in point.low..point.high)
    }

    @Test fun missingBandAndMissAreNotTurnedIntoHits() {
        val ungraded = nightChartPoint(date + 25.5, null, null)
        assertNull(ungraded.low)
        assertNull(ungraded.high)
        val miss = nightChartPoint(date + 25.5, date + 23.75, date + 24.25)
        assertTrue(miss.actual > miss.high!!)
    }
}

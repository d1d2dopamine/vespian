package dev.vespian.health

import androidx.health.connect.client.records.SleepSessionRecord
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class SleepStageMinutesTest {
    private val start = Instant.parse("2026-12-14T23:00:00Z")

    @Test
    fun shortStagesDoNotLoseMinutesAcrossTheNight() {
        val stages = (0L until 320).map { index ->
            val from = start.plusSeconds(index * 90)
            SleepSessionRecord.Stage(from, from.plusSeconds(90), SleepSessionRecord.STAGE_TYPE_LIGHT)
        }
        assertEquals(SleepStageMinutes(480, 0, 0, 0), summarizeSleepStages(stages, 480))
    }

    @Test
    fun sleepAndItsStagesKeepFractionsWithoutCountingGaps() {
        fun stage(at: Long, length: Long, kind: Int) =
            SleepSessionRecord.Stage(start.plusSeconds(at), start.plusSeconds(at + length), kind)

        val stages = listOf(
            stage(0, 35, SleepSessionRecord.STAGE_TYPE_DEEP),
            stage(35, 40, SleepSessionRecord.STAGE_TYPE_DEEP),
            stage(75, 35, SleepSessionRecord.STAGE_TYPE_REM),
            stage(110, 40, SleepSessionRecord.STAGE_TYPE_REM),
            stage(150, 30, SleepSessionRecord.STAGE_TYPE_LIGHT),
            stage(180, 39, SleepSessionRecord.STAGE_TYPE_AWAKE),
            stage(220, 32, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED),
            stage(260, 120, SleepSessionRecord.STAGE_TYPE_UNKNOWN),
        )
        assertEquals(SleepStageMinutes(3, 1, 1, 1), summarizeSleepStages(stages, 480))
    }

    @Test
    fun withoutAStageBreakdownTheSessionTotalIsRetained() {
        assertEquals(SleepStageMinutes(477, 0, 0, 0), summarizeSleepStages(emptyList(), 477))
    }
}

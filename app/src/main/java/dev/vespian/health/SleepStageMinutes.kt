package dev.vespian.health

import androidx.health.connect.client.records.SleepSessionRecord
import java.time.Duration

internal data class SleepStageMinutes(val asleep: Long, val deep: Long, val rem: Long, val awake: Long)

internal fun summarizeSleepStages(
    stages: List<SleepSessionRecord.Stage>,
    sessionMinutes: Long,
): SleepStageMinutes {
    if (stages.isEmpty()) return SleepStageMinutes(sessionMinutes, 0, 0, 0)

    var deep = Duration.ZERO
    var rem = Duration.ZERO
    var awake = Duration.ZERO
    var lightOrUnspecifiedSleep = Duration.ZERO
    for (stage in stages) {
        val duration = Duration.between(stage.startTime, stage.endTime)
        when (stage.stage) {
            SleepSessionRecord.STAGE_TYPE_DEEP -> deep = deep.plus(duration)
            SleepSessionRecord.STAGE_TYPE_REM -> rem = rem.plus(duration)
            SleepSessionRecord.STAGE_TYPE_LIGHT,
            SleepSessionRecord.STAGE_TYPE_SLEEPING -> lightOrUnspecifiedSleep = lightOrUnspecifiedSleep.plus(duration)
            SleepSessionRecord.STAGE_TYPE_AWAKE,
            SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
            SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> awake = awake.plus(duration)
        }
    }
    // Convert only after summing; a watch may record stages shorter than a minute.
    val asleep = deep.plus(rem).plus(lightOrUnspecifiedSleep)
    return SleepStageMinutes(asleep.toMinutes(), deep.toMinutes(), rem.toMinutes(), awake.toMinutes())
}

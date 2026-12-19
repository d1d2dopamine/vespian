package dev.vespian.bridge

import dev.vespian.db.Nap
import dev.vespian.db.Night
import dev.vespian.model.Forecast

/**
 * Pure-JVM JSON serialization and validation for the open on-device `vespian-sleep-v1`
 * and `screen-activity-v1` local bridge schemas (zero Android `org.json` runtime dependency
 * so unit tests run identically on JVM and Android).
 */
object SleepBridgeContract {
    const val AUTHORITY: String = "dev.vespian.bridge"
    const val SLEEP_URI: String = "content://$AUTHORITY/v1/sleep"
    const val SCHEMA_SLEEP_V1: String = "vespian-sleep-v1"
    const val SCHEMA_SCREEN_V1: String = "screen-activity-v1"
    const val SCHEMA_VERSION: Int = 1
    const val METHOD_INGEST_SCREEN_SIGNALS: String = "ingest_screen_signals"

    const val COL_SCHEMA: String = "schema"
    const val COL_PAYLOAD_JSON: String = "payload_json"
    const val COL_GENERATED_AT_MS: String = "generated_at_ms"

    const val MAX_SCREEN_SIGNAL_DAYS: Int = 90

    data class ScreenDaySignal(
        val dateKey: String,
        val lastScreenOffMs: Long?,
        val firstScreenOnMs: Long?,
        val nightChecks: Int,
    )

    fun buildSleepPayload(
        appVersion: String,
        timeZoneId: String,
        generatedAtMs: Long,
        nights: List<Night>,
        naps: List<Nap>,
        forecast: Forecast?,
    ): String {
        val sb = StringBuilder(2048)
        sb.append('{')
        sb.append("\"schema\":").append(q(SCHEMA_SLEEP_V1))
        sb.append(",\"schema_version\":").append(SCHEMA_VERSION)
        sb.append(",\"app_version\":").append(q(appVersion))
        sb.append(",\"generated_at_ms\":").append(generatedAtMs)
        sb.append(",\"time_zone\":").append(q(timeZoneId))

        sb.append(",\"nights\":[")
        val sortedNights = nights.sortedBy { it.dateKey }
        for (i in sortedNights.indices) {
            if (i > 0) sb.append(',')
            val n = sortedNights[i]
            sb.append('{')
            sb.append("\"date_key\":").append(q(n.dateKey))
            sb.append(",\"sleep_start_ms\":").append(n.sleepStart)
            sb.append(",\"sleep_end_ms\":").append(n.sleepEnd)
            sb.append(",\"minutes_asleep\":").append(n.minutesAsleep)
            sb.append(",\"minutes_deep\":").append(n.minutesDeep)
            sb.append(",\"minutes_rem\":").append(n.minutesRem)
            sb.append(",\"minutes_awake\":").append(n.minutesAwake)
            sb.append(",\"hr_min\":").append(n.hrMin?.toString() ?: "null")
            sb.append(",\"hr_min_at_ms\":").append(n.hrMinAt?.toString() ?: "null")
            sb.append(",\"hr_mean\":").append(n.hrMean?.toString() ?: "null")
            sb.append(",\"spo2_mean\":").append(n.spo2Mean?.let { round2(it.toDouble()).toString() } ?: "null")
            sb.append(",\"source\":").append(q(n.source))
            sb.append('}')
        }
        sb.append(']')

        sb.append(",\"naps\":[")
        val validNaps = naps.filter { it.end > it.start }.sortedBy { it.start }
        for (i in validNaps.indices) {
            if (i > 0) sb.append(',')
            val nap = validNaps[i]
            sb.append('{')
            sb.append("\"start_ms\":").append(nap.start)
            sb.append(",\"end_ms\":").append(nap.end)
            sb.append(",\"minutes\":").append(nap.minutes)
            sb.append(",\"source\":").append(q(nap.source))
            sb.append('}')
        }
        sb.append(']')

        if (forecast != null && forecast.nights > 0) {
            sb.append(",\"forecast\":{")
            sb.append("\"computed_at_ms\":").append(forecast.computedAt ?: generatedAtMs)
            sb.append(",\"nights_used\":").append(forecast.nights)
            sb.append(",\"onset_low_hour\":").append(round2(forecast.onset.low))
            sb.append(",\"onset_median_hour\":").append(round2(forecast.onset.median))
            sb.append(",\"onset_high_hour\":").append(round2(forecast.onset.high))
            sb.append(",\"wake_median_hour\":").append(round2(forecast.wake.median))
            sb.append(",\"drift_per_day_hours\":").append(round2(forecast.driftPerDay))
            sb.append('}')
        }

        sb.append('}')
        return sb.toString()
    }

    private val SCHEMA_RE = Regex("\"schema\"\\s*:\\s*\"([^\"]+)\"")
    private val DAYS_ARRAY_RE = Regex("\"days\"\\s*:\\s*\\[(.*)]", setOf(RegexOption.DOT_MATCHES_ALL))
    private val OBJECT_RE = Regex("\\{[^{}]*}")
    private val DATE_KEY_RE = Regex("\"date_key\"\\s*:\\s*\"(\\d{4}-\\d{2}-\\d{2})\"")
    private val OFF_MS_RE = Regex("\"last_screen_off_ms\"\\s*:\\s*(\\d+)")
    private val ON_MS_RE = Regex("\"first_screen_on_ms\"\\s*:\\s*(\\d+)")
    private val CHECKS_RE = Regex("\"night_checks\"\\s*:\\s*(\\d+)")

    fun parseScreenSignals(payloadJson: String): List<ScreenDaySignal>? {
        val trimmed = payloadJson.trim()
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return null
        val schema = SCHEMA_RE.find(trimmed)?.groupValues?.getOrNull(1) ?: return null
        if (schema != SCHEMA_SCREEN_V1) return null
        val daysBody = DAYS_ARRAY_RE.find(trimmed)?.groupValues?.getOrNull(1) ?: return null

        val out = ArrayList<ScreenDaySignal>()
        for (match in OBJECT_RE.findAll(daysBody)) {
            if (out.size >= MAX_SCREEN_SIGNAL_DAYS) break
            val item = match.value
            val dateKey = DATE_KEY_RE.find(item)?.groupValues?.getOrNull(1) ?: continue
            val offMs = OFF_MS_RE.find(item)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
            val onMs = ON_MS_RE.find(item)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
            val checks = (CHECKS_RE.find(item)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0).coerceIn(0, 500)
            out.add(ScreenDaySignal(dateKey, offMs, onMs, checks))
        }
        return out
    }

    fun encodeScreenSignals(signals: List<ScreenDaySignal>): String {
        val sb = StringBuilder(512)
        sb.append("{\"schema\":").append(q(SCHEMA_SCREEN_V1)).append(",\"days\":[")
        val sorted = signals.sortedBy { it.dateKey }.takeLast(MAX_SCREEN_SIGNAL_DAYS)
        for (i in sorted.indices) {
            if (i > 0) sb.append(',')
            val s = sorted[i]
            sb.append('{')
            sb.append("\"date_key\":").append(q(s.dateKey))
            sb.append(",\"last_screen_off_ms\":").append(s.lastScreenOffMs?.toString() ?: "null")
            sb.append(",\"first_screen_on_ms\":").append(s.firstScreenOnMs?.toString() ?: "null")
            sb.append(",\"night_checks\":").append(s.nightChecks)
            sb.append('}')
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun q(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) sb.append(' ') else sb.append(ch)
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
}

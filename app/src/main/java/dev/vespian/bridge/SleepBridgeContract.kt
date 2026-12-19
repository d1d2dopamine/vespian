package dev.vespian.bridge

import dev.vespian.db.Nap
import dev.vespian.db.Night
import dev.vespian.model.Forecast
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure JSON serialization and validation for the open on-device `vespian-sleep-v1`
 * and `screen-activity-v1` local bridge schemas.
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
        val root = JSONObject()
        root.put("schema", SCHEMA_SLEEP_V1)
        root.put("schema_version", SCHEMA_VERSION)
        root.put("app_version", appVersion)
        root.put("generated_at_ms", generatedAtMs)
        root.put("time_zone", timeZoneId)

        val nightsArr = JSONArray()
        for (n in nights.sortedBy { it.dateKey }) {
            val o = JSONObject()
            o.put("date_key", n.dateKey)
            o.put("sleep_start_ms", n.sleepStart)
            o.put("sleep_end_ms", n.sleepEnd)
            o.put("minutes_asleep", n.minutesAsleep)
            o.put("minutes_deep", n.minutesDeep)
            o.put("minutes_rem", n.minutesRem)
            o.put("minutes_awake", n.minutesAwake)
            o.put("hr_min", n.hrMin ?: JSONObject.NULL)
            o.put("hr_min_at_ms", n.hrMinAt ?: JSONObject.NULL)
            o.put("hr_mean", n.hrMean ?: JSONObject.NULL)
            o.put("spo2_mean", n.spo2Mean?.toDouble() ?: JSONObject.NULL)
            o.put("source", n.source)
            nightsArr.put(o)
        }
        root.put("nights", nightsArr)

        val napsArr = JSONArray()
        for (nap in naps.sortedBy { it.start }) {
            if (nap.end <= nap.start) continue
            val o = JSONObject()
            o.put("start_ms", nap.start)
            o.put("end_ms", nap.end)
            o.put("minutes", nap.minutes)
            o.put("source", nap.source)
            napsArr.put(o)
        }
        root.put("naps", napsArr)

        if (forecast != null && forecast.nights > 0) {
            val f = JSONObject()
            f.put("computed_at_ms", forecast.computedAt ?: generatedAtMs)
            f.put("nights_used", forecast.nights)
            f.put("onset_low_hour", round2(forecast.onset.low))
            f.put("onset_median_hour", round2(forecast.onset.median))
            f.put("onset_high_hour", round2(forecast.onset.high))
            f.put("wake_median_hour", round2(forecast.wake.median))
            f.put("drift_per_day_hours", round2(forecast.driftPerDay))
            root.put("forecast", f)
        }

        return root.toString()
    }

    fun parseScreenSignals(payloadJson: String): List<ScreenDaySignal>? {
        val root = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return null
        if (root.optString("schema") != SCHEMA_SCREEN_V1) return null
        val days = root.optJSONArray("days") ?: return null
        val out = ArrayList<ScreenDaySignal>(minOf(days.length(), MAX_SCREEN_SIGNAL_DAYS))
        val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        for (i in 0 until minOf(days.length(), MAX_SCREEN_SIGNAL_DAYS)) {
            val item = days.optJSONObject(i) ?: continue
            val dateKey = item.optString("date_key")
            if (!dateRegex.matches(dateKey)) continue
            val offMs = if (item.isNull("last_screen_off_ms")) null else item.optLong("last_screen_off_ms", -1L).takeIf { it > 0L }
            val onMs = if (item.isNull("first_screen_on_ms")) null else item.optLong("first_screen_on_ms", -1L).takeIf { it > 0L }
            val checks = item.optInt("night_checks", 0).coerceIn(0, 500)
            out.add(ScreenDaySignal(dateKey, offMs, onMs, checks))
        }
        return out
    }

    fun encodeScreenSignals(signals: List<ScreenDaySignal>): String {
        val root = JSONObject()
        root.put("schema", SCHEMA_SCREEN_V1)
        val arr = JSONArray()
        for (s in signals.sortedBy { it.dateKey }.takeLast(MAX_SCREEN_SIGNAL_DAYS)) {
            val o = JSONObject()
            o.put("date_key", s.dateKey)
            o.put("last_screen_off_ms", s.lastScreenOffMs ?: JSONObject.NULL)
            o.put("first_screen_on_ms", s.firstScreenOnMs ?: JSONObject.NULL)
            o.put("night_checks", s.nightChecks)
            arr.put(o)
        }
        root.put("days", arr)
        return root.toString()
    }

    private fun round2(v: Double): Double = Math.round(v * 100.0) / 100.0
}

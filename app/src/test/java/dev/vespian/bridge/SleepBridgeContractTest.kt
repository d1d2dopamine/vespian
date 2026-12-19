package dev.vespian.bridge

import dev.vespian.db.Nap
import dev.vespian.db.Night
import dev.vespian.model.Band
import dev.vespian.model.Forecast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepBridgeContractTest {

    @Test
    fun buildSleepPayload_serializesNightsNapsAndForecastWithoutSecrets() {
        val night = Night(
            dateKey = "2026-12-19",
            sleepStart = 1_766_091_600_000L,
            sleepEnd = 1_766_118_600_000L,
            minutesAsleep = 430,
            minutesDeep = 95,
            minutesRem = 102,
            minutesAwake = 20,
            hrMin = 52,
            hrMinAt = 1_766_102_400_000L,
            hrMean = 60,
            spo2Mean = 97.5f,
            source = "mi",
            importedAt = 1_766_120_000_000L,
        )
        val nap = Nap(
            start = 1_766_142_000_000L,
            end = 1_766_145_600_000L,
            source = "mi",
        )
        val forecast = Forecast(
            gate = Band(median = 1.5, low = 0.8, high = 2.2),
            onset = Band(median = 2.1, low = 1.25, high = 3.05),
            wake = Band(median = 9.8, low = 8.9, high = 10.7),
            reverseAlarm = null,
            driftPerDay = 0.12,
            nights = 14,
            caffeineNow = 0.0,
            computedAt = 1_766_120_500_000L,
        )

        val json = SleepBridgeContract.buildSleepPayload(
            appVersion = "0.1.99",
            timeZoneId = "Asia/Yekaterinburg",
            generatedAtMs = 1_766_121_000_000L,
            nights = listOf(night),
            naps = listOf(nap),
            forecast = forecast,
        )

        assertTrue(json.contains("\"schema\":\"vespian-sleep-v1\""))
        assertTrue(json.contains("\"date_key\":\"2026-12-19\""))
        assertTrue(json.contains("\"minutes_asleep\":430"))
        assertTrue(json.contains("\"hr_min\":52"))
        assertTrue(json.contains("\"onset_median_hour\":2.1"))
        assertFalse(json.contains("bot_token"))
        assertFalse(json.contains("vespian_secrets"))
    }

    @Test
    fun screenSignals_roundTripAndRejectInvalidSchema() {
        val raw = SleepBridgeContract.encodeScreenSignals(
            listOf(
                SleepBridgeContract.ScreenDaySignal(
                    dateKey = "2026-12-19",
                    lastScreenOffMs = 1_766_091_000_000L,
                    firstScreenOnMs = 1_766_119_000_000L,
                    nightChecks = 1,
                )
            )
        )
        val parsed = SleepBridgeContract.parseScreenSignals(raw)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.size)
        assertEquals("2026-12-19", parsed[0].dateKey)
        assertEquals(1_766_091_000_000L, parsed[0].lastScreenOffMs)
        assertEquals(1, parsed[0].nightChecks)

        assertNull(SleepBridgeContract.parseScreenSignals("{\"schema\":\"wrong\"}"))
        assertNull(SleepBridgeContract.parseScreenSignals("not json"))
    }
}

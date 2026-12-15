package dev.vespian.db

import android.content.Context
import dev.vespian.export.Backup
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.system.measureTimeMillis

class LightRestoreHarness {
    private val context = Context()
    private val now = System.currentTimeMillis()
    private val bright = LightSample(at = now - 60_000, lux = 1500f, screenOn = true, screenMs = 60_000, brightness = 123)

    @Before fun resetDb() { Db.current = Db() }

    private suspend fun backupWith(vararg entries: LightSample): String {
        for (row in entries) Db.current.light().put(row)
        return Backup.build(context).also { Db.current = Db() }
    }

    private suspend fun rows() = Db.current.light().between(0L, now)
    private suspend fun dataTabCounts(): Pair<Int, Int> {
        val samples = Db.current.light().between(now - 24 * 3_600_000L, now)
        return samples.size to samples.count { it.lux >= 1000f }
    }

    @Test fun secondRestoreDoesNotRaiseVisibleDataTabCounts() = runBlocking {
        val backup = backupWith(bright, bright.copy(at = bright.at - 1, lux = 22f))
        val insertedFirst = Backup.restore(context, backup).light
        val first = dataTabCounts()
        val insertedAgain = Backup.restore(context, backup).light
        val second = dataTabCounts()
        println("Data tab (total / >= 1000 lux): $first after first restore, $second after second; restored light: $insertedFirst, $insertedAgain")
        assertEquals(2 to 1, first)
        assertEquals(first, second)
        assertEquals(2, insertedFirst)
        assertEquals(0, insertedAgain)
    }

    @Test fun identicalMeasurementsKeepTheirMultiplicityAndExistingIds() = runBlocking {
        val unrelated = bright.copy(at = bright.at + 1)
        val sameTimeButDifferent = bright.copy(brightness = 124)
        val backup = backupWith(bright, bright, sameTimeButDifferent)
        Db.current.light().put(bright)
        Db.current.light().put(unrelated)
        assertEquals(2, Backup.restore(context, backup).light)
        val actual = rows()
        assertEquals(listOf(1L, 2L), actual.filter { it.id <= 2 }.map { it.id })
        assertEquals(2, actual.count { it.copy(id = 0) == bright })
        assertEquals(1, actual.count { it.copy(id = 0) == sameTimeButDifferent })
        assertEquals(0, Backup.restore(context, backup).light)
        assertEquals(actual, rows())
    }

    @Test fun allPersistedFieldsSeparateDifferentMeasurements() = runBlocking {
        val entries = listOf(bright, bright.copy(lux = 1510f), bright.copy(screenOn = false),
            bright.copy(kind = LightSample.KIND_GAP), bright.copy(screenMs = 12L),
            bright.copy(brightness = 12), bright.copy(at = bright.at - 1))
        val backup = backupWith(*entries.toTypedArray())
        Db.current.light().put(bright)
        assertEquals(entries.size - 1, Backup.restore(context, backup).light)
        assertEquals(entries.toSet(), rows().map { it.copy(id = 0) }.toSet())
    }

    @Test fun legacyColumnsAndSignedZeroAreStillAccepted() = runBlocking {
        val backup = """{"format":"vespian-backup","backup_version":1,"light":[[${bright.at},-0.0,0]]}"""
        assertEquals(1, Backup.restore(context, backup).light)
        val first = rows().single()
        assertEquals(0f, first.lux)
        assertFalse(first.screenOn)
        assertEquals(LightSample.KIND_OK, first.kind)
        assertEquals(0L, first.screenMs)
        assertEquals(-1, first.brightness)
        assertEquals(0, Backup.restore(context, backup).light)
        assertEquals(first, rows().single())
    }

    @Test fun fullRetentionWindowUsesBoundedBatchesAndIndexedPaging() = runBlocking {
        val size = 90 * 288
        val data = JSONArray()
        for (i in 1..size) data.put(JSONArray(listOf(now - i * 300_000L, i % 2000, 0, 0, 0, -1)))
        val backup = JSONObject().put("format", "vespian-backup").put("backup_version", 1).put("light", data).toString()
        val firstMs = measureTimeMillis { assertEquals(size, Backup.restore(context, backup).light) }
        val againMs = measureTimeMillis { assertEquals(0, Backup.restore(context, backup).light) }
        assertEquals(size, rows().size)
        val db = Db.current.lightFixture
        assertTrue(db.biggestRead in 1..512)
        assertTrue(db.biggestBatch in 1..512)
        assertEquals(1 + (size + 511) / 512, db.readPages)
        val plan = db.restorePlan()
        assertTrue(plan, plan.contains("USING INTEGER PRIMARY KEY"))
        println("SQLite: $size points, first restore ${firstMs} ms, repeated restore ${againMs} ms, ${db.readPages} pages, max ${db.biggestRead}/${db.biggestBatch} read/write rows; $plan")
    }

    @Test fun failedLightBatchRollsBackEarlierLightWrites() = runBlocking {
        val data = JSONArray()
        for (i in 1..520) data.put(JSONArray(listOf(now - i, i, 0, 0, 0, -1)))
        val backup = JSONObject().put("format", "vespian-backup").put("backup_version", 1).put("light", data).toString()
        Db.current.lightFixture.failWriteAfter = 513
        val failure = runCatching { Backup.restore(context, backup) }.exceptionOrNull()
        assertEquals("Synthetic storage failure", failure?.message)
        assertTrue(rows().isEmpty())
    }
}

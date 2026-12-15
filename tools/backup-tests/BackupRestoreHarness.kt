package dev.vespian.db

import android.content.Context
import dev.vespian.export.Backup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class BackupRestoreHarness {
    private val context = Context()
    private val coffee = Sip(at = 1_700_000_000_000L, loggedAt = 1_700_000_012_345L, kind = Sip.KIND_COFFEE)

    @Before fun resetDb() { Db.current = Db() }

    private fun rows() = Db.current.drinks.toList()

    private suspend fun backupWith(vararg entries: Sip): String {
        Db.current = Db()
        for (sip in entries) Db.current.sips().put(sip)
        return Backup.build(context).also { Db.current = Db() }
    }

    @Test fun restoringSameBackupTwiceDoesNotDoubleDrinks() = runBlocking {
        val backup = backupWith(coffee)
        assertEquals(1, Backup.restore(context, backup).sips)
        val once = rows()
        assertEquals(1, once.size)
        assertEquals(1, Backup.restore(context, backup).sips)
        assertEquals("Repeating a restore must neither add a drink nor change its ID", once, rows())
    }

    @Test fun overlapKeepsNewerDrinksAndImportsMissingOlderOnes() = runBlocking {
        val older = coffee.copy(at = coffee.at - 1, loggedAt = coffee.loggedAt - 1)
        val newer = coffee.copy(at = coffee.at + 1, loggedAt = coffee.loggedAt + 1)
        val backup = backupWith(coffee, older)
        Db.current.sips().put(coffee)
        Db.current.sips().put(newer)
        val originals = rows()
        Backup.restore(context, backup)
        assertEquals(originals, rows().take(2))
        assertEquals(listOf(coffee, newer, older), rows().map { it.copy(id = 0) })
    }

    @Test fun identicalRowsInASingleBackupAreNotCollapsed() = runBlocking {
        val backup = backupWith(coffee, coffee)
        Db.current.sips().put(coffee)
        Backup.restore(context, backup)
        assertEquals(listOf(coffee, coffee), rows().map { it.copy(id = 0) })
        Backup.restore(context, backup)
        assertEquals(2, rows().size)
    }

    @Test fun equalDrinkTimesDoNotMergeDifferentRecords() = runBlocking {
        val sameTime = listOf(coffee, coffee.copy(loggedAt = coffee.loggedAt + 1),
            coffee.copy(kind = Sip.KIND_CAN), coffee.copy(slackMinutes = 30))
        Backup.restore(context, backupWith(*sameTime.toTypedArray()))
        assertEquals(sameTime, rows().map { it.copy(id = 0) })
    }

    @Test fun legacyBackupsWithoutDrinksOrOptionalFieldsStillRestore() = runBlocking {
        val old = """{"format":"vespian-backup","backup_version":1}"""
        assertEquals(0, Backup.restore(context, old).sips)
        assertEquals(emptyList<Sip>(), rows())
        val later = """{"format":"vespian-backup","backup_version":1,"sips":[{"at":1700000000000}]}"""
        assertEquals(1, Backup.restore(context, later).sips)
        Backup.restore(context, later)
        assertEquals(listOf(coffee.copy(loggedAt = coffee.at)), rows().map { it.copy(id = 0) })
    }

    @Test fun overlappingRestoreCallsDoNotDoubleRows() = runBlocking {
        val backup = backupWith(coffee)
        listOf(async { Backup.restore(context, backup) }, async { Backup.restore(context, backup) }).awaitAll()
        assertEquals(listOf(coffee), rows().map { it.copy(id = 0) })
    }
}

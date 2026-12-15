package androidx.room

import dev.vespian.db.Db
import kotlinx.coroutines.sync.withLock

annotation class Dao
annotation class Delete
annotation class Entity(val tableName: String, val indices: Array<Index> = [])
annotation class Index(val value: Array<String>)
annotation class Insert(val onConflict: Int)
annotation class PrimaryKey(val autoGenerate: Boolean = false)
annotation class Query(val value: String)
annotation class Update
object OnConflictStrategy { const val REPLACE = 1 }

// Real SQLite commit/rollback for light samples, not Android Room scheduling.
suspend fun <T> Db.withTransaction(block: suspend () -> T): T = fixtureLock.withLock {
    val connection = lightFixture.connection
    connection.autoCommit = false
    try {
        block().also { connection.commit() }
    } catch (failure: Throwable) {
        connection.rollback()
        throw failure
    } finally {
        connection.autoCommit = true
    }
}

package dev.vespian.db

import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.ResultSet

/** Executes the production LightDao queries against synthetic in-memory SQLite. */
internal class LightFixture {
    val connection = DriverManager.getConnection("jdbc:sqlite::memory:")
    var readPages = 0
    var biggestRead = 0
    var biggestBatch = 0
    var failWriteAfter = Int.MAX_VALUE
    private var written = 0

    init {
        connection.createStatement().use { it.execute("""
            CREATE TABLE light (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, at INTEGER NOT NULL,
                lux REAL NOT NULL, screenOn INTEGER NOT NULL, kind INTEGER NOT NULL,
                screenMs INTEGER NOT NULL, brightness INTEGER NOT NULL
            )
        """.trimIndent()) }
    }

    private fun readRow(rs: ResultSet) = LightSample(
        id = rs.getLong("id"),
        at = rs.getLong("at"),
        lux = rs.getFloat("lux"),
        screenOn = rs.getInt("screenOn") != 0,
        kind = rs.getInt("kind"),
        screenMs = rs.getLong("screenMs"),
        brightness = rs.getInt("brightness"),
    )

    fun call(method: String, args: Array<Any>): Any = when (method) {
        "put" -> {
            val value = args[0]
            val rows = if (value is List<*>) value.map { it as LightSample } else listOf(value as LightSample)
            biggestBatch = maxOf(biggestBatch, rows.size)
            connection.prepareStatement(
                "INSERT OR REPLACE INTO light (id,at,lux,screenOn,kind,screenMs,brightness) VALUES (nullif(?,0),?,?,?,?,?,?)"
            ).use { statement ->
                for (s in rows) {
                    check(written < failWriteAfter) { "Synthetic storage failure" }
                    statement.setLong(1, s.id)
                    statement.setLong(2, s.at)
                    statement.setFloat(3, s.lux)
                    statement.setInt(4, if (s.screenOn) 1 else 0)
                    statement.setInt(5, s.kind)
                    statement.setLong(6, s.screenMs)
                    statement.setInt(7, s.brightness)
                    statement.executeUpdate()
                    written++
                }
            }
        }
        "between", "restoreCandidates" -> {
            val rows = connection.prepareStatement(query(method)).use { st ->
                for (i in 0 until args.size - 1) st.setObject(i + 1, args[i])
                st.executeQuery().use { rs -> buildList { while (rs.next()) add(readRow(rs)) } }
            }
            if (method == "restoreCandidates") {
                readPages++
                biggestRead = maxOf(biggestRead, rows.size)
            }
            rows
        }
        else -> error("Unexpected LightDao call: $method")
    }

    fun restorePlan(): String {
        return connection.prepareStatement("EXPLAIN QUERY PLAN " + query("restoreCandidates")).use { st ->
            st.setLong(1, 0)
            st.setLong(2, 0)
            st.setLong(3, Long.MAX_VALUE)
            st.setInt(4, 512)
            st.executeQuery().use { rs -> check(rs.next()); rs.getString("detail") }
        }
    }

    companion object {
        private val lightDao = Files.readString(Path.of(System.getProperty("vespian.dao")))
            .substringAfter("interface LightDao {").substringBefore("@Dao")
        private fun query(method: String): String =
            Regex("""@Query\("([^"]+)"\)\s+suspend fun ${Regex.escape(method)}\(""")
                .find(lightDao)?.groupValues?.get(1) ?: error("No LightDao SQL for $method")
    }
}

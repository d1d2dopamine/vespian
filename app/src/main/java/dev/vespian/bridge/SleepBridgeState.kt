package dev.vespian.bridge

import android.content.Context
import dev.vespian.db.Db
import dev.vespian.db.Meta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Persists local bridge consent and optional auxiliary screen signals inside Room `meta`
 * (keeping `vespian_ui.xml` and `Secrets` untouched under Stage 4 backup boundaries).
 */
object SleepBridgeState {
    private const val KEY_ENABLED = "local_bridge_enabled"
    private const val KEY_SCREEN_SIGNALS = "bridge_screen_signals_v1"
    private const val KEY_LAST_READ_AT = "bridge_last_read_at_ms"

    suspend fun isEnabled(context: Context): Boolean = withContext(Dispatchers.IO) {
        Db.get(context).meta().get(KEY_ENABLED) == "1"
    }

    suspend fun setEnabled(context: Context, enabled: Boolean) = withContext(Dispatchers.IO) {
        Db.get(context).meta().put(Meta(KEY_ENABLED, if (enabled) "1" else "0"))
    }

    suspend fun markRead(context: Context, nowMs: Long) = withContext(Dispatchers.IO) {
        Db.get(context).meta().put(Meta(KEY_LAST_READ_AT, nowMs.toString()))
    }

    suspend fun saveScreenSignals(
        context: Context,
        incoming: List<SleepBridgeContract.ScreenDaySignal>,
    ): Int = withContext(Dispatchers.IO) {
        val db = Db.get(context)
        val existingRaw = db.meta().get(KEY_SCREEN_SIGNALS)
        val merged = LinkedHashMap<String, SleepBridgeContract.ScreenDaySignal>()
        if (!existingRaw.isNullOrBlank()) {
            SleepBridgeContract.parseScreenSignals(existingRaw).orEmpty().forEach {
                merged[it.dateKey] = it
            }
        }
        incoming.forEach { merged[it.dateKey] = it }
        val encoded = SleepBridgeContract.encodeScreenSignals(merged.values.toList())
        db.meta().put(Meta(KEY_SCREEN_SIGNALS, encoded))
        incoming.size
    }
}

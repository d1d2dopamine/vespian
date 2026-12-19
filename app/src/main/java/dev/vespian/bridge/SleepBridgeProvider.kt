package dev.vespian.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import dev.vespian.BuildConfig
import dev.vespian.db.Db
import dev.vespian.model.Engine
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/**
 * Fail-closed local ContentProvider implementing `vespian-sleep-v1` (see docs/LOCAL-BRIDGE.md).
 *
 * Disabled by default: returns null / ok=false until the user explicitly opts in via Settings.
 * Never exposes Telegram secrets, encrypted preferences, or raw database files.
 */
class SleepBridgeProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val ctx = context?.applicationContext ?: return null
        if (uri.path != "/v1/sleep") return null

        val enabled = runBlocking { SleepBridgeState.isEnabled(ctx) }
        if (!enabled) return null

        val nowMs = System.currentTimeMillis()
        val payload = runBlocking {
            val db = Db.get(ctx)
            val nights = db.nights().all()
            val naps = db.naps().between(0L, nowMs)
            val forecast = runCatching { Engine.forecast(ctx) }.getOrNull()
            SleepBridgeState.markRead(ctx, nowMs)
            SleepBridgeContract.buildSleepPayload(
                appVersion = BuildConfig.VERSION_NAME,
                timeZoneId = ZoneId.systemDefault().id,
                generatedAtMs = nowMs,
                nights = nights,
                naps = naps,
                forecast = forecast,
            )
        }

        val cursor = MatrixCursor(
            arrayOf(
                SleepBridgeContract.COL_SCHEMA,
                SleepBridgeContract.COL_PAYLOAD_JSON,
                SleepBridgeContract.COL_GENERATED_AT_MS,
            ),
            1,
        )
        cursor.addRow(arrayOf(SleepBridgeContract.SCHEMA_SLEEP_V1, payload, nowMs))
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val res = Bundle()
        val ctx = context?.applicationContext
        if (ctx == null || method != SleepBridgeContract.METHOD_INGEST_SCREEN_SIGNALS) {
            res.putBoolean("ok", false)
            res.putString("error", "unsupported_method")
            return res
        }

        val enabled = runBlocking { SleepBridgeState.isEnabled(ctx) }
        if (!enabled) {
            res.putBoolean("ok", false)
            res.putString("error", "bridge_disabled")
            return res
        }

        val rawJson = arg ?: extras?.getString("payload_json").orEmpty()
        val parsed = SleepBridgeContract.parseScreenSignals(rawJson)
        if (parsed == null) {
            res.putBoolean("ok", false)
            res.putString("error", "invalid_payload")
            return res
        }

        val stored = runBlocking { SleepBridgeState.saveScreenSignals(ctx, parsed) }
        res.putBoolean("ok", true)
        res.putInt("stored_days", stored)
        return res
    }

    override fun getType(uri: Uri): String? =
        if (uri.path == "/v1/sleep") "vnd.android.cursor.item/vnd.dev.vespian.sleep.v1" else null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}

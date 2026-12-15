package dev.vespian.db

import android.content.Context
import java.lang.reflect.Proxy
import kotlinx.coroutines.sync.Mutex

class Db {
    val fixtureLock = Mutex()
    val drinks = mutableListOf<Sip>()
    private var nextId = 1L

    private inline fun <reified T : Any> dao(crossinline call: (String, Array<Any>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args ->
            call(method.name, args ?: emptyArray())
        } as T

    fun sips(): SipDao = dao { method, args ->
        when (method) {
            "put" -> {
                val row = args[0] as Sip
                check(row.id == 0L)
                nextId.also { drinks += row.copy(id = it); nextId++ }
            }
            "between" -> drinks.filter { it.at >= args[0] as Long && it.at < args[1] as Long }
            "countBackupMatches" -> drinks.count {
                it.at == args[0] && it.loggedAt == args[1] &&
                    it.kind == args[2] && it.slackMinutes == args[3]
            }
            else -> error("Unexpected SipDao call: $method")
        }
    }

    private inline fun <reified T : Any> emptyRows(expected: String): T =
        dao { method, _ -> check(method == expected); emptyList<Any>() }

    fun nights(): NightDao = emptyRows("all")
    fun answers(): AnswerDao = emptyRows("last")
    fun hr(): HrDao = emptyRows("between")
    internal val lightFixture by lazy { LightFixture() }
    fun light(): LightDao = dao(lightFixture::call)
    fun naps(): NapDao = emptyRows("between")
    fun meta(): MetaDao = emptyRows("all")
    fun model(): ModelDao = dao { method, _ -> check(method == "get"); null }

    companion object {
        const val SCHEMA_VERSION = 7
        var current = Db()

        @Suppress("UNUSED_PARAMETER")
        fun get(context: Context) = current
    }
}

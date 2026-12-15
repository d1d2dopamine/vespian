package dev.vespian.model

import android.content.Context

object Engine {
    fun invalidate() = Unit
    @Suppress("UNUSED_PARAMETER")
    suspend fun refit(context: Context) = Unit
}

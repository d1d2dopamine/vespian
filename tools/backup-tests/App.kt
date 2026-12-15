@file:Suppress("UNUSED_PARAMETER")

package dev.vespian

import android.content.Context

object BuildConfig { const val VERSION_NAME = "synthetic" }

object Prefs {
    fun onboarded(c: Context) = false
    fun botLang(c: Context) = "en"
    fun manualMode(c: Context) = false
    fun mgPerMug(c: Context) = 80
    fun mgPerCan(c: Context) = 100
    fun energyOn(c: Context) = false
    fun alcoholOn(c: Context) = false
    fun askDrinks(c: Context) = false
    fun setOnboarded(c: Context, v: Boolean) = Unit
    fun setBotLang(c: Context, v: String) = Unit
    fun setManualMode(c: Context, v: Boolean) = Unit
    fun setMgPerMug(c: Context, v: Int) = Unit
    fun setMgPerCan(c: Context, v: Int) = Unit
    fun setEnergyOn(c: Context, v: Boolean) = Unit
    fun setAlcoholOn(c: Context, v: Boolean) = Unit
    fun setAskDrinks(c: Context, v: Boolean) = Unit
}

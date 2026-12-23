package com.turbogauge.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Boost massimo e medio dall'ultimo azzeramento (null finché non ci sono letture). */
data class BoostStatsValue(val peakKpa: Float? = null, val avgKpa: Float? = null)

/**
 * Statistiche del boost mostrate accanto al manometro: PEAK = valore più
 * alto registrato, AVG = media delle letture in cui il turbo sta
 * davvero spingendo (da [AVG_MIN_KPA] in su). Senza quella soglia la media
 * sarebbe schiacciata verso zero dal minimo e dalla guida a pedale leggero.
 * Alimentata dal client ELM327, quindi registra anche con altri preset a schermo.
 */
object BoostStats {
    /** 0,2 bar: sotto questo valore il turbo non sta caricando. */
    const val AVG_MIN_KPA = 20f

    private val _value = MutableStateFlow(BoostStatsValue())
    val value: StateFlow<BoostStatsValue> = _value.asStateFlow()

    private var sum = 0.0
    private var count = 0L

    @Synchronized
    fun record(boostKpa: Float) {
        val current = _value.value
        val peak = maxOf(current.peakKpa ?: boostKpa, boostKpa)
        if (boostKpa >= AVG_MIN_KPA) {
            sum += boostKpa
            count++
        }
        val avg = if (count > 0) (sum / count).toFloat() else null
        if (peak != current.peakKpa || avg != current.avgKpa) _value.value = BoostStatsValue(peak, avg)
    }

    @Synchronized
    fun reset() {
        sum = 0.0
        count = 0
        _value.value = BoostStatsValue()
    }
}

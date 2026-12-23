package com.turbogauge.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/** Boost registrato in una fascia di giri: ultimo valore letto e picco dall'ultimo azzeramento. */
data class RpmBoostEntry(val lastKpa: Float, val peakKpa: Float)

/**
 * Log giri motore → boost, a fasce di [BIN_RPM] giri (1000, 1500, 2000, ...).
 * Alimentato dal client ELM327 a ogni lettura in cui arrivano sia giri sia
 * boost, quindi continua a registrare anche quando a schermo c'è un altro preset.
 */
object RpmBoostLog {
    const val BIN_RPM = 500
    const val MIN_RPM = 1000
    const val MAX_RPM = 5000

    private val _entries = MutableStateFlow<Map<Int, RpmBoostEntry>>(emptyMap())
    /** Chiave = giri della fascia (multiplo di [BIN_RPM]). */
    val entries: StateFlow<Map<Int, RpmBoostEntry>> = _entries.asStateFlow()

    /** Fasce mostrate nel log, anche se ancora vuote. */
    val bins: List<Int> = (MIN_RPM..MAX_RPM step BIN_RPM).toList()

    fun record(rpm: Float, boostKpa: Float) {
        val bin = (rpm / BIN_RPM).roundToInt() * BIN_RPM
        if (bin < MIN_RPM || bin > MAX_RPM) return
        _entries.update { current ->
            val previous = current[bin]
            current + (bin to RpmBoostEntry(
                lastKpa = boostKpa,
                peakKpa = maxOf(previous?.peakKpa ?: boostKpa, boostKpa)
            ))
        }
    }

    fun reset() {
        _entries.value = emptyMap()
    }
}

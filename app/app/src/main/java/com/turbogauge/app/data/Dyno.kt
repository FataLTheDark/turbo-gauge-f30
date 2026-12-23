package com.turbogauge.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class DynoPhase(val message: String) {
    WAITING_STOP("Fermati per armare la misura"),
    ARMED("Pronto: parti quando vuoi"),
    RUNNING("Misura in corso…"),
    DONE("Fatto! Fermati per una nuova prova"),
    ABORTED("Prova annullata: fermati per riprovare")
}

data class DynoState(
    val phase: DynoPhase = DynoPhase.WAITING_STOP,
    val speedKmh: Float? = null,
    /** Tempo della prova in corso (RUNNING) o dell'ultima completata. */
    val elapsedMs: Long? = null,
    val bestMs: Long? = null,
    /** Boost per fascia di giri durante l'ultima prova (stesso formato del log). */
    val runBins: Map<Int, RpmBoostEntry> = emptyMap(),
    val runPeakKpa: Float? = null
)

/**
 * Misura 0-[TARGET_KMH] km/h dalla velocità OBD (PID 01 0D) e registra
 * boost/giri durante la prova. Ciclo: da fermi si arma, al primo valore di
 * velocità > 0 parte il cronometro, a [TARGET_KMH] si ferma (con
 * interpolazione tra le due letture a cavallo, per non dipendere dal
 * ritmo di lettura). Annulla se si torna a 0, se si rallenta sensibilmente
 * o dopo [TIMEOUT_MS].
 *
 * Precisione: la velocità OBD è intera e arriva ~10-20 volte al secondo,
 * quindi il tempo è indicativo (±0,1-0,2 s), non da cronometro omologato.
 */
object Dyno {
    const val TARGET_KMH = 100f
    private const val TIMEOUT_MS = 30_000L
    /** Calo di velocità oltre il quale la prova è considerata interrotta (frenata/rilascio). */
    private const val ABORT_DROP_KMH = 10f

    private val _state = MutableStateFlow(DynoState())
    val state: StateFlow<DynoState> = _state.asStateFlow()

    private var lastZeroMs = 0L
    private var startMs = 0L
    private var prevMs = 0L
    private var prevSpeed = 0f
    private var maxSpeed = 0f

    @Synchronized
    fun feed(nowMs: Long, speedKmh: Float, rpm: Float?, boostKpa: Float?) {
        val s = _state.value
        var next = s.copy(speedKmh = speedKmh)
        when (s.phase) {
            DynoPhase.WAITING_STOP, DynoPhase.DONE, DynoPhase.ABORTED ->
                if (speedKmh == 0f) {
                    lastZeroMs = nowMs
                    next = next.copy(phase = DynoPhase.ARMED)
                }
            DynoPhase.ARMED ->
                if (speedKmh == 0f) {
                    lastZeroMs = nowMs
                } else {
                    // Partenza: si conta dall'ultima lettura a 0 km/h.
                    startMs = lastZeroMs
                    maxSpeed = speedKmh
                    next = next.copy(
                        phase = DynoPhase.RUNNING,
                        elapsedMs = nowMs - startMs,
                        runBins = record(emptyMap(), rpm, boostKpa),
                        runPeakKpa = boostKpa
                    )
                }
            DynoPhase.RUNNING -> {
                val elapsed = nowMs - startMs
                maxSpeed = maxOf(maxSpeed, speedKmh)
                val bins = record(s.runBins, rpm, boostKpa)
                val peak = if (boostKpa != null) maxOf(s.runPeakKpa ?: boostKpa, boostKpa) else s.runPeakKpa
                next = when {
                    speedKmh >= TARGET_KMH -> {
                        // Istante in cui si è passati per TARGET_KMH, interpolato tra le due letture.
                        val fraction = if (speedKmh > prevSpeed) (TARGET_KMH - prevSpeed) / (speedKmh - prevSpeed) else 1f
                        val result = (prevMs - startMs) + ((nowMs - prevMs) * fraction.coerceIn(0f, 1f)).roundToLong()
                        next.copy(
                            phase = DynoPhase.DONE,
                            elapsedMs = result,
                            bestMs = minOf(s.bestMs ?: result, result),
                            runBins = bins,
                            runPeakKpa = peak
                        )
                    }
                    speedKmh == 0f || speedKmh < maxSpeed - ABORT_DROP_KMH || elapsed > TIMEOUT_MS ->
                        next.copy(phase = DynoPhase.ABORTED, elapsedMs = null, runBins = bins, runPeakKpa = peak)
                    else -> next.copy(elapsedMs = elapsed, runBins = bins, runPeakKpa = peak)
                }
                if (speedKmh == 0f) lastZeroMs = nowMs
            }
        }
        prevMs = nowMs
        prevSpeed = speedKmh
        if (next != s) _state.value = next
    }

    private fun record(bins: Map<Int, RpmBoostEntry>, rpm: Float?, boostKpa: Float?): Map<Int, RpmBoostEntry> {
        if (rpm == null || boostKpa == null) return bins
        val bin = (rpm / RpmBoostLog.BIN_RPM).roundToInt() * RpmBoostLog.BIN_RPM
        if (bin < RpmBoostLog.MIN_RPM || bin > RpmBoostLog.MAX_RPM) return bins
        val previous = bins[bin]
        return bins + (bin to RpmBoostEntry(lastKpa = boostKpa, peakKpa = maxOf(previous?.peakKpa ?: boostKpa, boostKpa)))
    }

    /** Il dongle si è scollegato: la prova in corso non è più valida. */
    @Synchronized
    fun connectionLost() {
        val s = _state.value
        _state.value = s.copy(
            phase = if (s.phase == DynoPhase.RUNNING) DynoPhase.ABORTED else s.phase,
            speedKmh = null,
            elapsedMs = if (s.phase == DynoPhase.RUNNING) null else s.elapsedMs
        )
    }

    /** Azzera tempo migliore e ultima prova. */
    @Synchronized
    fun reset() {
        val s = _state.value
        _state.value = DynoState(
            phase = if (s.phase == DynoPhase.RUNNING) DynoPhase.WAITING_STOP else s.phase,
            speedKmh = s.speedKmh
        )
    }
}

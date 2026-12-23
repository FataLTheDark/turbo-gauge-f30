package com.turbogauge.app.data

/** Valori di default condivisi da UI e client ELM327. */
object GaugeDefaults {
    const val MIN_KPA = 0f
    const val MAX_KPA = 200f
    const val ALARM_THRESHOLD_KPA = 140f
    const val BASELINE_KPA = 101.3f

    // Scale dei manometri temperatura (°C).
    const val MIN_TEMP_C = 40f
    const val MAX_TEMP_C = 140f

    /** Soglia di default dell'avviso "Motore freddo, non tirare" (modificabile in Impostazioni). */
    const val COLD_OIL_WARNING_C = 70f
}

fun Float.kpaToBar(): Float = this / 100f
fun Float.barToKpa(): Float = this * 100f

/**
 * Ultima lettura dalla centralina. Ogni valore è null se la centralina non
 * lo fornisce (PID non supportato) o non è ancora arrivato.
 */
data class TelemetryMessage(
    val ts: Long = System.currentTimeMillis(),
    val alarm: Boolean,
    /** Boost relativo (pressione assoluta collettore − baseline), kPa. */
    val boostKpa: Float?,
    val rpm: Float? = null,
    val coolantC: Float? = null,
    val oilC: Float? = null
)

/**
 * Config e stato della sorgente dati, mostrati in Impostazioni.
 * [baselineKpa] è quella effettivamente in uso: il barometro della centralina
 * se [autoBaseline] è attiva e disponibile, altrimenti [manualBaselineKpa].
 */
data class ConfigMessage(
    val alarmThresholdKpa: Float,
    val baselineKpa: Float,
    val manualBaselineKpa: Float = baselineKpa,
    val autoBaseline: Boolean = false,
    val ecuBaroKpa: Float? = null,
    /** true = PID 01 87 (nessun tetto pratico), false = PID 01 0B (max ~1.54 bar), null = ancora sconosciuto. */
    val extendedMap: Boolean? = null,
    val oilTempSupported: Boolean? = null,
    /** Olio letto dal canale BMW (22 4506) quando manca il PID standard: true/false, null = non ancora provato. */
    val bmwOilAvailable: Boolean? = null,
    /** Velocità (PID 01 0D), serve al cronometro 0-100 del dyno; null = ancora sconosciuto. */
    val speedSupported: Boolean? = null
)

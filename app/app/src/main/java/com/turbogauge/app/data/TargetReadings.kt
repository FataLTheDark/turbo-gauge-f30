package com.turbogauge.app.data

/**
 * Valori richiesti dalla centralina contro quelli misurati, per il preset
 * "Richiesto / reale". null = non fornito dalla centralina.
 *
 *  - Boost (kPa relativi): PID 01 70, comandato e misurato.
 *  - Rail (kPa): PID 01 6D, comandata e misurata; se manca, solo la
 *    misurata dal PID 01 23.
 *  - Turbo VNT (% posizione palette): PID 01 71, comandata e reale.
 *  - Massa d'aria (mg per colpo): misurata dal PID 01 66 (o 01 10).
 *    La richiesta non esiste tra i PID standard.
 *  - Gasolio iniettato (mg per colpo): calcolato dal consumo (PID 01 5E)
 *    e dai giri. La richiesta non esiste tra i PID standard.
 */
data class TargetReadings(
    val boostRequestedKpa: Float? = null,
    val boostActualKpa: Float? = null,
    val railRequestedKpa: Float? = null,
    val railActualKpa: Float? = null,
    val vntRequestedPct: Float? = null,
    val vntActualPct: Float? = null,
    val airMassMg: Float? = null,
    val fuelMassMg: Float? = null,
    /** false se la centralina non ha nessuno dei PID "comandati": la schermata lo spiega. */
    val requestedSupported: Boolean? = null
)

/** 4 cilindri, 4 tempi: aspirazioni al secondo = giri/min ÷ 30. */
private fun intakesPerSecond(rpm: Float) = rpm / 30f

/** Densità media del gasolio, g/L. */
private const val DIESEL_DENSITY_G_PER_L = 832f

/** Sotto questi giri il motore è fermo o sta partendo: il valore per colpo non ha senso. */
private const val MIN_RPM = 300f

/** Aria per colpo (mg) da flusso in g/s e giri. */
fun airMassPerStrokeMg(gramsPerSecond: Float, rpm: Float): Float? =
    if (rpm < MIN_RPM) null else gramsPerSecond * 1000f / intakesPerSecond(rpm)

/** Gasolio per colpo (mg) da consumo in L/h e giri. */
fun fuelMassPerStrokeMg(litersPerHour: Float, rpm: Float): Float? =
    if (rpm < MIN_RPM) null else litersPerHour * DIESEL_DENSITY_G_PER_L * 1000f / 3600f / intakesPerSecond(rpm)

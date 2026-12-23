package com.turbogauge.app.data

import kotlin.math.roundToInt

/**
 * Unità mostrate a schermo. Internamente l'app lavora sempre in kPa e °C
 * (come li dà la centralina): si converte solo per mostrare o leggere un input.
 */
enum class PressureUnit(val label: String, private val kpaPerUnit: Float, val decimals: Int) {
    BAR("bar", 100f, 2),
    PSI("psi", 6.894757f, 1);

    fun fromKpa(kpa: Float): Float = kpa / kpaPerUnit
    fun toKpa(value: Float): Float = value * kpaPerUnit

    /** Solo il numero, con i decimali giusti per l'unità (1,25 bar / 18,1 psi). */
    fun number(kpa: Float, decimals: Int = this.decimals): String = "%.${decimals}f".format(fromKpa(kpa))

    /** Numero e unità ("1.25 bar"). */
    fun format(kpa: Float?): String = kpa?.let { "${number(it)} $label" } ?: "--"
}

enum class TemperatureUnit(val label: String) {
    CELSIUS("°C"),
    FAHRENHEIT("°F");

    fun fromC(c: Float): Float = if (this == CELSIUS) c else c * 9f / 5f + 32f
    fun toC(value: Float): Float = if (this == CELSIUS) value else (value - 32f) * 5f / 9f

    fun number(c: Float): String = fromC(c).roundToInt().toString()
    fun format(c: Float?): String = c?.let { "${number(it)} $label" } ?: "--"
}

data class Units(
    val pressure: PressureUnit = PressureUnit.BAR,
    val temperature: TemperatureUnit = TemperatureUnit.CELSIUS
)

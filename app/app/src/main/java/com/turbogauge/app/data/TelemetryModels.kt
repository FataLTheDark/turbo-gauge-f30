package com.turbogauge.app.data

import kotlinx.serialization.Serializable

/**
 * Modelli del protocollo WebSocket ESP32 <-> app.
 * Vedi /docs/protocol.md per il formato completo.
 * L'array `sensors` è pensato per crescere con sensori futuri
 * (oil temp, AFR, ...) senza rompere il parsing.
 */

@Serializable
data class SensorReading(
    val id: String,
    val type: String,
    val value: Float,
    val unit: String
)

@Serializable
data class TelemetryMessage(
    val type: String,
    val ts: Long,
    val alarm: Boolean,
    val sensors: List<SensorReading> = emptyList()
) {
    fun boost(): SensorReading? = sensors.firstOrNull { it.id == "boost" }
}

@Serializable
data class ConfigMessage(
    val type: String,
    val alarm_threshold_kpa: Float,
    val baseline_kpa: Float
)

@Serializable
data class SetConfigCommand(
    val cmd: String = "set_config",
    val alarm_threshold_kpa: Float? = null,
    val baseline_kpa: Float? = null
)

@Serializable
data class GetConfigCommand(
    val cmd: String = "get_config"
)

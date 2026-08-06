package com.turbogauge.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.turbogauge.app.net.TurboGaugeWebSocketClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFS_NAME = "turbogauge_prefs"
private const val KEY_HOST = "esp32_host"
private const val DEFAULT_HOST = "192.168.4.1"

class GaugeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Application.MODE_PRIVATE)

    private val savedHost = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST

    val client = TurboGaugeWebSocketClient(initialHost = savedHost)

    val connectionState = client.connectionState
    val telemetry = client.telemetry
    val config = client.config

    private val _host = MutableStateFlow(savedHost)
    val host: StateFlow<String> = _host.asStateFlow()

    // L'avviso overboost (flash bianco a schermo intero, vedi MainActivity)
    // segue direttamente telemetry.alarm: lampeggia continuamente finché il
    // boost resta sopra la soglia impostata in Impostazioni, si ferma non
    // appena rientra — nessuna logica extra qui, la UI reagisce allo stato.

    // Modalità test/demo: uno slider in Impostazioni pilota il quadrante
    // direttamente sul telefono, senza bisogno di ESP32 o mock da banco —
    // comodo per mostrare l'app a qualcuno o provare l'animazione al volo.
    private val _testModeEnabled = MutableStateFlow(false)
    val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _testBoostKpa = MutableStateFlow(0f)
    val testBoostKpa: StateFlow<Float> = _testBoostKpa.asStateFlow()

    fun setTestMode(enabled: Boolean) {
        _testModeEnabled.value = enabled
    }

    fun setTestBoostKpa(kpa: Float) {
        _testBoostKpa.value = kpa
    }

    fun connect() {
        client.start(viewModelScope)
    }

    fun setAlarmThreshold(kpa: Float) {
        client.setConfig(alarmThresholdKpa = kpa)
    }

    fun setBaseline(kpa: Float) {
        client.setConfig(baselineKpa = kpa)
    }

    /** Cambia il server a cui l'app si collega (es. ESP32 reale vs mock da banco sul PC). */
    fun setHost(newHost: String) {
        val trimmed = newHost.trim()
        if (trimmed.isEmpty() || trimmed == _host.value) return
        prefs.edit().putString(KEY_HOST, trimmed).apply()
        _host.value = trimmed
        client.changeHost(trimmed)
    }

    override fun onCleared() {
        client.stop()
        super.onCleared()
    }
}

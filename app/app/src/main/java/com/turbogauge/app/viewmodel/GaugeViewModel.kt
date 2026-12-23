package com.turbogauge.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.turbogauge.app.data.Dyno
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.data.RpmBoostLog
import com.turbogauge.app.net.APP_PREFS_NAME
import com.turbogauge.app.net.TurboGaugeConnectionManager
import com.turbogauge.app.ui.DashboardPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_PRESET = "dashboard_preset"
private const val KEY_COLD_OIL_THRESHOLD = "cold_oil_threshold_c"

/**
 * Stato della schermata principale. Il client ELM327 è condiviso a
 * livello di app (TurboGaugeConnectionManager) e lo avvia
 * ConnectionForegroundService, così la connessione sopravvive a questo
 * ViewModel.
 */
class GaugeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(APP_PREFS_NAME, Application.MODE_PRIVATE)

    init {
        TurboGaugeConnectionManager.init(application)
    }

    private val client = TurboGaugeConnectionManager.client

    val connectionState = client.connectionState
    val telemetry = client.telemetry
    val config = client.config

    // Modalità test/demo: lo slider accanto al quadrante pilota il boost
    // anche senza auto/dongle: il client ELM327 sostituisce il boost letto
    // col valore dello slider (allarme compreso).
    private val _testModeEnabled = MutableStateFlow(false)
    val testModeEnabled: StateFlow<Boolean> = _testModeEnabled.asStateFlow()

    private val _testBoostKpa = MutableStateFlow(0f)
    val testBoostKpa: StateFlow<Float> = _testBoostKpa.asStateFlow()

    fun setTestMode(enabled: Boolean) {
        _testModeEnabled.value = enabled
        if (enabled) client.setTestValue(_testBoostKpa.value) else client.clearTestValue()
    }

    fun setTestBoostKpa(kpa: Float) {
        _testBoostKpa.value = kpa
        if (_testModeEnabled.value) client.setTestValue(kpa)
    }

    fun setAlarmThreshold(kpa: Float) = client.setAlarmThreshold(kpa)

    fun setManualBaseline(kpa: Float) = client.setManualBaseline(kpa)

    fun setAutoBaseline(enabled: Boolean) = client.setAutoBaseline(enabled)

    // Soglia dell'avviso "Motore freddo, non tirare" (temperatura olio, °C).
    private val _coldOilThresholdC = MutableStateFlow(
        prefs.getFloat(KEY_COLD_OIL_THRESHOLD, GaugeDefaults.COLD_OIL_WARNING_C)
    )
    val coldOilThresholdC: StateFlow<Float> = _coldOilThresholdC.asStateFlow()

    fun setColdOilThreshold(celsius: Float) {
        val value = celsius.coerceIn(GaugeDefaults.MIN_TEMP_C, GaugeDefaults.MAX_TEMP_C)
        _coldOilThresholdC.value = value
        prefs.edit().putFloat(KEY_COLD_OIL_THRESHOLD, value).apply()
    }

    // ===== Preset schermata e log giri/boost =====

    private val _preset = MutableStateFlow(
        runCatching { DashboardPreset.valueOf(prefs.getString(KEY_PRESET, null) ?: DashboardPreset.TURBO.name) }
            .getOrDefault(DashboardPreset.TURBO)
    )
    val preset: StateFlow<DashboardPreset> = _preset.asStateFlow()

    fun setPreset(preset: DashboardPreset) {
        _preset.value = preset
        prefs.edit().putString(KEY_PRESET, preset.name).apply()
        applyPresetPolling(preset)
    }

    /** Letture extra che servono solo a certi preset: tutti i PID o la velocità per il dyno. */
    private fun applyPresetPolling(preset: DashboardPreset) {
        client.setFullScan(preset == DashboardPreset.ALL_DATA)
        client.setDynoMode(preset == DashboardPreset.DYNO)
    }

    init {
        applyPresetPolling(_preset.value)
    }

    val dyno = Dyno.state

    fun resetDyno() = Dyno.reset()

    // Lettura di tutti i PID: attiva solo mentre il preset "Tutti i dati" è a schermo.
    val availablePids = client.availablePids
    val liveData = client.liveData

    val rpmBoostLog = RpmBoostLog.entries

    fun resetRpmBoostLog() = RpmBoostLog.reset()

    // ===== Scelta del dongle ELM327 =====

    private val _selectedElm327Address = MutableStateFlow(TurboGaugeConnectionManager.selectedElm327Address())
    val selectedElm327Address: StateFlow<String?> = _selectedElm327Address.asStateFlow()

    fun pairedElm327Devices(): List<Pair<String, String>> = TurboGaugeConnectionManager.pairedElm327Devices()

    fun selectElm327Device(address: String) {
        TurboGaugeConnectionManager.selectElm327Device(address)
        _selectedElm327Address.value = address
    }
}

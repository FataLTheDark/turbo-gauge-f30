package com.turbogauge.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.turbogauge.app.data.BmwScanKind
import com.turbogauge.app.data.Dyno
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.data.PressureUnit
import com.turbogauge.app.data.RpmBoostLog
import com.turbogauge.app.data.TemperatureUnit
import com.turbogauge.app.data.Units
import com.turbogauge.app.net.APP_PREFS_NAME
import com.turbogauge.app.net.TurboGaugeConnectionManager
import com.turbogauge.app.ui.DashboardPreset
import androidx.lifecycle.viewModelScope
import com.turbogauge.app.net.AppUpdater
import com.turbogauge.app.net.AvailableUpdate
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stato dell'auto-aggiornamento mostrato nel banner e in Impostazioni. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AvailableUpdate) : UpdateState
    data class Downloading(val update: AvailableUpdate, val progress: Float) : UpdateState
    data class Failed(val update: AvailableUpdate) : UpdateState
}

private const val KEY_PRESET = "dashboard_preset"
private const val KEY_COLD_OIL_THRESHOLD = "cold_oil_threshold_c"
private const val KEY_PRESSURE_UNIT = "pressure_unit"
private const val KEY_TEMPERATURE_UNIT = "temperature_unit"
private const val KEY_NIGHT_MODE = "night_mode"
private const val KEY_LAST_SEEN_VERSION = "last_seen_version"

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

    /** Letture extra che servono solo a certi preset: tutti i PID, la velocità per il dyno, richiesto/reale. */
    private fun applyPresetPolling(preset: DashboardPreset) {
        client.setFullScan(preset == DashboardPreset.ALL_DATA)
        client.setDynoMode(preset == DashboardPreset.DYNO)
        client.setTargetMode(preset == DashboardPreset.TARGET)
    }

    val targets = client.targets

    // ===== Scanner BMW =====

    val bmwScan = client.bmwScan

    fun startBmwScan(kind: BmwScanKind) = client.startBmwScan(kind)

    fun stopBmwScan() = client.stopBmwScan()

    /**
     * Testo da condividere: i codici che rispondono, più i valori che l'app
     * legge già (giri, boost, temperature) per riconoscere a cosa corrispondono.
     */
    fun bmwScanReport(): String {
        val scan = bmwScan.value
        val t = telemetry.value
        return buildString {
            appendLine("Turbo Gauge $installedVersion - Scanner BMW (${scan.kind?.label ?: "-"})")
            appendLine("Letti ${scan.done}/${scan.total}, rispondono ${scan.results.size}, muti ${scan.silent}")
            appendLine(
                "Ora: giri ${t?.rpm?.toInt() ?: "--"}, boost ${t?.boostKpa?.let { "%.1f kPa rel".format(it) } ?: "--"}, " +
                    "acqua ${t?.coolantC?.toInt() ?: "--"} C, olio ${t?.oilC?.toInt() ?: "--"} C, " +
                    "baro ${config.value.ecuBaroKpa?.toInt() ?: "--"} kPa"
            )
            appendLine()
            scan.results.forEach { r ->
                appendLine("22 ${r.didText}: ${r.hex}" + (r.firstWord?.let { "  ($it)" } ?: ""))
            }
        }
    }

    // ===== Unità di misura e modalità notte =====

    private val _units = MutableStateFlow(
        Units(
            pressure = runCatching { PressureUnit.valueOf(prefs.getString(KEY_PRESSURE_UNIT, null)!!) }
                .getOrDefault(PressureUnit.BAR),
            temperature = runCatching { TemperatureUnit.valueOf(prefs.getString(KEY_TEMPERATURE_UNIT, null)!!) }
                .getOrDefault(TemperatureUnit.CELSIUS)
        )
    )
    val units: StateFlow<Units> = _units.asStateFlow()

    fun setPressureUnit(unit: PressureUnit) {
        _units.value = _units.value.copy(pressure = unit)
        prefs.edit().putString(KEY_PRESSURE_UNIT, unit.name).apply()
    }

    fun setTemperatureUnit(unit: TemperatureUnit) {
        _units.value = _units.value.copy(temperature = unit)
        prefs.edit().putString(KEY_TEMPERATURE_UNIT, unit.name).apply()
    }

    private val _nightMode = MutableStateFlow(prefs.getBoolean(KEY_NIGHT_MODE, false))
    val nightMode: StateFlow<Boolean> = _nightMode.asStateFlow()

    fun toggleNightMode() {
        _nightMode.value = !_nightMode.value
        prefs.edit().putBoolean(KEY_NIGHT_MODE, _nightMode.value).apply()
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

    // ===== Auto-aggiornamento da GitHub Release =====

    private val updater = AppUpdater(application)
    val installedVersion: String = updater.installedVersion

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    init {
        checkForUpdates()
    }

    // "Cosa c'è di nuovo": dopo un aggiornamento mostra una volta le note della
    // release installata. Senza rete si riprova al prossimo avvio.
    private val _whatsNew = MutableStateFlow<String?>(null)
    val whatsNew: StateFlow<String?> = _whatsNew.asStateFlow()

    init {
        if (prefs.getString(KEY_LAST_SEEN_VERSION, null) != installedVersion) {
            viewModelScope.launch { _whatsNew.value = updater.notesForInstalled() }
        }
    }

    fun dismissWhatsNew() {
        _whatsNew.value = null
        prefs.edit().putString(KEY_LAST_SEEN_VERSION, installedVersion).apply()
    }

    fun checkForUpdates() {
        val current = _updateState.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return
        _updateState.value = UpdateState.Checking
        viewModelScope.launch {
            _updateState.value = updater.check()?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
        }
    }

    /** Scarica e avvia l'installazione; se manca il permesso apre prima le impostazioni di sistema. */
    fun installUpdate() {
        val update = when (val s = _updateState.value) {
            is UpdateState.Available -> s.update
            is UpdateState.Failed -> s.update
            else -> return
        }
        if (!updater.canInstall()) {
            // Al ritorno dalle impostazioni si ripreme "Aggiorna".
            updater.openInstallPermissionSettings()
            return
        }
        _updateState.value = UpdateState.Downloading(update, 0f)
        viewModelScope.launch {
            try {
                val apk = updater.download(update) { progress ->
                    _updateState.value = UpdateState.Downloading(update, progress)
                }
                _updateState.value = UpdateState.Available(update)
                updater.install(apk)
            } catch (e: Exception) {
                _updateState.value = UpdateState.Failed(update)
            }
        }
    }

    fun dismissUpdate() {
        _updateState.value = UpdateState.Idle
    }

    // ===== Scelta del dongle ELM327 =====

    private val _selectedElm327Address = MutableStateFlow(TurboGaugeConnectionManager.selectedElm327Address())
    val selectedElm327Address: StateFlow<String?> = _selectedElm327Address.asStateFlow()

    fun pairedElm327Devices(): List<Pair<String, String>> = TurboGaugeConnectionManager.pairedElm327Devices()

    fun selectElm327Device(address: String) {
        TurboGaugeConnectionManager.selectElm327Device(address)
        _selectedElm327Address.value = address
    }
}

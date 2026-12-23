package com.turbogauge.app.net

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.turbogauge.app.data.BoostStats
import com.turbogauge.app.data.ConfigMessage
import com.turbogauge.app.data.Dyno
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.data.ObdPids
import com.turbogauge.app.data.RpmBoostLog
import com.turbogauge.app.data.BmwDidResult
import com.turbogauge.app.data.BmwDids
import com.turbogauge.app.data.BmwScanKind
import com.turbogauge.app.data.BmwScanState
import com.turbogauge.app.data.TargetReadings
import com.turbogauge.app.data.airMassPerStrokeMg
import com.turbogauge.app.data.fuelMassPerStrokeMg
import com.turbogauge.app.data.TelemetryMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Executors

private const val PREFS_NAME = "turbogauge_elm327"
private const val KEY_DEVICE_ADDRESS = "device_address"
private const val KEY_BASELINE_KPA = "baseline_kpa"
private const val KEY_AUTO_BASELINE = "auto_baseline"
private const val KEY_ALARM_THRESHOLD_KPA = "alarm_threshold_kpa"

// UUID standard del profilo SPP (Serial Port Profile) — lo stesso usato da
// qualunque adattatore Bluetooth seriale, non specifico dell'ELM327.
private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Sorgente del boost: adattatore OBD-II ELM327 via Bluetooth Classico (SPP).
 * La radio/telefono si accoppia col dongle nel connettore diagnosi dell'auto
 * e legge la pressione assoluta del collettore, già tarata dalla centralina:
 *  - PID 01 87 (due byte, risoluzione 1/32 kPa, nessun tetto pratico) se la
 *    centralina lo supporta;
 *  - altrimenti PID 01 0B (un byte: massimo 255 kPa assoluti, ~1.54 bar di boost).
 * Il boost è la pressione assoluta meno la baseline atmosferica, letta in
 * automatico dal barometro della centralina (PID 01 33) o impostata a mano.
 *
 * Config salvata in SharedPreferences locali. Riconnessione automatica ogni
 * RETRY_DELAY_MS se il dongle non risponde.
 */
class Elm327Client(private val appContext: Context) {

    companion object {
        private const val TAG = "TurboGaugeElm327"
        private const val RETRY_DELAY_MS = 3000L

        // Periodo minimo tra due letture (~20 Hz). Se il dongle è più lento
        // si va semplicemente alla sua velocità massima.
        private const val POLL_INTERVAL_MS = 50L
        private const val PID_TIMEOUT_MS = 500L

        // Il barometro cambia lentamente (quota/meteo): basta rileggerlo ogni minuto.
        private const val BARO_REFRESH_MS = 60_000L
        private const val BARO_MIN_KPA = 60f   // ~4000 m di quota
        private const val BARO_MAX_KPA = 110f

        // Le temperature cambiano lentamente: una delle due ogni SLOW_PID_INTERVAL_MS,
        // così boost e giri restano veloci.
        private const val SLOW_PID_INTERVAL_MS = 1000L

        // La lettura BMW costa ~6 comandi AT in più (cambio intestazione e
        // ritorno): la si fa più di rado, l'olio scalda comunque lentamente.
        private const val BMW_OIL_INTERVAL_MS = 5000L
        private const val BMW_OIL_MIN_C = -40f
        private const val BMW_OIL_MAX_C = 160f

        // Scanner BMW: codici per giro del ciclo e attesa massima per codice.
        private const val BMW_SCAN_CHUNK = 12
        private const val BMW_SCAN_TIMEOUT_MS = 250L

        private const val PID_COOLANT_TEMP = 0x05
        private const val PID_MAP = 0x0B
        private const val PID_RPM = 0x0C
        private const val PID_SPEED = 0x0D
        private const val PID_MAF = 0x10
        private const val PID_RAIL_GAUGE = 0x23
        private const val PID_FUEL_RATE = 0x5E
        private const val PID_MAF_SENSOR = 0x66
        private const val PID_RAIL_CONTROL = 0x6D
        private const val PID_BOOST_CONTROL = 0x70
        private const val PID_VNT_CONTROL = 0x71
        private const val PID_BARO = 0x33
        private const val PID_OIL_TEMP = 0x5C
        private const val PID_MAP_EXTENDED = 0x87

        private val LINE_SEPARATORS = Regex("[\\r\\n>]+")
        private val WHITESPACE = Regex("\\s+")
        private val HEX_LINE = Regex("[0-9A-F]+")
        private val MULTI_FRAME_LENGTH = Regex("[0-9A-F]{3}")
        private val MULTI_FRAME_LINE = Regex("[0-9A-F]:([0-9A-F]+)")
    }

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val ioExecutor = Executors.newSingleThreadExecutor()

    @Volatile private var running = false
    @Volatile private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _telemetry = MutableStateFlow<TelemetryMessage?>(null)
    val telemetry: StateFlow<TelemetryMessage?> = _telemetry.asStateFlow()

    // ===== Config =====

    private var alarmThresholdKpa = prefs.getFloat(KEY_ALARM_THRESHOLD_KPA, GaugeDefaults.ALARM_THRESHOLD_KPA)
    private var manualBaselineKpa = prefs.getFloat(KEY_BASELINE_KPA, GaugeDefaults.BASELINE_KPA)
    @Volatile private var autoBaseline = prefs.getBoolean(KEY_AUTO_BASELINE, true)

    // Valori scoperti dalla centralina a ogni connessione.
    @Volatile private var ecuBaroKpa: Float? = null
    @Volatile private var useExtendedMap: Boolean? = null
    /** PID modalità 01 supportati dalla centralina; null = ancora sconosciuti (es. quadro spento). */
    @Volatile private var supportedPids: Set<Int>? = null

    private fun supports(pid: Int) = supportedPids?.contains(pid) == true

    /** PID con un valore da mostrare (bitmap escluse), in ordine; vuota finché non sono noti. */
    private val _availablePids = MutableStateFlow<List<Int>>(emptyList())
    val availablePids: StateFlow<List<Int>> = _availablePids.asStateFlow()

    /** Ultimi byte dati letti per ogni PID durante la scansione completa. */
    private val _liveData = MutableStateFlow<Map<Int, IntArray>>(emptyMap())
    val liveData: StateFlow<Map<Int, IntArray>> = _liveData.asStateFlow()

    // Scansione completa: attiva solo mentre è aperta la schermata "Tutti i
    // dati", così negli altri preset boost e giri restano alla massima velocità.
    @Volatile private var fullScan = false

    fun setFullScan(enabled: Boolean) {
        fullScan = enabled
    }

    // Modalità dyno: velocità letta a ogni ciclo per il cronometro 0-100,
    // solo mentre la schermata Dyno è aperta (costa un PID in più a ciclo).
    @Volatile private var dynoMode = false

    fun setDynoMode(enabled: Boolean) {
        dynoMode = enabled
    }

    // Modalità "richiesto / reale": boost e rail comandati vs misurati, letti
    // solo mentre quella schermata è aperta (sono PID lunghi, multi-frame).
    @Volatile private var targetMode = false

    fun setTargetMode(enabled: Boolean) {
        targetMode = enabled
    }

    private val _targets = MutableStateFlow(TargetReadings())
    val targets: StateFlow<TargetReadings> = _targets.asStateFlow()

    /**
     * Boost e rail a ogni ciclo (cambiano in fretta); VNT, aria e gasolio a
     * ogni [readSlow], per non rallentare troppo la lettura del boost.
     */
    private fun readTargets(readSlow: Boolean) {
        var t = _targets.value.copy(
            requestedSupported = if (supportedPids == null) null
            else supports(PID_BOOST_CONTROL) || supports(PID_RAIL_CONTROL) || supports(PID_VNT_CONTROL)
        )
        if (supports(PID_BOOST_CONTROL)) {
            // A = sensori presenti (bit0 comandato A, bit1 misurato A); B-C comandato, D-E misurato, in 1/32 kPa assoluti.
            requestLongPid(PID_BOOST_CONTROL)?.takeIf { it.size >= 5 }?.let { d ->
                t = t.copy(
                    boostRequestedKpa = if ((d[0] and 0x01) != 0) ((d[1] shl 8) or d[2]) / 32f - baselineKpa else null,
                    boostActualKpa = if ((d[0] and 0x02) != 0) ((d[3] shl 8) or d[4]) / 32f - baselineKpa else null
                )
            }
        } else {
            t = t.copy(boostRequestedKpa = null, boostActualKpa = lastBoostKpa)
        }
        if (supports(PID_RAIL_CONTROL)) {
            // A = sensori presenti (bit0 comandata A, bit1 misurata A); B-C comandata, D-E misurata, in 10 kPa.
            requestLongPid(PID_RAIL_CONTROL)?.takeIf { it.size >= 5 }?.let { d ->
                t = t.copy(
                    railRequestedKpa = if ((d[0] and 0x01) != 0) ((d[1] shl 8) or d[2]) * 10f else null,
                    railActualKpa = if ((d[0] and 0x02) != 0) ((d[3] shl 8) or d[4]) * 10f else null
                )
            }
        } else if (supports(PID_RAIL_GAUGE)) {
            requestPid(PID_RAIL_GAUGE)?.takeIf { it.size >= 2 }?.let { d ->
                t = t.copy(railRequestedKpa = null, railActualKpa = ((d[0] shl 8) or d[1]) * 10f)
            }
        }
        if (readSlow) {
            if (supports(PID_VNT_CONTROL)) {
                // A = sensori presenti (bit0 comandata A, bit1 reale A); B comandata, C reale, in 100/255 %.
                requestLongPid(PID_VNT_CONTROL)?.takeIf { it.size >= 3 }?.let { d ->
                    t = t.copy(
                        vntRequestedPct = if ((d[0] and 0x01) != 0) d[1] * 100f / 255f else null,
                        vntActualPct = if ((d[0] and 0x02) != 0) d[2] * 100f / 255f else null
                    )
                }
            }
            val rpm = lastRpm
            if (rpm != null) {
                readAirFlowGramsPerSecond()?.let { t = t.copy(airMassMg = airMassPerStrokeMg(it, rpm)) }
                if (supports(PID_FUEL_RATE)) {
                    requestPid(PID_FUEL_RATE)?.takeIf { it.size >= 2 }?.let { d ->
                        t = t.copy(fuelMassMg = fuelMassPerStrokeMg(((d[0] shl 8) or d[1]) / 20f, rpm))
                    }
                }
            }
        }
        _targets.value = t
    }

    /** Flusso aria in g/s: PID 01 66 (sensore A, 1/32 g/s) o, se manca, 01 10 (1/100 g/s). */
    private fun readAirFlowGramsPerSecond(): Float? = when {
        supports(PID_MAF_SENSOR) -> requestLongPid(PID_MAF_SENSOR)
            ?.takeIf { it.size >= 3 && (it[0] and 0x01) != 0 }
            ?.let { ((it[1] shl 8) or it[2]) / 32f }
        supports(PID_MAF) -> requestPid(PID_MAF)
            ?.takeIf { it.size >= 2 }
            ?.let { ((it[0] shl 8) or it[1]) / 100f }
        else -> null
    }

    // Ultime letture dei valori secondari (null se non supportati o non ancora letti).
    @Volatile private var lastBoostKpa: Float? = null
    @Volatile private var lastRpm: Float? = null
    @Volatile private var lastCoolantC: Float? = null
    @Volatile private var lastOilC: Float? = null

    /** Baseline effettiva: il barometro della centralina se attivo e disponibile, altrimenti quella manuale. */
    private val baselineKpa: Float
        get() = (if (autoBaseline) ecuBaroKpa else null) ?: manualBaselineKpa

    private val _config = MutableStateFlow(currentConfig())
    val config: StateFlow<ConfigMessage> = _config.asStateFlow()

    private fun currentConfig() = ConfigMessage(
        alarmThresholdKpa = alarmThresholdKpa,
        baselineKpa = baselineKpa,
        manualBaselineKpa = manualBaselineKpa,
        autoBaseline = autoBaseline,
        ecuBaroKpa = ecuBaroKpa,
        extendedMap = useExtendedMap,
        oilTempSupported = supportedPids?.contains(PID_OIL_TEMP),
        bmwOilAvailable = bmwOilAvailable,
        speedSupported = supportedPids?.contains(PID_SPEED)
    )

    private fun publishConfig() {
        _config.value = currentConfig()
    }

    // Override manuale dallo slider di test: finché è attivo sostituisce la lettura OBD.
    @Volatile private var testOverrideKpa: Float? = null

    /** Pubblica l'ultima lettura; durante il test lo slider sostituisce solo il boost. */
    private fun publishTelemetry() {
        val boost = testOverrideKpa ?: lastBoostKpa
        _telemetry.value = TelemetryMessage(
            alarm = boost != null && boost >= alarmThresholdKpa,
            boostKpa = boost,
            rpm = lastRpm,
            coolantC = lastCoolantC,
            oilC = lastOilC
        )
    }

    // ===== Selezione dispositivo =====

    private fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    private fun adapter(): BluetoothAdapter? {
        val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    /** Dispositivi già accoppiati dalle impostazioni Bluetooth di sistema — l'ELM327 va scelto tra questi. */
    @SuppressLint("MissingPermission") // guardia esplicita con hasConnectPermission() prima della chiamata
    fun pairedDevices(): List<BluetoothDevice> {
        if (!hasConnectPermission()) return emptyList()
        val a = adapter() ?: return emptyList()
        return try {
            a.bondedDevices?.toList() ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    fun savedDeviceAddress(): String? = prefs.getString(KEY_DEVICE_ADDRESS, null)

    /** Salva il dispositivo scelto (dalla schermata Impostazioni) e forza una riconnessione verso di esso. */
    fun selectDevice(address: String) {
        prefs.edit().putString(KEY_DEVICE_ADDRESS, address).apply()
        closeSocket()
    }

    // ===== Ciclo di vita =====

    fun start() {
        if (running) return
        running = true
        ioExecutor.submit { connectLoop() }
    }

    private fun connectLoop() {
        while (running) {
            val address = savedDeviceAddress()
            if (address == null) {
                Log.w(TAG, "Nessun dispositivo ELM327 selezionato in Impostazioni")
                _connectionState.value = ConnectionState.DISCONNECTED
                Thread.sleep(RETRY_DELAY_MS)
                continue
            }
            if (!hasConnectPermission()) {
                Log.w(TAG, "Permesso BLUETOOTH_CONNECT non concesso")
                _connectionState.value = ConnectionState.DISCONNECTED
                Thread.sleep(RETRY_DELAY_MS)
                continue
            }
            Log.i(TAG, "Tentativo di connessione a $address")
            if (connectAndInit(address)) {
                Log.i(TAG, "Connesso, PID pressione: ${if (useExtendedMap == true) "01 87" else "01 0B"}")
                pollLoop()
            } else {
                Log.w(TAG, "connectAndInit fallita per $address")
            }
            closeSocket()
            _connectionState.value = ConnectionState.DISCONNECTED
            // Niente valori vecchi a schermo mentre si è scollegati.
            lastBoostKpa = null
            lastRpm = null
            lastCoolantC = null
            lastOilC = null
            _liveData.value = emptyMap()
            _targets.value = TargetReadings()
            bmwOilAvailable = null
            bmwOilFailures = 0
            Dyno.connectionLost()
            if (bmwScanQueue.isNotEmpty() || _bmwScan.value.running) {
                bmwScanQueue.clear()
                _bmwScan.value = _bmwScan.value.copy(running = false, message = "Scansione interrotta: dongle scollegato")
            }
            publishTelemetry()
            if (running) Thread.sleep(RETRY_DELAY_MS)
        }
    }

    @SuppressLint("MissingPermission") // guardia esplicita con hasConnectPermission() prima della chiamata
    private fun connectAndInit(address: String): Boolean {
        _connectionState.value = ConnectionState.CONNECTING
        val a = adapter() ?: return false
        val device = try {
            a.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Indirizzo Bluetooth non valido: $address")
            return false
        }
        // La discovery in corso rallenta o fa fallire silenziosamente
        // connect() su molti stack Bluetooth Android — va sempre fermata
        // prima di aprire il socket.
        try {
            a.cancelDiscovery()
        } catch (e: SecurityException) { /* permesso mancante, non bloccante */ }

        // I cloni ELM327 economici spesso non espongono un record SDP valido
        // per l'UUID SPP standard: il metodo "corretto" Android
        // (createRfcommSocketToServiceRecord) si blocca o fallisce con loro.
        // Il canale RFCOMM fisso 1 via reflection è il workaround noto e
        // usato di fatto dalle app OBD-II diffuse (Torque, CarScanner):
        // provato per primo, con lo standard come ripiego.
        val s = fallbackConnect(device) ?: try {
            device.createRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        } catch (e: IOException) {
            Log.e(TAG, "Connessione SPP fallita (sia canale 1 che UUID standard)", e)
            null
        } ?: return false
        socket = s
        input = s.inputStream
        output = s.outputStream

        return try {
            initElm()
            detectCapabilities()
            _connectionState.value = ConnectionState.CONNECTED
            true
        } catch (e: IOException) {
            Log.w(TAG, "Init ELM327 fallita", e)
            false
        }
    }

    /**
     * Init dell'ELM327: reset, niente eco/linefeed/spazi/header (risposte più
     * corte = meno byte via Bluetooth), timing adattivo aggressivo (ATAT2,
     * l'ELM327 smette di aspettare appena la centralina ha risposto).
     * Protocollo fissato a CAN 11 bit 500 kbps (ATSP6, quello della F30): evita
     * la ricerca automatica a ogni connessione. Se l'auto non risponde, si
     * torna alla ricerca automatica (ATSP0).
     */
    private fun initElm() {
        sendAt("ATZ", 2000)
        for (cmd in listOf("ATE0", "ATL0", "ATS0", "ATH0", "ATAT2", "ATSP6")) sendAt(cmd, 300)
        if (requestPid("00", timeoutMs = 2000) == null) {
            Log.i(TAG, "Nessuna risposta su CAN 500k (ATSP6), passo alla ricerca automatica del protocollo")
            sendAt("ATSP0", 300)
            requestPid("00", timeoutMs = 8000) // la prima richiesta avvia la ricerca, che può durare secondi
        }
        // Il canale BMW (6F1/612) esiste solo su CAN 11 bit 500 kbps (protocollo 6, "A6" se trovato in automatico).
        val protocol = sendAt("ATDPN", 300).uppercase().replace(WHITESPACE, "").replace(LINE_SEPARATORS, "")
        if (!protocol.endsWith("6")) bmwOilAvailable = false
    }

    /**
     * Scopre i PID supportati leggendo le bitmap 01 00, 01 20, 01 40, ... :
     * ogni bitmap copre i 32 PID successivi (bit più alto = primo PID) e il
     * suo ultimo bit dice se esiste la bitmap seguente. Da qui si decide se
     * usare il PID pressione esteso (01 87), il barometro, giri e temperature.
     * Se la centralina non risponde (es. quadro spento) lascia tutto
     * "sconosciuto" e ritorna false: si riprova da pollLoop.
     */
    private fun detectCapabilities(): Boolean {
        val found = mutableSetOf<Int>()
        var base = 0x00
        while (base <= 0xA0) {
            val bitmap = requestPid("%02X".format(base)) ?: break
            if (bitmap.size < 4) break
            for (i in 0 until 32) {
                if (((bitmap[i / 8] shr (7 - i % 8)) and 1) == 1) found += base + 1 + i
            }
            if (base + 0x20 !in found) break
            base += 0x20
        }
        if (found.isEmpty()) {
            supportedPids = null
            useExtendedMap = null
            _availablePids.value = emptyList()
            publishConfig()
            return false
        }
        supportedPids = found
        _availablePids.value = ObdPids.displayable(found)
        useExtendedMap = supports(PID_MAP_EXTENDED) && readExtendedMapKpa() != null
        refreshBaro()
        publishConfig()
        return true
    }

    // Richiesta di rileggere subito il barometro (es. baseline automatica appena attivata).
    @Volatile private var baroRefreshRequested = false

    private fun pollLoop() {
        var lastBaroRefresh = System.currentTimeMillis()
        var lastSlowRead = 0L
        var readOilNext = false
        var lastBmwOilRead = 0L
        var scanIndex = 0
        while (running && socket != null) {
            try {
                val cycleStart = System.currentTimeMillis()

                // Ogni ciclo: boost e giri (servono anche al log giri/pressione).
                val absoluteKpa = if (useExtendedMap == true) readExtendedMapKpa() else readMapKpa()
                lastBoostKpa = absoluteKpa?.let { it - baselineKpa }
                if (supports(PID_RPM)) lastRpm = readRpm()
                if (dynoMode && supports(PID_SPEED)) {
                    requestPid(PID_SPEED)?.firstOrNull()?.let { speed ->
                        Dyno.feed(System.currentTimeMillis(), speed.toFloat(), lastRpm, lastBoostKpa)
                    }
                }

                val slowTick = supportedPids != null && cycleStart - lastSlowRead >= SLOW_PID_INTERVAL_MS
                if (targetMode && supportedPids != null) readTargets(readSlow = slowTick)

                // Una temperatura per volta, a intervalli: cambiano lentamente.
                if (slowTick) {
                    lastSlowRead = cycleStart
                    if (readOilNext && supports(PID_OIL_TEMP)) {
                        lastOilC = readTemperatureC(PID_OIL_TEMP)
                    } else if (readOilNext && bmwOilAvailable != false && cycleStart - lastBmwOilRead >= BMW_OIL_INTERVAL_MS) {
                        // Olio non sul PID standard: canale diagnostico BMW.
                        lastBmwOilRead = cycleStart
                        readBmwOilTempC()?.let { lastOilC = it }
                    } else if (supports(PID_COOLANT_TEMP)) {
                        lastCoolantC = readTemperatureC(PID_COOLANT_TEMP)
                    }
                    readOilNext = !readOilNext
                }

                // Scanner BMW: un blocco di codici per giro, così il quadrante resta vivo.
                if (bmwScanQueue.isNotEmpty()) runBmwScanChunk()

                // Scansione completa: altri due PID a giro, a rotazione.
                val scanList = _availablePids.value
                if (fullScan && scanList.isNotEmpty()) {
                    repeat(minOf(2, scanList.size)) {
                        val pid = scanList[scanIndex % scanList.size]
                        scanIndex++
                        requestPid(pid)?.let { data -> _liveData.value = _liveData.value + (pid to data) }
                    }
                }

                publishTelemetry()
                val boost = lastBoostKpa
                val rpm = lastRpm
                if (boost != null && testOverrideKpa == null) {
                    BoostStats.record(boost)
                    if (rpm != null) RpmBoostLog.record(rpm, boost)
                }

                if (supportedPids == null && absoluteKpa != null) {
                    // La centralina ha iniziato a rispondere dopo la connessione (quadro acceso ora).
                    detectCapabilities()
                    lastBaroRefresh = cycleStart
                } else if (baroRefreshRequested || cycleStart - lastBaroRefresh >= BARO_REFRESH_MS) {
                    baroRefreshRequested = false
                    lastBaroRefresh = cycleStart
                    if (refreshBaro()) publishConfig()
                }
                // Periodo costante: si attende solo il tempo che resta dopo il round-trip.
                val remaining = POLL_INTERVAL_MS - (System.currentTimeMillis() - cycleStart)
                if (remaining > 0) Thread.sleep(remaining)
            } catch (e: IOException) {
                Log.w(TAG, "Errore I/O Bluetooth, riconnetto", e)
                return
            }
        }
    }

    // ===== Letture OBD-II =====

    private fun requestPid(pid: Int, timeoutMs: Long = PID_TIMEOUT_MS) = requestPid("%02X".format(pid), timeoutMs)

    /**
     * PID lunghi (più frame CAN): senza il suffisso "1", che su alcuni ELM327
     * fa chiudere la lettura dopo il primo frame e tronca la risposta.
     */
    private fun requestLongPid(pid: Int): IntArray? =
        requestPid("%02X".format(pid), PID_TIMEOUT_MS, allowSingleResponse = false)

    /** PID 01 0B: un byte, kPa assoluti (SAE J1979). */
    private fun readMapKpa(): Float? = requestPid(PID_MAP)?.firstOrNull()?.toFloat()

    /** PID 01 87: byte A = sensori presenti (bit 0 = sensore A), B-C = sensore A in 1/32 kPa. */
    private fun readExtendedMapKpa(): Float? {
        val d = requestPid(PID_MAP_EXTENDED) ?: return null
        if (d.size < 3 || (d[0] and 0x01) == 0) return null
        return ((d[1] shl 8) or d[2]) / 32f
    }

    /** PID 01 0C: giri motore = (A*256 + B) / 4. */
    private fun readRpm(): Float? {
        val d = requestPid(PID_RPM) ?: return null
        if (d.size < 2) return null
        return ((d[0] shl 8) or d[1]) / 4f
    }

    /** PID 01 05 (acqua) e 01 5C (olio): un byte, °C = A − 40. */
    private fun readTemperatureC(pid: Int): Float? = requestPid(pid)?.firstOrNull()?.let { it - 40f }

    // ===== Temperatura olio dal canale diagnostico BMW =====
    // Molte BMW (anche le diesel N47) non danno l'olio sul PID standard 01 5C.
    // La si chiede allora direttamente alla centralina motore (indirizzo 0x12)
    // con una lettura UDS "22 4506", come documentato per la F30 dal progetto
    // OBDb (github.com/OBDb/BMW-3-Series): risposta "62 45 06 <A> ...",
    // A = °C. Solo lettura (servizio 22), nessuna scrittura in centralina.
    //
    // Indirizzamento esteso BMW: richiesta su CAN id 6F1 col primo byte = 0x12,
    // risposta da 612 col primo byte = 0xF1. Per non dipendere da ATCEA (che
    // molti cloni ELM327 non hanno) si spegne la formattazione automatica
    // (ATCAF0) e si scrive il frame a mano: 12 | 03 (lunghezza) | 22 45 06.

    /** null = non ancora provata, true = funziona, false = la centralina non risponde (non si riprova). */
    @Volatile private var bmwOilAvailable: Boolean? = null
    private var bmwOilFailures = 0

    private fun readBmwOilTempC(): Float? {
        val response = try {
            sendAt("ATCAF0", 300)
            sendAt("ATSH6F1", 300)
            sendAt("ATCRA612", 300)
            sendAt("1203224506000000", PID_TIMEOUT_MS)
        } finally {
            // Si torna sempre alle richieste OBD standard (broadcast 7DF, risposte da chiunque).
            sendAt("ATCRA", 300)
            sendAt("ATSH7DF", 300)
            sendAt("ATCAF1", 300)
        }
        val hex = response.uppercase().replace(WHITESPACE, "").replace(LINE_SEPARATORS, "")
        val at = hex.indexOf("624506")
        val celsius = if (at >= 0 && hex.length >= at + 8) {
            hex.substring(at + 6, at + 8).toIntOrNull(16)?.toFloat()
        } else null

        // Valori fuori scala = lettura non valida (formato diverso su questa centralina).
        val valid = celsius?.takeIf { it in BMW_OIL_MIN_C..BMW_OIL_MAX_C }
        if (valid != null) {
            if (bmwOilAvailable != true) {
                bmwOilAvailable = true
                publishConfig()
            }
            bmwOilFailures = 0
        } else if (bmwOilAvailable != true && ++bmwOilFailures >= 3) {
            Log.i(TAG, "Temperatura olio BMW (22 4506) non disponibile, risposta: $response")
            bmwOilAvailable = false
            publishConfig()
        }
        return valid
    }

    // ===== Scanner BMW (solo lettura) =====
    // Interroga la centralina motore con "22 <codice>" per una lista di
    // codici e raccoglie quelli che rispondono "62 <codice> ...". Gira dentro
    // pollLoop a blocchi, perché il socket va usato da un solo thread.

    private val _bmwScan = MutableStateFlow(BmwScanState())
    val bmwScan: StateFlow<BmwScanState> = _bmwScan.asStateFlow()

    /** Codici ancora da leggere; svuotata per fermare la scansione. */
    private val bmwScanQueue = java.util.concurrent.ConcurrentLinkedQueue<Int>()

    fun startBmwScan(kind: BmwScanKind) {
        if (_connectionState.value != ConnectionState.CONNECTED) {
            _bmwScan.value = BmwScanState(message = "Collega prima il dongle ELM327 (quadro acceso o motore in moto)")
            return
        }
        val dids = BmwDids.forKind(kind)
        bmwScanQueue.clear()
        bmwScanQueue.addAll(dids)
        _bmwScan.value = BmwScanState(running = true, kind = kind, total = dids.size)
    }

    fun stopBmwScan() {
        bmwScanQueue.clear()
        _bmwScan.value = _bmwScan.value.copy(running = false, message = "Scansione fermata")
    }

    private fun runBmwScanChunk() {
        val chunk = generateSequence { bmwScanQueue.poll() }.take(BMW_SCAN_CHUNK).toList()
        if (chunk.isEmpty()) return
        val found = mutableListOf<BmwDidResult>()
        var silent = 0
        try {
            sendAt("ATCAF0", 300)
            sendAt("ATSH6F1", 300)
            sendAt("ATCRA612", 300)
            for (did in chunk) {
                when (val r = parseBmwResponse(did, sendAt("120322%04X000000".format(did), BMW_SCAN_TIMEOUT_MS))) {
                    null -> silent++
                    else -> r.data?.let { found += BmwDidResult(did, it) }
                }
            }
        } finally {
            sendAt("ATCRA", 300)
            sendAt("ATSH7DF", 300)
            sendAt("ATCAF1", 300)
        }
        val s = _bmwScan.value
        if (!s.running) return
        val done = s.done + chunk.size
        val finished = bmwScanQueue.isEmpty()
        _bmwScan.value = s.copy(
            done = done,
            results = s.results + found,
            silent = s.silent + silent,
            running = !finished,
            message = if (finished) "Scansione finita: ${s.results.size + found.size} codici rispondono" else null
        )
    }

    /** Esito di una lettura: data != null se positiva, data == null se la centralina ha risposto "no". */
    private class BmwResponse(val data: IntArray?)

    /**
     * Risposta attesa (formattazione spenta, indirizzamento esteso):
     * "F1 <PCI> 62 <codice> <dati...>" se c'è, "F1 03 7F 22 <motivo>" se no.
     * Ritorna null se non è arrivato niente di riconoscibile.
     */
    private fun parseBmwResponse(did: Int, response: String): BmwResponse? {
        val hex = response.uppercase().replace(WHITESPACE, "").replace(LINE_SEPARATORS, "")
        val positive = "62%04X".format(did)
        val at = hex.indexOf(positive)
        if (at >= 0) {
            val tail = hex.substring(at + positive.length).takeWhile { it.isDigit() || it in 'A'..'F' }
            val bytes = tail.chunked(2).filter { it.length == 2 }.map { it.toInt(16) }
            // Single frame: la lunghezza (PCI) sta nel byte prima di "62"; il resto è riempimento.
            val pci = if (at >= 2) hex.substring(at - 2, at).toIntOrNull(16) else null
            val dataLen = if (pci != null && pci in 3..7) pci - 3 else bytes.size
            return BmwResponse(bytes.take(dataLen).toIntArray())
        }
        return if (hex.contains("7F22")) BmwResponse(null) else null
    }

    /** Rilegge il barometro (PID 01 33) se la baseline automatica è attiva. Ritorna true se il valore è cambiato. */
    private fun refreshBaro(): Boolean {
        if (!autoBaseline || !supports(PID_BARO)) {
            // Se la centralina non ha il barometro si resta sulla baseline manuale.
            return false
        }
        val baro = requestPid(PID_BARO)?.firstOrNull()?.toFloat()
            ?.takeIf { it in BARO_MIN_KPA..BARO_MAX_KPA } ?: return false
        if (baro == ecuBaroKpa) return false
        ecuBaroKpa = baro
        return true
    }

    // Suffisso "1" dopo il PID: l'ELM327 smette di aspettare altre
    // centraline appena arriva la prima risposta (grande risparmio di tempo).
    // I cloni molto vecchi non lo capiscono e rispondono "?": in quel caso
    // lo si disattiva per il resto della connessione.
    private var singleResponseSuffix = true

    /**
     * Invia una richiesta in modalità 01 e ritorna i byte dati della risposta
     * (dopo "41 <pid>"), o null se la centralina non risponde/non supporta il PID.
     */
    private fun requestPid(pid: String, timeoutMs: Long = PID_TIMEOUT_MS, allowSingleResponse: Boolean = true): IntArray? {
        val useSuffix = singleResponseSuffix && allowSingleResponse
        var command = "01$pid" + if (useSuffix) "1" else ""
        var response = sendAt(command, timeoutMs)
        if (useSuffix && response.contains('?')) {
            singleResponseSuffix = false
            command = "01$pid"
            response = sendAt(command, timeoutMs)
        }
        // Una riga per centralina; con ATS0 niente spazi, ma si tollerano comunque.
        // Le righe di testo (eco, "SEARCHING...", "NO DATA") non sono esadecimali e vengono scartate.
        val prefix = "41$pid"
        val lines = response.uppercase()
            .split(LINE_SEPARATORS)
            .map { it.replace(WHITESPACE, "") }
        val line = joinMultiFrame(lines)?.takeIf { it.startsWith(prefix) }
            ?: lines.firstOrNull { it.startsWith(prefix) && it.matches(HEX_LINE) && it.length % 2 == 0 }
            ?: return null
        return line.substring(prefix.length).chunked(2).map { it.toInt(16) }.toIntArray()
    }

    /**
     * Risposte più lunghe di un frame CAN (es. PID 6D e 70): l'ELM327 le
     * stampa come "00D" (numero di byte) seguito da righe "0:…", "1:…", ...
     * Le ricompone in un'unica stringa esadecimale lunga quanto dichiarato,
     * o null se la risposta non è in questo formato.
     */
    private fun joinMultiFrame(lines: List<String>): String? {
        val lengthIndex = lines.indexOfFirst { it.matches(MULTI_FRAME_LENGTH) }
        if (lengthIndex < 0) return null
        val byteCount = lines[lengthIndex].toInt(16)
        val joined = lines.drop(lengthIndex + 1)
            .mapNotNull { MULTI_FRAME_LINE.matchEntire(it)?.groupValues?.get(1) }
            .joinToString("")
        return joined.takeIf { it.length >= byteCount * 2 }?.substring(0, byteCount * 2)
    }

    /** Invia un comando AT/PID e legge la risposta fino al prompt '>' dell'ELM327. */
    private fun sendAt(command: String, timeoutMs: Long): String {
        val out = output ?: throw IOException("socket non aperto")
        val inp = input ?: throw IOException("socket non aperto")
        out.write((command + "\r").toByteArray(Charsets.US_ASCII))
        out.flush()

        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        val buf = ByteArray(256)
        while (System.currentTimeMillis() < deadline) {
            if (inp.available() > 0) {
                val n = inp.read(buf)
                if (n > 0) {
                    sb.append(String(buf, 0, n, Charsets.US_ASCII))
                    if (sb.contains('>')) break
                }
            } else {
                Thread.sleep(2)
            }
        }
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    private fun fallbackConnect(device: BluetoothDevice): BluetoothSocket? = try {
        val method = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        (method.invoke(device, 1) as BluetoothSocket).also { it.connect() }
    } catch (e: Exception) {
        Log.e(TAG, "Fallback connessione RFCOMM fallito", e)
        null
    }

    private fun closeSocket() {
        try {
            input?.close()
        } catch (e: IOException) { /* già chiuso, ignorabile */ }
        try {
            output?.close()
        } catch (e: IOException) { /* già chiuso, ignorabile */ }
        try {
            socket?.close()
        } catch (e: IOException) { /* già chiuso, ignorabile */ }
        input = null
        output = null
        socket = null
        singleResponseSuffix = true
    }

    // ===== Config dalle Impostazioni =====

    fun setAlarmThreshold(kpa: Float) {
        alarmThresholdKpa = kpa
        prefs.edit().putFloat(KEY_ALARM_THRESHOLD_KPA, kpa).apply()
        publishConfig()
    }

    fun setManualBaseline(kpa: Float) {
        manualBaselineKpa = kpa
        prefs.edit().putFloat(KEY_BASELINE_KPA, kpa).apply()
        publishConfig()
    }

    /** Se attiva, la baseline segue il barometro della centralina (riletto al prossimo ciclo). */
    fun setAutoBaseline(enabled: Boolean) {
        autoBaseline = enabled
        prefs.edit().putBoolean(KEY_AUTO_BASELINE, enabled).apply()
        if (enabled) baroRefreshRequested = true
        publishConfig()
    }

    fun setTestValue(boostKpa: Float) {
        testOverrideKpa = boostKpa
        BoostStats.record(boostKpa)
        publishTelemetry()
    }

    fun clearTestValue() {
        testOverrideKpa = null
        publishTelemetry()
    }
}

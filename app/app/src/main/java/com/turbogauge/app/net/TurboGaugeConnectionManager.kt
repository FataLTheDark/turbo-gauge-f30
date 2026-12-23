package com.turbogauge.app.net

import android.content.Context

/** SharedPreferences generali dell'app (es. stile quadrante). */
const val APP_PREFS_NAME = "turbogauge_prefs"

/**
 * Possiede il client ELM327 condiviso a livello di app, così la
 * connessione Bluetooth sopravvive alla schermata. Lo avvia
 * ConnectionForegroundService.
 */
object TurboGaugeConnectionManager {

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    val client: Elm327Client by lazy { Elm327Client(appContext!!) }

    /** Avvia la connessione. Idempotente. */
    fun start() = client.start()

    /** Dispositivi Bluetooth accoppiati, come coppie (nome, indirizzo), candidati come ELM327. */
    fun pairedElm327Devices(): List<Pair<String, String>> =
        client.pairedDevices().map { device ->
            val name = runCatching { device.name }.getOrNull() ?: device.address
            name to device.address
        }

    fun selectedElm327Address(): String? = client.savedDeviceAddress()

    /** Salva il dongle scelto: il client si riconnette subito verso di esso. */
    fun selectElm327Device(address: String) = client.selectDevice(address)
}

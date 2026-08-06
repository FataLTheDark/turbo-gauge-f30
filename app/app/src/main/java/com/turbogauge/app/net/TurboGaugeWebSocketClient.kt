package com.turbogauge.app.net

import android.util.Log
import com.turbogauge.app.data.ConfigMessage
import com.turbogauge.app.data.SetConfigCommand
import com.turbogauge.app.data.TelemetryMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Client WebSocket verso l'ESP32 (SoftAP) o verso il mock server da banco
 * (vedi firmware/tools/mock_esp32_server.py). Gestisce riconnessione
 * automatica: se il collegamento cade, ritenta ogni RECONNECT_DELAY_MS.
 * Il default host/porta corrisponde all'IP del SoftAP dell'ESP32
 * (192.168.4.1); l'host è modificabile a runtime con changeHost() per
 * puntare a un server diverso (es. il PC in fase di test) senza
 * ricreare il client.
 */
class TurboGaugeWebSocketClient(
    initialHost: String = "192.168.4.1",
    private val port: Int = 80,
    private val path: String = "/ws"
) {
    companion object {
        private const val TAG = "TurboGaugeWS"
        private const val RECONNECT_DELAY_MS = 2000L
    }

    // explicitNulls = false: i campi non impostati (es. baseline quando si
    // salva solo la soglia) non vengono serializzati come "campo": null.
    // encodeDefaults = true: senza questo, kotlinx.serialization omette i
    // campi che hanno il valore di default — "cmd" ha sempre lo stesso
    // default ("set_config"), quindi veniva *sempre* omesso dal JSON e il
    // server non riconosceva mai il comando. Era il bug per cui "Salva"
    // non salvava mai nulla, silenziosamente.
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket: nessun timeout letture
        .build()

    @Volatile
    private var host: String = initialHost

    private var webSocket: WebSocket? = null
    private var scope: CoroutineScope? = null
    private var shouldRun = false

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _telemetry = MutableStateFlow<TelemetryMessage?>(null)
    val telemetry: StateFlow<TelemetryMessage?> = _telemetry.asStateFlow()

    private val _config = MutableStateFlow<ConfigMessage?>(null)
    val config: StateFlow<ConfigMessage?> = _config.asStateFlow()

    fun start(externalScope: CoroutineScope) {
        if (shouldRun) return
        shouldRun = true
        scope = externalScope
        externalScope.launch(Dispatchers.IO) {
            while (isActive && shouldRun) {
                connectOnce()
                if (!shouldRun) break
                delay(RECONNECT_DELAY_MS)
            }
        }
    }

    fun stop() {
        shouldRun = false
        webSocket?.close(1000, "client stop")
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
    }

    fun currentHost(): String = host

    /** Cambia l'host a runtime e forza una riconnessione immediata verso il nuovo indirizzo. */
    fun changeHost(newHost: String) {
        if (newHost == host) return
        host = newHost
        webSocket?.close(1000, "host change")
    }

    fun setConfig(alarmThresholdKpa: Float? = null, baselineKpa: Float? = null) {
        val cmd = SetConfigCommand(
            alarm_threshold_kpa = alarmThresholdKpa,
            baseline_kpa = baselineKpa
        )
        send(json.encodeToString(SetConfigCommand.serializer(), cmd))
    }

    private fun send(text: String) {
        webSocket?.send(text)
    }

    private suspend fun connectOnce() {
        _connectionState.value = ConnectionState.CONNECTING
        val request = Request.Builder()
            .url("ws://$host:$port$path")
            .build()

        var closedNaturally = false
        val listener = object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                Log.i(TAG, "Connesso a $host:$port$path")
                _connectionState.value = ConnectionState.CONNECTED
            }

            override fun onMessage(ws: WebSocket, text: String) {
                try {
                    val type = json.parseToJsonElement(text).jsonObject["type"]?.jsonPrimitive?.content
                    when (type) {
                        "telemetry" -> _telemetry.value =
                            json.decodeFromString(TelemetryMessage.serializer(), text)
                        "config" -> _config.value =
                            json.decodeFromString(ConfigMessage.serializer(), text)
                    }
                } catch (e: SerializationException) {
                    Log.w(TAG, "Messaggio non valido: $text", e)
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Connessione WS fallita, riprovo tra ${RECONNECT_DELAY_MS}ms", t)
                _connectionState.value = ConnectionState.DISCONNECTED
                closedNaturally = true
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                _connectionState.value = ConnectionState.DISCONNECTED
                closedNaturally = true
            }
        }

        webSocket = client.newWebSocket(request, listener)

        // Attende finché la connessione non cade, poi il loop esterno ritenta.
        while (shouldRun && !closedNaturally) {
            delay(500)
        }
    }
}

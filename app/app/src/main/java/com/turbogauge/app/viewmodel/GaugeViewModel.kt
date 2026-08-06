package com.turbogauge.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.turbogauge.app.net.ConnectionState
import com.turbogauge.app.net.TurboGaugeWebSocketClient

class GaugeViewModel : ViewModel() {

    val client = TurboGaugeWebSocketClient()

    val connectionState = client.connectionState
    val telemetry = client.telemetry
    val config = client.config

    fun connect() {
        client.start(viewModelScope)
    }

    fun setAlarmThreshold(kpa: Float) {
        client.setConfig(alarmThresholdKpa = kpa)
    }

    fun setBaseline(kpa: Float) {
        client.setConfig(baselineKpa = kpa)
    }

    override fun onCleared() {
        client.stop()
        super.onCleared()
    }
}

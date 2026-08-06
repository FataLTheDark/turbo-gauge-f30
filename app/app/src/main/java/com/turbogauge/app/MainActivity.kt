package com.turbogauge.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.turbogauge.app.net.ConnectionState
import com.turbogauge.app.service.ConnectionForegroundService
import com.turbogauge.app.ui.GaugeScreen
import com.turbogauge.app.ui.SettingsScreen
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextPrimary
import com.turbogauge.app.ui.theme.TurboGaugeTheme
import com.turbogauge.app.viewmodel.GaugeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val serviceIntent = Intent(this, ConnectionForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }

        setContent {
            TurboGaugeTheme {
                TurboGaugeApp()
            }
        }
    }
}

@Composable
fun TurboGaugeApp(viewModel: GaugeViewModel = viewModel()) {
    var showSettings by remember { mutableStateOf(false) }

    val connectionState by viewModel.connectionState.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val config by viewModel.config.collectAsState()
    val host by viewModel.host.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.connect()
    }

    // Flash bianco a schermo intero in caso di overboost: cattura
    // l'attenzione anche in un ambiente rumoroso come l'abitacolo. Lampeggia
    // di continuo finché il boost resta sopra soglia, si ferma non appena
    // rientra (il LaunchedEffect si ricrea a ogni cambio di alarmActive,
    // cancellando il loop precedente).
    val alarmActive = telemetry?.alarm ?: false
    val flashAlpha = remember { Animatable(0f) }
    LaunchedEffect(alarmActive) {
        if (alarmActive) {
            while (true) {
                flashAlpha.animateTo(1f, animationSpec = tween(durationMillis = 220))
                flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
            }
        } else {
            flashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 150))
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showSettings = !showSettings },
                containerColor = MBlue,
                contentColor = TextPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
            ) {
                Text(if (showSettings) "⬅" else "⚙")
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            if (showSettings) {
                SettingsScreen(
                    currentConfig = config,
                    currentHost = host,
                    onSaveHost = { viewModel.setHost(it) },
                    onSaveAlarmThreshold = { viewModel.setAlarmThreshold(it) },
                    onSaveBaseline = { viewModel.setBaseline(it) }
                )
            } else {
                GaugeScreen(
                    boostKpa = telemetry?.boost()?.value,
                    alarmActive = alarmActive,
                    connected = connectionState == ConnectionState.CONNECTED,
                    alarmThresholdKpa = config?.alarm_threshold_kpa ?: 140f
                )
            }

            if (flashAlpha.value > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = flashAlpha.value))
                )
            }
        }
    }
}

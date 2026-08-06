package com.turbogauge.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.turbogauge.app.net.ConnectionState
import com.turbogauge.app.service.ConnectionForegroundService
import com.turbogauge.app.ui.GaugeScreen
import com.turbogauge.app.ui.SettingsScreen
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextMuted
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
    val testModeEnabled by viewModel.testModeEnabled.collectAsState()
    val testBoostKpa by viewModel.testBoostKpa.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.connect()
    }

    val alarmThresholdKpa = config?.alarm_threshold_kpa ?: 140f

    // In modalità test lo slider in Impostazioni pilota il quadrante al
    // posto della telemetria reale — comodo per una demo senza ESP32/PC.
    val displayedBoostKpa = if (testModeEnabled) testBoostKpa else telemetry?.boost()?.value
    val alarmActive = if (testModeEnabled) {
        testBoostKpa >= alarmThresholdKpa
    } else {
        telemetry?.alarm ?: false
    }
    val displayedConnected = if (testModeEnabled) true else connectionState == ConnectionState.CONNECTED

    // Flash bianco a schermo intero in caso di overboost: cattura
    // l'attenzione anche in un ambiente rumoroso come l'abitacolo. Lampeggia
    // di continuo finché il boost resta sopra soglia, si ferma non appena
    // rientra (il LaunchedEffect si ricrea a ogni cambio di alarmActive,
    // cancellando il loop precedente).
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
                    onSaveBaseline = { viewModel.setBaseline(it) },
                    testModeEnabled = testModeEnabled,
                    onToggleTestMode = { viewModel.setTestMode(it) }
                )
            } else {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f)) {
                        GaugeScreen(
                            boostKpa = displayedBoostKpa,
                            alarmActive = alarmActive,
                            connected = displayedConnected,
                            alarmThresholdKpa = alarmThresholdKpa
                        )
                    }
                    if (testModeEnabled) {
                        TestBoostSlider(
                            testBoostKpa = testBoostKpa,
                            onTestBoostChange = { viewModel.setTestBoostKpa(it) }
                        )
                    }
                }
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

/**
 * Pannello di test accanto al quadrante: sposta lo slider fuori da
 * Impostazioni così chi guida/mostra l'app vede insieme il quadrante e
 * il controllo, comodo per una demo dal vivo senza ESP32/PC.
 */
@Composable
private fun TestBoostSlider(testBoostKpa: Float, onTestBoostChange: (Float) -> Unit) {
    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .background(BgVoid)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "TEST",
            color = TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        Text(
            text = "%.2f bar".format(testBoostKpa / 100f),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )
        Slider(
            value = testBoostKpa,
            onValueChange = onTestBoostChange,
            valueRange = 0f..200f,
            colors = SliderDefaults.colors(
                thumbColor = MBlue,
                activeTrackColor = MBlue,
                inactiveTrackColor = TextMuted
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

package com.turbogauge.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.connect()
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
                    alarmActive = telemetry?.alarm ?: false,
                    connected = connectionState == ConnectionState.CONNECTED,
                    alarmThresholdKpa = config?.alarm_threshold_kpa ?: 140f
                )
            }
        }
    }
}

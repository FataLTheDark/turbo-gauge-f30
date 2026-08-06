package com.turbogauge.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.turbogauge.app.data.ConfigMessage

/**
 * Impostazioni: soglia allarme overboost e baseline atmosferica di
 * calibrazione. L'elenco sensori è un placeholder pensato per essere
 * popolato quando si aggiungeranno altri sensori (oil temp, AFR, ...)
 * al pacchetto di telemetria.
 */
@Composable
fun SettingsScreen(
    currentConfig: ConfigMessage?,
    onSaveAlarmThreshold: (Float) -> Unit,
    onSaveBaseline: (Float) -> Unit
) {
    var alarmThreshold by remember(currentConfig) {
        mutableStateOf(currentConfig?.alarm_threshold_kpa?.toString() ?: "")
    }
    var baseline by remember(currentConfig) {
        mutableStateOf(currentConfig?.baseline_kpa?.toString() ?: "")
    }

    Column(modifier = Modifier.padding(24.dp)) {
        Text(text = "Impostazioni")

        OutlinedTextField(
            value = alarmThreshold,
            onValueChange = { alarmThreshold = it },
            label = { Text("Soglia allarme (kPa boost relativo)") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
        )
        Button(
            onClick = { alarmThreshold.toFloatOrNull()?.let(onSaveAlarmThreshold) },
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Salva soglia")
        }

        OutlinedTextField(
            value = baseline,
            onValueChange = { baseline = it },
            label = { Text("Baseline atmosferica (kPa assoluti)") },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp)
        )
        Button(
            onClick = { baseline.toFloatOrNull()?.let(onSaveBaseline) },
            modifier = Modifier.padding(top = 8.dp)
        ) {
            Text("Salva baseline")
        }

        // Placeholder: qui in futuro l'elenco dei sensori aggiuntivi
        // (oil temp, AFR, ecc.) con relative soglie/config.
        Text(
            text = "Sensori aggiuntivi: nessuno configurato",
            modifier = Modifier.padding(top = 32.dp)
        )
    }
}

package com.turbogauge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.data.ConfigMessage
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary

/**
 * Impostazioni: soglia allarme overboost e baseline atmosferica di
 * calibrazione. L'elenco sensori è un placeholder pensato per essere
 * popolato quando si aggiungeranno altri sensori (oil temp, AFR, ...)
 * al pacchetto di telemetria.
 */
@Composable
fun SettingsScreen(
    currentConfig: ConfigMessage?,
    currentHost: String,
    onSaveHost: (String) -> Unit,
    onSaveAlarmThreshold: (Float) -> Unit,
    onSaveBaseline: (Float) -> Unit,
    testModeEnabled: Boolean,
    onToggleTestMode: (Boolean) -> Unit
) {
    // Il protocollo verso il server parla in kPa (vedi /docs/protocol.md);
    // qui si mostra e si accetta input in bar, convertendo ai bordi.
    var alarmThreshold by remember(currentConfig) {
        mutableStateOf(currentConfig?.alarm_threshold_kpa?.let { "%.2f".format(it / 100f) } ?: "")
    }
    var baseline by remember(currentConfig) {
        mutableStateOf(currentConfig?.baseline_kpa?.let { "%.3f".format(it / 100f) } ?: "")
    }
    var host by remember(currentHost) { mutableStateOf(currentHost) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgVoid)
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        SectionTitle("IMPOSTAZIONI")

        SectionLabel("Modalità test / demo", topPadding = 20.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text(
                text = "Simula il boost sul telefono (niente ESP32/PC richiesti)",
                color = TextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = testModeEnabled,
                onCheckedChange = onToggleTestMode,
                colors = SwitchDefaults.colors(checkedThumbColor = MBlue, checkedTrackColor = MBlue.copy(alpha = 0.5f))
            )
        }
        if (testModeEnabled) {
            Text(
                text = "Lo slider per pilotare il boost è accanto al quadrante nella schermata principale.",
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        SectionLabel("Connessione", topPadding = 28.dp)
        OutlinedTextField(
            value = host,
            onValueChange = { host = it },
            label = { Text("IP server (ESP32 o mock da banco)") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(text = "Connetti", onClick = { onSaveHost(host) })

        SectionLabel("Soglia allarme overboost", topPadding = 28.dp)
        OutlinedTextField(
            value = alarmThreshold,
            onValueChange = { alarmThreshold = it },
            label = { Text("bar boost relativo — oltre questo valore lo schermo lampeggia") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(
            text = "Salva soglia",
            onClick = { alarmThreshold.parseLocalizedFloat()?.let { onSaveAlarmThreshold(it * 100f) } }
        )

        SectionLabel("Calibrazione", topPadding = 28.dp)
        OutlinedTextField(
            value = baseline,
            onValueChange = { baseline = it },
            label = { Text("Baseline atmosferica (bar assoluti)") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(
            text = "Salva baseline",
            onClick = { baseline.parseLocalizedFloat()?.let { onSaveBaseline(it * 100f) } }
        )

        // Placeholder: qui in futuro l'elenco dei sensori aggiuntivi
        // (oil temp, AFR, ecc.) con relative soglie/config.
        Text(
            text = "SENSORI AGGIUNTIVI: NESSUNO CONFIGURATO",
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(top = 32.dp, bottom = 24.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        color = TextPrimary,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp
    )
}

@Composable
private fun SectionLabel(text: String, topPadding: androidx.compose.ui.unit.Dp) {
    Text(
        text = text.uppercase(),
        color = TextMuted,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.5.sp,
        modifier = Modifier.padding(top = topPadding)
    )
}

@Composable
private fun AccentButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = MBlue, contentColor = TextPrimary),
        modifier = Modifier.padding(top = 10.dp)
    ) {
        Text(text)
    }
}

/**
 * I campi mostrano i numeri col separatore decimale del locale (es. "1,40"
 * in italiano), ma Float.toFloatOrNull() capisce solo il punto: senza
 * questa normalizzazione il parsing falliva silenziosamente e "Salva"
 * non salvava nulla se l'utente non toccava la virgola pre-compilata.
 */
private fun String.parseLocalizedFloat(): Float? = trim().replace(',', '.').toFloatOrNull()

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedLabelColor = MBlue,
    unfocusedLabelColor = TextMuted,
    focusedBorderColor = MBlue,
    unfocusedBorderColor = TextMuted,
    cursorColor = MBlue,
)

package com.turbogauge.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.foundation.layout.Arrangement
import com.turbogauge.app.data.BmwScanKind
import com.turbogauge.app.data.BmwScanState
import com.turbogauge.app.data.PressureUnit
import com.turbogauge.app.data.TemperatureUnit
import com.turbogauge.app.data.Units
import com.turbogauge.app.data.barToKpa
import com.turbogauge.app.data.kpaToBar
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary
import com.turbogauge.app.viewmodel.UpdateState
import kotlin.math.roundToInt

/**
 * Impostazioni: modalità test, soglia allarme overboost,
 * soglia avviso motore freddo, dongle ELM327 e baseline atmosferica (automatica o manuale).
 */
@Composable
fun SettingsScreen(
    currentConfig: ConfigMessage,
    onSaveAlarmThreshold: (Float) -> Unit,
    onSaveBaseline: (Float) -> Unit,
    onToggleAutoBaseline: (Boolean) -> Unit,
    coldOilThresholdC: Float,
    onSaveColdOilThreshold: (Float) -> Unit,
    testModeEnabled: Boolean,
    onToggleTestMode: (Boolean) -> Unit,
    pairedElm327Devices: () -> List<Pair<String, String>>,
    selectedElm327Address: String?,
    onSelectElm327Device: (String) -> Unit,
    installedVersion: String,
    updateState: UpdateState,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    units: Units,
    onPressureUnit: (PressureUnit) -> Unit,
    onTemperatureUnit: (TemperatureUnit) -> Unit,
    bmwScan: BmwScanState,
    onStartBmwScan: (BmwScanKind) -> Unit,
    onStopBmwScan: () -> Unit,
    onShareBmwScan: () -> Unit
) {
    // La config è salvata in kPa e °C; qui si mostra e si accetta input
    // nelle unità scelte. Chiavi sui singoli valori: gli aggiornamenti del
    // barometro non devono cancellare quello che si sta scrivendo negli altri campi.
    val pressure = units.pressure
    val temperature = units.temperature
    var alarmThreshold by remember(currentConfig.alarmThresholdKpa, pressure) {
        mutableStateOf(pressure.number(currentConfig.alarmThresholdKpa))
    }
    var baseline by remember(currentConfig.manualBaselineKpa) {
        mutableStateOf("%.3f".format(currentConfig.manualBaselineKpa.kpaToBar()))
    }
    var coldOilThreshold by remember(coldOilThresholdC, temperature) {
        mutableStateOf(temperature.number(coldOilThresholdC))
    }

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
                text = "Simula il boost sul telefono (niente auto/dongle richiesti)",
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

        SectionLabel("Unità di misura", topPadding = 28.dp)
        Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PressureUnit.entries.forEach { unit ->
                SelectableButton(selected = unit == pressure, onClick = { onPressureUnit(unit) }) { Text(unit.label) }
            }
            Spacer(modifier = Modifier.width(16.dp))
            TemperatureUnit.entries.forEach { unit ->
                SelectableButton(selected = unit == temperature, onClick = { onTemperatureUnit(unit) }) { Text(unit.label) }
            }
        }

        SectionLabel("Soglia allarme overboost", topPadding = 28.dp)
        OutlinedTextField(
            value = alarmThreshold,
            onValueChange = { alarmThreshold = it },
            label = { Text("${pressure.label} boost relativo — oltre questo valore lo schermo lampeggia") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(
            text = "Salva soglia",
            onClick = { alarmThreshold.parseLocalizedFloat()?.let { onSaveAlarmThreshold(pressure.toKpa(it)) } }
        )

        SectionLabel("Avviso motore freddo", topPadding = 28.dp)
        OutlinedTextField(
            value = coldOilThreshold,
            onValueChange = { coldOilThreshold = it },
            label = { Text("${temperature.label} olio — sotto questo valore compare \"Motore freddo, non tirare\"") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(
            text = "Salva soglia olio",
            onClick = { coldOilThreshold.parseLocalizedFloat()?.let { onSaveColdOilThreshold(temperature.toC(it)) } }
        )

        SectionLabel("Dongle ELM327 (OBD-II Bluetooth)", topPadding = 28.dp)
        var pairedDevices by remember { mutableStateOf(pairedElm327Devices()) }
        Text(
            text = "Accoppia prima il dongle dalle impostazioni Bluetooth di sistema (PIN di solito 1234), poi selezionalo qui.",
            color = TextMuted,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
        if (pairedDevices.isEmpty()) {
            Text(
                text = "Nessun dispositivo Bluetooth accoppiato trovato.",
                color = TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        } else {
            pairedDevices.forEach { (name, address) ->
                val selected = address == selectedElm327Address
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = "$name  ($address)",
                        color = if (selected) MBlue else TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    SelectableButton(selected = selected, onClick = { onSelectElm327Device(address) }) {
                        Text(if (selected) "Selezionato" else "Usa questo")
                    }
                }
            }
        }
        Row(modifier = Modifier.padding(top = 10.dp)) {
            AccentButton(text = "Aggiorna lista", onClick = { pairedDevices = pairedElm327Devices() })
        }
        InfoText(
            when (currentConfig.extendedMap) {
                true -> "Pressione letta dal PID 01 87: nessun limite pratico di lettura."
                false -> "Pressione letta dal PID 01 0B: la centralina non va oltre 255 kPa assoluti (circa ${"%.2f".format((255f - currentConfig.baselineKpa).kpaToBar())} bar di boost)."
                null -> "Capacità della centralina non ancora rilevate (dongle scollegato o quadro spento)."
            }
        )
        InfoText(
            when {
                currentConfig.oilTempSupported == true -> "Temperatura olio: PID standard 01 5C."
                currentConfig.bmwOilAvailable == true -> "Temperatura olio: canale diagnostico BMW (22 4506)."
                currentConfig.bmwOilAvailable == false -> "Temperatura olio: non disponibile né sul PID standard né sul canale BMW."
                else -> "Temperatura olio: in verifica…"
            }
        )

        SectionLabel("Scanner BMW (centralina motore)", topPadding = 28.dp)
        BmwScannerSection(
            state = bmwScan,
            onStart = onStartBmwScan,
            onStop = onStopBmwScan,
            onShare = onShareBmwScan
        )

        SectionLabel("Calibrazione", topPadding = 28.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text(
                text = "Baseline automatica dal barometro della centralina",
                color = TextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = currentConfig.autoBaseline,
                onCheckedChange = onToggleAutoBaseline,
                colors = SwitchDefaults.colors(checkedThumbColor = MBlue, checkedTrackColor = MBlue.copy(alpha = 0.5f))
            )
        }
        if (currentConfig.autoBaseline) {
            InfoText(
                currentConfig.ecuBaroKpa?.let { "Letta dalla centralina: ${"%.3f".format(it.kpaToBar())} bar." }
                    ?: "Barometro non ancora letto: finché non arriva si usa il valore manuale qui sotto."
            )
        }
        OutlinedTextField(
            value = baseline,
            onValueChange = { baseline = it },
            label = { Text(if (currentConfig.autoBaseline) "Baseline manuale di riserva (bar assoluti)" else "Baseline atmosferica (bar assoluti)") },
            colors = fieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
        AccentButton(
            text = "Salva baseline",
            onClick = { baseline.parseLocalizedFloat()?.let { onSaveBaseline(it.barToKpa()) } }
        )

        SectionLabel("Aggiornamenti", topPadding = 28.dp)
        InfoText(
            "Versione installata: $installedVersion. " + when (updateState) {
                UpdateState.Idle -> ""
                UpdateState.Checking -> "Controllo in corso…"
                UpdateState.UpToDate -> "È l'ultima (o la rete non è disponibile)."
                is UpdateState.Available -> "Disponibile la ${updateState.update.versionName}."
                is UpdateState.Downloading -> "Download della ${updateState.update.versionName} in corso…"
                is UpdateState.Failed -> "Download della ${updateState.update.versionName} non riuscito."
            }
        )
        Row {
            AccentButton(text = "Controlla aggiornamenti", onClick = onCheckUpdates)
            if (updateState is UpdateState.Available || updateState is UpdateState.Failed) {
                Spacer(modifier = Modifier.width(8.dp))
                AccentButton(text = "Aggiorna", onClick = onInstallUpdate)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun InfoText(text: String) {
    Text(
        text = text,
        color = TextMuted,
        fontSize = 12.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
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

/** Pulsante di scelta: pieno se selezionato, solo bordo altrimenti. */
@Composable
private fun SelectableButton(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) MBlue else BgVoid,
            contentColor = if (selected) TextPrimary else TextMuted
        ),
        border = if (selected) null else BorderStroke(1.dp, TextMuted),
        modifier = modifier,
        content = content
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

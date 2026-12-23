package com.turbogauge.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.turbogauge.app.ui.LocalUnits
import com.turbogauge.app.ui.TargetDashboard
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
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
import androidx.compose.material3.TextButton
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
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.net.ConnectionState
import com.turbogauge.app.service.ConnectionForegroundService
import com.turbogauge.app.ui.AllDataDashboard
import com.turbogauge.app.ui.DashboardPreset
import com.turbogauge.app.ui.DynoDashboard
import com.turbogauge.app.ui.GaugeScreen
import com.turbogauge.app.ui.PresetTabs
import com.turbogauge.app.ui.RpmBoostLogDashboard
import com.turbogauge.app.ui.SettingsScreen
import com.turbogauge.app.ui.TurboTempsDashboard
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary
import com.turbogauge.app.ui.theme.TurboGaugeTheme
import com.turbogauge.app.viewmodel.GaugeViewModel
import com.turbogauge.app.viewmodel.UpdateState
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val requestBluetoothPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* se negato, la lista ELM327 in Impostazioni resta vuota */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Serve per leggere/aprire il socket verso l'ELM327 accoppiato (vedi
        // Elm327Client). Su Android < 12 non serve richiesta a runtime.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestBluetoothPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }

        // Il servizio avvia la connessione e la tiene viva anche quando la radio passa ad altre app.
        ConnectionForegroundService.start(this)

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
    val testModeEnabled by viewModel.testModeEnabled.collectAsState()
    val testBoostKpa by viewModel.testBoostKpa.collectAsState()
    val preset by viewModel.preset.collectAsState()
    val rpmBoostLog by viewModel.rpmBoostLog.collectAsState()
    val availablePids by viewModel.availablePids.collectAsState()
    val liveData by viewModel.liveData.collectAsState()
    val selectedElm327Address by viewModel.selectedElm327Address.collectAsState()
    val coldOilThresholdC by viewModel.coldOilThresholdC.collectAsState()
    val dyno by viewModel.dyno.collectAsState()
    val updateState by viewModel.updateState.collectAsState()
    val targets by viewModel.targets.collectAsState()
    val units by viewModel.units.collectAsState()
    val nightMode by viewModel.nightMode.collectAsState()
    val whatsNew by viewModel.whatsNew.collectAsState()

    // Modalità notte: abbassa la luminosità della finestra (se la radio lo
    // permette) e, in ogni caso, scurisce tutto con un velo nero.
    val bmwScan by viewModel.bmwScan.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    LaunchedEffect(nightMode) {
        activity?.window?.let { window ->
            window.attributes = window.attributes.apply {
                screenBrightness = if (nightMode) NIGHT_BRIGHTNESS else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    // In modalità test il client sostituisce già il boost col valore dello
    // slider (allarme compreso): qui basta mostrare il quadrante come "attivo".
    val boostKpa = telemetry?.boostKpa
    val alarmActive = telemetry?.alarm ?: false
    val displayedConnected = testModeEnabled || connectionState == ConnectionState.CONNECTED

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
        CompositionLocalProvider(LocalUnits provides units) {
        Box(modifier = Modifier.padding(padding)) {
            if (showSettings) {
                SettingsScreen(
                    currentConfig = config,
                    onSaveAlarmThreshold = { viewModel.setAlarmThreshold(it) },
                    onSaveBaseline = { viewModel.setManualBaseline(it) },
                    onToggleAutoBaseline = { viewModel.setAutoBaseline(it) },
                    coldOilThresholdC = coldOilThresholdC,
                    onSaveColdOilThreshold = { viewModel.setColdOilThreshold(it) },
                    testModeEnabled = testModeEnabled,
                    onToggleTestMode = { viewModel.setTestMode(it) },
                    pairedElm327Devices = { viewModel.pairedElm327Devices() },
                    selectedElm327Address = selectedElm327Address,
                    onSelectElm327Device = { viewModel.selectElm327Device(it) },
                    installedVersion = viewModel.installedVersion,
                    updateState = updateState,
                    onCheckUpdates = { viewModel.checkForUpdates() },
                    onInstallUpdate = { viewModel.installUpdate() },
                    units = units,
                    onPressureUnit = { viewModel.setPressureUnit(it) },
                    onTemperatureUnit = { viewModel.setTemperatureUnit(it) },
                    bmwScan = bmwScan,
                    onStartBmwScan = { viewModel.startBmwScan(it) },
                    onStopBmwScan = { viewModel.stopBmwScan() },
                    onShareBmwScan = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "Turbo Gauge - Scanner BMW")
                            .putExtra(Intent.EXTRA_TEXT, viewModel.bmwScanReport())
                        context.startActivity(Intent.createChooser(send, "Condividi risultati scanner"))
                    }
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    UpdateBanner(
                        state = updateState,
                        onInstall = { viewModel.installUpdate() },
                        onDismiss = { viewModel.dismissUpdate() }
                    )
                    PresetTabs(
                        selected = preset,
                        onSelect = { viewModel.setPreset(it) },
                        nightMode = nightMode,
                        onToggleNight = { viewModel.toggleNightMode() }
                    )
                    Row(modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.weight(1f)) {
                            when (preset) {
                                DashboardPreset.TURBO -> GaugeScreen(
                                    boostKpa = boostKpa,
                                    connected = displayedConnected,
                                    alarmThresholdKpa = config.alarmThresholdKpa
                                )
                                DashboardPreset.TURBO_TEMPS -> TurboTempsDashboard(
                                    boostKpa = boostKpa,
                                    connected = displayedConnected,
                                    alarmThresholdKpa = config.alarmThresholdKpa,
                                    coolantC = telemetry?.coolantC,
                                    oilC = telemetry?.oilC
                                )
                                DashboardPreset.TARGET -> TargetDashboard(
                                    readings = targets,
                                    connected = connectionState == ConnectionState.CONNECTED
                                )
                                DashboardPreset.LOG -> RpmBoostLogDashboard(
                                    entries = rpmBoostLog,
                                    liveRpm = telemetry?.rpm,
                                    liveBoostKpa = boostKpa,
                                    onReset = { viewModel.resetRpmBoostLog() }
                                )
                                DashboardPreset.DYNO -> DynoDashboard(
                                    state = dyno,
                                    speedSupported = config.speedSupported,
                                    connected = connectionState == ConnectionState.CONNECTED,
                                    onReset = { viewModel.resetDyno() }
                                )
                                DashboardPreset.ALL_DATA -> AllDataDashboard(
                                    availablePids = availablePids,
                                    liveData = liveData,
                                    connected = connectionState == ConnectionState.CONNECTED
                                )
                            }
                            // Olio sotto soglia: avviso in basso, nello spazio libero
                            // sotto il quadrante. Senza lettura olio non compare.
                            val oilC = telemetry?.oilC
                            if (oilC != null && oilC < coldOilThresholdC) {
                                ColdEngineWarning(
                                    oilC = oilC,
                                    thresholdC = coldOilThresholdC,
                                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                                )
                            }
                        }
                        if (testModeEnabled && preset in listOf(DashboardPreset.TURBO, DashboardPreset.TURBO_TEMPS)) {
                            TestBoostSlider(
                                testBoostKpa = testBoostKpa,
                                onTestBoostChange = { viewModel.setTestBoostKpa(it) }
                            )
                        }
                    }
                }
            }

            if (nightMode) {
                // Velo scuro: non intercetta i tocchi, i pulsanti restano usabili.
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = NIGHT_DIM_ALPHA)))
            }

            // Il flash di overboost resta sopra il velo notte: deve vedersi sempre.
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

    whatsNew?.let { notes ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissWhatsNew() },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissWhatsNew() }) { Text("OK", fontWeight = FontWeight.Bold) }
            },
            title = { Text("Novità della versione ${viewModel.installedVersion}") },
            text = {
                Text(
                    text = notes,
                    fontSize = 15.sp,
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())
                )
            }
        )
    }
}

private const val NIGHT_BRIGHTNESS = 0.15f
private const val NIGHT_DIM_ALPHA = 0.45f

/** Striscia in alto quando c'è una nuova versione su GitHub (o durante il download). */
@Composable
private fun UpdateBanner(state: UpdateState, onInstall: () -> Unit, onDismiss: () -> Unit) {
    val text = when (state) {
        is UpdateState.Available -> "Nuova versione ${state.update.versionName} disponibile" +
            (firstNoteLine(state.update.notes)?.let { ": $it" } ?: "")
        is UpdateState.Downloading ->
            if (state.progress >= 0f) "Download ${state.update.versionName}… ${(state.progress * 100).roundToInt()}%"
            else "Download ${state.update.versionName}…"
        is UpdateState.Failed -> "Download di ${state.update.versionName} non riuscito"
        else -> return
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MBlue)
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Text(text, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (state !is UpdateState.Downloading) {
            TextButton(onClick = onDismiss) { Text("Più tardi", color = TextPrimary) }
            TextButton(onClick = onInstall) {
                Text(if (state is UpdateState.Failed) "Riprova" else "Aggiorna", color = TextPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Prima riga utile delle note di release (senza elenchi/markdown), per l'anteprima nel banner. */
private fun firstNoteLine(notes: String): String? =
    notes.lineSequence()
        .map { it.trim().trimStart('-', '*', '#', ' ') }
        .firstOrNull { it.isNotBlank() }

/** Banner "Motore freddo, non tirare" con la temperatura olio attuale e quella da raggiungere. */
@Composable
private fun ColdEngineWarning(oilC: Float, thresholdC: Float, modifier: Modifier = Modifier) {
    val temperature = LocalUnits.current.temperature
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "⚠️ MOTORE FREDDO, NON TIRARE ⚠️",
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Text(
            text = "Olio ${temperature.format(oilC)} · attendi ${temperature.format(thresholdC)}",
            color = TextPrimary.copy(alpha = 0.85f),
            fontSize = 13.sp
        )
    }
}

/**
 * Pannello di test accanto al quadrante: sposta lo slider fuori da
 * Impostazioni così chi guida/mostra l'app vede insieme il quadrante e
 * il controllo, comodo per una demo dal vivo senza auto/dongle.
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
            text = LocalUnits.current.pressure.format(testBoostKpa),
            color = TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp)
        )
        Slider(
            value = testBoostKpa,
            onValueChange = onTestBoostChange,
            valueRange = GaugeDefaults.MIN_KPA..GaugeDefaults.MAX_KPA,
            colors = SliderDefaults.colors(
                thumbColor = MBlue,
                activeTrackColor = MBlue,
                inactiveTrackColor = TextMuted
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

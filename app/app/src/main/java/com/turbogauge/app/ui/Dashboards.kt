package com.turbogauge.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.data.DynoPhase
import com.turbogauge.app.data.DynoState
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.data.ObdPids
import com.turbogauge.app.data.PressureUnit
import com.turbogauge.app.data.RpmBoostEntry
import com.turbogauge.app.data.RpmBoostLog
import com.turbogauge.app.data.TargetReadings
import com.turbogauge.app.data.kpaToBar
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.NeonBg
import com.turbogauge.app.ui.theme.NeonBlue
import com.turbogauge.app.ui.theme.NeonGreen
import com.turbogauge.app.ui.theme.NeonOrange
import com.turbogauge.app.ui.theme.NeonTitle
import com.turbogauge.app.ui.theme.NeonTrackDim
import com.turbogauge.app.ui.theme.NeonUnit
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary
import com.turbogauge.app.ui.theme.neonColorAt
import kotlin.math.roundToInt

/** Schermate selezionabili dalla barra in alto. */
enum class DashboardPreset(val label: String) {
    TURBO("Turbo"),
    TURBO_TEMPS("Turbo + temperature"),
    TARGET("Richiesto / reale"),
    LOG("Log giri / boost"),
    DYNO("Dyno"),
    ALL_DATA("Tutti i dati")
}

private val TempRed = Color(0xFFFF3B30)

/**
 * Barra dei preset: un pulsante per schermata, quello attivo è pieno.
 * Pulsanti alti 48 dp, comodi da toccare guidando; scorre in orizzontale se
 * lo schermo è stretto. In fondo l'interruttore della modalità notte.
 */
@Composable
fun PresetTabs(
    selected: DashboardPreset,
    onSelect: (DashboardPreset) -> Unit,
    nightMode: Boolean,
    onToggleNight: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NeonBg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DashboardPreset.entries.forEach { preset ->
                val isSelected = preset == selected
                Button(
                    onClick = { onSelect(preset) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) MBlue else NeonBg,
                        contentColor = if (isSelected) TextPrimary else TextMuted
                    ),
                    border = if (isSelected) null else BorderStroke(1.dp, NeonTrackDim),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(preset.label, fontSize = 15.sp)
                }
            }
        }
        Button(
            onClick = onToggleNight,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (nightMode) MBlue else NeonBg,
                contentColor = if (nightMode) TextPrimary else TextMuted
            ),
            border = if (nightMode) null else BorderStroke(1.dp, NeonTrackDim),
            modifier = Modifier.padding(start = 8.dp).height(48.dp)
        ) {
            Text("☾ Notte", fontSize = 15.sp)
        }
    }
}

// ===== Preset "Turbo + temperature" =====

/**
 * Boost grande a sinistra (stesso quadrante del preset Turbo) e due
 * manometri più piccoli a destra: acqua e olio.
 */
@Composable
fun TurboTempsDashboard(
    boostKpa: Float?,
    connected: Boolean,
    alarmThresholdKpa: Float,
    coolantC: Float?,
    oilC: Float?
) {
    Row(modifier = Modifier.fillMaxSize().background(NeonBg)) {
        Box(modifier = Modifier.weight(1.5f)) {
            GaugeScreen(
                boostKpa = boostKpa,
                connected = connected,
                alarmThresholdKpa = alarmThresholdKpa
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            TempGauge(
                title = "ACQUA",
                valueC = coolantC,
                warnC = 105f,
                dangerC = 112f,
                modifier = Modifier.weight(1f)
            )
            TempGauge(
                title = "OLIO",
                valueC = oilC,
                warnC = 105f,
                dangerC = 130f,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Colore della temperatura: blu a freddo, verde in esercizio, arancio/rosso oltre le soglie. */
private fun tempColor(valueC: Float, warnC: Float, dangerC: Float): Color = when {
    valueC < 70f -> NeonBlue
    valueC < warnC -> NeonGreen
    valueC < dangerC -> NeonOrange
    else -> TempRed
}

private val tempNumberStyle = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.SansSerif)

/** Manometro temperatura compatto: arco che si riempie, numero in °C al centro. */
@Composable
private fun TempGauge(
    title: String,
    valueC: Float?,
    warnC: Float,
    dangerC: Float,
    modifier: Modifier = Modifier
) {
    val minC = GaugeDefaults.MIN_TEMP_C
    val maxC = GaugeDefaults.MAX_TEMP_C
    val color = valueC?.let { tempColor(it, warnC, dangerC) } ?: TextMuted

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Spacer(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .padding(8.dp)
                .drawWithCache {
                    val stroke = size.minDimension * 0.07f
                    val inset = stroke / 2
                    val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
                    val topLeft = Offset((size.width - arcSize.width) / 2, inset)
                    val trackStroke = Stroke(width = stroke, cap = StrokeCap.Round)
                    onDrawBehind {
                        drawArc(NeonTrackDim, GAUGE_START_ANGLE, GAUGE_SWEEP_ANGLE, false, topLeft, arcSize, style = trackStroke)
                        if (valueC != null) {
                            val fraction = ((valueC - minC) / (maxC - minC)).coerceIn(0f, 1f)
                            drawArc(color, GAUGE_START_ANGLE, GAUGE_SWEEP_ANGLE * fraction, false, topLeft, arcSize, style = trackStroke)
                        }
                    }
                }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = NeonTitle, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text(
                text = valueC?.let { "${LocalUnits.current.temperature.number(it)}°" } ?: "--",
                style = tempNumberStyle,
                color = color
            )
        }
    }
}

// ===== Preset "Richiesto / reale" =====

private val RequestedColor = Color(0xFF7FB2FF)

/**
 * Boost, rail e turbo VNT: quanto chiede la centralina contro quanto misura.
 * Se il reale resta molto lontano dal richiesto sotto carico, di solito è una
 * perdita (manicotti, intercooler), palette VNT incrostate o un problema di
 * pompa/regolatore. Sotto: aria e gasolio per colpo e il loro rapporto.
 */
@Composable
fun TargetDashboard(readings: TargetReadings, connected: Boolean) {
    val pressure = LocalUnits.current.pressure
    Column(modifier = Modifier.fillMaxSize().background(NeonBg).padding(16.dp)) {
        val notice = when {
            !connected -> "Dongle ELM327 non collegato"
            readings.requestedSupported == false ->
                "La centralina non fornisce i valori richiesti (PID 01 70 / 6D / 71): mostro solo quelli misurati"
            else -> null
        }
        if (notice != null) {
            Text(notice, color = TextMuted, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TargetPanel(
                title = "BOOST",
                requested = readings.boostRequestedKpa,
                actual = readings.boostActualKpa,
                max = GaugeDefaults.MAX_KPA,
                formatValue = { pressure.number(it) },
                unit = pressure.label,
                modifier = Modifier.weight(1f)
            )
            // Rail nell'unità di pressione scelta: valori tipici diesel 250-2000 bar.
            TargetPanel(
                title = "RAIL",
                requested = readings.railRequestedKpa,
                actual = readings.railActualKpa,
                max = RAIL_MAX_KPA,
                formatValue = { pressure.number(it, decimals = 0) },
                unit = pressure.label,
                modifier = Modifier.weight(1f)
            )
            TargetPanel(
                title = "TURBO VNT",
                requested = readings.vntRequestedPct,
                actual = readings.vntActualPct,
                max = 100f,
                formatValue = { "${it.roundToInt()}" },
                unit = "%",
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            DynoFigure("ARIA", readings.airMassMg?.let { "${it.roundToInt()}" } ?: "--", "mg/colpo")
            DynoFigure("GASOLIO INIETTATO", readings.fuelMassMg?.let { "%.1f".format(it) } ?: "--", "mg/colpo")
            // Rapporto aria/gasolio: sotto ~17 un diesel inizia a fumare nero.
            val ratio = readings.airMassMg?.let { air -> readings.fuelMassMg?.takeIf { it > 0.5f }?.let { air / it } }
            DynoFigure("ARIA / GASOLIO", ratio?.let { "%.1f".format(it) } ?: "--", ": 1")
        }
        Text(
            text = "Aria e gasolio: solo valori reali. I richiesti sono nel canale BMW della centralina diesel, non ancora supportato.",
            color = TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp).align(Alignment.CenterHorizontally)
        )
    }
}

private const val RAIL_MAX_KPA = 200_000f

/** Due barre affiancate (richiesto e reale), numeri sopra e differenza sotto. */
@Composable
private fun TargetPanel(
    title: String,
    requested: Float?,
    actual: Float?,
    max: Float,
    formatValue: (Float) -> String,
    unit: String,
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(NeonTrackDim.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = NeonTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TargetFigure("RICHIESTO", requested?.let(formatValue), unit, RequestedColor)
            TargetFigure("REALE", actual?.let(formatValue), unit, TextPrimary)
        }
        Spacer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(0.6f)
                .padding(vertical = 12.dp)
                .drawWithCache {
                    val gap = size.width * 0.12f
                    val barWidth = (size.width - gap) / 2
                    fun height(value: Float?) = size.height * ((value ?: 0f) / max).coerceIn(0f, 1f)
                    val reqH = height(requested)
                    val actH = height(actual)
                    val actFraction = ((actual ?: 0f) / max).coerceIn(0f, 1f)
                    onDrawBehind {
                        drawRoundRect(NeonTrackDim, Offset.Zero, Size(barWidth, size.height), CornerRadius(6f, 6f))
                        drawRoundRect(NeonTrackDim, Offset(barWidth + gap, 0f), Size(barWidth, size.height), CornerRadius(6f, 6f))
                        if (requested != null) {
                            drawRoundRect(RequestedColor, Offset(0f, size.height - reqH), Size(barWidth, reqH), CornerRadius(6f, 6f))
                        }
                        if (actual != null) {
                            drawRoundRect(neonColorAt(actFraction), Offset(barWidth + gap, size.height - actH), Size(barWidth, actH), CornerRadius(6f, 6f))
                        }
                        // Linea del richiesto anche sulla barra del reale, per vedere subito lo scarto.
                        if (requested != null) {
                            val y = size.height - reqH
                            drawLine(Color.White, Offset(barWidth + gap, y), Offset(size.width, y), strokeWidth = 3f)
                        }
                    }
                }
        )
        val diff = if (requested != null && actual != null) actual - requested else null
        Text(
            text = diff?.let { (if (it >= 0) "+" else "−") + formatValue(kotlin.math.abs(it)) + " $unit" } ?: "--",
            color = TextMuted,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text("REALE − RICHIESTO", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
    }
}

@Composable
private fun TargetFigure(label: String, value: String?, unit: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(value ?: "--", color = color, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = TextMuted, fontSize = 11.sp)
    }
}

// ===== Preset "Dyno" =====

private fun formatSeconds(ms: Long?): String = ms?.let { "%.2f".format(it / 1000f) } ?: "--"

/**
 * Cronometro 0-100 km/h e boost per fascia di giri durante la prova.
 * Si arma da fermi, parte da solo al primo movimento, si ferma a 100 km/h.
 */
@Composable
fun DynoDashboard(state: DynoState, speedSupported: Boolean?, connected: Boolean, onReset: () -> Unit) {
    Row(modifier = Modifier.fillMaxSize().background(NeonBg).padding(12.dp)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("0-100 km/h", color = NeonTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
            val timeColor = when (state.phase) {
                DynoPhase.DONE -> NeonGreen
                DynoPhase.RUNNING -> NeonOrange
                else -> TextPrimary
            }
            Text(formatSeconds(state.elapsedMs), color = timeColor, fontSize = 72.sp, fontWeight = FontWeight.Bold)
            Text("secondi", color = NeonUnit, fontSize = 14.sp)
            Text(
                text = when {
                    !connected -> "Dongle ELM327 non collegato"
                    speedSupported == false -> "La centralina non fornisce la velocità"
                    else -> state.phase.message
                },
                color = if (state.phase == DynoPhase.ARMED && connected) NeonGreen else TextMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 14.dp)
            )
            Row(modifier = Modifier.padding(top = 24.dp)) {
                DynoFigure("VELOCITÀ", state.speedKmh?.let { "${it.roundToInt()}" } ?: "--", "km/h")
                Spacer(modifier = Modifier.width(32.dp))
                DynoFigure("MIGLIORE", formatSeconds(state.bestMs), "s")
                Spacer(modifier = Modifier.width(32.dp))
                val pressure = LocalUnits.current.pressure
                DynoFigure("PICCO BOOST", state.runPeakKpa?.let { pressure.number(it) } ?: "--", pressure.label)
            }
            Button(
                onClick = onReset,
                colors = ButtonDefaults.buttonColors(containerColor = MBlue, contentColor = TextPrimary),
                modifier = Modifier.padding(top = 24.dp)
            ) {
                Text("Azzera")
            }
        }
        Column(modifier = Modifier.weight(1.3f).fillMaxHeight().padding(start = 16.dp)) {
            Text("BOOST / GIRI DURANTE LA PROVA", color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            RpmBoostChart(
                bins = RpmBoostLog.bins,
                entries = state.runBins,
                currentBin = null,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)
            )
        }
    }
}

@Composable
private fun DynoFigure(label: String, value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        Text(value, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(unit, color = TextMuted, fontSize = 11.sp)
    }
}

// ===== Preset "Tutti i dati" =====

/**
 * Elenco live dei PID standard utili (vedi ObdPids) che la centralina
 * dichiara di supportare, a schede su più colonne. Ogni valore si aggiorna
 * circa ogni secondo.
 */
@Composable
fun AllDataDashboard(availablePids: List<Int>, liveData: Map<Int, IntArray>, connected: Boolean) {
    Box(modifier = Modifier.fillMaxSize().background(NeonBg).padding(12.dp)) {
        if (availablePids.isEmpty()) {
            Text(
                text = if (connected) "In attesa della centralina (quadro acceso?)…" else "Dongle ELM327 non collegato.",
                color = TextMuted,
                fontSize = 16.sp,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 220.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(availablePids, key = { it }) { pid ->
                val data = liveData[pid]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NeonTrackDim.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = ObdPids.name(pid),
                        color = TextMuted,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                    Text(
                        text = data?.let { ObdPids.format(pid, it) } ?: "…",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "PID 01 %02X".format(pid),
                        color = NeonTrackDim,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

// ===== Preset "Log giri / boost" =====

private val axisLabelStyle = TextStyle(color = TextMuted, fontSize = 11.sp, fontFamily = FontFamily.SansSerif)

/**
 * Log del boost per fascia di 500 giri. A sinistra il grafico (barra = picco,
 * trattino bianco = ultimo valore letto in quella fascia, fascia attuale
 * evidenziata), a destra la tabella con i numeri e il pulsante di azzeramento.
 */
@Composable
fun RpmBoostLogDashboard(
    entries: Map<Int, RpmBoostEntry>,
    liveRpm: Float?,
    liveBoostKpa: Float?,
    onReset: () -> Unit
) {
    val bins = RpmBoostLog.bins
    val currentBin = liveRpm?.let { (it / RpmBoostLog.BIN_RPM).roundToInt() * RpmBoostLog.BIN_RPM }
    val pressure = LocalUnits.current.pressure

    Row(modifier = Modifier.fillMaxSize().background(NeonBg).padding(12.dp)) {
        RpmBoostChart(
            bins = bins,
            entries = entries,
            currentBin = currentBin,
            modifier = Modifier.weight(1.6f).fillMaxHeight()
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 16.dp)
        ) {
            Text(
                text = "ORA: ${liveRpm?.roundToInt() ?: "--"} giri · ${pressure.format(liveBoostKpa)}",
                color = NeonUnit,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            LogRow("GIRI", "ULTIMO (${pressure.label})", "PICCO (${pressure.label})", header = true)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
                bins.forEach { bin ->
                    val entry = entries[bin]
                    LogRow(
                        rpm = bin.toString(),
                        last = entry?.let { pressure.number(it.lastKpa) } ?: "--",
                        peak = entry?.let { pressure.number(it.peakKpa) } ?: "--",
                        highlighted = bin == currentBin
                    )
                }
            }
            Button(
                onClick = onReset,
                colors = ButtonDefaults.buttonColors(containerColor = MBlue, contentColor = TextPrimary),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                Text("Azzera log")
            }
        }
    }
}

@Composable
private fun LogRow(rpm: String, last: String, peak: String, header: Boolean = false, highlighted: Boolean = false) {
    val color = when {
        header -> TextMuted
        highlighted -> NeonOrange
        else -> TextPrimary
    }
    val size = if (header) 11.sp else 14.sp
    val weight = if (header || highlighted) FontWeight.Bold else FontWeight.Normal
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(rpm, color = color, fontSize = size, fontWeight = weight, modifier = Modifier.width(64.dp))
        Text(last, color = color, fontSize = size, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(peak, color = color, fontSize = size, fontWeight = weight, modifier = Modifier.weight(1f))
    }
}

/** Grafico a barre: asse X = fasce di giri, asse Y = boost in bar (0 → scala massima del quadrante). */
@Composable
private fun RpmBoostChart(
    bins: List<Int>,
    entries: Map<Int, RpmBoostEntry>,
    currentBin: Int?,
    modifier: Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val maxKpa = GaugeDefaults.MAX_KPA
    val pressure = LocalUnits.current.pressure
    Spacer(
        modifier = modifier.drawWithCache {
            val leftAxis = 40.dp.toPx()
            val bottomAxis = 24.dp.toPx()
            val plotWidth = size.width - leftAxis
            val plotHeight = size.height - bottomAxis
            val slot = plotWidth / bins.size
            val barWidth = slot * 0.6f

            // Griglia orizzontale ogni 0,5 bar o 5 psi, con etichette nell'unità scelta.
            val gridStep = if (pressure == PressureUnit.BAR) 0.5f else 5f
            val gridValues = generateSequence(0f) { it + gridStep }
                .takeWhile { pressure.toKpa(it) <= maxKpa + 0.01f }
                .toList()
            val gridLines = gridValues.map { value ->
                val y = plotHeight * (1f - pressure.toKpa(value) / maxKpa)
                val text = if (pressure == PressureUnit.BAR) "%.1f".format(value) else value.roundToInt().toString()
                val label = textMeasurer.measure(text, axisLabelStyle)
                Triple(y, label, Offset(leftAxis - label.size.width - 6f, y - label.size.height / 2f))
            }
            // Etichette giri sotto le barre (in migliaia, per stare larghe).
            val rpmLabels = bins.mapIndexed { i, bin ->
                val label = textMeasurer.measure("%.1fk".format(bin / 1000f), axisLabelStyle)
                label to Offset(leftAxis + slot * (i + 0.5f) - label.size.width / 2f, plotHeight + 4f)
            }

            onDrawBehind {
                for ((y, label, labelPos) in gridLines) {
                    drawLine(NeonTrackDim, Offset(leftAxis, y), Offset(size.width, y), strokeWidth = 1f)
                    drawText(label, topLeft = labelPos)
                }
                for ((label, pos) in rpmLabels) drawText(label, topLeft = pos)

                bins.forEachIndexed { i, bin ->
                    val left = leftAxis + slot * i + (slot - barWidth) / 2
                    if (bin == currentBin) {
                        // Fascia di giri attuale: sfondo evidenziato.
                        drawRect(NeonTrackDim.copy(alpha = 0.5f), Offset(leftAxis + slot * i, 0f), Size(slot, plotHeight))
                    }
                    val entry = entries[bin] ?: return@forEachIndexed
                    val peakFraction = (entry.peakKpa / maxKpa).coerceIn(0f, 1f)
                    val peakHeight = plotHeight * peakFraction
                    drawRoundRect(
                        color = neonColorAt(peakFraction),
                        topLeft = Offset(left, plotHeight - peakHeight),
                        size = Size(barWidth, peakHeight),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    val lastY = plotHeight * (1f - (entry.lastKpa / maxKpa).coerceIn(0f, 1f))
                    drawLine(Color.White, Offset(left, lastY), Offset(left + barWidth, lastY), strokeWidth = 3f)
                }
            }
        }
    )
}

package com.turbogauge.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.data.BoostStats
import com.turbogauge.app.data.GaugeDefaults
import com.turbogauge.app.data.kpaToBar
import com.turbogauge.app.ui.theme.NeonOrange
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary

/**
 * Quadrante boost (manometro analogico, vedi GaugeScreenMechanical.kt).
 * In alto agli angoli mostra AVG e PEAK del boost (tenere premuto per azzerarli).
 */
@Composable
fun GaugeScreen(
    boostKpa: Float?,
    connected: Boolean,
    alarmThresholdKpa: Float = GaugeDefaults.ALARM_THRESHOLD_KPA,
    minKpa: Float = GaugeDefaults.MIN_KPA,
    maxKpa: Float = GaugeDefaults.MAX_KPA
) {
    val stats by BoostStats.value.collectAsState()

    Box(modifier = Modifier.fillMaxSize()) {
        // L'allarme sul quadrante è segnalato dal colore dell'ago, che sfuma verso la soglia.
        GaugeScreenMechanical(
            boostKpa = boostKpa,
            connected = connected,
            alarmThresholdKpa = alarmThresholdKpa,
            minKpa = minKpa,
            maxKpa = maxKpa
        )
        BoostStat(
            label = "AVG",
            kpa = stats.avgKpa,
            color = TextPrimary,
            alignment = Alignment.Start,
            modifier = Modifier.align(Alignment.TopStart)
        )
        BoostStat(
            label = "PEAK",
            kpa = stats.peakKpa,
            color = NeonOrange,
            alignment = Alignment.End,
            modifier = Modifier.align(Alignment.TopEnd)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoostStat(
    label: String,
    kpa: Float?,
    color: Color,
    alignment: Alignment.Horizontal,
    modifier: Modifier
) {
    Column(
        horizontalAlignment = alignment,
        modifier = modifier
            .combinedClickable(onClick = {}, onLongClick = { BoostStats.reset() })
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(label, color = TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(
            text = kpa?.let { "%.2f".format(it.kpaToBar()) } ?: "--",
            color = color,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold
        )
        Text("bar", color = TextMuted, fontSize = 11.sp)
    }
}

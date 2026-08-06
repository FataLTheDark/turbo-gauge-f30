package com.turbogauge.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.MRed
import com.turbogauge.app.ui.theme.SurfacePanel
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary
import com.turbogauge.app.ui.theme.TrackDim
import com.turbogauge.app.ui.theme.mStripeColorAt
import kotlin.math.cos
import kotlin.math.sin

private const val SEGMENT_COUNT = 32
private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/** Valori (in bar) da evidenziare come tacche principali sul quadrante. */
private val MAJOR_BAR_VALUES = listOf(0f, 1f, 1.5f, 2f)

/**
 * Quadrante boost "cockpit M": arco a segmenti discreti colorati lungo
 * la terna blu -> viola -> rosso (la posizione del colore lungo l'arco
 * è fissa; i segmenti si "accendono" fino al valore corrente, come nei
 * bar gauge digitali da cruscotto). Numero centrale in monospace,
 * ago sottile con perno rosso, firma a tre barre in stile M.
 */
@Composable
fun GaugeScreen(
    boostKpa: Float?,
    alarmActive: Boolean,
    connected: Boolean,
    minKpa: Float = -20f,
    maxKpa: Float = 200f
) {
    val target = (boostKpa ?: 0f).coerceIn(minKpa, maxKpa)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 150),
        label = "boostNeedle"
    )
    val textMeasurer = rememberTextMeasurer()
    val majorLabelStyle = TextStyle(
        color = TextPrimary,
        fontSize = 15.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold
    )
    val minorLabelStyle = TextStyle(
        color = TextMuted,
        fontSize = 9.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(colors = listOf(SurfacePanel, BgVoid))
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .padding(24.dp)
        ) {
            val strokeWidth = size.minDimension * 0.055f
            val labelMargin = size.minDimension * 0.09f
            val radius = (size.minDimension - strokeWidth) / 2 - labelMargin
            val center = Offset(size.width / 2, size.height / 2)
            val fraction = ((animated - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)

            val anglePerSegment = SWEEP_ANGLE / SEGMENT_COUNT
            val segmentSweep = anglePerSegment * 0.68f

            for (i in 0 until SEGMENT_COUNT) {
                val segFraction = i / (SEGMENT_COUNT - 1).toFloat()
                val lit = segFraction <= fraction
                val color = if (lit) mStripeColorAt(segFraction) else TrackDim
                val segStart = START_ANGLE + anglePerSegment * i
                drawArc(
                    color = color,
                    startAngle = segStart,
                    sweepAngle = segmentSweep,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            }

            // Ago
            val needleAngleDeg = START_ANGLE + SWEEP_ANGLE * fraction
            val needleAngleRad = Math.toRadians(needleAngleDeg.toDouble())
            val needleLength = radius * 0.8f
            val needleEnd = Offset(
                x = (center.x + needleLength * cos(needleAngleRad)).toFloat(),
                y = (center.y + needleLength * sin(needleAngleRad)).toFloat()
            )
            drawLine(
                color = TextPrimary,
                start = center,
                end = needleEnd,
                strokeWidth = strokeWidth * 0.18f,
                cap = StrokeCap.Round
            )
            // Perno centrale rosso, come i tasti/dettagli M
            drawCircle(color = MRed, radius = strokeWidth * 0.34f, center = center)
            drawCircle(color = BgVoid, radius = strokeWidth * 0.14f, center = center)

            // Numeri di pressione (bar) lungo il quadrante esterno: tacche
            // principali (0 / 1 / 1.5 / 2, più grandi) e decimi intermedi
            // (1.1, 1.2, 1.3, ... più piccoli) su tutto il range.
            val labelRadius = radius + strokeWidth / 2 + labelMargin * 0.55f
            val minBar = minKpa / 100f
            val maxBar = maxKpa / 100f
            val minTenth = Math.round(minBar * 10)
            val maxTenth = Math.round(maxBar * 10)
            val majorTenths = MAJOR_BAR_VALUES.map { Math.round(it * 10) }.toSet()

            fun drawBarLabel(barValue: Float, style: TextStyle, text: String) {
                val fraction = ((barValue * 100f - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)
                val layout = textMeasurer.measure(text, style)
                val angleDeg = START_ANGLE + SWEEP_ANGLE * fraction
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val point = Offset(
                    x = (center.x + labelRadius * cos(angleRad)).toFloat(),
                    y = (center.y + labelRadius * sin(angleRad)).toFloat()
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        x = point.x - layout.size.width / 2f,
                        y = point.y - layout.size.height / 2f
                    )
                )
            }

            for (tenth in minTenth..maxTenth) {
                val barValue = tenth / 10f
                if (tenth in majorTenths) continue
                drawBarLabel(barValue, minorLabelStyle, "%.1f".format(barValue))
            }
            for (majorValue in MAJOR_BAR_VALUES) {
                val label = if (majorValue == majorValue.toInt().toFloat()) {
                    majorValue.toInt().toString()
                } else {
                    "%.1f".format(majorValue)
                }
                drawBarLabel(majorValue, majorLabelStyle, label)
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MStripe()
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (boostKpa != null) "%.2f".format(boostKpa / 100f) else "–.––",
                color = TextPrimary,
                fontSize = 58.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "BAR BOOST",
                color = TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 3.sp
            )
            Text(
                text = if (connected) "CONNESSO" else "IN ATTESA ESP32",
                color = if (connected) mStripeColorAt(0.05f) else TextMuted,
                fontSize = 11.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 10.dp)
            )
            if (alarmActive) {
                Text(
                    text = "OVERBOOST",
                    color = MRed,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

/** Firma visiva: tre barre in stile strisce M, blu / viola / rosso. */
@Composable
private fun MStripe() {
    Row {
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(mStripeColorAt(0f))
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(mStripeColorAt(0.5f))
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(mStripeColorAt(1f))
        )
    }
}

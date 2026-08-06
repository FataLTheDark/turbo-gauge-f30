package com.turbogauge.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.ui.theme.NeonBg
import com.turbogauge.app.ui.theme.NeonGreen
import com.turbogauge.app.ui.theme.NeonOrange
import com.turbogauge.app.ui.theme.NeonTitle
import com.turbogauge.app.ui.theme.NeonTrackDim
import com.turbogauge.app.ui.theme.NeonUnit
import com.turbogauge.app.ui.theme.neonColorAt
import kotlin.math.cos
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f
private const val TICK_COUNT = 44

/**
 * Quadrante boost "digital neon": tacche radiali a gradiente blu/viola/
 * magenta/arancio che si accendono progressivamente col boost (il resto
 * resta buio, non un binario spento), quadrante nero, numero con glow —
 * ispirato ai boost gauge digitali stile P3/AEM.
 */
@Composable
fun GaugeScreen(
    boostKpa: Float?,
    alarmActive: Boolean,
    connected: Boolean,
    alarmThresholdKpa: Float = 140f,
    minKpa: Float = 0f,
    maxKpa: Float = 200f
) {
    val target = (boostKpa ?: 0f).coerceIn(minKpa, maxKpa)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 150),
        label = "boostNeedle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NeonBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .padding(28.dp)
        ) {
            val outerRadius = size.minDimension / 2
            val center = Offset(size.width / 2, size.height / 2)
            val fraction = ((animated - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)

            // Ghiera nera opaca con un sottile bordo chiaro, come un
            // bezel in plastica/metallo opaco.
            drawCircle(color = Color(0xFF1A1A20), radius = outerRadius, center = center)
            drawCircle(
                color = Color(0xFF3A3A44),
                radius = outerRadius,
                center = center,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = outerRadius * 0.012f)
            )
            val faceRadius = outerRadius * 0.90f
            drawCircle(color = NeonBg, radius = faceRadius, center = center)

            val tickOuterRadius = faceRadius * 0.93f
            val tickInnerRadius = faceRadius * 0.78f
            val tickStrokeWidth = faceRadius * 0.045f
            val anglePerTick = SWEEP_ANGLE / (TICK_COUNT - 1)

            for (i in 0 until TICK_COUNT) {
                val tickFraction = i / (TICK_COUNT - 1).toFloat()
                val lit = tickFraction <= fraction

                val angleDeg = START_ANGLE + anglePerTick * i
                val angleRad = Math.toRadians(angleDeg.toDouble())
                val from = Offset(
                    (center.x + tickInnerRadius * cos(angleRad)).toFloat(),
                    (center.y + tickInnerRadius * sin(angleRad)).toFloat()
                )
                val to = Offset(
                    (center.x + tickOuterRadius * cos(angleRad)).toFloat(),
                    (center.y + tickOuterRadius * sin(angleRad)).toFloat()
                )

                if (lit) {
                    val color = neonColorAt(tickFraction)
                    // Glow: stessa tacca più larga e trasparente, sotto quella nitida.
                    drawLine(
                        color = color.copy(alpha = 0.45f),
                        start = from,
                        end = to,
                        strokeWidth = tickStrokeWidth * 2.6f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = color,
                        start = from,
                        end = to,
                        strokeWidth = tickStrokeWidth,
                        cap = StrokeCap.Round
                    )
                } else {
                    // Tacca spenta: visibile ma tenue, così l'anello non sembra vuoto.
                    drawLine(
                        color = NeonTrackDim,
                        start = from,
                        end = to,
                        strokeWidth = tickStrokeWidth * 0.7f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "TURBO",
                color = NeonTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center
            )
            Text(
                text = "BOOST",
                color = NeonTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center
            )

            val numberText = if (boostKpa != null) "%.1f".format(boostKpa / 100f) else "–.–"
            val numberStyle = TextStyle(
                fontSize = 60.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif
            )
            Box(contentAlignment = Alignment.Center) {
                // Glow: copia sfocata dietro al numero nitido.
                Text(
                    text = numberText,
                    style = numberStyle,
                    color = NeonOrange,
                    modifier = Modifier
                        .blur(radius = 24.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                        .padding(top = 4.dp)
                )
                Text(
                    text = numberText,
                    style = numberStyle,
                    modifier = Modifier.padding(top = 4.dp),
                    color = NeonOrange
                )
            }

            Text(
                text = "bar",
                color = NeonUnit,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif
            )

            Text(
                text = when {
                    alarmActive -> "OVERBOOST"
                    connected -> "READY"
                    else -> "OFFLINE"
                },
                color = when {
                    alarmActive -> NeonOrange
                    connected -> NeonGreen
                    else -> Color(0xFF6B6B75)
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

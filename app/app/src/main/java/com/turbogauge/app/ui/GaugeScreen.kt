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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.ui.theme.NeonBg
import com.turbogauge.app.ui.theme.NeonGreen
import com.turbogauge.app.ui.theme.NeonOrange
import com.turbogauge.app.ui.theme.NeonMagenta
import com.turbogauge.app.ui.theme.NeonTitle
import com.turbogauge.app.ui.theme.NeonTrackDim
import com.turbogauge.app.ui.theme.neonColorAt

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f
private const val SEGMENT_COUNT = 40

/**
 * Quadrante boost "digital neon": anello LED a gradiente viola/magenta/
 * arancio/blu che si riempie col boost, quadrante nero, numero centrale
 * con glow — ispirato ai boost gauge digitali stile P3/AEM.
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

            // Ghiera nera opaca, sottile rilievo per profondità.
            drawCircle(color = Color(0xFF1C1C22), radius = outerRadius, center = center)
            val faceRadius = outerRadius * 0.92f
            drawCircle(color = NeonBg, radius = faceRadius, center = center)

            val ringRadius = faceRadius * 0.90f
            val strokeWidth = faceRadius * 0.075f
            val anglePerSegment = SWEEP_ANGLE / SEGMENT_COUNT
            val segmentSweep = anglePerSegment * 0.62f

            for (i in 0 until SEGMENT_COUNT) {
                val segFraction = i / (SEGMENT_COUNT - 1).toFloat()
                val lit = segFraction <= fraction
                val segStart = START_ANGLE + anglePerSegment * i

                if (lit) {
                    val color = neonColorAt(segFraction)
                    // Passata "glow": più larga e trasparente, sotto quella nitida.
                    drawArc(
                        color = color.copy(alpha = 0.35f),
                        startAngle = segStart,
                        sweepAngle = segmentSweep,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = Stroke(width = strokeWidth * 2.1f, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = color,
                        startAngle = segStart,
                        sweepAngle = segmentSweep,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                } else {
                    drawArc(
                        color = NeonTrackDim,
                        startAngle = segStart,
                        sweepAngle = segmentSweep,
                        useCenter = false,
                        topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                        size = Size(ringRadius * 2, ringRadius * 2),
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "TURBO BOOST",
                color = NeonTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                fontFamily = FontFamily.SansSerif
            )

            val numberText = if (boostKpa != null) "%.1f".format(boostKpa / 100f) else "–.–"
            val numberStyle = TextStyle(
                fontSize = 64.sp,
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
                        .blur(radius = 22.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                        .padding(top = 6.dp)
                )
                Text(
                    text = numberText,
                    style = numberStyle,
                    modifier = Modifier.padding(top = 6.dp),
                    color = NeonOrange
                )
            }

            Text(
                text = "bar",
                color = NeonMagenta,
                fontSize = 16.sp,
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
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

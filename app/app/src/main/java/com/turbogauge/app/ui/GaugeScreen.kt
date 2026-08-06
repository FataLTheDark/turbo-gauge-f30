package com.turbogauge.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Quadrante boost: arco da -45° a 225° (270° totali) che rappresenta
 * il range [minKpa, maxKpa]. Ago animato, valore digitale al centro,
 * colore rosso/flash quando alarm=true.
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

    val needleColor = if (alarmActive) Color(0xFFE53935) else Color(0xFF29B6F6)
    val bgColor = Color(0xFF101418)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .padding(24.dp)
        ) {
            val strokeWidth = size.minDimension * 0.06f
            val radius = (size.minDimension - strokeWidth) / 2
            val center = Offset(size.width / 2, size.height / 2)

            val startAngle = 135f
            val sweepAngle = 270f

            // Arco di sfondo
            drawArc(
                color = Color(0xFF2A2F36),
                startAngle = startAngle,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Arco valore corrente
            val fraction = ((animated - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)
            drawArc(
                color = needleColor,
                startAngle = startAngle,
                sweepAngle = sweepAngle * fraction,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Ago
            val needleAngleDeg = startAngle + sweepAngle * fraction
            val needleAngleRad = Math.toRadians(needleAngleDeg.toDouble())
            val needleLength = radius * 0.85f
            val needleEnd = Offset(
                x = (center.x + needleLength * cos(needleAngleRad)).toFloat(),
                y = (center.y + needleLength * sin(needleAngleRad)).toFloat()
            )
            drawLine(
                color = Color.White,
                start = center,
                end = needleEnd,
                strokeWidth = strokeWidth * 0.25f,
                cap = StrokeCap.Round
            )
        }

        // Valore digitale + stato connessione, sovrapposti al centro del quadrante
        Box(contentAlignment = Alignment.Center) {
            androidx.compose.foundation.layout.Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (boostKpa != null) "%.0f".format(boostKpa) else "--",
                    color = Color.White,
                    fontSize = 56.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "kPa boost",
                    color = Color(0xFF9AA5B1),
                    fontSize = 14.sp
                )
                Text(
                    text = if (connected) "connesso" else "in attesa ESP32...",
                    color = if (connected) Color(0xFF66BB6A) else Color(0xFFFFB300),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (alarmActive) {
                    Text(
                        text = "OVERBOOST",
                        color = Color(0xFFE53935),
                        fontSize = 16.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

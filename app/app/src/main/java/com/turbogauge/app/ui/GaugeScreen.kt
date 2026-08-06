package com.turbogauge.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.R
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.GaugeAmber
import com.turbogauge.app.ui.theme.GaugeAmberDim
import com.turbogauge.app.ui.theme.GaugeBezelHighlight
import com.turbogauge.app.ui.theme.GaugeBezelMid
import com.turbogauge.app.ui.theme.GaugeBezelShadow
import com.turbogauge.app.ui.theme.GaugeDigitalBlue
import com.turbogauge.app.ui.theme.GaugeFaceBlack
import com.turbogauge.app.ui.theme.GaugeNeedleRed
import com.turbogauge.app.ui.theme.SurfacePanel
import com.turbogauge.app.ui.theme.needleColorForBar
import kotlin.math.cos
import kotlin.math.sin

private const val START_ANGLE = 135f
private const val SWEEP_ANGLE = 270f

/** Valori (in bar) con tacca lunga + numero, come sui manometri meccanici da tuning. */
private val MAJOR_BAR_VALUES = listOf(0f, 0.5f, 1f, 1.5f, 2f)
private const val MINOR_STEP_BAR = 0.1f

/** Font "stile calcolatrice" (DSEG7 Classic, licenza SIL OFL) per il display digitale. */
private val CalculatorFontFamily = FontFamily(Font(R.font.dseg7_classic_bold, FontWeight.Bold))

/**
 * Quadrante boost in stile manometro meccanico analogico: ghiera cromata,
 * quadrante nero, tacche/numeri ambra, ago rosso, piccolo display digitale
 * LED blu con il valore esatto (come i boost gauge da tuning Defi/Prosport).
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
    // L'ago sfuma verso il rosso avvicinandosi alla soglia di allarme
    // impostata dall'utente (non più un valore fisso): raggiunge il rosso
    // pieno esattamente alla soglia, in coerenza con lo scatto di "OVERBOOST".
    val needleWarnEnd = alarmThresholdKpa / 100f
    val needleWarnStart = (needleWarnEnd - 0.7f).coerceAtLeast(minKpa / 100f)
    val target = (boostKpa ?: 0f).coerceIn(minKpa, maxKpa)
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 150),
        label = "boostNeedle"
    )
    val textMeasurer = rememberTextMeasurer()
    val majorLabelStyle = TextStyle(
        color = GaugeAmber,
        fontSize = 17.sp,
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold
    )
    val digitalStyle = TextStyle(
        color = GaugeDigitalBlue,
        fontSize = 24.sp,
        fontFamily = CalculatorFontFamily
    )
    val faceCaptionStyle = TextStyle(
        color = GaugeAmber,
        fontSize = 13.sp,
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(colors = listOf(SurfacePanel, BgVoid))),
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

            // Ghiera cromata: anello con gradiente per simulare la lucentezza del metallo.
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        GaugeBezelMid, GaugeBezelHighlight, GaugeBezelShadow,
                        GaugeBezelMid, GaugeBezelHighlight, GaugeBezelShadow,
                        GaugeBezelMid
                    ),
                    center = center
                ),
                radius = outerRadius,
                center = center
            )
            drawCircle(color = GaugeBezelShadow, radius = outerRadius * 0.93f, center = center)

            // Quadrante nero con leggera vignettatura.
            val faceRadius = outerRadius * 0.88f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF16161A), GaugeFaceBlack),
                    center = center - Offset(faceRadius * 0.25f, faceRadius * 0.3f),
                    radius = faceRadius * 1.8f
                ),
                radius = faceRadius,
                center = center
            )

            val tickOuterRadius = faceRadius * 0.93f
            val majorTickInnerRadius = faceRadius * 0.74f
            val minorTickInnerRadius = faceRadius * 0.83f
            val labelRadius = faceRadius * 0.60f

            val majorSet = MAJOR_BAR_VALUES.map { Math.round(it * 100) }.toSet()
            val minTenth = Math.round(minKpa / 100f / MINOR_STEP_BAR)
            val maxTenth = Math.round(maxKpa / 100f / MINOR_STEP_BAR)

            fun angleForBar(barValue: Float): Double {
                val f = ((barValue * 100f - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)
                return Math.toRadians((START_ANGLE + SWEEP_ANGLE * f).toDouble())
            }

            // Tacche minori (senza numero)
            for (t in minTenth..maxTenth) {
                val barValue = t * MINOR_STEP_BAR
                if (Math.round(barValue * 100) in majorSet) continue
                val angle = angleForBar(barValue)
                val from = Offset(
                    (center.x + minorTickInnerRadius * cos(angle)).toFloat(),
                    (center.y + minorTickInnerRadius * sin(angle)).toFloat()
                )
                val to = Offset(
                    (center.x + tickOuterRadius * cos(angle)).toFloat(),
                    (center.y + tickOuterRadius * sin(angle)).toFloat()
                )
                drawLine(GaugeAmberDim, from, to, strokeWidth = 3f, cap = StrokeCap.Round)
            }

            // Tacche maggiori + numeri
            for (barValue in MAJOR_BAR_VALUES) {
                val angle = angleForBar(barValue)
                val from = Offset(
                    (center.x + majorTickInnerRadius * cos(angle)).toFloat(),
                    (center.y + majorTickInnerRadius * sin(angle)).toFloat()
                )
                val to = Offset(
                    (center.x + tickOuterRadius * cos(angle)).toFloat(),
                    (center.y + tickOuterRadius * sin(angle)).toFloat()
                )
                drawLine(GaugeAmber, from, to, strokeWidth = 6f, cap = StrokeCap.Round)

                val label = if (barValue == barValue.toInt().toFloat()) {
                    "${barValue.toInt()}.0"
                } else {
                    "%.1f".format(barValue)
                }
                val layout = textMeasurer.measure(label, majorLabelStyle)
                val point = Offset(
                    (center.x + labelRadius * cos(angle)).toFloat(),
                    (center.y + labelRadius * sin(angle)).toFloat()
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(point.x - layout.size.width / 2f, point.y - layout.size.height / 2f)
                )
            }

            // Etichette fisse del quadrante, impilate in alto per lasciare libero
            // l'angolo in basso a destra per il display digitale.
            val barLabel = textMeasurer.measure("BAR", faceCaptionStyle)
            val barLabelTop = center.y - faceRadius * 0.32f - barLabel.size.height / 2f
            drawText(
                textLayoutResult = barLabel,
                topLeft = Offset(center.x - barLabel.size.width / 2f, barLabelTop)
            )
            val turboLabel = textMeasurer.measure("TURBO", faceCaptionStyle)
            drawText(
                textLayoutResult = turboLabel,
                topLeft = Offset(
                    center.x - turboLabel.size.width / 2f,
                    barLabelTop + barLabel.size.height + 2f
                )
            )

            // Ago rosso
            val needleAngle = angleForBar(animated / 100f)
            val needleLength = faceRadius * 0.80f
            val needleEnd = Offset(
                (center.x + needleLength * cos(needleAngle)).toFloat(),
                (center.y + needleLength * sin(needleAngle)).toFloat()
            )
            val needleTailAngle = needleAngle + Math.PI
            val needleTail = Offset(
                (center.x + faceRadius * 0.12f * cos(needleTailAngle)).toFloat(),
                (center.y + faceRadius * 0.12f * sin(needleTailAngle)).toFloat()
            )
            val needleColor = needleColorForBar(animated / 100f, needleWarnStart, needleWarnEnd)
            drawLine(
                color = needleColor,
                start = needleTail,
                end = needleEnd,
                strokeWidth = faceRadius * 0.035f,
                cap = StrokeCap.Round
            )
            drawCircle(color = Color(0xFF1A1A1E), radius = faceRadius * 0.09f, center = center)
            drawCircle(color = needleColor, radius = faceRadius * 0.045f, center = center)

            // Display digitale LED blu con il valore esatto, in basso a destra
            // (dove nei manometri di riferimento sta il display sotto la tacca alta).
            // Punto invece di virgola: convenzione universale sui display a 7 segmenti.
            val digitalText = if (boostKpa != null) {
                String.format(java.util.Locale.US, "%.2f", boostKpa / 100f)
            } else {
                "--.--"
            }
            val digitalLayout = textMeasurer.measure(digitalText, digitalStyle)
            val digitalBoxCenter = Offset(
                center.x + faceRadius * 0.20f,
                center.y + faceRadius * 0.58f
            )
            val boxWidth = digitalLayout.size.width + 28f
            val boxHeight = digitalLayout.size.height + 12f
            drawRoundRect(
                color = Color(0xFF000000),
                topLeft = Offset(digitalBoxCenter.x - boxWidth / 2f, digitalBoxCenter.y - boxHeight / 2f),
                size = Size(boxWidth, boxHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = GaugeAmberDim,
                topLeft = Offset(digitalBoxCenter.x - boxWidth / 2f, digitalBoxCenter.y - boxHeight / 2f),
                size = Size(boxWidth, boxHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                style = Stroke(width = 2f)
            )
            drawText(
                textLayoutResult = digitalLayout,
                topLeft = Offset(
                    digitalBoxCenter.x - digitalLayout.size.width / 2f,
                    digitalBoxCenter.y - digitalLayout.size.height / 2f
                )
            )
        }

        // Stato connessione / allarme, sotto il quadrante
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 20.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = when {
                    alarmActive -> "OVERBOOST"
                    connected -> "CONNESSO"
                    else -> "IN ATTESA ESP32"
                },
                color = when {
                    alarmActive -> GaugeNeedleRed
                    connected -> GaugeDigitalBlue
                    else -> GaugeAmberDim
                },
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

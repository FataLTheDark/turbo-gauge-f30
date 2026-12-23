package com.turbogauge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.R
import com.turbogauge.app.data.PressureUnit
import com.turbogauge.app.data.kpaToBar
import com.turbogauge.app.ui.theme.BgVoid
import com.turbogauge.app.ui.theme.GaugeAmber
import com.turbogauge.app.ui.theme.GaugeAmberDim
import com.turbogauge.app.ui.theme.GaugeBezelHighlight
import com.turbogauge.app.ui.theme.GaugeBezelMid
import com.turbogauge.app.ui.theme.GaugeBezelShadow
import com.turbogauge.app.ui.theme.GaugeFaceBlack
import com.turbogauge.app.ui.theme.SurfacePanel
import com.turbogauge.app.ui.theme.needleColorForBar
import kotlin.math.roundToInt

/**
 * Scala del quadrante nell'unità scelta: valori con tacca lunga + numero
 * (come sui manometri meccanici da tuning) e passo delle tacche corte.
 */
private class DialScale(val majors: List<Float>, val minorStep: Float, val labels: List<String>)

private fun dialScale(unit: PressureUnit, maxKpa: Float): DialScale {
    val max = unit.fromKpa(maxKpa) + 1e-3f
    return when (unit) {
        PressureUnit.BAR -> {
            val majors = listOf(0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f).filter { it <= max }
            DialScale(majors, 0.1f, majors.map { "%.1f".format(it) })
        }
        PressureUnit.PSI -> {
            val majors = (0..60 step 5).map { it.toFloat() }.filter { it <= max }
            DialScale(majors, 1f, majors.map { it.toInt().toString() })
        }
    }
}

private val FaceHighlight = Color(0xFF16161A)
private val NeedleHub = Color(0xFF1A1A1E)
private val BezelColors = listOf(
    GaugeBezelMid, GaugeBezelHighlight, GaugeBezelShadow,
    GaugeBezelMid, GaugeBezelHighlight, GaugeBezelShadow,
    GaugeBezelMid
)
private val BackgroundBrush = Brush.radialGradient(colors = listOf(SurfacePanel, BgVoid))

private val majorLabelStyle = TextStyle(
    color = GaugeAmber,
    fontSize = 17.sp,
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold
)
private val faceCaptionStyle = TextStyle(
    color = GaugeAmber,
    fontSize = 13.sp,
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Bold,
    letterSpacing = 1.sp
)

/**
 * Quadrante boost in stile manometro meccanico analogico: ghiera cromata,
 * quadrante nero, tacche/numeri ambra, ago colorato, logo M — ispirato ai
 * boost gauge da tuning (Defi/Prosport/RS-style).
 */
@Composable
fun GaugeScreenMechanical(
    boostKpa: Float?,
    connected: Boolean,
    alarmThresholdKpa: Float,
    minKpa: Float,
    maxKpa: Float
) {
    // L'ago sfuma verso il rosso avvicinandosi alla soglia di allarme
    // impostata dall'utente: rosso pieno esattamente alla soglia.
    val needleWarnEnd = alarmThresholdKpa.kpaToBar()
    val needleWarnStart = (needleWarnEnd - 0.7f).coerceAtLeast(minKpa.kpaToBar())
    val animated = rememberAnimatedBoost(boostKpa, minKpa, maxKpa)
    val textMeasurer = rememberTextMeasurer()
    val mLogo = ImageBitmap.imageResource(id = R.drawable.bmw_m_logo)
    val unit = LocalUnits.current.pressure
    // La scala cambia solo se cambia l'unità: calcolata una volta sola.
    val scale = remember(unit, maxKpa) { dialScale(unit, maxKpa) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundBrush),
        contentAlignment = Alignment.Center
    ) {
        Spacer(
            modifier = Modifier
                .aspectRatio(1f)
                .fillMaxSize()
                .padding(28.dp)
                .drawWithCache {
                    // Quadrante statico (ghiera, tacche, numeri, logo) calcolato una
                    // volta per dimensione; a ogni fotogramma si ridisegna solo l'ago.
                    val outerRadius = size.minDimension / 2
                    val center = Offset(size.width / 2, size.height / 2)
                    val faceRadius = outerRadius * 0.88f

                    fun angleForKpa(kpa: Float): Double = Math.toRadians(
                        (GAUGE_START_ANGLE + GAUGE_SWEEP_ANGLE * gaugeFraction(kpa, minKpa, maxKpa)).toDouble()
                    )

                    val bezelBrush = Brush.sweepGradient(BezelColors, center = center)
                    val faceBrush = Brush.radialGradient(
                        colors = listOf(FaceHighlight, GaugeFaceBlack),
                        center = center - Offset(faceRadius * 0.25f, faceRadius * 0.3f),
                        radius = faceRadius * 1.8f
                    )

                    val tickOuterRadius = faceRadius * 0.93f
                    val majorTickInnerRadius = faceRadius * 0.74f
                    val minorTickInnerRadius = faceRadius * 0.83f
                    val labelRadius = faceRadius * 0.60f

                    // Tacche nell'unità scelta, posizionate convertendo in kPa.
                    val majorHundredths = scale.majors.map { Math.round(it * 100) }.toSet()
                    val minStep = Math.ceil((unit.fromKpa(minKpa) / scale.minorStep).toDouble() - 1e-3).toInt()
                    val maxStep = Math.floor((unit.fromKpa(maxKpa) / scale.minorStep).toDouble() + 1e-3).toInt()
                    val minorTicks = (minStep..maxStep)
                        .map { it * scale.minorStep }
                        .filter { Math.round(it * 100) !in majorHundredths }
                        .map { value ->
                            val angle = angleForKpa(unit.toKpa(value))
                            polar(center, minorTickInnerRadius, angle) to polar(center, tickOuterRadius, angle)
                        }
                    val majorTicks = scale.majors.map { value ->
                        val angle = angleForKpa(unit.toKpa(value))
                        polar(center, majorTickInnerRadius, angle) to polar(center, tickOuterRadius, angle)
                    }
                    val labels = scale.majors.zip(scale.labels) { value, text ->
                        val layout = textMeasurer.measure(text, majorLabelStyle)
                        val point = polar(center, labelRadius, angleForKpa(unit.toKpa(value)))
                        layout to Offset(point.x - layout.size.width / 2f, point.y - layout.size.height / 2f)
                    }

                    // Etichette fisse impilate in alto, per lasciare libera la parte bassa.
                    val barLabel = textMeasurer.measure(unit.label.uppercase(), faceCaptionStyle)
                    val barLabelTopLeft = Offset(
                        center.x - barLabel.size.width / 2f,
                        center.y - faceRadius * 0.32f - barLabel.size.height / 2f
                    )
                    val turboLabel = textMeasurer.measure("TURBO", faceCaptionStyle)
                    val turboLabelTopLeft = Offset(
                        center.x - turboLabel.size.width / 2f,
                        barLabelTopLeft.y + barLabel.size.height + 2f
                    )

                    // Logo M nello spazio vuoto in basso, sotto il perno dell'ago.
                    val logoWidth = faceRadius * 0.42f
                    val logoHeight = logoWidth * (mLogo.height.toFloat() / mLogo.width.toFloat())
                    val logoOffset = IntOffset(
                        (center.x - logoWidth / 2f).roundToInt(),
                        (center.y + faceRadius * 0.50f).roundToInt()
                    )
                    val logoSize = IntSize(logoWidth.roundToInt(), logoHeight.roundToInt())

                    val needleLength = faceRadius * 0.80f
                    val needleTailLength = faceRadius * 0.12f

                    onDrawBehind {
                        drawCircle(brush = bezelBrush, radius = outerRadius, center = center)
                        drawCircle(color = GaugeBezelShadow, radius = outerRadius * 0.93f, center = center)
                        drawCircle(brush = faceBrush, radius = faceRadius, center = center)

                        for ((from, to) in minorTicks) drawLine(GaugeAmberDim, from, to, 3f, StrokeCap.Round)
                        for ((from, to) in majorTicks) drawLine(GaugeAmber, from, to, 6f, StrokeCap.Round)
                        for ((layout, topLeft) in labels) drawText(layout, topLeft = topLeft)
                        drawText(barLabel, topLeft = barLabelTopLeft)
                        drawText(turboLabel, topLeft = turboLabelTopLeft)

                        // Ago
                        val needleBar = animated.value.kpaToBar()
                        val needleAngle = angleForKpa(animated.value)
                        val needleColor = needleColorForBar(needleBar, needleWarnStart, needleWarnEnd)
                        drawLine(
                            color = needleColor,
                            start = polar(center, needleTailLength, needleAngle + Math.PI),
                            end = polar(center, needleLength, needleAngle),
                            strokeWidth = faceRadius * 0.035f,
                            cap = StrokeCap.Round
                        )
                        drawCircle(color = NeedleHub, radius = faceRadius * 0.09f, center = center)
                        drawCircle(color = needleColor, radius = faceRadius * 0.045f, center = center)

                        drawImage(image = mLogo, dstOffset = logoOffset, dstSize = logoSize)
                    }
                }
        )

        // Stato connessione sotto il quadrante: visibile solo quando NON
        // connesso (l'allarme è già segnalato dal colore dell'ago).
        if (!connected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 20.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Text(
                    text = "DISCONNESSO",
                    color = GaugeAmberDim,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

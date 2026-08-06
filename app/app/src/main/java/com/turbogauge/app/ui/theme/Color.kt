package com.turbogauge.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palette "cockpit M": sfondo cruscotto quasi nero + terna cromatica
 * ispirata alle strisce M (blu / viola / rosso), usata non solo come
 * accento decorativo ma per colorare funzionalmente l'arco del boost
 * (basso -> blu, medio -> viola, alto/overboost -> rosso).
 */
val BgVoid = Color(0xFF0A0C10)
val SurfacePanel = Color(0xFF15181F)
val SurfaceRaised = Color(0xFF1C2029)
val TrackDim = Color(0xFF272C36)

val MBlue = Color(0xFF1E5FDE)
val MViolet = Color(0xFF6E2CC7)
val MRed = Color(0xFFE8112D)

val TextPrimary = Color(0xFFF2F4F7)
val TextMuted = Color(0xFF7C8698)

/** Interpola blu -> viola -> rosso su t in [0,1], usato per l'arco segmentato. */
fun mStripeColorAt(t: Float): Color {
    val clamped = t.coerceIn(0f, 1f)
    return if (clamped <= 0.5f) {
        androidx.compose.ui.graphics.lerp(MBlue, MViolet, clamped / 0.5f)
    } else {
        androidx.compose.ui.graphics.lerp(MViolet, MRed, (clamped - 0.5f) / 0.5f)
    }
}

/**
 * Palette "manometro meccanico": quadrante nero, ghiera cromata, tacche e
 * numeri ambra/arancio, ago rosso, display digitale LED blu — ispirata ai
 * boost gauge analogici da tuning (Defi/Prosport/RS-style).
 */
val GaugeFaceBlack = Color(0xFF07070A)
val GaugeBezelHighlight = Color(0xFFF1F1F3)
val GaugeBezelMid = Color(0xFFAEB0B8)
val GaugeBezelShadow = Color(0xFF3E4046)
val GaugeAmber = Color(0xFFFF6A16)
val GaugeAmberDim = Color(0xFF8A3D10)
val GaugeNeedleRed = Color(0xFFFF3319)
val GaugeNeedleFuchsia = Color(0xFFFF2FD1)
val GaugeDigitalBlue = Color(0xFF3DD6FF)

/**
 * Colore dell'ago: fucsia in condizioni normali, transizione graduale al
 * rosso man mano che il boost si avvicina/supera warnEnd (in pratica la
 * soglia di allarme impostata dall'utente, vedi GaugeScreen).
 */
fun needleColorForBar(barValue: Float, warnStart: Float = 1.0f, warnEnd: Float = 1.7f): Color {
    val t = ((barValue - warnStart) / (warnEnd - warnStart)).coerceIn(0f, 1f)
    return androidx.compose.ui.graphics.lerp(GaugeNeedleFuchsia, GaugeNeedleRed, t)
}

/**
 * Palette "digital neon": quadrante nero, anello LED a gradiente
 * blu -> viola -> magenta -> arancio (basso -> alto boost), numero
 * centrale con glow — ispirata ai boost gauge digitali stile P3/AEM.
 */
val NeonBg = Color(0xFF08080C)
val NeonBlue = Color(0xFF3B6BFF)
val NeonPurple = Color(0xFF8A3BFF)
val NeonMagenta = Color(0xFFE0299B)
val NeonOrange = Color(0xFFFF9142)
val NeonGreen = Color(0xFF34D399)
val NeonTitle = Color(0xFF9AA8FF)
val NeonUnit = Color(0xFFE7E9F0)
val NeonTrackDim = Color(0xFF2A2A32)

private val neonStops = listOf(
    0f to NeonBlue,
    0.35f to NeonPurple,
    0.65f to NeonMagenta,
    1f to NeonOrange
)

/** Interpola blu -> viola -> magenta -> arancio su t in [0,1], per l'anello LED. */
fun neonColorAt(t: Float): Color {
    val clamped = t.coerceIn(0f, 1f)
    for (i in 0 until neonStops.size - 1) {
        val (t0, c0) = neonStops[i]
        val (t1, c1) = neonStops[i + 1]
        if (clamped <= t1) {
            val local = ((clamped - t0) / (t1 - t0)).coerceIn(0f, 1f)
            return androidx.compose.ui.graphics.lerp(c0, c1, local)
        }
    }
    return neonStops.last().second
}

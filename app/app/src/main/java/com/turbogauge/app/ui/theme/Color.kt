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

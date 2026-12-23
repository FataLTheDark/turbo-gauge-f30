package com.turbogauge.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin

/** Arco comune a tutti i quadranti: parte in basso a sinistra, 270° in senso orario. */
const val GAUGE_START_ANGLE = 135f
const val GAUGE_SWEEP_ANGLE = 270f

/** Punto a distanza [radius] da [center] lungo l'angolo [angleRad]. */
fun polar(center: Offset, radius: Float, angleRad: Double) = Offset(
    (center.x + radius * cos(angleRad)).toFloat(),
    (center.y + radius * sin(angleRad)).toFloat()
)

/** Posizione 0..1 di [kpa] sulla scala [minKpa, maxKpa]. */
fun gaugeFraction(kpa: Float, minKpa: Float, maxKpa: Float): Float =
    ((kpa - minKpa) / (maxKpa - minKpa)).coerceIn(0f, 1f)

/**
 * Valore boost animato. Ritorna lo [State] (non il valore) così chi disegna
 * può leggerlo solo nella fase di draw, senza ricomporre ad ogni fotogramma.
 */
@Composable
fun rememberAnimatedBoost(boostKpa: Float?, minKpa: Float, maxKpa: Float): State<Float> =
    animateFloatAsState(
        targetValue = (boostKpa ?: 0f).coerceIn(minKpa, maxKpa),
        animationSpec = tween(durationMillis = 150),
        label = "boostNeedle"
    )

package com.turbogauge.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val TurboGaugeColorScheme = darkColorScheme(
    primary = MBlue,
    secondary = MViolet,
    tertiary = MRed,
    error = MRed,
    background = BgVoid,
    surface = SurfacePanel,
    surfaceVariant = SurfaceRaised,
    onPrimary = TextPrimary,
    onSecondary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextMuted,
)

/**
 * Tema "cockpit M": sempre scuro (un cruscotto d'auto non passa a un
 * tema chiaro col sistema), per coerenza tra quadrante e schermate UI.
 */
@Composable
fun TurboGaugeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TurboGaugeColorScheme,
        typography = MaterialTheme.typography,
        content = content
    )
}

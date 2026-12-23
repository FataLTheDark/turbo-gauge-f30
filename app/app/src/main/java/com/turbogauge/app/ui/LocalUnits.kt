package com.turbogauge.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.turbogauge.app.data.Units

/** Unità scelte in Impostazioni, disponibili a tutte le schermate senza passarle a mano. */
val LocalUnits = staticCompositionLocalOf { Units() }

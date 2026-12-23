package com.turbogauge.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turbogauge.app.data.BmwScanKind
import com.turbogauge.app.data.BmwScanState
import com.turbogauge.app.ui.theme.MBlue
import com.turbogauge.app.ui.theme.TextMuted
import com.turbogauge.app.ui.theme.TextPrimary

/**
 * Sezione "Scanner BMW" in Impostazioni: avvia/ferma la lettura dei codici
 * dalla centralina motore e mostra quelli che rispondono, da condividere.
 */
@Composable
fun BmwScannerSection(
    state: BmwScanState,
    onStart: (BmwScanKind) -> Unit,
    onStop: () -> Unit,
    onShare: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(
            text = "Legge dalla centralina motore (solo lettura, non modifica niente) quali valori BMW fornisce. " +
                "Fallo a motore acceso, al minimo; poi rifallo mentre qualcuno tiene il motore a ~2500 giri da fermo. " +
                "Al termine premi \"Condividi\" e mandami il testo.",
            color = TextMuted,
            fontSize = 12.sp
        )
        if (state.running) {
            val progress = if (state.total > 0) state.done.toFloat() / state.total else 0f
            Text(
                text = "${state.kind?.label}: ${state.done}/${state.total} · trovati ${state.results.size}",
                color = TextPrimary,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 10.dp)
            )
            LinearProgressIndicator(
                progress = { progress },
                color = MBlue,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
            ScanButton("Ferma", onStop)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScanButton("${BmwScanKind.KNOWN.label} (~1 min)") { onStart(BmwScanKind.KNOWN) }
                ScanButton("Completa (~10 min)") { onStart(BmwScanKind.FULL) }
            }
        }
        state.message?.let {
            Text(it, color = TextPrimary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
        if (state.results.isNotEmpty()) {
            if (!state.running) ScanButton("Condividi risultati", onShare)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .background(TextMuted.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                // Gli ultimi trovati in alto; l'elenco completo è nel testo condiviso.
                state.results.takeLast(MAX_SHOWN).reversed().forEach { r ->
                    Text(
                        text = "22 ${r.didText}: ${r.hex}" + (r.firstWord?.let { "  ($it)" } ?: ""),
                        color = TextPrimary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1
                    )
                }
                if (state.results.size > MAX_SHOWN) {
                    Text("… altri ${state.results.size - MAX_SHOWN} nel testo condiviso", color = TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

private const val MAX_SHOWN = 40

@Composable
private fun ScanButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = MBlue, contentColor = TextPrimary),
        modifier = Modifier.padding(top = 10.dp)
    ) {
        Text(text)
    }
}

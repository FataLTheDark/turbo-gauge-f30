package com.turbogauge.app.data

/** Come mostrare un PID OBD-II modalità 01: nome, unità e formula sui byte dati (A, B, ...). */
class ObdPidInfo(val name: String, val unit: String, val decimals: Int = 0, val decode: (IntArray) -> Float?)

private fun a(d: IntArray) = d.getOrNull(0)
private fun ab(d: IntArray) = if (d.size >= 2) (d[0] shl 8) or d[1] else null

/**
 * Formule SAE J1979 dei PID standard utili su un diesel. "Tutti i dati"
 * mostra solo questi: i PID non in tabella (contatori, doppioni, valori
 * grezzi senza formula) non vengono né letti né mostrati.
 */
object ObdPids {

    private val table: Map<Int, ObdPidInfo> = mapOf(
        0x04 to ObdPidInfo("Carico motore", "%") { d -> a(d)?.let { it * 100f / 255f } },
        0x05 to ObdPidInfo("Temperatura acqua", "°C") { d -> a(d)?.let { it - 40f } },
        0x0B to ObdPidInfo("Pressione collettore", "kPa") { d -> a(d)?.toFloat() },
        0x0C to ObdPidInfo("Giri motore", "giri") { d -> ab(d)?.let { it / 4f } },
        0x0D to ObdPidInfo("Velocità", "km/h") { d -> a(d)?.toFloat() },
        0x0F to ObdPidInfo("Temperatura aria aspirata", "°C") { d -> a(d)?.let { it - 40f } },
        0x10 to ObdPidInfo("Flusso aria (MAF)", "g/s", 1) { d -> ab(d)?.let { it / 100f } },
        0x23 to ObdPidInfo("Pressione rail", "bar") { d -> ab(d)?.let { it * 10f / 100f } },
        0x2C to ObdPidInfo("EGR comandato", "%") { d -> a(d)?.let { it * 100f / 255f } },
        0x2D to ObdPidInfo("Errore EGR", "%") { d -> a(d)?.let { (it - 128) * 100f / 128f } },
        0x2F to ObdPidInfo("Livello carburante", "%") { d -> a(d)?.let { it * 100f / 255f } },
        0x33 to ObdPidInfo("Pressione barometrica", "kPa") { d -> a(d)?.toFloat() },
        0x42 to ObdPidInfo("Tensione batteria", "V", 2) { d -> ab(d)?.let { it / 1000f } },
        0x46 to ObdPidInfo("Temperatura aria esterna", "°C") { d -> a(d)?.let { it - 40f } },
        0x49 to ObdPidInfo("Pedale acceleratore", "%") { d -> a(d)?.let { it * 100f / 255f } },
        0x5C to ObdPidInfo("Temperatura olio", "°C") { d -> a(d)?.let { it - 40f } },
        0x5E to ObdPidInfo("Consumo carburante", "L/h", 1) { d -> ab(d)?.let { it / 20f } },
        0x61 to ObdPidInfo("Coppia richiesta", "%") { d -> a(d)?.let { it - 125f } },
        0x62 to ObdPidInfo("Coppia effettiva", "%") { d -> a(d)?.let { it - 125f } },
        // 01 87: byte A = sensori presenti, B-C = sensore A in 1/32 kPa.
        0x87 to ObdPidInfo("Pressione collettore", "kPa", 1) { d ->
            if (d.size >= 3 && (d[0] and 0x01) != 0) ((d[1] shl 8) or d[2]) / 32f else null
        }
    )

    /**
     * PID da mostrare in "Tutti i dati", tra quelli che la centralina
     * supporta: solo quelli in tabella, e la pressione collettore una volta
     * sola (la versione estesa 01 87 se c'è, altrimenti 01 0B).
     */
    fun displayable(supported: Set<Int>): List<Int> =
        supported
            .filter { it in table }
            .filterNot { it == 0x0B && 0x87 in supported }
            .sorted()

    fun info(pid: Int): ObdPidInfo? = table[pid]

    /** Testo da mostrare per un PID: valore decodificato con unità, o byte grezzi se la formula non è nota. */
    fun format(pid: Int, data: IntArray): String {
        val info = table[pid]
        val value = info?.decode?.invoke(data)
        return if (info != null && value != null) {
            "%.${info.decimals}f".format(value) + if (info.unit.isNotEmpty()) " ${info.unit}" else ""
        } else {
            data.joinToString(" ") { "%02X".format(it) }
        }
    }

    fun name(pid: Int): String = table[pid]?.name ?: "PID %02X".format(pid)
}

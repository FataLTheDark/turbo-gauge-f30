package com.turbogauge.app.data

/**
 * Scanner BMW: legge (solo lettura, servizio UDS 22) una serie di codici
 * dalla centralina motore (indirizzo 0x12) e raccoglie quelli che
 * rispondono, per capire quali valori fornisce davvero la DDE dell'N47.
 */

/** Una risposta positiva: codice letto e byte dati che seguono "62 <codice>". */
data class BmwDidResult(val did: Int, val data: IntArray) {
    val didText: String get() = "%04X".format(did)
    val hex: String get() = data.joinToString(" ") { "%02X".format(it) }

    /** Primi due byte come numero senza segno (molti valori BMW sono a 16 bit), per aiutare a riconoscerli. */
    val firstWord: Int? get() = if (data.size >= 2) (data[0] shl 8) or data[1] else null

    override fun equals(other: Any?) = other is BmwDidResult && did == other.did && data.contentEquals(other.data)
    override fun hashCode() = 31 * did + data.contentHashCode()
}

enum class BmwScanKind(val label: String) {
    /** Codici già noti per le BMW (boost, rail, aria, gasolio, olio...): ~1 minuto. */
    KNOWN("Codici noti"),
    /** Tutti i codici da 4000 a 5FFF: ~10 minuti. */
    FULL("Scansione completa 4000-5FFF")
}

data class BmwScanState(
    val running: Boolean = false,
    val kind: BmwScanKind? = null,
    val done: Int = 0,
    val total: Int = 0,
    val results: List<BmwDidResult> = emptyList(),
    /** Codici a cui la centralina non ha risposto per niente (né sì né no). */
    val silent: Int = 0,
    val message: String? = null
)

object BmwDids {
    /**
     * Codici candidati per boost, rail, aria, gasolio, turbo e temperature.
     * Molti vengono dal database OBDb delle BMW (soprattutto benzina): sulla
     * diesel possono mancare o voler dire altro, per questo si verificano.
     */
    val KNOWN: List<Int> = listOf(
        0x4201, 0x4205, 0x4206, 0x4300, 0x4402, 0x4506, 0x4521, 0x4522, 0x4536,
        0x4807, 0x480B, 0x480C, 0x4A2D,
        0x5511, 0x5621, 0x5629, 0x5658, 0x56C1, 0x56C2, 0x56D7, 0x57A1, 0x57AD,
        0x5812, 0x5818, 0x5837, 0x58EF, 0x58F0, 0x598F, 0x59E3
    ) + (0x4000..0x403F) + (0x4100..0x411F) + (0x4200..0x421F) + (0x4300..0x431F) +
        (0x4500..0x453F) + (0x4600..0x461F) + (0x5500..0x551F) + (0x5600..0x56FF) + (0x5700..0x57FF)

    val FULL: List<Int> = (0x4000..0x5FFF).toList()

    fun forKind(kind: BmwScanKind): List<Int> = when (kind) {
        BmwScanKind.KNOWN -> KNOWN.distinct()
        BmwScanKind.FULL -> FULL
    }
}

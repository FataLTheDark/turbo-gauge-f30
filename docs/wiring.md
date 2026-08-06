# Schema di cablaggio — ESP32 + sensore MAP 3-bar

## Alimentazione

```
Linea accesa a chiave (12V, fusibile 1A)
        │
        ▼
  [Buck converter 12V→5V]
        │
        ▼
   ESP32 pin VIN (5V) ── GND comune
```

- Prelevare il +12V da una linea **accesa a chiave** (non permanente), per evitare che l'ESP32 resti alimentato a motore spento e scarichi la batteria.
- Mettere sempre un fusibile da 1A il più vicino possibile al punto di prelievo 12V.
- GND del circuito va a massa comune con il telaio/impianto elettrico dell'auto.

## Segnale sensore MAP (0–5V) → ADC ESP32 (max 3.3V)

Partitore resistivo con R1 = 10kΩ (verso GND) e R2 = 10kΩ (verso segnale) NON basta a scendere a 3.3V da 5V con rapporto 1:1 (dà 2.5V, sottostima il fondo scala). Usare invece:

- **R_top = 10kΩ** (tra segnale sensore e nodo ADC)
- **R_bottom = 20kΩ** (tra nodo ADC e GND)

```
Sensore MAP OUT (0–5V)
        │
       [R_top 10kΩ]
        │
        ├───────────► ESP32 ADC pin (es. GPIO34)
        │
       [R_bottom 20kΩ]
        │
       GND
```

Rapporto partitore = R_bottom / (R_top + R_bottom) = 20k / 30k = 0.667
→ 5V × 0.667 = 3.33V (appena sopra il limite, margine minimo)

**Alternativa più sicura** (consigliata): R_top = 10kΩ, R_bottom = 15kΩ → rapporto 0.6 → 5V × 0.6 = 3.0V, con margine di sicurezza contro overshoot/rumore.

Aggiungere un condensatore ceramico da 100nF tra il pin ADC e GND per filtrare rumore ad alta frequenza (tipico in ambiente motore).

Usare un pin ADC1 dell'ESP32 (es. GPIO32–GPIO39), **non** ADC2, perché ADC2 è condiviso con il WiFi e non è utilizzabile mentre il WiFi è attivo.

## Sensore MAP — alimentazione e massa

```
Sensore MAP:
  Pin 1 → +5V (dal buck converter, stesso ramo alimentazione ESP32)
  Pin 2 → GND (massa comune)
  Pin 3 → segnale OUT → partitore → ADC ESP32
```

Verificare il pinout esatto sul datasheet del sensore acquistato (varia tra fornitori).

## Calibrazione

Il sensore 3-bar tipico ha caratteristica lineare:
- 0.5V → ~10 kPa (quasi vuoto)
- 4.5V → ~300 kPa (fondo scala)

Formula indicativa (da verificare/tarare col sensore reale):
```
kPa = (V_sensore - 0.5) * (300 - 10) / (4.5 - 0.5) + 10
```

Dove `V_sensore` è la tensione ricostruita nel firmware a partire dalla lettura ADC (tenendo conto del partitore):
```
V_sensore = V_adc / rapporto_partitore
```

Il boost relativo mostrato in app sarà:
```
boost_kPa = kPa_assoluti - kPa_atmosferica_riferimento
```

con `kPa_atmosferica_riferimento` calibrabile da app (default 101.3 kPa, regolabile in base ad altitudine/condizioni).

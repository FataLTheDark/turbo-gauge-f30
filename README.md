# Turbo Gauge Digitale — BMW F30 2014

Manometro digitale della pressione turbo: un'app Android nativa,
installata come APK direttamente sulla radio aftermarket, legge il boost
dalla centralina tramite un dongle OBD-II **ELM327 Bluetooth**.

## Struttura

```
app/    Progetto Android Studio (Kotlin + Jetpack Compose)
docs/   Licenze di terze parti
Stile/  Riferimenti grafici
```

## Come funziona

- L'app si collega al dongle ELM327 via Bluetooth Classico (SPP), rileva
  quali PID supporta la centralina e legge boost e giri a ogni ciclo (fino
  a ~20 Hz, in base al dongle), temperature acqua/olio ogni secondo.
- Pressione: PID `01 87` (due byte, nessun limite pratico) se la centralina
  lo supporta, altrimenti `01 0B` (un byte: massimo 255 kPa assoluti, circa
  1,54 bar di boost). Impostazioni mostra quale è in uso.
- Boost mostrato = pressione assoluta − baseline atmosferica. La baseline
  si legge in automatico dal barometro della centralina (PID `01 33`), con
  un valore manuale di riserva.
- Oltre la soglia di allarme (default 1,4 bar) lo schermo lampeggia.

## Preset

Barra in alto nella schermata principale:

- **Turbo**: un solo manometro boost analogico, con AVG e PEAK in alto.
- **Turbo + temperature**: boost più manometri acqua e olio. La
  temperatura olio (PID `01 5C`) non è fornita da tutte le centraline.
- **Log giri / boost**: per ogni fascia di 500 giri (1000–5000) l'ultimo
  boost letto e il picco, in grafico e tabella. Registra anche mentre è
  aperto un altro preset; si azzera col pulsante.

## Uso

1. Accoppia l'ELM327 dalle impostazioni Bluetooth di sistema (PIN di solito
   `1234`).
2. Apri l'app → ⚙ → "Dongle ELM327" → scegli il dispositivo. Il client si
   collega subito e ritenta da solo se la connessione cade.

Impostazioni disponibili: soglia allarme, soglia avviso motore freddo,
baseline, modalità test con slider (per demo
senza auto).

## Build

Apri la cartella `app/` in Android Studio, oppure:

```bash
cd app
./gradlew assembleDebug
```

L'APK esce in `app/app/build/outputs/apk/debug/app-debug.apk`: copialo
sulla radio (chiavetta USB o `adb install`) e installalo.

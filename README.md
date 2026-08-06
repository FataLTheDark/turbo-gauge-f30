# Turbo Gauge Digitale — BMW F30 2014

Misuratore di pressione turbo digitale: ESP32 + sensore MAP → app Android
nativa sulla radio aftermarket, via WiFi/WebSocket.

Vedi il piano completo in `docs/` e nel file di progetto Claude:
`~/.claude/plans/devo-creare-un-progetto-graceful-stroustrup.md`.

## Struttura

```
firmware/   Progetto PlatformIO (ESP32, C++/Arduino)
app/        Progetto Android Studio (Kotlin + Jetpack Compose)
docs/       BOM, schema di cablaggio, protocollo WebSocket
```

## Firmware (`firmware/`)

Richiede [PlatformIO](https://platformio.org/) (estensione VS Code o CLI).

```bash
cd firmware
pio run              # compila
pio run -t upload    # carica su ESP32 (via USB)
pio device monitor    # log seriale
```

Configurazione (SSID/password AP, pin ADC, calibrazione sensore, ...) in
`firmware/include/config.h`. **Cambiare la password WiFi di default prima
dell'uso reale.**

L'ESP32 crea una rete WiFi propria (SoftAP, default `TurboGauge-ESP32`) e
espone un server WebSocket su `ws://192.168.4.1/ws`. Protocollo dati
documentato in `docs/protocol.md`.

## App Android (`app/`)

Apri la cartella `app/` in Android Studio (progetto Gradle standard).
Build/installazione tramite Android Studio o:

```bash
cd app
./gradlew installDebug
```

L'app si connette di default a `192.168.4.1:80/ws` (vedi
`TurboGaugeWebSocketClient`). Per usarla sulla radio: connettere il WiFi
della radio alla rete `TurboGauge-ESP32` prima di aprire l'app (nota: mentre
connessa a questa rete la radio perde l'accesso a internet, vedi `docs/`).

## Hardware

BOM e schema di cablaggio completi in `docs/BOM.md` e `docs/wiring.md`.
Sensore consigliato: MAP 3-bar (0–5V analogico) con partitore resistivo
verso l'ADC dell'ESP32.

## Stato del progetto

Scheletro iniziale (v0.1): firmware con lettura sensore + streaming
WebSocket + allarme configurabile; app con quadrante boost live,
riconnessione automatica, schermata impostazioni base. Da fare: build/test
reali su hardware, tuning UI, installazione in auto. Architettura dati
(`sensors[]` nel JSON) già pronta per aggiungere sensori futuri (temp olio,
AFR, ecc.).

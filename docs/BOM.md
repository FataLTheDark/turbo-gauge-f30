# Bill of Materials — Turbo Boost Gauge Digitale (BMW F30 2014)

## Elettronica

| Componente | Riferimento consigliato | Note |
|---|---|---|
| Microcontrollore | ESP32-WROOM-32 DevKit (38 pin) | WiFi integrato, ADC 12-bit, alimentazione 5V via VIN |
| Sensore pressione | GM/Bosch 3-BAR MAP sensor (0–5V analogico, 0–300 kPa assoluti) | Reperibile online (~10€), range copre boost fino a ~2 bar relativi |
| Regolatore 12V→5V | Convertitore buck automotive-grade (es. basato su LM2596 o mini-360, con filtro per transitori) | Alimenta ESP32 da linea accesa a chiave |
| Resistenze partitore | 1x 10kΩ + 1x 20kΩ (o 10kΩ+10kΩ per rapporto ~0.6, vedi calcolo in wiring.md) | Riporta uscita sensore 0–5V entro i 3.3V max dell'ADC |
| Condensatore filtro | 100nF ceramico, sul segnale ADC | Riduce rumore elettrico sulla lettura |
| Fusibile | 1A, in linea con l'alimentazione 12V | Protezione circuito |
| Contenitore | Scatola stagna piccola (IP54+) | Protezione ESP32 e connessioni nel vano motore/abitacolo |
| Connettori | Morsettiere a vite o connettori automotive (es. Deutsch/JST impermeabili) | Per alimentazione e segnale sensore |
| Cavo | Cavo automotive multipolare, sezione adeguata (0.5mm² per segnale, 0.75mm² per alimentazione) | |

## Pneumatico

| Componente | Note |
|---|---|
| Raccordo a T (vacuum/boost line) | Per derivare la pressione dalla linea del turbo/collettore senza intercettare il sensore MAP originale |
| Tubo silicone/gomma per vacuum | Diametro compatibile col raccordo a T e con la presa del sensore |
| Fascette stringitubo | Per fissaggio tenuta tubo |

## Software / Tooling

- PlatformIO (VS Code extension) per firmware ESP32
- Android Studio per l'app Kotlin

## Note

- Il sensore MAP 3-bar è **assoluto** (misura pressione assoluta, non relativa all'atmosfera): il firmware dovrà sottrarre la pressione atmosferica di riferimento (~101.3 kPa a livello del mare, calibrabile) per mostrare il boost relativo (0 = pressione atmosferica, valori positivi = sovralimentazione).
- Verificare la posizione ottimale per il prelievo pressione: preferibile una presa post-turbina/collettore d'aspirazione già prevista o un raccordo a T su una linea vacuum esistente, evitando di forare componenti originali senza necessità.

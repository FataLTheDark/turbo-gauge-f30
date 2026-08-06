# Protocollo WebSocket ESP32 ↔ App

Connessione: WebSocket su `ws://<ip-esp32>/ws` (porta 80). L'ESP32 opera come
SoftAP con SSID/password definiti in `firmware/include/config.h`
(default `TurboGauge-ESP32` / `boost1234`, IP tipico `192.168.4.1`).

## Server → Client

### Telemetria (periodica, ~20 Hz)
```json
{
  "type": "telemetry",
  "ts": 123456,
  "alarm": false,
  "sensors": [
    { "id": "boost", "type": "pressure", "value": 45.2, "unit": "kPa" }
  ]
}
```
- `sensors` è un array per poter aggiungere in futuro altri sensori (es.
  `{"id":"oil_temp","type":"temperature","value":92.0,"unit":"C"}`) senza
  cambiare il formato del pacchetto.
- `alarm` è true quando l'ultimo valore boost ha superato la soglia configurata.

### Config (inviata alla connessione e dopo ogni `set_config`)
```json
{
  "type": "config",
  "alarm_threshold_kpa": 140.0,
  "baseline_kpa": 101.3
}
```

## Client → Server

### Richiedi config corrente
```json
{ "cmd": "get_config" }
```

### Imposta soglia allarme / baseline calibrazione
```json
{ "cmd": "set_config", "alarm_threshold_kpa": 150.0, "baseline_kpa": 101.3 }
```
Entrambi i campi sono opzionali: si può inviare solo quello che si vuole aggiornare.

## Note per l'app
- `value` per il boost è già relativo (kPa assoluti sensore − `baseline_kpa`), pronto per la UI.
- Per convertire in bar: `bar = kPa / 100`. Per psi: `psi = kPa * 0.145038`.
- Prevedere riconnessione automatica: se il collegamento WiFi/WS cade (fuori
  portata, riavvio ESP32), il client deve ritentare la connessione a
  intervalli (es. ogni 2s) finché non riesce.

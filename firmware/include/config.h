#pragma once

// ===== WiFi SoftAP =====
#define WIFI_AP_SSID       "TurboGauge-ESP32"
#define WIFI_AP_PASSWORD   "boost1234"   // min 8 caratteri, cambiare prima dell'uso reale
#define WIFI_AP_CHANNEL    6
#define WEBSOCKET_PORT     80
#define WEBSOCKET_PATH     "/ws"

// ===== Sensore pressione (MAP 3-bar, 0-5V) =====
#define BOOST_ADC_PIN      34            // ADC1 (non usare ADC2, condiviso col WiFi)
#define ADC_MAX_RAW        4095.0f       // ESP32 ADC 12-bit
#define ADC_VREF           3.3f          // riferimento ADC ESP32

// Rapporto partitore resistivo: R_bottom / (R_top + R_bottom)
// Default: R_top=10k, R_bottom=15k => 0.6
#define VOLTAGE_DIVIDER_RATIO   0.6f

// Caratteristica lineare sensore 3-bar (vedi docs/wiring.md)
#define SENSOR_V_MIN       0.5f
#define SENSOR_V_MAX       4.5f
#define SENSOR_KPA_MIN     10.0f
#define SENSOR_KPA_MAX     300.0f

// Pressione atmosferica di riferimento di default (kPa), calibrabile via app
#define DEFAULT_BASELINE_KPA   101.3f

// ===== Streaming =====
#define SENSOR_READ_INTERVAL_MS   50     // ~20 Hz
#define SENSOR_SMOOTHING_SAMPLES  4       // media mobile per ridurre rumore

// ===== Allarme overboost =====
#define DEFAULT_ALARM_THRESHOLD_KPA   140.0f  // default ~1.4 bar boost relativo

// ===== NVS namespace =====
#define NVS_NAMESPACE      "turbogauge"

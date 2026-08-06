#include <Arduino.h>
#include <WiFi.h>
#include <ESPAsyncWebServer.h>
#include <ArduinoJson.h>

#include "config.h"
#include "settings.h"
#include "sensors.h"

AsyncWebServer server(WEBSOCKET_PORT);
AsyncWebSocket ws(WEBSOCKET_PATH);

static unsigned long lastSensorSend = 0;

// ---- Protocollo JSON ----
// Telemetria (server -> client), inviata periodicamente:
// {"type":"telemetry","ts":<millis>,"sensors":[{"id":"boost","type":"pressure","value":123.4,"unit":"kPa"}],"alarm":false}
//
// Config (server -> client), inviata alla connessione e dopo ogni set_config:
// {"type":"config","alarm_threshold_kpa":140.0,"baseline_kpa":101.3}
//
// Comandi (client -> server):
// {"cmd":"get_config"}
// {"cmd":"set_config","alarm_threshold_kpa":140.0,"baseline_kpa":101.3}

void sendConfig(AsyncWebSocketClient* client) {
    Settings s = settingsGet();
    JsonDocument doc;
    doc["type"] = "config";
    doc["alarm_threshold_kpa"] = s.alarmThresholdKpa;
    doc["baseline_kpa"] = s.baselineKpa;
    String out;
    serializeJson(doc, out);
    if (client) {
        client->text(out);
    } else {
        ws.textAll(out);
    }
}

void broadcastTelemetry() {
    float boostKpa = readBoostKpa();
    Settings s = settingsGet();
    bool alarm = boostKpa >= s.alarmThresholdKpa;

    JsonDocument doc;
    doc["type"] = "telemetry";
    doc["ts"] = millis();
    doc["alarm"] = alarm;

    JsonArray sensors = doc["sensors"].to<JsonArray>();
    JsonObject boost = sensors.add<JsonObject>();
    boost["id"] = "boost";
    boost["type"] = "pressure";
    boost["value"] = boostKpa;
    boost["unit"] = "kPa";

    String out;
    serializeJson(doc, out);
    ws.textAll(out);
}

void handleCommand(AsyncWebSocketClient* client, const String& msg) {
    JsonDocument doc;
    DeserializationError err = deserializeJson(doc, msg);
    if (err) return;

    const char* cmd = doc["cmd"] | "";

    if (strcmp(cmd, "get_config") == 0) {
        sendConfig(client);
    } else if (strcmp(cmd, "set_config") == 0) {
        if (doc["alarm_threshold_kpa"].is<float>()) {
            settingsSetAlarmThreshold(doc["alarm_threshold_kpa"].as<float>());
        }
        if (doc["baseline_kpa"].is<float>()) {
            settingsSetBaseline(doc["baseline_kpa"].as<float>());
        }
        sendConfig(nullptr); // notifica tutti i client connessi
    }
}

void onWsEvent(AsyncWebSocket* server, AsyncWebSocketClient* client,
               AwsEventType type, void* arg, uint8_t* data, size_t len) {
    if (type == WS_EVT_CONNECT) {
        Serial.printf("Client WS connesso: #%u\n", client->id());
        sendConfig(client);
    } else if (type == WS_EVT_DISCONNECT) {
        Serial.printf("Client WS disconnesso: #%u\n", client->id());
    } else if (type == WS_EVT_DATA) {
        AwsFrameInfo* info = (AwsFrameInfo*)arg;
        if (info->final && info->index == 0 && info->len == len && info->opcode == WS_TEXT) {
            String msg;
            msg.reserve(len);
            for (size_t i = 0; i < len; i++) msg += (char)data[i];
            handleCommand(client, msg);
        }
    }
}

void setup() {
    Serial.begin(115200);
    delay(200);

    settingsInit();
    sensorsInit();

    WiFi.mode(WIFI_AP);
    WiFi.softAP(WIFI_AP_SSID, WIFI_AP_PASSWORD, WIFI_AP_CHANNEL);
    Serial.print("SoftAP avviato. IP: ");
    Serial.println(WiFi.softAPIP());

    ws.onEvent(onWsEvent);
    server.addHandler(&ws);
    server.begin();

    Serial.println("Server WebSocket avviato su /ws");
}

void loop() {
    ws.cleanupClients();

    unsigned long now = millis();
    if (now - lastSensorSend >= SENSOR_READ_INTERVAL_MS) {
        lastSensorSend = now;
        broadcastTelemetry();
    }
}

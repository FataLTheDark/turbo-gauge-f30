#include "sensors.h"
#include "config.h"
#include "settings.h"
#include <Arduino.h>

static float smoothingBuffer[SENSOR_SMOOTHING_SAMPLES];
static int smoothingIndex = 0;
static bool bufferFilled = false;

void sensorsInit() {
    analogReadResolution(12);
    analogSetPinAttenuation(BOOST_ADC_PIN, ADC_11db); // range fino a ~3.3V
    for (int i = 0; i < SENSOR_SMOOTHING_SAMPLES; i++) {
        smoothingBuffer[i] = 0;
    }
}

static float rawToVoltageAtSensor(int raw) {
    float vAdc = (raw / ADC_MAX_RAW) * ADC_VREF;
    float vSensor = vAdc / VOLTAGE_DIVIDER_RATIO;
    return vSensor;
}

static float voltageToKpa(float v) {
    if (v < SENSOR_V_MIN) v = SENSOR_V_MIN;
    if (v > SENSOR_V_MAX) v = SENSOR_V_MAX;
    float kpa = (v - SENSOR_V_MIN) * (SENSOR_KPA_MAX - SENSOR_KPA_MIN) /
                (SENSOR_V_MAX - SENSOR_V_MIN) + SENSOR_KPA_MIN;
    return kpa;
}

float readAbsolutePressureKpa() {
    int raw = analogRead(BOOST_ADC_PIN);

    smoothingBuffer[smoothingIndex] = raw;
    smoothingIndex = (smoothingIndex + 1) % SENSOR_SMOOTHING_SAMPLES;
    if (smoothingIndex == 0) bufferFilled = true;

    int count = bufferFilled ? SENSOR_SMOOTHING_SAMPLES : smoothingIndex;
    if (count == 0) count = 1;

    float sum = 0;
    for (int i = 0; i < count; i++) sum += smoothingBuffer[i];
    float avgRaw = sum / count;

    float vSensor = rawToVoltageAtSensor((int)avgRaw);
    return voltageToKpa(vSensor);
}

float readBoostKpa() {
    Settings s = settingsGet();
    return readAbsolutePressureKpa() - s.baselineKpa;
}

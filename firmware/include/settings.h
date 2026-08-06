#pragma once

// Impostazioni persistenti (NVS) modificabili da app: soglia allarme e
// baseline atmosferica per calcolo boost relativo. Pensato per essere
// esteso in futuro con impostazioni per sensori aggiuntivi.
struct Settings {
    float alarmThresholdKpa;
    float baselineKpa;
};

void settingsInit();
Settings settingsGet();
void settingsSetAlarmThreshold(float kpa);
void settingsSetBaseline(float kpa);

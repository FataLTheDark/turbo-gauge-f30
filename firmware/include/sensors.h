#pragma once

// Layer sensori: pensato per essere esteso con altri sensori in futuro
// (temp olio, AFR, ...) mantenendo la stessa interfaccia id/type/value/unit
// usata nel pacchetto JSON di telemetria.

struct SensorReading {
    const char* id;     // es. "boost"
    const char* type;   // es. "pressure"
    float value;        // valore già convertito nell'unita' indicata
    const char* unit;   // es. "kPa"
};

void sensorsInit();

// Legge il sensore di pressione boost, applica smoothing e sottrae la
// baseline atmosferica corrente. Ritorna il boost relativo in kPa.
float readBoostKpa();

// Lettura raw della pressione assoluta in kPa (senza sottrazione baseline),
// utile per calibrazione/debug.
float readAbsolutePressureKpa();

#include "settings.h"
#include "config.h"
#include <Preferences.h>

static Preferences prefs;
static Settings current;

void settingsInit() {
    prefs.begin(NVS_NAMESPACE, false);
    current.alarmThresholdKpa = prefs.getFloat("alarmKpa", DEFAULT_ALARM_THRESHOLD_KPA);
    current.baselineKpa = prefs.getFloat("baselineKpa", DEFAULT_BASELINE_KPA);
}

Settings settingsGet() {
    return current;
}

void settingsSetAlarmThreshold(float kpa) {
    current.alarmThresholdKpa = kpa;
    prefs.putFloat("alarmKpa", kpa);
}

void settingsSetBaseline(float kpa) {
    current.baselineKpa = kpa;
    prefs.putFloat("baselineKpa", kpa);
}

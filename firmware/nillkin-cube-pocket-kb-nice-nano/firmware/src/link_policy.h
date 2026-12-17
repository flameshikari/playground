#pragma once
// Signal thresholds are heuristics, not an estimate of actual packet loss.
static int auto_power(int rssi, int previous) {
    if (rssi == 127) return previous == 127 ? 0 : previous;
    if (rssi <= -80 || (previous == 8 && rssi < -73)) return 8;
    if (rssi <= -67 || ((previous == 4 || previous == 8) && rssi < -60)) return 4;
    return 0;
}

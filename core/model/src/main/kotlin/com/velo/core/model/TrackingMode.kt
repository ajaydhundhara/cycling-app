package com.velo.core.model

/** Measurement sources used for a ride. */
enum class TrackingMode {
    /** Speed, distance and route from GNSS location only. */
    GPS_ONLY,

    /** Speed and distance from a Bluetooth speed sensor; no route is recorded. */
    SENSORS_ONLY,

    /** Route from GPS; speed from BLE sensor when valid, GPS speed as fallback. */
    HYBRID,
}

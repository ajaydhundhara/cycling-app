package com.velo.core.model

/** Measurement sources used for a ride. */
enum class TrackingMode {
    /** Speed, distance and route from GNSS location only. */
    GPS_ONLY,

    /** Speed, distance and moving time from a Bluetooth wheel sensor; no route is recorded. */
    SENSORS_ONLY,

    /** Route and elevation from GPS; speed and distance from a live wheel sensor, GPS as fallback. */
    HYBRID,
    ;

    val usesGps: Boolean get() = this != SENSORS_ONLY
    val usesSensors: Boolean get() = this != GPS_ONLY
}

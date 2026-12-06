package com.velo.core.model

/** Bluetooth sensor categories. Speed/cadence types use the standard CSC profile. */
enum class SensorType {
    SPEED,
    CADENCE,
    SPEED_AND_CADENCE,
    HEART_RATE,
    ;

    val reportsWheelRevolutions: Boolean get() = this == SPEED || this == SPEED_AND_CADENCE
    val isCyclingSpeedCadence: Boolean get() = this != HEART_RATE
}

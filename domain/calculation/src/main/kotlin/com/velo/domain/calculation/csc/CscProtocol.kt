package com.velo.domain.calculation.csc

/**
 * Bluetooth SIG Cycling Speed and Cadence (CSC) profile constants (CSCS 1.0).
 * Pure data so both the decoder and the Android GATT client share one definition.
 */
object CscProtocol {
    const val SERVICE_UUID = "00001816-0000-1000-8000-00805f9b34fb"
    const val MEASUREMENT_UUID = "00002a5b-0000-1000-8000-00805f9b34fb"
    const val FEATURE_UUID = "00002a5c-0000-1000-8000-00805f9b34fb"

    /** Client Characteristic Configuration descriptor, written to enable notifications. */
    const val CCCD_UUID = "00002902-0000-1000-8000-00805f9b34fb"

    /** Event times are in units of 1/1024 s and wrap every 64 s (uint16). */
    const val EVENT_TIME_UNITS_PER_SECOND = 1024.0

    const val FLAG_WHEEL_DATA_PRESENT = 0x01
    const val FLAG_CRANK_DATA_PRESENT = 0x02

    const val FEATURE_WHEEL_REVOLUTION_DATA = 0x0001
    const val FEATURE_CRANK_REVOLUTION_DATA = 0x0002
    const val FEATURE_MULTIPLE_SENSOR_LOCATIONS = 0x0004

    const val UINT16_RANGE = 0x1_0000L
    const val UINT32_RANGE = 0x1_0000_0000L
}

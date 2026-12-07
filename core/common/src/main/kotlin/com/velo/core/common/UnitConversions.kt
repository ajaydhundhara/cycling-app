package com.velo.core.common

import com.velo.core.model.UnitSystem

/**
 * SI <-> display unit conversions. Internal storage is always SI
 * (metres, metres per second); conversions happen only at the presentation edge.
 */
object UnitConversions {
    const val METERS_PER_KILOMETER = 1_000.0
    const val METERS_PER_MILE = 1_609.344
    const val METERS_PER_FOOT = 0.3048
    private const val SECONDS_PER_HOUR = 3_600.0

    fun metersToKilometers(meters: Double): Double = meters / METERS_PER_KILOMETER
    fun metersToMiles(meters: Double): Double = meters / METERS_PER_MILE
    fun kilometersToMeters(km: Double): Double = km * METERS_PER_KILOMETER
    fun milesToMeters(miles: Double): Double = miles * METERS_PER_MILE

    fun mpsToKmh(mps: Double): Double = mps * SECONDS_PER_HOUR / METERS_PER_KILOMETER
    fun mpsToMph(mps: Double): Double = mps * SECONDS_PER_HOUR / METERS_PER_MILE

    /** Metres to the distance unit of [unitSystem] (km or mi). */
    fun distanceFromMeters(meters: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.METRIC -> metersToKilometers(meters)
        UnitSystem.IMPERIAL -> metersToMiles(meters)
    }

    /** Distance in the unit of [unitSystem] (km or mi) to metres. */
    fun distanceToMeters(value: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.METRIC -> kilometersToMeters(value)
        UnitSystem.IMPERIAL -> milesToMeters(value)
    }

    /** Elevation in metres to metres or feet. */
    fun elevationFromMeters(meters: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.METRIC -> meters
        UnitSystem.IMPERIAL -> meters / METERS_PER_FOOT
    }

    /** Metres per second to km/h or mph. */
    fun speedFromMps(mps: Double, unitSystem: UnitSystem): Double = when (unitSystem) {
        UnitSystem.METRIC -> mpsToKmh(mps)
        UnitSystem.IMPERIAL -> mpsToMph(mps)
    }
}

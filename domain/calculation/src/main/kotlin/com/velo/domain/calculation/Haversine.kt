package com.velo.domain.calculation

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Great-circle distance on a spherical Earth. Error vs. the WGS-84 ellipsoid is < 0.5%. */
object Haversine {
    /** IUGG mean Earth radius (metres). */
    const val EARTH_RADIUS_METERS = 6_371_008.8

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dPhi = Math.toRadians(lat2 - lat1)
        val dLambda = Math.toRadians(lon2 - lon1)
        val a = sin(dPhi / 2).let { it * it } + cos(phi1) * cos(phi2) * sin(dLambda / 2).let { it * it }
        // min() guards against rounding pushing `a` slightly above 1 for antipodal points.
        return 2 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(a)))
    }
}

object Coordinates {
    /** Finite, within range, and not the (0,0) "null island" placeholder some providers emit. */
    fun isValid(latitude: Double, longitude: Double): Boolean =
        latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)
}

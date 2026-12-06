package com.velo.domain.calculation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HaversineTest {
    @Test
    fun `identical points are zero apart`() {
        assertEquals(0.0, Haversine.distanceMeters(52.52, 13.405, 52.52, 13.405), 0.0)
    }

    @Test
    fun `one degree along the equator and a meridian`() {
        val expected = Haversine.EARTH_RADIUS_METERS * Math.PI / 180 // 111 195.08 m
        assertEquals(expected, Haversine.distanceMeters(0.0, 0.0, 0.0, 1.0), 1e-6)
        assertEquals(expected, Haversine.distanceMeters(10.0, 20.0, 11.0, 20.0), 1e-6)
    }

    @Test
    fun `known city distance Berlin to Paris`() {
        // Great-circle reference ≈ 877.5 km (spherical model).
        val d = Haversine.distanceMeters(52.5200, 13.4050, 48.8566, 2.3522)
        assertEquals(877_500.0, d, 1_500.0)
    }

    @Test
    fun `is symmetric`() {
        val a = Haversine.distanceMeters(51.5, -0.12, 40.71, -74.0)
        val b = Haversine.distanceMeters(40.71, -74.0, 51.5, -0.12)
        assertEquals(a, b, 1e-6)
    }

    @Test
    fun `crossing the antimeridian takes the short way`() {
        val d = Haversine.distanceMeters(0.0, 179.9, 0.0, -179.9)
        assertEquals(0.2 * Haversine.EARTH_RADIUS_METERS * Math.PI / 180, d, 1e-3)
    }

    @Test
    fun `antipodal points do not produce NaN`() {
        val d = Haversine.distanceMeters(0.0, 0.0, 0.0, 180.0)
        assertEquals(Math.PI * Haversine.EARTH_RADIUS_METERS, d, 1e-3)
    }

    @Test
    fun `short distances are accurate at metre scale`() {
        val tenMetersNorth = 10.0 / Fixes.METERS_PER_DEG_LAT
        assertEquals(10.0, Haversine.distanceMeters(52.52, 13.405, 52.52 + tenMetersNorth, 13.405), 1e-6)
    }

    @Test
    fun `coordinate validation`() {
        assertTrue(Coordinates.isValid(52.52, 13.405))
        assertTrue(Coordinates.isValid(-90.0, 180.0))
        assertFalse(Coordinates.isValid(0.0, 0.0))
        assertFalse(Coordinates.isValid(91.0, 0.0))
        assertFalse(Coordinates.isValid(0.0, -180.1))
        assertFalse(Coordinates.isValid(Double.NaN, 1.0))
        assertFalse(Coordinates.isValid(1.0, Double.POSITIVE_INFINITY))
    }
}

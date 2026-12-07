package com.velo.domain.calculation.route

import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideTrackPoint
import com.velo.domain.calculation.Haversine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class RouteShapeTest {
    private val ride = UUID.randomUUID()
    private val t0 = Instant.parse("2026-06-01T07:00:00Z")
    private val mPerDeg = Haversine.EARTH_RADIUS_METERS * PI / 180.0

    private fun pt(lat: Double, lon: Double, i: Int = 0, segment: Int = 0) = RideTrackPoint(
        rideId = ride, latitude = lat, longitude = lon, altitudeMeters = null, accuracyMeters = 5f, speedMps = null,
        recordedAt = t0.plusSeconds(i.toLong()), source = MeasurementSource.GPS, segment = segment,
    )

    @Test
    fun `no valid points gives no shape`() {
        assertNull(RouteShapeBuilder.build(emptyList()))
        assertNull(RouteShapeBuilder.build(listOf(pt(Double.NaN, 13.0), pt(95.0, 13.0), pt(52.0, 181.0))))
    }

    @Test
    fun `projection keeps real proportions in metres`() {
        // 1 km north then 1 km east at 60°N: on the ground both legs are 1 km long.
        val lat = 60.0
        val dLat = 1_000.0 / mPerDeg
        val dLon = 1_000.0 / (mPerDeg * cos(lat * PI / 180))
        val shape = RouteShapeBuilder.build(listOf(pt(lat, 10.0, 0), pt(lat + dLat, 10.0, 1), pt(lat + dLat, 10.0 + dLon, 2)))!!
        assertEquals(1_000.0, shape.heightMeters, 1.0)
        assertEquals(1_000.0, shape.widthMeters, 5.0) // centre-latitude scale: within 0.5 %
        assertEquals(RoutePoint(0f, 0f), shape.start)
        assertEquals(1_000f, shape.end.y, 1f)
        assertEquals(1_000f, shape.end.x, 5f)
    }

    @Test
    fun `segments stay separate lines and invalid points are skipped`() {
        val points = listOf(
            pt(52.50, 13.40, 0, 0), pt(52.51, 13.40, 1, 0),
            pt(Double.NaN, 13.40, 2, 0),
            pt(52.52, 13.41, 3, 1), pt(52.53, 13.41, 4, 1),
            pt(52.54, 13.42, 5, 2),
        )
        val shape = RouteShapeBuilder.build(points)!!
        assertEquals(listOf(2, 2, 1), shape.segments.map { it.size })
        assertEquals(5, shape.sourcePointCount)
    }

    @Test
    fun `a route across the antimeridian is not drawn around the world`() {
        val shape = RouteShapeBuilder.build(listOf(pt(-17.0, 179.99, 0), pt(-17.0, -179.99, 1)))!!
        val expected = 0.02 * mPerDeg * cos(17.0 * PI / 180)
        assertEquals(expected, shape.widthMeters, 1.0)
    }

    @Test
    fun `a single point is a zero-size shape`() {
        val shape = RouteShapeBuilder.build(listOf(pt(52.5, 13.4)))!!
        assertEquals(0.0, shape.widthMeters, 0.0)
        assertEquals(0.0, shape.heightMeters, 0.0)
        assertEquals(shape.start, shape.end)
    }

    @Test
    fun `long routes are simplified within budget keeping segment ends and shape`() {
        // A 2 km radius circle sampled every second for 3 hours: 10 800 points, two segments.
        val points = (0 until 10_800).map { i ->
            val a = 2 * PI * i / 10_800
            pt(52.5 + 2_000 * sin(a) / mPerDeg, 13.4 + 2_000 * cos(a) / (mPerDeg * cos(52.5 * PI / 180)), i, if (i < 5_000) 0 else 1)
        }
        val shape = RouteShapeBuilder.build(points, maxPoints = 300)!!
        assertTrue("drawn ${shape.drawnPointCount}", shape.drawnPointCount <= 300)
        assertTrue("still a circle, not a line: ${shape.drawnPointCount}", shape.drawnPointCount >= 20)
        assertEquals(2, shape.segments.size)
        assertEquals(10_800, shape.sourcePointCount)
        val full = RouteShapeBuilder.build(points, maxPoints = 20_000)!!
        assertEquals(full.segments[0].first(), shape.segments[0].first())
        assertEquals(full.segments[0].last(), shape.segments[0].last())
        assertEquals(full.segments[1].first(), shape.segments[1].first())
        assertEquals(full.end, shape.end)
        assertEquals(4_000.0, shape.widthMeters, 5.0)
        assertEquals(4_000.0, shape.heightMeters, 5.0)
    }
}

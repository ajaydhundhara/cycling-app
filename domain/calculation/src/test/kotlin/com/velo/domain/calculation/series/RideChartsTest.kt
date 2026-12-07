package com.velo.domain.calculation.series

import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideTrackPoint
import com.velo.domain.calculation.Haversine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant
import java.util.UUID
import kotlin.math.PI

class RideChartsTest {
    private val ride = UUID.randomUUID()
    private val t0 = Instant.parse("2026-06-01T07:00:00Z")
    private val mPerDegLat = Haversine.EARTH_RADIUS_METERS * PI / 180.0

    private fun pt(sec: Long, north: Double, speed: Double? = null, alt: Double? = null, segment: Int = 0) = RideTrackPoint(
        rideId = ride, latitude = 52.5 + north / mPerDegLat, longitude = 13.4, altitudeMeters = alt, accuracyMeters = 5f,
        speedMps = speed, recordedAt = t0.plusSeconds(sec), source = MeasurementSource.GPS, segment = segment,
    )

    private fun sample(sec: Long, speed: Double? = null, cadence: Int? = null) =
        RideSensorSample(rideId = ride, sensorId = null, recordedAt = t0.plusSeconds(sec), speedMps = speed, cadenceRpm = cadence, heartRateBpm = null)

    @Test
    fun `no duration or no samples gives empty charts`() {
        assertSame(RideCharts.EMPTY, RideChartsBuilder.build(t0, t0, listOf(pt(0, 0.0, 5.0)), emptyList()))
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(600), emptyList(), emptyList())
        assertEquals(true, charts.isEmpty)
        assertNull(charts.speedSource)
    }

    @Test
    fun `buckets average samples and leave gaps where nothing was recorded`() {
        // 10 minutes in 10 buckets of 60 s; riding in minutes 0-2 and 6-9, paused in 3-5.
        val points = (0L..179L).map { pt(it, it * 5.0, speed = 5.0, alt = 100.0 + it / 60) } +
            (360L..599L).map { pt(it, 900 + it * 8.0, speed = 8.0, alt = 120.0, segment = 1) }
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(600), points, emptyList(), buckets = 10)
        val speed = charts.speed!!
        assertEquals(60_000L, speed.bucketMillis)
        assertEquals(listOf(5.0, 5.0, 5.0, null, null, null, 8.0, 8.0, 8.0, 8.0), speed.values)
        assertEquals(5.0, speed.min, 0.0)
        assertEquals(8.0, speed.max, 0.0)
        assertEquals(SpeedSource.GPS, charts.speedSource)
        assertEquals(listOf(100.0, 101.0, 102.0, null, null, null, 120.0, 120.0, 120.0, 120.0), charts.elevation!!.values)
        assertNull("no sensor, no cadence chart", charts.cadence)
    }

    @Test
    fun `GPS speed is derived from the previous point of the same segment when the fix has none`() {
        // 10 m per second, no reported speed; the first point of each segment has no derivable speed.
        val points = (0L..9L).map { pt(it, it * 10.0) } + (10L..19L).map { pt(it, 5_000 + it * 10.0, segment = 1) }
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(20), points, emptyList(), buckets = 20)
        val values = charts.speed!!.values
        assertNull(values[0])
        assertNull("no line across the 5 km jump between segments", values[10])
        assertEquals(10.0, values[5]!!, 0.01)
        assertEquals(10.0, values[15]!!, 0.01)
    }

    @Test
    fun `implausible values are dropped`() {
        // 100 m per second between fixes: the derived fallback is implausible too.
        val points = listOf(pt(0, 0.0, speed = 5.0), pt(1, 100.0, speed = 99.0), pt(2, 200.0, speed = Double.NaN, alt = Double.NaN))
        val samples = listOf(sample(0, cadence = 900), sample(1, cadence = -1))
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(3), points, samples, buckets = 3)
        assertEquals(listOf(5.0, null, null), charts.speed!!.values)
        assertNull(charts.elevation)
        assertNull(charts.cadence)
    }

    @Test
    fun `sensor speed wins where present and GPS fills sensor dropouts`() {
        val points = (0L..59L).map { pt(it, it * 6.0, speed = 6.0) }
        val samples = (0L..29L).map { sample(it, speed = 7.0, cadence = if (it < 10) 0 else 90) }
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(60), points, samples, buckets = 2)
        assertEquals(listOf(7.0, 6.0), charts.speed!!.values)
        assertEquals(SpeedSource.SENSOR_AND_GPS, charts.speedSource)
        assertEquals(60, charts.speed.sampleCount) // 30 sensor + 30 GPS, never both for one bucket
        assertEquals("coasting zeros are real data", 60.0, charts.cadence!!.values[0]!!, 1e-9)
        assertNull(charts.cadence.values[1])
    }

    @Test
    fun `sensors only ride has sensor speed and no elevation`() {
        val samples = (0L..119L).map { sample(it, speed = 8.0, cadence = 85) }
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(120), emptyList(), samples, buckets = 4)
        assertEquals(SpeedSource.SENSOR, charts.speedSource)
        assertEquals(List(4) { 8.0 }, charts.speed!!.values)
        assertEquals(List(4) { 85.0 }, charts.cadence!!.values)
        assertNull(charts.elevation)
    }

    @Test
    fun `samples outside the ride are ignored and buckets are at least one second`() {
        val points = listOf(pt(-5, 0.0, speed = 3.0), pt(1, 0.0, speed = 4.0), pt(10, 0.0, speed = 9.0))
        val charts = RideChartsBuilder.build(t0, t0.plusSeconds(3), points, emptyList(), buckets = 120)
        assertEquals(1_000L, charts.speed!!.bucketMillis)
        assertEquals(listOf(null, 4.0, null), charts.speed.values)
    }
}

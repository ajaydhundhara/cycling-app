package com.velo.domain.calculation.csc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Replays the notification fixtures through decoder + processors. The fixtures are SYNTHETIC
 * (spec-derived); this checks the maths against an ideal sensor, not hardware compatibility.
 */
class CscFixtureReplayTest {

    private data class Replay(
        val distanceMeters: Double,
        val wheelRevolutions: Long,
        val crankRevolutions: Long,
        val speedsKmh: List<Pair<Long, Double>>,
        val cadences: List<Double>,
        val baselines: List<Pair<Long, BaselineReason>>,
    )

    private fun replay(fixture: CscFixture): Replay {
        val wheel = WheelRevolutionProcessor()
        val crank = CrankRevolutionProcessor()
        var distance = 0.0
        var wheelRevs = 0L
        var crankRevs = 0L
        val speeds = mutableListOf<Pair<Long, Double>>()
        val cadences = mutableListOf<Double>()
        val baselines = mutableListOf<Pair<Long, BaselineReason>>()
        fixture.notifications.forEach { (ms, bytes) ->
            val m = (CscDecoder.decodeMeasurement(bytes) as CscDecodeResult.Success).measurement
            val now = ms * 1_000_000L
            m.wheel?.let { data ->
                when (val u = wheel.onData(data, now, fixture.circumferenceMeters)) {
                    is WheelUpdate.Revolutions -> {
                        distance += u.distanceMeters
                        wheelRevs += u.revolutions
                    }
                    is WheelUpdate.Baseline -> baselines += ms to u.reason
                    WheelUpdate.NoNewEvent -> Unit
                }
                speeds += ms to wheel.speedAt(now)!! * 3.6
            }
            m.crank?.let { data ->
                when (val u = crank.onData(data, now)) {
                    is CrankUpdate.Revolutions -> {
                        crankRevs += u.revolutions
                        u.cadenceRpm?.let { cadences += it }
                    }
                    is CrankUpdate.Baseline -> baselines += ms to u.reason
                    CrankUpdate.NoNewEvent -> Unit
                }
            }
        }
        return Replay(distance, wheelRevs, crankRevs, speeds, cadences, baselines)
    }

    @Test
    fun `fixtures are labelled as synthetic`() {
        listOf(
            "steady_wheel_25kmh.csc", "combined_30kmh_90rpm.csc", "crank_only_rollover.csc",
            "wheel_uint32_rollover.csc", "stop_and_go.csc", "sensor_reset.csc", "malformed.csc",
        ).forEach { name ->
            assertTrue(name, CscFixture.load(name).origin.startsWith("SYNTHETIC"))
        }
    }

    @Test
    fun `steady wheel - distance exact and speed within quantisation`() {
        val f = CscFixture.load("steady_wheel_25kmh.csc")
        val r = replay(f)
        assertEquals(f.expect("wheel_revolutions").toLong(), r.wheelRevolutions)
        assertEquals(f.expect("distance_m").toDouble(), r.distanceMeters, 1e-6)
        assertEquals(listOf(0L to BaselineReason.FIRST_READING), r.baselines)
        // Each speed uses whole revolutions over the event interval: within 0.5 km/h of 25.
        r.speedsKmh.drop(1).forEach { (ms, kmh) -> assertEquals("at $ms ms", 25.0, kmh, 0.5) }
    }

    @Test
    fun `combined sensor - speed and cadence`() {
        val f = CscFixture.load("combined_30kmh_90rpm.csc")
        val r = replay(f)
        assertEquals(f.expect("distance_m").toDouble(), r.distanceMeters, 1e-6)
        assertEquals(f.expect("crank_revolutions").toLong(), r.crankRevolutions)
        r.speedsKmh.drop(1).forEach { (_, kmh) -> assertEquals(30.0, kmh, 0.6) }
        r.cadences.forEach { assertEquals(90.0, it, 1.0) }
    }

    @Test
    fun `crank counter wraps without a glitch`() {
        val f = CscFixture.load("crank_only_rollover.csc")
        val r = replay(f)
        assertEquals(f.expect("crank_revolutions").toLong(), r.crankRevolutions)
        assertEquals(1, r.baselines.size)
        r.cadences.forEach { assertEquals(85.0, it, 1.0) }
    }

    @Test
    fun `uint32 wheel counter wraps without a glitch`() {
        val f = CscFixture.load("wheel_uint32_rollover.csc")
        val r = replay(f)
        assertEquals(f.expect("wheel_revolutions").toLong(), r.wheelRevolutions)
        assertEquals(1, r.baselines.size)
    }

    @Test
    fun `stop and go - zero speed while stopped and exact distance`() {
        val f = CscFixture.load("stop_and_go.csc")
        val r = replay(f)
        assertEquals(f.expect("distance_m").toDouble(), r.distanceMeters, 1e-6)
        val from = f.expect("stopped_from_ms").toLong()
        val to = f.expect("stopped_to_ms").toLong()
        r.speedsKmh.filter { it.first in from..to }.forEach { (ms, kmh) -> assertEquals("at $ms ms", 0.0, kmh, 0.0) }
        assertTrue(r.speedsKmh.filter { it.first < from && it.first > 1000 }.all { it.second > 19.0 })
    }

    @Test
    fun `sensor reset drops one interval instead of billions of revolutions`() {
        val f = CscFixture.load("sensor_reset.csc")
        val r = replay(f)
        val resetAt = f.expect("reset_at_ms").toLong()
        assertEquals(listOf(0L to BaselineReason.FIRST_READING, resetAt to BaselineReason.IMPLAUSIBLE), r.baselines)
        val expected = f.expect("distance_m").toDouble()
        // At most one notification interval (≈ 3.3 revolutions at 25 km/h) is lost at the reset.
        assertTrue("distance ${r.distanceMeters}", r.distanceMeters <= expected && r.distanceMeters >= expected - 4 * f.circumferenceMeters)
        assertTrue(r.speedsKmh.maxOf { it.second } < 26.0)
    }
}

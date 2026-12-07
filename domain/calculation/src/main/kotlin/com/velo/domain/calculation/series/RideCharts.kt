package com.velo.domain.calculation.series

import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideTrackPoint
import com.velo.domain.calculation.Haversine
import java.time.Instant
import kotlin.math.ceil

/**
 * A ride measurement over the ride's elapsed time, averaged into equal time buckets.
 *
 * A bucket without any sample (a pause, a GPS gap, a sensor dropout) is null: it is a gap, never a
 * zero. [min] and [max] are over the bucket averages, which is what the chart draws.
 */
data class ChartSeries(
    val values: List<Double?>,
    val bucketMillis: Long,
    val durationMillis: Long,
    val min: Double,
    val max: Double,
    /** Raw samples the buckets were averaged from. */
    val sampleCount: Int,
)

/** Where the speed chart's values come from. */
enum class SpeedSource { GPS, SENSOR, SENSOR_AND_GPS }

data class RideCharts(
    val speed: ChartSeries?,
    val speedSource: SpeedSource?,
    val elevation: ChartSeries?,
    val cadence: ChartSeries?,
) {
    val isEmpty: Boolean get() = speed == null && elevation == null && cadence == null

    companion object {
        val EMPTY = RideCharts(null, null, null, null)
    }
}

object RideChartsBuilder {
    const val DEFAULT_BUCKETS = 120
    private const val MAX_PLAUSIBLE_SPEED_MPS = 40.0
    private const val MAX_PLAUSIBLE_CADENCE_RPM = 250

    /**
     * Builds the speed, elevation and cadence series of a ride between [start] and [end].
     *
     * - Speed: the sensor speed where a sensor reported in that bucket, otherwise GPS. A GPS point's
     *   own speed is used when present, otherwise the speed from the previous point of the same
     *   segment. Implausible values (negative, not finite, above 40 m/s) are dropped.
     * - Elevation: GPS altitude where known (raw GPS altitude; the ride's elevation gain uses the
     *   filtered calculation instead).
     * - Cadence: sensor cadence, including zeros while coasting.
     *
     * Samples outside `[start, end]` are ignored. Returns [RideCharts.EMPTY] when [end] is not after [start].
     */
    fun build(
        start: Instant,
        end: Instant,
        points: List<RideTrackPoint>,
        samples: List<RideSensorSample>,
        buckets: Int = DEFAULT_BUCKETS,
    ): RideCharts {
        require(buckets > 0) { "buckets must be positive" }
        val durationMillis = end.toEpochMilli() - start.toEpochMilli()
        if (durationMillis <= 0) return RideCharts.EMPTY
        val grid = Grid(start.toEpochMilli(), durationMillis, buckets)

        val gpsSpeed = grid.average(gpsSpeeds(points))
        val sensorSpeed = grid.average(
            samples.mapNotNull { s -> s.speedMps?.takeIf { plausibleSpeed(it) }?.let { s.recordedAt to it } },
        )
        val speedValues = sensorSpeed.values.indices.map { i -> sensorSpeed.values[i] ?: gpsSpeed.values[i] }
        val usesSensor = sensorSpeed.values.any { it != null }
        val usesGps = gpsSpeed.values.indices.any { sensorSpeed.values[it] == null && gpsSpeed.values[it] != null }
        val speedSource = when {
            usesSensor && usesGps -> SpeedSource.SENSOR_AND_GPS
            usesSensor -> SpeedSource.SENSOR
            usesGps -> SpeedSource.GPS
            else -> null
        }
        val speedCount = sensorSpeed.counts.indices.sumOf { i ->
            if (sensorSpeed.values[i] != null) sensorSpeed.counts[i] else gpsSpeed.counts[i]
        }

        val elevation = grid.average(
            points.mapNotNull { p -> p.altitudeMeters?.takeIf { it.isFinite() }?.let { p.recordedAt to it } },
        )
        val cadence = grid.average(
            samples.mapNotNull { s ->
                s.cadenceRpm?.takeIf { it in 0..MAX_PLAUSIBLE_CADENCE_RPM }?.let { s.recordedAt to it.toDouble() }
            },
        )
        return RideCharts(
            speed = grid.series(speedValues, speedCount),
            speedSource = speedSource,
            elevation = grid.series(elevation.values, elevation.counts.sum()),
            cadence = grid.series(cadence.values, cadence.counts.sum()),
        )
    }

    private fun plausibleSpeed(v: Double) = v.isFinite() && v >= 0 && v <= MAX_PLAUSIBLE_SPEED_MPS

    private fun gpsSpeeds(points: List<RideTrackPoint>): List<Pair<Instant, Double>> {
        val out = ArrayList<Pair<Instant, Double>>(points.size)
        var previous: RideTrackPoint? = null
        for (p in points) {
            val own = p.speedMps?.takeIf { plausibleSpeed(it) }
            val derived = previous?.takeIf { it.segment == p.segment }?.let { prev ->
                val seconds = (p.recordedAt.toEpochMilli() - prev.recordedAt.toEpochMilli()) / 1000.0
                if (seconds <= 0) {
                    null
                } else {
                    (Haversine.distanceMeters(prev.latitude, prev.longitude, p.latitude, p.longitude) / seconds)
                        .takeIf { plausibleSpeed(it) }
                }
            }
            (own ?: derived)?.let { out += p.recordedAt to it }
            previous = p
        }
        return out
    }

    private class Averages(val values: List<Double?>, val counts: IntArray)

    private class Grid(private val startMillis: Long, private val durationMillis: Long, buckets: Int) {
        val bucketMillis: Long = maxOf(1_000L, ceil(durationMillis.toDouble() / buckets).toLong())
        val size: Int = ceil(durationMillis.toDouble() / bucketMillis).toInt().coerceAtLeast(1)

        fun average(samples: List<Pair<Instant, Double>>): Averages {
            val sums = DoubleArray(size)
            val counts = IntArray(size)
            for ((at, value) in samples) {
                val offset = at.toEpochMilli() - startMillis
                if (offset < 0 || offset > durationMillis) continue
                val index = (offset / bucketMillis).toInt().coerceAtMost(size - 1)
                sums[index] += value
                counts[index]++
            }
            return Averages(List(size) { i -> if (counts[i] > 0) sums[i] / counts[i] else null }, counts)
        }

        fun series(values: List<Double?>, sampleCount: Int): ChartSeries? {
            val present = values.filterNotNull()
            if (present.isEmpty()) return null
            return ChartSeries(values, bucketMillis, durationMillis, present.min(), present.max(), sampleCount)
        }
    }
}

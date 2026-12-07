package com.velo.domain.calculation.route

import com.velo.core.model.RideTrackPoint
import com.velo.domain.calculation.Coordinates
import com.velo.domain.calculation.Haversine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max

/** A point of a [RouteShape], in metres east ([x]) and north ([y]) of the route's south-west corner. */
data class RoutePoint(val x: Float, val y: Float)

/**
 * A recorded route reduced to a drawable shape, independent of any map provider (DECISIONS D-037).
 *
 * Coordinates are a local equirectangular projection in metres, accurate enough to draw the shape of
 * a bike ride; they are not a map. Each stored segment stays a separate line, so nothing is drawn
 * across a pause or a GPS gap.
 */
data class RouteShape(
    /** One polyline per stored segment, in recording order. A segment may hold a single point. */
    val segments: List<List<RoutePoint>>,
    val widthMeters: Double,
    val heightMeters: Double,
    /** Valid stored points the shape was built from (before simplification). */
    val sourcePointCount: Int,
) {
    val start: RoutePoint get() = segments.first().first()
    val end: RoutePoint get() = segments.last().last()
    val drawnPointCount: Int get() = segments.sumOf { it.size }
}

object RouteShapeBuilder {
    private val METERS_PER_DEGREE = Haversine.EARTH_RADIUS_METERS * PI / 180.0

    /** Default budget of drawn points: plenty for a phone-sized preview. */
    const val DEFAULT_MAX_POINTS = 800

    /**
     * Builds the shape of [points] (recording order). Points outside WGS84 ranges are ignored.
     * Returns null when there is no valid point, e.g. a sensors-only ride.
     *
     * The line is simplified with Douglas–Peucker until at most [maxPoints] points remain; the
     * first and last point of every segment are always kept.
     */
    fun build(points: List<RideTrackPoint>, maxPoints: Int = DEFAULT_MAX_POINTS): RouteShape? {
        require(maxPoints >= 2) { "maxPoints must be at least 2" }
        val valid = points.filter {
            it.latitude.isFinite() && it.longitude.isFinite() && Coordinates.isValid(it.latitude, it.longitude)
        }
        if (valid.isEmpty()) return null

        // A ride crossing the antimeridian (longitude ±180°) is unwrapped so it is not drawn
        // across the whole world.
        val lonSpan = valid.maxOf { it.longitude } - valid.minOf { it.longitude }
        fun lon(p: RideTrackPoint) = if (lonSpan > 180.0 && p.longitude < 0) p.longitude + 360.0 else p.longitude

        val minLat = valid.minOf { it.latitude }
        val maxLat = valid.maxOf { it.latitude }
        val minLon = valid.minOf { lon(it) }
        val maxLon = valid.maxOf { lon(it) }
        val lonScale = cos(((minLat + maxLat) / 2.0) * PI / 180.0) * METERS_PER_DEGREE

        val segments = mutableListOf<MutableList<Projected>>()
        var currentSegment: Int? = null
        for (p in valid) {
            if (p.segment != currentSegment) {
                segments += mutableListOf<Projected>()
                currentSegment = p.segment
            }
            segments.last() += Projected((lon(p) - minLon) * lonScale, (p.latitude - minLat) * METERS_PER_DEGREE)
        }
        val width = (maxLon - minLon) * lonScale
        val height = (maxLat - minLat) * METERS_PER_DEGREE

        val simplified = simplify(segments, max(width, height), maxPoints)
        return RouteShape(
            segments = simplified.map { seg -> seg.map { RoutePoint(it.x.toFloat(), it.y.toFloat()) } },
            widthMeters = width,
            heightMeters = height,
            sourcePointCount = valid.size,
        )
    }

    private data class Projected(val x: Double, val y: Double)

    private fun simplify(segments: List<List<Projected>>, extent: Double, maxPoints: Int): List<List<Projected>> {
        val total = segments.sumOf { it.size }
        if (total <= maxPoints) return segments
        // Start at 1/2000 of the route's extent (invisible at phone size) and coarsen until the budget fits.
        var tolerance = max(extent / 2_000.0, 0.01)
        var result: List<List<Projected>>
        var attempts = 0
        do {
            result = segments.map { douglasPeucker(it, tolerance) }
            tolerance *= 2
            attempts++
        } while (result.sumOf { it.size } > maxPoints && attempts < 40)
        return result
    }

    /** Iterative Douglas–Peucker; keeps both end points. */
    private fun douglasPeucker(points: List<Projected>, tolerance: Double): List<Projected> {
        if (points.size <= 2) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)
        while (stack.isNotEmpty()) {
            val (first, last) = stack.removeLast()
            var maxDistance = -1.0
            var index = -1
            for (i in first + 1 until last) {
                val d = distanceToSegment(points[i], points[first], points[last])
                if (d > maxDistance) {
                    maxDistance = d
                    index = i
                }
            }
            if (index >= 0 && maxDistance > tolerance) {
                keep[index] = true
                stack.addLast(first to index)
                stack.addLast(index to last)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    private fun distanceToSegment(p: Projected, a: Projected, b: Projected): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }
}

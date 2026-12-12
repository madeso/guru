package com.madeso.guru.domain

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/** Which way an activity went along a route; a route can be followed from its end. */
enum class MatchDirection { FORWARD, REVERSE, BOTH }

/**
 * How well an activity's track follows a route, for any tolerance up to the one it was analysed with: each
 * route sample's distance to the track ([routeDistances]) and each track sample's distance to the route
 * ([trackDistances]), sorted, with distances beyond the analysis tolerance stored as infinity. The score doesn't
 * depend on the direction; [forwardMeters] and [reverseMeters] say how far the track went each way along the route.
 */
class RouteMatch(
    private val routeDistances: DoubleArray,
    private val trackDistances: DoubleArray,
    val forwardMeters: Double = 0.0,
    val reverseMeters: Double = 0.0,
) {
    /**
     * The way the activity went: one way when at least [RouteMatching.ONE_WAY_SHARE] of its progress along the route
     * went that way, both otherwise; null when it hardly moved along the route.
     */
    val direction: MatchDirection?
        get() {
            val total = forwardMeters + reverseMeters
            return when {
                total < RouteMatching.MIN_DIRECTION_METERS -> null
                forwardMeters >= total * RouteMatching.ONE_WAY_SHARE -> MatchDirection.FORWARD
                reverseMeters >= total * RouteMatching.ONE_WAY_SHARE -> MatchDirection.REVERSE
                else -> MatchDirection.BOTH
            }
        }

    /** Share of the route that the track passed within [toleranceMeters] of. */
    fun coverage(toleranceMeters: Double): Double = share(routeDistances, toleranceMeters)

    /** Share of the track that stayed within [toleranceMeters] of the route. */
    fun onRoute(toleranceMeters: Double): Double = share(trackDistances, toleranceMeters)

    /**
     * Overall match: the harmonic mean of [coverage] and [onRoute], so a short walk along part of the route and a
     * long ride that only crosses it both score low.
     */
    fun score(toleranceMeters: Double): Double {
        val c = coverage(toleranceMeters)
        val o = onRoute(toleranceMeters)
        return if (c + o == 0.0) 0.0 else 2 * c * o / (c + o)
    }

    private fun share(sorted: DoubleArray, tolerance: Double): Double {
        if (sorted.isEmpty()) return 0.0
        // Index of the first distance above the tolerance.
        var lo = 0
        var hi = sorted.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (sorted[mid] <= tolerance) lo = mid + 1 else hi = mid
        }
        return lo.toDouble() / sorted.size
    }
}

object RouteMatching {
    /** Tolerances offered by the filter, in meters. */
    val TOLERANCES = listOf(25.0, 50.0, 100.0, 200.0)
    const val DEFAULT_TOLERANCE = 50.0
    const val DEFAULT_MIN_SCORE = 0.6

    /** Share of the progress along the route that must go one way for the activity to count as going that way. */
    const val ONE_WAY_SHARE = 0.75

    /** Less progress along the route than this says nothing about the direction. */
    const val MIN_DIRECTION_METERS = 100.0

    /** Distance between the samples compared along the route and the track. */
    private const val SAMPLE_METERS = 20.0
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    /**
     * Compares [track] (its pause-separated parts) with [route], measuring distances up to [maxToleranceMeters].
     * Null when either has no line or they are nowhere near each other, so unrelated activities are skipped cheaply.
     */
    fun analyze(route: List<LatLon>, track: List<List<LatLon>>, maxToleranceMeters: Double = TOLERANCES.last()): RouteMatch? {
        val parts = track.filter { it.isNotEmpty() }
        if (route.isEmpty() || parts.isEmpty()) return null
        val projection = Projection(route.first())
        val routeLine = route.map(projection::project)
        val trackLines = parts.map { part -> part.map(projection::project) }
        if (!Box.of(listOf(routeLine)).overlaps(Box.of(trackLines), maxToleranceMeters)) return null

        val routeIndex = LineIndex(listOf(routeLine), maxToleranceMeters)
        val trackIndex = LineIndex(trackLines, maxToleranceMeters)
        val routeDistances = resample(routeLine).map { trackIndex.distance(it) }.toDoubleArray().also { it.sort() }
        val trackSamples = trackLines.map(::resample)
        val trackDistances = trackSamples.flatten().map { routeIndex.distance(it) }.toDoubleArray().also { it.sort() }
        val (forward, reverse) = progress(routeLine, routeIndex, trackSamples)
        return RouteMatch(routeDistances, trackDistances, forward, reverse)
    }

    /**
     * How far the track's samples moved along the route in its direction and against it: the step between
     * consecutive samples near the route, where it is no longer than the samples are apart (a jump to another part
     * of the route isn't progress). On a loop, crossing the start counts the short way round.
     */
    private fun progress(routeLine: List<P>, routeIndex: LineIndex, parts: List<List<P>>): Pair<Double, Double> {
        val length = routeIndex.length
        val loop = routeLine.size > 2 && length > 2 * RouteDetails.LOOP_MAX_GAP_METERS &&
            hypot(routeLine.last().x - routeLine.first().x, routeLine.last().y - routeLine.first().y) <= RouteDetails.LOOP_MAX_GAP_METERS
        var forward = 0.0
        var reverse = 0.0
        for (part in parts) {
            var last: Double? = null
            var trend = 0.0
            for (p in part) {
                // Keep going the way the track went, so the two legs of an out-and-back aren't mixed up.
                val along = routeIndex.along(p, last?.let { it + trend })
                if (along == null) {
                    last = null
                    trend = 0.0
                    continue
                }
                last?.let { from ->
                    var step = along - from
                    if (loop) {
                        if (step > length / 2) step -= length
                        if (step < -length / 2) step += length
                    }
                    if (kotlin.math.abs(step) <= 2 * SAMPLE_METERS) {
                        if (step > 0) forward += step else reverse -= step
                        trend = step
                    }
                }
                last = along
            }
        }
        return forward to reverse
    }

    /** A point in meters east ([x]) and north ([y]) of the projection's origin. */
    private data class P(val x: Double, val y: Double)

    /** A local flat projection; accurate enough over the size of a route. */
    private class Projection(origin: LatLon) {
        private val lat0 = origin.latitude
        private val lon0 = origin.longitude
        private val metersPerDegree = Math.toRadians(1.0) * EARTH_RADIUS_METERS
        private val xScale = cos(Math.toRadians(lat0)) * metersPerDegree
        fun project(p: LatLon) = P((p.longitude - lon0) * xScale, (p.latitude - lat0) * metersPerDegree)
    }

    private data class Box(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
        fun overlaps(other: Box, margin: Double) = minX - margin <= other.maxX && other.minX <= maxX + margin &&
            minY - margin <= other.maxY && other.minY <= maxY + margin

        companion object {
            fun of(lines: List<List<P>>): Box {
                val all = lines.flatten()
                return Box(all.minOf { it.x }, all.minOf { it.y }, all.maxOf { it.x }, all.maxOf { it.y })
            }
        }
    }

    /** Points every [SAMPLE_METERS] along [line], including both ends. */
    private fun resample(line: List<P>): List<P> {
        if (line.size < 2) return line
        val out = mutableListOf(line.first())
        var carried = 0.0
        for (i in 1 until line.size) {
            val a = line[i - 1]
            val b = line[i]
            val length = hypot(b.x - a.x, b.y - a.y)
            var at = SAMPLE_METERS - carried
            while (at <= length) {
                val t = at / length
                out += P(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                at += SAMPLE_METERS
            }
            carried = length - (at - SAMPLE_METERS)
        }
        if (out.last() != line.last()) out += line.last()
        return out
    }

    private fun hypot(dx: Double, dy: Double) = sqrt(dx * dx + dy * dy)

    /**
     * The legs of some lines in a grid of [cap]-sized cells, so the distance to the nearest leg only looks at the
     * neighbouring cells. Distances above [cap] come back as infinity.
     */
    private class LineIndex(lines: List<List<P>>, private val cap: Double) {
        /** A leg from [a] to [b], starting [start] meters along its line. */
        private class Leg(val a: P, val b: P, val start: Double)

        private val cells = HashMap<Long, MutableList<Leg>>()

        /** Length of the first line, which [along] measures. */
        val length: Double

        init {
            var first = -1.0
            for (line in lines) {
                var along = 0.0
                if (line.size == 1) add(Leg(line[0], line[0], 0.0))
                for (i in 1 until line.size) {
                    add(Leg(line[i - 1], line[i], along))
                    along += hypot(line[i].x - line[i - 1].x, line[i].y - line[i - 1].y)
                }
                if (first < 0) first = along
            }
            length = first.coerceAtLeast(0.0)
        }

        private fun cell(v: Double) = floor(v / cap).toInt()
        private fun key(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)

        private fun add(leg: Leg) {
            val (a, b) = leg.a to leg.b
            for (cx in cell(minOf(a.x, b.x))..cell(maxOf(a.x, b.x))) {
                for (cy in cell(minOf(a.y, b.y))..cell(maxOf(a.y, b.y))) {
                    cells.getOrPut(key(cx, cy)) { mutableListOf() } += leg
                }
            }
        }

        /** Every leg near [p] within [cap], as (distance, meters along). */
        private fun candidates(p: P): List<Pair<Double, Double>> {
            val cx = cell(p.x)
            val cy = cell(p.y)
            val out = mutableListOf<Pair<Double, Double>>()
            for (dx in -1..1) for (dy in -1..1) {
                val legs = cells[key(cx + dx, cy + dy)] ?: continue
                for (leg in legs) {
                    val ldx = leg.b.x - leg.a.x
                    val ldy = leg.b.y - leg.a.y
                    val lengthSquared = ldx * ldx + ldy * ldy
                    val t = if (lengthSquared == 0.0) 0.0 else (((p.x - leg.a.x) * ldx + (p.y - leg.a.y) * ldy) / lengthSquared).coerceIn(0.0, 1.0)
                    val d = hypot(leg.a.x + t * ldx - p.x, leg.a.y + t * ldy - p.y)
                    if (d <= cap) out += d to leg.start + t * sqrt(lengthSquared)
                }
            }
            return out
        }

        fun distance(p: P): Double = candidates(p).minOfOrNull { it.first } ?: Double.POSITIVE_INFINITY

        /**
         * How far along the line the nearest point to [p] is, or null when no leg is within [cap]. Of the legs about
         * as near as the nearest (an out-and-back runs over the same ground twice), the one closest to [expected] wins.
         */
        fun along(p: P, expected: Double?): Double? {
            val all = candidates(p)
            val best = all.minOfOrNull { it.first } ?: return null
            val close = all.filter { it.first <= best + SAME_GROUND_METERS }
            return if (expected == null) {
                close.minBy { it.first }.second
            } else {
                close.minBy { kotlin.math.abs(it.second - expected) }.second
            }
        }
    }

    /** Legs this much further away than the nearest are still on the same ground. */
    private const val SAME_GROUND_METERS = 10.0

    /** A tolerance for the filter, e.g. "50 m" or "160 ft". */
    fun formatTolerance(meters: Double, units: UnitSystem): String =
        if (units == UnitSystem.METRIC) "${meters.toInt()} m" else "${Math.round(meters * 3.28084 / 10) * 10} ft"
}

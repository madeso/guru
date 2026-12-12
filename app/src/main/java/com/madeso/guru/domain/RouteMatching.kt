package com.madeso.guru.domain

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * How well an activity's track follows a route, for any tolerance up to the one it was analysed with: each
 * route sample's distance to the track ([routeDistances]) and each track sample's distance to the route
 * ([trackDistances]), sorted, with distances beyond the analysis tolerance stored as infinity.
 */
class RouteMatch(private val routeDistances: DoubleArray, private val trackDistances: DoubleArray) {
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
        val trackDistances = trackLines.flatMap(::resample).map { routeIndex.distance(it) }.toDoubleArray().also { it.sort() }
        return RouteMatch(routeDistances, trackDistances)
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
        private val cells = HashMap<Long, MutableList<Pair<P, P>>>()

        init {
            for (line in lines) {
                if (line.size == 1) add(line[0], line[0])
                for (i in 1 until line.size) add(line[i - 1], line[i])
            }
        }

        private fun cell(v: Double) = floor(v / cap).toInt()
        private fun key(cx: Int, cy: Int) = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)

        private fun add(a: P, b: P) {
            val leg = a to b
            for (cx in cell(minOf(a.x, b.x))..cell(maxOf(a.x, b.x))) {
                for (cy in cell(minOf(a.y, b.y))..cell(maxOf(a.y, b.y))) {
                    cells.getOrPut(key(cx, cy)) { mutableListOf() } += leg
                }
            }
        }

        fun distance(p: P): Double {
            val cx = cell(p.x)
            val cy = cell(p.y)
            var best = Double.POSITIVE_INFINITY
            for (dx in -1..1) for (dy in -1..1) {
                val legs = cells[key(cx + dx, cy + dy)] ?: continue
                for ((a, b) in legs) best = minOf(best, toLeg(p, a, b))
            }
            return if (best <= cap) best else Double.POSITIVE_INFINITY
        }

        private fun toLeg(p: P, a: P, b: P): Double {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else (((p.x - a.x) * dx + (p.y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
            return hypot(a.x + t * dx - p.x, a.y + t * dy - p.y)
        }
    }

    /** A tolerance for the filter, e.g. "50 m" or "160 ft". */
    fun formatTolerance(meters: Double, units: UnitSystem): String =
        if (units == UnitSystem.METRIC) "${meters.toInt()} m" else "${Math.round(meters * 3.28084 / 10) * 10} ft"
}

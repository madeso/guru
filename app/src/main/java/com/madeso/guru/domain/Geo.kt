package com.madeso.guru.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val segment: Int,
)

data class LatLon(val latitude: Double, val longitude: Double)

/** A planned route that can be followed while tracking. */
data class PlannedRoute(val id: Long, val name: String, val points: List<LatLon>) {
    val distanceMeters: Double get() = Geo.pathDistanceMeters(points)
}

/** Where a position is relative to a planned route. */
data class RouteProgress(val alongMeters: Double, val remainingMeters: Double, val offRouteMeters: Double)

object Geo {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

    fun pathDistanceMeters(points: List<LatLon>): Double {
        var total = 0.0
        for (i in 1 until points.size) {
            total += distanceMeters(points[i - 1].latitude, points[i - 1].longitude, points[i].latitude, points[i].longitude)
        }
        return total
    }

    /**
     * Projects [position] onto the closest leg of [route]. Uses a local flat projection, which is
     * accurate enough for the distances between route points.
     */
    fun progress(route: List<LatLon>, position: LatLon): RouteProgress? {
        if (route.isEmpty()) return null
        val total = pathDistanceMeters(route)
        if (route.size == 1) {
            val off = distanceMeters(route[0].latitude, route[0].longitude, position.latitude, position.longitude)
            return RouteProgress(0.0, total, off)
        }
        val metersPerDegree = Math.toRadians(1.0) * EARTH_RADIUS_METERS
        val xScale = cos(Math.toRadians(position.latitude)) * metersPerDegree
        fun x(p: LatLon) = (p.longitude - position.longitude) * xScale
        fun y(p: LatLon) = (p.latitude - position.latitude) * metersPerDegree

        var bestOff = Double.MAX_VALUE
        var bestAlong = 0.0
        var legStart = 0.0
        for (i in 1 until route.size) {
            val a = route[i - 1]
            val b = route[i]
            val legLength = distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            val ax = x(a)
            val ay = y(a)
            val dx = x(b) - ax
            val dy = y(b) - ay
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val px = ax + t * dx
            val py = ay + t * dy
            val off = sqrt(px * px + py * py)
            if (off < bestOff) {
                bestOff = off
                bestAlong = legStart + t * legLength
            }
            legStart += legLength
        }
        return RouteProgress(bestAlong, (total - bestAlong).coerceAtLeast(0.0), bestOff)
    }

    /** Douglas-Peucker simplification; keeps the shape within [toleranceMeters]. */
    fun simplify(points: List<LatLon>, toleranceMeters: Double): List<LatLon> {
        if (points.size < 3) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)
        while (stack.isNotEmpty()) {
            val (first, last) = stack.removeLast()
            if (last - first < 2) continue
            val leg = listOf(points[first], points[last])
            var maxOff = -1.0
            var index = -1
            for (i in first + 1 until last) {
                val off = progress(leg, points[i])!!.offRouteMeters
                if (off > maxOff) {
                    maxOff = off
                    index = i
                }
            }
            if (maxOff > toleranceMeters) {
                keep[index] = true
                stack.addLast(first to index)
                stack.addLast(index to last)
            }
        }
        return points.filterIndexed { i, _ -> keep[i] }
    }

    /** Great-circle distance using the haversine formula. */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Total distance of a route; gaps between segments (pauses) are not counted. */
    fun routeDistanceMeters(points: List<RoutePoint>): Double {
        var total = 0.0
        for (i in 1 until points.size) {
            val prev = points[i - 1]
            val cur = points[i]
            if (prev.segment == cur.segment) {
                total += distanceMeters(prev.latitude, prev.longitude, cur.latitude, cur.longitude)
            }
        }
        return total
    }
}

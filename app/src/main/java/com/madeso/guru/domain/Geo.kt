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

object Geo {
    private const val EARTH_RADIUS_METERS = 6_371_008.8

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

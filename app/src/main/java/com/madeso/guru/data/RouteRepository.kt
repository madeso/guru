package com.madeso.guru.data

import com.madeso.guru.data.db.RouteDao
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.RouteSegment
import com.madeso.guru.domain.RouteSegments
import com.madeso.guru.domain.Routing
import com.madeso.guru.domain.SegmentKind
import kotlinx.coroutines.flow.Flow

class RouteRepository(private val dao: RouteDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun observeAll(): Flow<List<RouteEntity>> = dao.observeAll()

    suspend fun get(id: Long): PlannedRoute? {
        val route = dao.get(id) ?: return null
        return PlannedRoute(route.id, route.name, dao.getPoints(id).map { LatLon(it.latitude, it.longitude) })
    }

    /**
     * The segments a route was built from. Routes saved before segments were stored come back
     * as a single segment holding the route line.
     */
    suspend fun getSegments(id: Long): List<RouteSegment> {
        val segments = dao.getSegments(id)
        if (segments.isEmpty()) {
            val line = dao.getPoints(id).map { LatLon(it.latitude, it.longitude) }
            return if (line.isEmpty()) emptyList() else listOf(RouteSegment(SegmentKind.TRACK, Routing.NONE, line, line))
        }
        val points = dao.getSegmentPoints(id).groupBy { it.segmentId }
        return segments.map { segment ->
            val (raw, line) = points[segment.id].orEmpty().partition { it.raw }
            RouteSegment(
                kind = SegmentKind.entries.firstOrNull { it.name == segment.kind } ?: SegmentKind.TRACK,
                routing = Routing.entries.firstOrNull { it.name == segment.routing } ?: Routing.NONE,
                raw = raw.map { LatLon(it.latitude, it.longitude) },
                line = line.map { LatLon(it.latitude, it.longitude) },
            )
        }
    }

    /** Creates the route when [id] is null, otherwise replaces it. Returns the route id. */
    suspend fun save(id: Long?, name: String, segments: List<RouteSegment>): Long {
        val points = RouteSegments.flatten(segments)
        return dao.save(
            RouteEntity(
                id = id ?: 0,
                name = name.trim().ifEmpty { DEFAULT_NAME },
                updatedAt = clock(),
                distanceMeters = Geo.pathDistanceMeters(points),
            ),
            points,
            segments,
        )
    }

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    companion object {
        const val DEFAULT_NAME = "Route"

        /** Tracks often have a point per second; this keeps converted routes compact. */
        private const val TRACK_SIMPLIFY_TOLERANCE_METERS = 3.0

        /** A recorded track as a route segment: the full track is kept as the original input. */
        fun fromTrack(points: List<RoutePoint>): RouteSegment {
            val raw = points.map { LatLon(it.latitude, it.longitude) }
            return RouteSegment(
                SegmentKind.TRACK,
                Routing.NONE,
                raw,
                RouteSegments.straight(SegmentKind.TRACK, raw, TRACK_SIMPLIFY_TOLERANCE_METERS),
            )
        }
    }
}
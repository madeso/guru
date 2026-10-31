package com.madeso.guru.data

import com.madeso.guru.data.db.RouteDao
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RoutePoint
import kotlinx.coroutines.flow.Flow

class RouteRepository(private val dao: RouteDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun observeAll(): Flow<List<RouteEntity>> = dao.observeAll()

    suspend fun get(id: Long): PlannedRoute? {
        val route = dao.get(id) ?: return null
        return PlannedRoute(route.id, route.name, dao.getPoints(id).map { LatLon(it.latitude, it.longitude) })
    }

    /** Creates the route when [id] is null, otherwise replaces it. Returns the route id. */
    suspend fun save(id: Long?, name: String, points: List<LatLon>): Long = dao.save(
        RouteEntity(
            id = id ?: 0,
            name = name.trim().ifEmpty { DEFAULT_NAME },
            updatedAt = clock(),
            distanceMeters = Geo.pathDistanceMeters(points),
        ),
        points,
    )

    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun deleteAll() = dao.deleteAll()

    companion object {
        const val DEFAULT_NAME = "Route"

        /** Tracks often have a point per second; this keeps converted routes compact. */
        private const val TRACK_SIMPLIFY_TOLERANCE_METERS = 3.0

        fun fromTrack(points: List<RoutePoint>): List<LatLon> =
            Geo.simplify(points.map { LatLon(it.latitude, it.longitude) }, TRACK_SIMPLIFY_TOLERANCE_METERS)
    }
}

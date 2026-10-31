package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RouteSegment
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun get(id: Long): RouteEntity?

    @Query("SELECT * FROM route_points WHERE routeId = :routeId ORDER BY position ASC")
    suspend fun getPoints(routeId: Long): List<RoutePointEntity>

    @Query("SELECT * FROM route_segments WHERE routeId = :routeId ORDER BY position ASC")
    suspend fun getSegments(routeId: Long): List<RouteSegmentEntity>

    @Query(
        "SELECT * FROM route_segment_points WHERE segmentId IN " +
            "(SELECT id FROM route_segments WHERE routeId = :routeId) ORDER BY segmentId, raw, position",
    )
    suspend fun getSegmentPoints(routeId: Long): List<RouteSegmentPointEntity>

    @Insert
    suspend fun insertSegment(segment: RouteSegmentEntity): Long

    @Insert
    suspend fun insertSegmentPoints(points: List<RouteSegmentPointEntity>)

    @Query("DELETE FROM route_segments WHERE routeId = :routeId")
    suspend fun deleteSegments(routeId: Long)

    @Insert
    suspend fun insert(route: RouteEntity): Long

    @Update
    suspend fun update(route: RouteEntity)

    @Insert
    suspend fun insertPoints(points: List<RoutePointEntity>)

    @Query("DELETE FROM route_points WHERE routeId = :routeId")
    suspend fun deletePoints(routeId: Long)

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM routes")
    suspend fun deleteAll()

    /** Inserts or replaces a route together with its line and segments and returns its id. */
    @Transaction
    suspend fun save(route: RouteEntity, points: List<LatLon>, segments: List<RouteSegment>): Long {
        val id = if (route.id == 0L) {
            insert(route)
        } else {
            update(route)
            deletePoints(route.id)
            deleteSegments(route.id)
            route.id
        }
        segments.forEachIndexed { index, segment ->
            val segmentId = insertSegment(
                RouteSegmentEntity(routeId = id, position = index, kind = segment.kind.name, routing = segment.routing.name),
            )
            insertSegmentPoints(
                segment.raw.mapIndexed { i, p -> RouteSegmentPointEntity(segmentId = segmentId, raw = true, position = i, latitude = p.latitude, longitude = p.longitude) } +
                    segment.line.mapIndexed { i, p -> RouteSegmentPointEntity(segmentId = segmentId, raw = false, position = i, latitude = p.latitude, longitude = p.longitude) },
            )
        }
        insertPoints(
            points.mapIndexed { i, p ->
                RoutePointEntity(routeId = id, position = i, latitude = p.latitude, longitude = p.longitude)
            },
        )
        return id
    }
}

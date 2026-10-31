package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.madeso.guru.domain.LatLon
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RouteEntity>>

    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun get(id: Long): RouteEntity?

    @Query("SELECT * FROM route_points WHERE routeId = :routeId ORDER BY position ASC")
    suspend fun getPoints(routeId: Long): List<RoutePointEntity>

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

    /** Inserts or replaces a route together with its points and returns its id. */
    @Transaction
    suspend fun save(route: RouteEntity, points: List<LatLon>): Long {
        val id = if (route.id == 0L) {
            insert(route)
        } else {
            update(route)
            deletePoints(route.id)
            route.id
        }
        insertPoints(
            points.mapIndexed { i, p ->
                RoutePointEntity(routeId = id, position = i, latitude = p.latitude, longitude = p.longitude)
            },
        )
        return id
    }
}

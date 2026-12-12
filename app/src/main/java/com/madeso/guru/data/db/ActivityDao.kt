package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.madeso.guru.domain.ActivityType
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activities WHERE endTime IS NOT NULL ORDER BY startTime DESC")
    fun observeFinished(): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activities WHERE endTime IS NOT NULL ORDER BY startTime ASC")
    suspend fun getFinished(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE endTime IS NULL")
    suspend fun getUnfinished(): List<ActivityEntity>

    @Query("SELECT * FROM activities WHERE id = :id")
    fun observe(id: Long): Flow<ActivityEntity?>

    /** Per planned route: how many finished activities followed it, the newest start and the shortest duration. */
    @Query(
        "SELECT routeId, COUNT(*) AS count, MAX(startTime) AS lastStart, MIN(durationMs) AS fastestMs " +
            "FROM activities WHERE routeId IS NOT NULL AND endTime IS NOT NULL GROUP BY routeId",
    )
    fun observeRouteFollowStats(): Flow<List<RouteFollowRow>>

    /** Finished activities that followed planned route [routeId], newest first. */
    @Query("SELECT * FROM activities WHERE routeId = :routeId AND endTime IS NOT NULL ORDER BY startTime DESC")
    fun observeForRoute(routeId: Long): Flow<List<ActivityEntity>>

    /** Activities that have at least one GPS point. */
    @Query("SELECT DISTINCT activityId FROM track_points")
    fun observeIdsWithPoints(): Flow<List<Long>>

    @Query("SELECT * FROM activities WHERE id = :id")
    suspend fun get(id: Long): ActivityEntity?

    @Insert
    suspend fun insert(activity: ActivityEntity): Long

    @Update
    suspend fun update(activity: ActivityEntity)

    @Query("UPDATE activities SET durationMs = :durationMs, distanceMeters = :distanceMeters WHERE id = :id")
    suspend fun updateProgress(id: Long, durationMs: Long, distanceMeters: Double)

    @Query("UPDATE activities SET routeId = :routeId WHERE id IN (:ids)")
    suspend fun setRoute(ids: List<Long>, routeId: Long?)

    @Query("UPDATE activities SET type = :type WHERE id = :id")
    suspend fun updateTypeOnly(id: Long, type: ActivityType)

    @Query("UPDATE activities SET steps = :steps WHERE id = :id")
    suspend fun updateSteps(id: Long, steps: Int)

    @Query("UPDATE activities SET ascentMeters = :ascent, avgCadence = :avgCadence, maxCadence = :maxCadence WHERE id = :id")
    suspend fun updateSensorTotals(id: Long, ascent: Double?, avgCadence: Int?, maxCadence: Int?)

    @Query("DELETE FROM activities WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM activities")
    suspend fun deleteAll()

    @Insert
    suspend fun insertPoint(point: TrackPointEntity): Long

    @Query("SELECT * FROM track_points WHERE activityId = :activityId ORDER BY time ASC, id ASC")
    fun observePoints(activityId: Long): Flow<List<TrackPointEntity>>

    @Query("SELECT * FROM track_points WHERE activityId = :activityId ORDER BY time ASC, id ASC")
    suspend fun getPoints(activityId: Long): List<TrackPointEntity>

    @Insert
    suspend fun insertPoints(points: List<TrackPointEntity>)

    @Insert
    suspend fun insertHeartRate(sample: HeartRateSampleEntity): Long

    @Insert
    suspend fun insertHeartRates(samples: List<HeartRateSampleEntity>)

    @Query("SELECT * FROM heart_rate_samples WHERE activityId = :activityId ORDER BY time ASC, id ASC")
    fun observeHeartRate(activityId: Long): Flow<List<HeartRateSampleEntity>>

    @Query("SELECT * FROM heart_rate_samples WHERE activityId = :activityId ORDER BY time ASC, id ASC")
    suspend fun getHeartRate(activityId: Long): List<HeartRateSampleEntity>

    @Query(
        "SELECT CAST(ROUND(AVG(bpm)) AS INTEGER) AS avg, MAX(bpm) AS max " +
            "FROM heart_rate_samples WHERE activityId = :activityId",
    )
    suspend fun heartRateSummary(activityId: Long): HeartRateSummary

    @Query("SELECT COUNT(*) FROM activities WHERE startTime BETWEEN :from AND :to")
    suspend fun countStartingBetween(from: Long, to: Long): Int

    @Query("DELETE FROM track_points WHERE activityId = :activityId")
    suspend fun deletePoints(activityId: Long)

    @Query("DELETE FROM heart_rate_samples WHERE activityId = :activityId")
    suspend fun deleteHeartRates(activityId: Long)

    @Query("DELETE FROM track_points WHERE activityId = :activityId AND (time < :from OR time > :to)")
    suspend fun deletePointsOutside(activityId: Long, from: Long, to: Long)

    @Query("DELETE FROM heart_rate_samples WHERE activityId = :activityId AND (time < :from OR time > :to)")
    suspend fun deleteHeartRateOutside(activityId: Long, from: Long, to: Long)

    /** Replaces the GPS track of [activity] with [points] and stores the activity (with its new distance). */
    @Transaction
    suspend fun replaceTrack(activity: ActivityEntity, points: List<TrackPointEntity>) {
        deletePoints(activity.id)
        insertPoints(points.map { it.copy(id = 0, activityId = activity.id) })
        update(activity)
    }

    /** Drops GPS points and heart rate samples outside [from]..[to] and stores [trimmed] with the new heart rate summary. */
    @Transaction
    suspend fun applyTrim(trimmed: ActivityEntity, from: Long, to: Long): ActivityEntity {
        deletePointsOutside(trimmed.id, from, to)
        deleteHeartRateOutside(trimmed.id, from, to)
        val heartRate = heartRateSummary(trimmed.id)
        val updated = trimmed.copy(avgHeartRate = heartRate.avg, maxHeartRate = heartRate.max)
        update(updated)
        return updated
    }

    /** Inserts a finished activity with its track and heart rate samples and returns its id. */
    @Transaction
    suspend fun insertComplete(
        activity: ActivityEntity,
        points: List<TrackPointEntity>,
        heartRate: List<HeartRateSampleEntity>,
    ): Long {
        val id = insert(activity)
        insertPoints(points.map { it.copy(activityId = id) })
        insertHeartRates(heartRate.map { it.copy(activityId = id) })
        return id
    }
}

/** One route's row of [ActivityDao.observeRouteFollowStats]. */
data class RouteFollowRow(val routeId: Long, val count: Int, val lastStart: Long, val fastestMs: Long)

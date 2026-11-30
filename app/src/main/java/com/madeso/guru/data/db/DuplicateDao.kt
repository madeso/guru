package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DuplicateDao {
    @Query("SELECT * FROM activity_duplicates ORDER BY foundAt DESC")
    fun observeAll(): Flow<List<ActivityDuplicateEntity>>

    @Query("SELECT * FROM activity_duplicates WHERE activityId = :activityId OR otherActivityId = :activityId ORDER BY foundAt DESC")
    fun observeFor(activityId: Long): Flow<List<ActivityDuplicateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(duplicate: ActivityDuplicateEntity)

    @Query("DELETE FROM activity_duplicates WHERE (activityId = :a AND otherActivityId = :b) OR (activityId = :b AND otherActivityId = :a)")
    suspend fun deletePair(a: Long, b: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMergedSession(session: MergedSessionEntity)

    @Query("UPDATE merged_sessions SET activityId = :to WHERE activityId = :from")
    suspend fun moveMergedSessions(from: Long, to: Long)

    @Query("UPDATE track_points SET activityId = :to WHERE activityId = :from")
    suspend fun movePoints(from: Long, to: Long)

    @Query("UPDATE heart_rate_samples SET activityId = :to WHERE activityId = :from")
    suspend fun moveHeartRates(from: Long, to: Long)

    @Query("DELETE FROM activity_weather WHERE activityId = :activityId")
    suspend fun deleteWeather(activityId: Long)

    @Query("UPDATE activity_weather SET activityId = :to WHERE activityId = :from")
    suspend fun moveWeather(from: Long, to: Long)

    @Query("INSERT OR IGNORE INTO activity_gear (activityId, gearId) SELECT :to, gearId FROM activity_gear WHERE activityId = :from")
    suspend fun copyGear(from: Long, to: Long)

    @Query("SELECT COUNT(*) FROM activity_intervals WHERE activityId = :activityId")
    suspend fun intervalCount(activityId: Long): Int

    @Query("UPDATE activity_intervals SET activityId = :to WHERE activityId = :from")
    suspend fun moveIntervals(from: Long, to: Long)

    @Query("SELECT COUNT(*) FROM plan_event_logs WHERE activityId = :activityId")
    suspend fun planLogCount(activityId: Long): Int

    @Query("UPDATE plan_event_logs SET activityId = :to WHERE activityId = :from")
    suspend fun movePlanLogs(from: Long, to: Long)

    @Query("SELECT COUNT(*) FROM track_points WHERE activityId = :activityId")
    suspend fun pointCount(activityId: Long): Int

    @Query("SELECT COUNT(*) FROM heart_rate_samples WHERE activityId = :activityId")
    suspend fun heartRateCount(activityId: Long): Int
}

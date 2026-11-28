package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Transaction
    @Query("SELECT * FROM plans ORDER BY name COLLATE NOCASE")
    fun observePlans(): Flow<List<PlanWithDetails>>

    @Transaction
    @Query("SELECT * FROM plans WHERE id = :id")
    fun observePlan(id: Long): Flow<PlanWithDetails?>

    @Transaction
    @Query("SELECT * FROM plans WHERE id = :id")
    suspend fun getPlan(id: Long): PlanWithDetails?

    @Insert
    suspend fun insertPlan(plan: PlanEntity): Long

    @Update
    suspend fun updatePlan(plan: PlanEntity)

    @Query("DELETE FROM plans WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("DELETE FROM plans")
    suspend fun deleteAllPlans()

    @Query("SELECT * FROM plan_events WHERE id = :id")
    suspend fun getEvent(id: Long): PlanEventEntity?

    @Insert
    suspend fun insertEvent(event: PlanEventEntity): Long

    @Update
    suspend fun updateEvent(event: PlanEventEntity)

    @Query("DELETE FROM plan_events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT * FROM plan_events WHERE planId = :planId")
    suspend fun getEvents(planId: Long): List<PlanEventEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: PlanEventLogEntity)

    @Query("DELETE FROM plan_event_logs WHERE eventId = :eventId AND occurrence = :occurrence")
    suspend fun deleteLog(eventId: Long, occurrence: Int)

    @Query("DELETE FROM plan_event_logs WHERE eventId IN (:eventIds)")
    suspend fun deleteLogs(eventIds: List<Long>)

    /** Unlinks [activityId] from whatever occurrence it was linked to. */
    @Query("DELETE FROM plan_event_logs WHERE activityId = :activityId")
    suspend fun unlinkActivity(activityId: Long)

    @Query("DELETE FROM plan_event_logs WHERE planId = :planId")
    suspend fun deleteAllLogs(planId: Long)

    @Query("SELECT * FROM plan_event_logs WHERE activityId = :activityId LIMIT 1")
    fun observeLogForActivity(activityId: Long): Flow<PlanEventLogEntity?>

    /** Moves the events of weeks after [after] by [by] weeks. */
    @Query("UPDATE plan_events SET week = week + :by WHERE planId = :planId AND week > :after")
    suspend fun shiftWeeks(planId: Long, after: Int, by: Int)

    @Query("DELETE FROM plan_events WHERE planId = :planId AND week = :week")
    suspend fun deleteWeekEvents(planId: Long, week: Int)

    /** Interval programs that belong to events (hidden) but no event uses any more. */
    @Query("SELECT id FROM interval_programs WHERE hidden = 1 AND id NOT IN (SELECT intervalProgramId FROM plan_events WHERE intervalProgramId IS NOT NULL)")
    suspend fun orphanIntervalIds(): List<Long>

    @Query("DELETE FROM interval_programs WHERE id IN (:ids)")
    suspend fun deleteIntervals(ids: List<Long>)
}

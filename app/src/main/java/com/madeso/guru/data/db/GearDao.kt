package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

private const val USAGE_SELECT =
    "SELECT g.*, COUNT(a.id) AS activityCount, " +
        "g.startDistanceMeters + COALESCE(SUM(a.distanceMeters), 0) AS totalDistanceMeters " +
        "FROM gear g LEFT JOIN activity_gear ag ON ag.gearId = g.id " +
        "LEFT JOIN activities a ON a.id = ag.activityId AND a.endTime IS NOT NULL "

@Dao
interface GearDao {
    @Query(USAGE_SELECT + "GROUP BY g.id ORDER BY g.retired ASC, g.name COLLATE NOCASE ASC")
    fun observeUsage(): Flow<List<GearUsage>>

    @Query(
        USAGE_SELECT + "WHERE g.id IN (SELECT gearId FROM activity_gear WHERE activityId = :activityId) " +
            "GROUP BY g.id ORDER BY g.name COLLATE NOCASE ASC",
    )
    fun observeUsageForActivity(activityId: Long): Flow<List<GearUsage>>

    @Query("SELECT * FROM activity_gear")
    fun observeLinks(): Flow<List<ActivityGearEntity>>

    @Query("SELECT gearId FROM activity_gear WHERE activityId = :activityId")
    suspend fun getGearIds(activityId: Long): List<Long>

    /** Non-retired gear used on the most recent activity of [type] that had any gear. */
    @Query(
        "SELECT ag.gearId FROM activity_gear ag JOIN gear g ON g.id = ag.gearId AND g.retired = 0 " +
            "WHERE ag.activityId = (SELECT a.id FROM activities a " +
            "WHERE a.type = :type AND EXISTS (SELECT 1 FROM activity_gear x WHERE x.activityId = a.id) " +
            "ORDER BY a.startTime DESC LIMIT 1)",
    )
    suspend fun lastGearIdsForType(type: String): List<Long>

    @Insert
    suspend fun insert(gear: GearEntity): Long

    @Update
    suspend fun update(gear: GearEntity)

    @Query("UPDATE gear SET retired = :retired WHERE id = :id")
    suspend fun setRetired(id: Long, retired: Boolean)

    @Query("DELETE FROM gear WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM gear")
    suspend fun deleteAll()

    @Insert
    suspend fun insertLinks(links: List<ActivityGearEntity>)

    @Query("DELETE FROM activity_gear WHERE activityId = :activityId")
    suspend fun deleteLinks(activityId: Long)

    @Transaction
    suspend fun setActivityGear(activityId: Long, gearIds: Collection<Long>) {
        deleteLinks(activityId)
        insertLinks(gearIds.distinct().map { ActivityGearEntity(activityId, it) })
    }
}

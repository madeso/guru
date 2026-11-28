package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HealthSyncDao {
    @Query("SELECT * FROM health_connect_sync WHERE activityId = :activityId")
    fun observe(activityId: Long): Flow<HealthSyncEntity?>

    @Query("SELECT * FROM health_connect_sync WHERE activityId = :activityId")
    suspend fun get(activityId: Long): HealthSyncEntity?

    @Upsert
    suspend fun upsert(sync: HealthSyncEntity)

    @Query("DELETE FROM health_connect_sync WHERE activityId = :activityId")
    suspend fun delete(activityId: Long)

    @Query("DELETE FROM health_connect_sync WHERE direction = 'EXPORTED'")
    suspend fun deleteExported()

    @Query("SELECT * FROM health_connect_sync WHERE direction = 'EXPORTED'")
    suspend fun getExported(): List<HealthSyncEntity>

    @Query("SELECT hcSessionId FROM health_connect_sync WHERE hcSessionId IS NOT NULL")
    suspend fun knownSessionIds(): List<String>

    /** Finished activities that have never been exported, or whose export failed. Imported ones are excluded. */
    @Query(
        "SELECT a.id FROM activities a LEFT JOIN health_connect_sync s ON s.activityId = a.id " +
            "WHERE a.endTime IS NOT NULL AND (s.activityId IS NULL OR (s.direction = 'EXPORTED' AND s.status = 'FAILED')) " +
            "ORDER BY a.startTime ASC",
    )
    fun observePendingExport(): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM health_connect_sync WHERE direction = 'EXPORTED' AND status = 'SYNCED'")
    fun observeExportedCount(): Flow<Int>
}

package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityTypeDao {
    @Query("SELECT * FROM activity_categories ORDER BY position, label")
    fun observeCategories(): Flow<List<ActivityCategoryEntity>>

    @Query("SELECT * FROM activity_types ORDER BY position, label")
    fun observeTypes(): Flow<List<ActivityTypeEntity>>

    @Query("SELECT * FROM health_connect_type_map")
    fun observeImportMap(): Flow<List<HealthConnectTypeMapEntity>>

    @Query("SELECT * FROM activity_categories ORDER BY position, label")
    suspend fun categories(): List<ActivityCategoryEntity>

    @Query("SELECT * FROM activity_types ORDER BY position, label")
    suspend fun types(): List<ActivityTypeEntity>

    @Query("SELECT COUNT(*) FROM activity_types")
    suspend fun typeCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<ActivityCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTypes(types: List<ActivityTypeEntity>)

    @Upsert
    suspend fun upsertCategory(category: ActivityCategoryEntity)

    @Upsert
    suspend fun upsertCategories(categories: List<ActivityCategoryEntity>)

    @Upsert
    suspend fun upsertType(type: ActivityTypeEntity)

    @Upsert
    suspend fun upsertTypes(types: List<ActivityTypeEntity>)

    @Query("DELETE FROM activity_types WHERE `key` = :key")
    suspend fun deleteTypeRow(key: String)

    @Query("DELETE FROM activity_categories WHERE `key` = :key")
    suspend fun deleteCategoryRow(key: String)

    @Upsert
    suspend fun setImportMapping(mapping: HealthConnectTypeMapEntity)

    @Query("DELETE FROM health_connect_type_map WHERE exerciseType = :exerciseType")
    suspend fun clearImportMapping(exerciseType: Int)

    @Query("DELETE FROM health_connect_type_map WHERE activityType = :type")
    suspend fun clearImportMappingsTo(type: String)

    @Query("SELECT COUNT(*) FROM activities WHERE type = :type")
    suspend fun activityCount(type: String): Int

    @Query("SELECT COUNT(*) FROM start_presets WHERE type = :type")
    suspend fun presetCount(type: String): Int

    @Query("SELECT COUNT(*) FROM plan_events WHERE activityType = :type")
    suspend fun planEventCount(type: String): Int

    @Query("UPDATE activities SET type = :to WHERE type = :from")
    suspend fun moveActivities(from: String, to: String)

    @Query("UPDATE start_presets SET type = :to WHERE type = :from")
    suspend fun movePresets(from: String, to: String)

    @Query("UPDATE plan_events SET activityType = :to WHERE activityType = :from")
    suspend fun movePlanEvents(from: String, to: String)

    @Query("UPDATE activity_types SET categoryKey = :to WHERE categoryKey = :from")
    suspend fun moveTypesToCategory(from: String, to: String)

    /** Deletes type [key], moving everything that uses it to [replacement]. */
    @Transaction
    suspend fun deleteType(key: String, replacement: String) {
        moveActivities(key, replacement)
        movePresets(key, replacement)
        movePlanEvents(key, replacement)
        clearImportMappingsTo(key)
        deleteTypeRow(key)
    }

    /** Deletes category [key], moving its types to [replacement]. */
    @Transaction
    suspend fun deleteCategory(key: String, replacement: String) {
        moveTypesToCategory(key, replacement)
        deleteCategoryRow(key)
    }
}
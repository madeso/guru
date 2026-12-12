package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TimeEstimateDao {
    @Query("SELECT * FROM time_estimate_profiles ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TimeEstimateProfileEntity>>

    @Upsert
    suspend fun upsert(profile: TimeEstimateProfileEntity): Long

    @Insert
    suspend fun insertAll(profiles: List<TimeEstimateProfileEntity>)

    @Query("DELETE FROM time_estimate_profiles WHERE id = :id")
    suspend fun delete(id: Long)
}

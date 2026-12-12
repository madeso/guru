package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TimeEstimateDao {
    @Transaction
    @Query("SELECT * FROM time_estimate_profiles ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TimeEstimateProfileWithBreaks>>

    @Transaction
    @Query("SELECT * FROM time_estimate_profiles WHERE id = :id")
    suspend fun get(id: Long): TimeEstimateProfileWithBreaks?

    @Upsert
    suspend fun upsert(profile: TimeEstimateProfileEntity): Long

    @Insert
    suspend fun insertBreaks(breaks: List<TimeEstimateBreakEntity>)

    @Query("DELETE FROM time_estimate_breaks WHERE profileId = :profileId")
    suspend fun deleteBreaks(profileId: Long)

    @Query("DELETE FROM time_estimate_profiles WHERE id = :id")
    suspend fun delete(id: Long)

    /** Inserts or updates [profile] and replaces its breaks; returns its id. */
    @Transaction
    suspend fun save(profile: TimeEstimateProfileEntity, breaks: List<TimeEstimateBreakEntity>): Long {
        val inserted = upsert(profile)
        val id = if (profile.id == 0L) inserted else profile.id
        deleteBreaks(id)
        insertBreaks(breaks.mapIndexed { i, b -> b.copy(id = 0, profileId = id, position = i) })
        return id
    }
}

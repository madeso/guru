package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineAreaDao {
    @Query("SELECT * FROM offline_areas ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<OfflineAreaEntity>>

    @Query("SELECT * FROM offline_areas WHERE id = :id")
    suspend fun get(id: Long): OfflineAreaEntity?

    @Query("SELECT * FROM offline_areas WHERE status = 'DOWNLOADING'")
    suspend fun getDownloading(): List<OfflineAreaEntity>

    @Insert
    suspend fun insert(area: OfflineAreaEntity): Long

    @Update
    suspend fun update(area: OfflineAreaEntity)

    @Query("DELETE FROM offline_areas WHERE id = :id")
    suspend fun delete(id: Long)
}

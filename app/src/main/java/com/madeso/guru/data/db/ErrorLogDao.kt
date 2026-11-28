package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ErrorLogDao {
    @Query("SELECT * FROM error_log ORDER BY time DESC, id DESC")
    fun observeAll(): Flow<List<ErrorLogEntity>>

    @Query("SELECT COUNT(*) FROM error_log")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM error_log ORDER BY time DESC, id DESC")
    suspend fun getAll(): List<ErrorLogEntity>

    @Query("SELECT * FROM error_log WHERE id = :id")
    suspend fun get(id: Long): ErrorLogEntity?

    @Insert
    suspend fun insert(entry: ErrorLogEntity): Long

    /** Keeps the newest [keep] entries. */
    @Query("DELETE FROM error_log WHERE id NOT IN (SELECT id FROM error_log ORDER BY time DESC, id DESC LIMIT :keep)")
    suspend fun prune(keep: Int)

    @Query("DELETE FROM error_log WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM error_log")
    suspend fun deleteAll()
}

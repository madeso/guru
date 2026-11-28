package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncRunDao {
    @Transaction
    @Query("SELECT * FROM sync_runs ORDER BY startedAt DESC, id DESC")
    fun observeAll(): Flow<List<SyncRunWithItems>>

    @Transaction
    @Query("SELECT * FROM sync_runs WHERE id = :id")
    fun observe(id: Long): Flow<SyncRunWithItems?>

    @Transaction
    @Query("SELECT * FROM sync_runs WHERE id = :id")
    suspend fun get(id: Long): SyncRunWithItems?

    @Insert
    suspend fun insertRun(run: SyncRunEntity): Long

    @Insert
    suspend fun insertItems(items: List<SyncRunItemEntity>)

    @Query("UPDATE sync_runs SET revertedBy = :revertedBy WHERE id = :id")
    suspend fun markReverted(id: Long, revertedBy: Long)

    /** Keeps the newest [keep] runs; their items go with them. */
    @Query("DELETE FROM sync_runs WHERE id NOT IN (SELECT id FROM sync_runs ORDER BY startedAt DESC, id DESC LIMIT :keep)")
    suspend fun prune(keep: Int)

    @Query("DELETE FROM sync_runs")
    suspend fun deleteAll()
}

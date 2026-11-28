package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface IntervalDao {
    @Query("SELECT * FROM interval_types ORDER BY name COLLATE NOCASE")
    fun observeTypes(): Flow<List<IntervalTypeEntity>>

    @Query("SELECT * FROM interval_types")
    suspend fun getTypes(): List<IntervalTypeEntity>

    @Upsert
    suspend fun upsertType(type: IntervalTypeEntity): Long

    @Insert
    suspend fun insertTypes(types: List<IntervalTypeEntity>)

    @Query("DELETE FROM interval_types WHERE id = :id")
    suspend fun deleteType(id: Long)

    @Query("DELETE FROM interval_programs")
    suspend fun deleteAllPrograms()

    @Query("DELETE FROM interval_types")
    suspend fun deleteAllTypes()

    @Transaction
    @Query("SELECT * FROM interval_programs WHERE hidden = 0 ORDER BY name COLLATE NOCASE")
    fun observePrograms(): Flow<List<IntervalProgramWithSections>>

    @Transaction
    @Query("SELECT * FROM interval_programs WHERE id = :id")
    suspend fun getProgram(id: Long): IntervalProgramWithSections?

    @Insert
    suspend fun insertProgram(program: IntervalProgramEntity): Long

    @androidx.room.Update
    suspend fun updateProgram(program: IntervalProgramEntity)

    @Query("DELETE FROM interval_programs WHERE id = :id")
    suspend fun deleteProgram(id: Long)

    @Query("DELETE FROM interval_sections WHERE programId = :programId")
    suspend fun deleteSections(programId: Long)

    @Insert
    suspend fun insertSections(sections: List<IntervalSectionEntity>)

    /** Stores [program] with exactly [sections], in order; returns its id. */
    @Transaction
    suspend fun saveProgram(program: IntervalProgramEntity, sections: List<IntervalSectionEntity>): Long {
        val id = if (program.id == 0L) insertProgram(program) else program.id.also { updateProgram(program) }
        deleteSections(id)
        insertSections(sections.mapIndexed { i, s -> s.copy(id = 0, programId = id, position = i) })
        return id
    }

    @Query("SELECT * FROM activity_intervals WHERE activityId = :activityId ORDER BY position")
    fun observeActivityIntervals(activityId: Long): Flow<List<ActivityIntervalEntity>>

    @Insert
    suspend fun insertActivityInterval(interval: ActivityIntervalEntity)
}

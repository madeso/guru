package com.madeso.guru.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.madeso.guru.domain.ActivityType
import kotlinx.coroutines.flow.Flow

/**
 * Named start options for the Track screen. [routeId] and [gearIds] are not foreign keys, so a
 * deleted route or gear item can be reported when the preset is used.
 */
@Entity(tableName = "start_presets")
data class StartPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** [com.madeso.guru.domain.DisplayIcon] id; empty for the activity type's icon. */
    val icon: String,
    val type: ActivityType,
    val routeId: Long? = null,
    /** Comma separated gear ids, see [com.madeso.guru.domain.StartPresets.encodeGearIds]. */
    val gearIds: String = "",
    val createdAt: Long,
    /** Interval program, not a foreign key so a deleted program can be reported. */
    @ColumnInfo(defaultValue = "NULL") val intervalId: Long? = null,
    /** [com.madeso.guru.domain.ActivityGoals.encode]d goal; empty for none. */
    @ColumnInfo(defaultValue = "") val goal: String = "",
    /** Start countdown to switch to; null keeps the current one. */
    @ColumnInfo(defaultValue = "NULL") val countdownSeconds: Int? = null,
    /** Encouragement on or off; null keeps the current setting. */
    @ColumnInfo(defaultValue = "NULL") val encouragement: Boolean? = null,
    /** With [encouragement] on: how often; null keeps the current setting, 0 turns that kind off. */
    @ColumnInfo(defaultValue = "NULL") val encouragementDistanceMeters: Int? = null,
    @ColumnInfo(defaultValue = "NULL") val encouragementMinutes: Int? = null,
)

@Dao
interface StartPresetDao {
    @Query("SELECT * FROM start_presets ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<StartPresetEntity>>

    @Query("SELECT * FROM start_presets WHERE id = :id")
    suspend fun get(id: Long): StartPresetEntity?

    @Upsert
    suspend fun upsert(preset: StartPresetEntity): Long

    @Query("DELETE FROM start_presets WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM start_presets")
    suspend fun deleteAll()
}

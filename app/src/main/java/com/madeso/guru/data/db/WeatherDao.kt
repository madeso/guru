package com.madeso.guru.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WeatherDao {
    @Query("SELECT * FROM activity_weather WHERE activityId = :activityId")
    fun observe(activityId: Long): Flow<ActivityWeatherEntity?>

    @Query("SELECT * FROM activity_weather")
    fun observeAll(): Flow<List<ActivityWeatherEntity>>

    @Upsert
    suspend fun upsert(weather: ActivityWeatherEntity)

    @Query("DELETE FROM activity_weather WHERE activityId = :activityId")
    suspend fun delete(activityId: Long)
}

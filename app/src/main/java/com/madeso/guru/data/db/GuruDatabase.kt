package com.madeso.guru.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.madeso.guru.domain.ActivityType

class Converters {
    @TypeConverter
    fun fromActivityType(type: ActivityType): String = type.name

    @TypeConverter
    fun toActivityType(name: String): ActivityType =
        ActivityType.entries.firstOrNull { it.name == name } ?: ActivityType.OTHER
}

@Database(
    entities = [
        ActivityEntity::class,
        TrackPointEntity::class,
        HeartRateSampleEntity::class,
        RouteEntity::class,
        RoutePointEntity::class,
        RouteSegmentEntity::class,
        RouteSegmentPointEntity::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
@TypeConverters(Converters::class)
abstract class GuruDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun routeDao(): RouteDao

    companion object {
        fun create(context: Context): GuruDatabase =
            Room.databaseBuilder(context, GuruDatabase::class.java, "guru.db").build()
    }
}

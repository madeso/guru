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
        GearEntity::class,
        ActivityGearEntity::class,
        HealthSyncEntity::class,
        StartPresetEntity::class,
        ErrorLogEntity::class,
        SyncRunEntity::class,
        SyncRunItemEntity::class,
        ActivityWeatherEntity::class,
        OfflineAreaEntity::class,
    ],
    version = 17,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 10, to = 11),
        AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16),
        AutoMigration(from = 16, to = 17),
    ],
)
@TypeConverters(Converters::class)
abstract class GuruDatabase : RoomDatabase() {
    abstract fun activityDao(): ActivityDao
    abstract fun routeDao(): RouteDao
    abstract fun gearDao(): GearDao
    abstract fun healthSyncDao(): HealthSyncDao
    abstract fun startPresetDao(): StartPresetDao
    abstract fun errorLogDao(): ErrorLogDao
    abstract fun syncRunDao(): SyncRunDao
    abstract fun weatherDao(): WeatherDao
    abstract fun offlineAreaDao(): OfflineAreaDao

    companion object {
        fun create(context: Context): GuruDatabase =
            Room.databaseBuilder(context, GuruDatabase::class.java, "guru.db").build()
    }
}

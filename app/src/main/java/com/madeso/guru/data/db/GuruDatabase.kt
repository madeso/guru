package com.madeso.guru.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import androidx.room.migration.Migration
import com.madeso.guru.domain.StartPresets
import androidx.sqlite.db.SupportSQLiteDatabase
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.DisplayIcons

class Converters {
    @TypeConverter
    fun fromActivityType(type: ActivityType): String = type.name

    @TypeConverter
    fun toActivityType(name: String): ActivityType = ActivityType(name)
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
        IntervalTypeEntity::class,
        IntervalProgramEntity::class,
        IntervalSectionEntity::class,
        ActivityIntervalEntity::class,
        PlanEntity::class,
        PlanEventEntity::class,
        PlanEventLogEntity::class,
        ActivityDuplicateEntity::class,
        MergedSessionEntity::class,
        ActivityCategoryEntity::class,
        ActivityTypeEntity::class,
        HealthConnectTypeMapEntity::class,
        TimeEstimateProfileEntity::class,
        TimeEstimateBreakEntity::class,
    ],
    version = 30,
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
        AutoMigration(from = 17, to = 18),
        AutoMigration(from = 19, to = 20),
        AutoMigration(from = 20, to = 21),
        AutoMigration(from = 21, to = 22),
        AutoMigration(from = 22, to = 23),
        AutoMigration(from = 23, to = 24),
        AutoMigration(from = 24, to = 25),
        AutoMigration(from = 25, to = 26, spec = GuruDatabase.PresetIconsSpec::class),
        AutoMigration(from = 26, to = 27),
        AutoMigration(from = 27, to = 28),
        AutoMigration(from = 28, to = 29),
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
    abstract fun intervalDao(): IntervalDao
    abstract fun planDao(): PlanDao
    abstract fun duplicateDao(): DuplicateDao
    abstract fun activityTypeDao(): ActivityTypeDao
    abstract fun timeEstimateDao(): TimeEstimateDao

    /** Adds the preset interval, goal and countdown, and moves preset icons from enum names to [DisplayIcon] ids. */
    class PresetIconsSpec : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) {
            db.execSQL(DisplayIcons.legacyUpdateSql("start_presets", "icon", StartPresets.LEGACY_ICONS))
        }
    }

    companion object {
        fun create(context: Context): GuruDatabase =
            Room.databaseBuilder(context, GuruDatabase::class.java, "guru.db").addMigrations(MIGRATION_18_19, MIGRATION_29_30).build()

        /**
         * Time estimation breaks become a list (`time_estimate_breaks`): the profile's break every N minutes, break
         * every N meters and its fixed breaks (one row each) move there, and the profile keeps only name, icon and
         * speed. The old table is copied aside first, so the new one can be created without the old columns.
         */
        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE `_time_estimate_profiles_old` AS SELECT * FROM `time_estimate_profiles`")
                db.execSQL("DROP TABLE `time_estimate_profiles`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `time_estimate_profiles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `icon` TEXT, `speedMetersPerSecond` REAL NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO `time_estimate_profiles` (`id`, `name`, `icon`, `speedMetersPerSecond`) " +
                        "SELECT `id`, `name`, `icon`, `speedMetersPerSecond` FROM `_time_estimate_profiles_old`",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `time_estimate_breaks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`profileId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `basis` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, `lengthSeconds` INTEGER NOT NULL, FOREIGN KEY(`profileId`) " +
                        "REFERENCES `time_estimate_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_time_estimate_breaks_profileId` ON `time_estimate_breaks` (`profileId`)")
                val insert = "INSERT INTO `time_estimate_breaks` (`profileId`, `position`, `repeat`, `basis`, `amount`, `lengthSeconds`) "
                db.execSQL(
                    insert + "SELECT `id`, 0, 'EVERY', 'TIME', `breakEveryMinutes` * 60.0, `timeBreakSeconds` " +
                        "FROM `_time_estimate_profiles_old` WHERE `breakEveryMinutes` > 0 AND `timeBreakSeconds` > 0",
                )
                db.execSQL(
                    insert + "SELECT `id`, 1, 'EVERY', 'DISTANCE', `breakEveryMeters`, `distanceBreakSeconds` " +
                        "FROM `_time_estimate_profiles_old` WHERE `breakEveryMeters` > 0 AND `distanceBreakSeconds` > 0",
                )
                // One row per fixed break.
                db.execSQL(
                    "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 1000) " +
                        insert + "SELECT p.`id`, 1 + n.i, 'FIXED', 'TIME', 0, p.`fixedBreakSeconds` " +
                        "FROM `_time_estimate_profiles_old` p JOIN n ON n.i <= p.`fixedBreaks` WHERE p.`fixedBreakSeconds` > 0",
                )
                db.execSQL("DROP TABLE `_time_estimate_profiles_old`")
            }
        }

        /** No schema change: gear and section type icons move from enum names to [DisplayIcon] ids. */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(DisplayIcons.legacyUpdateSql("gear", "icon", DisplayIcons.LEGACY_GEAR))
                db.execSQL(DisplayIcons.legacyUpdateSql("interval_types", "icon", DisplayIcons.LEGACY_INTERVAL))
            }
        }
    }
}

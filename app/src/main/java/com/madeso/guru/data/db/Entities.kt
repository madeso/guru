package com.madeso.guru.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.ErrorReport

@Entity(tableName = "activities")
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: ActivityType,
    /** Wall clock start time in epoch millis. */
    val startTime: Long,
    /** Wall clock end time in epoch millis, null while the activity is still being tracked. */
    val endTime: Long?,
    /** Active (non-paused) duration. */
    val durationMs: Long,
    val distanceMeters: Double,
    val avgHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    /** Null when the step counter was not used. */
    val steps: Int? = null,
    /** Estimated kcal, set when the activity finishes. */
    val calories: Double? = null,
    /** Planned route followed while tracking; may point to a route that has since been deleted. */
    val routeId: Long? = null,
    /** Metres climbed, from the phone's barometer; null without one. */
    val ascentMeters: Double? = null,
    /** Steps per minute while moving (standing still doesn't lower it); null without the step counter. */
    val avgCadence: Int? = null,
    val maxCadence: Int? = null,
)

/** Shoes, bikes and other equipment whose usage is tracked across activities. */
@Entity(tableName = "gear")
data class GearEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** [com.madeso.guru.domain.GearKind] name. */
    val kind: String,
    /** Distance the gear was used before it was added to the app. */
    val startDistanceMeters: Double = 0.0,
    /** Optional distance after which the gear should be replaced. */
    val retireAtMeters: Double? = null,
    /** Retired gear is kept for history but no longer offered when starting an activity. */
    val retired: Boolean = false,
    val createdAt: Long,
    /** [com.madeso.guru.domain.DisplayIcon] id; null shows the kind's icon. */
    val icon: String? = null,
)

/** Gear used during an activity; an activity can use several items (e.g. a bike and shoes). */
@Entity(
    tableName = "activity_gear",
    primaryKeys = ["activityId", "gearId"],
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GearEntity::class,
            parentColumns = ["id"],
            childColumns = ["gearId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("gearId")],
)
data class ActivityGearEntity(val activityId: Long, val gearId: Long)

/** Gear with its total distance (start distance plus finished activities) and activity count. */
data class GearUsage(
    @Embedded val gear: GearEntity,
    val activityCount: Int,
    val totalDistanceMeters: Double,
)

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Epoch millis of the last save. */
    val updatedAt: Long,
    val distanceMeters: Double,
)

@Entity(
    tableName = "route_points",
    foreignKeys = [
        ForeignKey(
            entity = RouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("routeId")],
)
data class RoutePointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routeId: Long,
    /** Order of the point within the route. */
    val position: Int,
    val latitude: Double,
    val longitude: Double,
)

/**
 * The input a planned route was built from. `route_points` holds the resulting line; segments keep
 * how each part was entered (kind, routing) and its original points so it can be converted again.
 */
@Entity(
    tableName = "route_segments",
    foreignKeys = [
        ForeignKey(
            entity = RouteEntity::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("routeId")],
)
data class RouteSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routeId: Long,
    /** Order of the segment within the route. */
    val position: Int,
    /** [com.madeso.guru.domain.SegmentKind] name. */
    val kind: String,
    /** [com.madeso.guru.domain.Routing] name. */
    val routing: String,
)

@Entity(
    tableName = "route_segment_points",
    foreignKeys = [
        ForeignKey(
            entity = RouteSegmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["segmentId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("segmentId")],
)
data class RouteSegmentPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val segmentId: Long,
    /** True for the original input, false for the converted line. */
    val raw: Boolean,
    val position: Int,
    val latitude: Double,
    val longitude: Double,
)

@Entity(
    tableName = "heart_rate_samples",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("activityId")],
)
data class HeartRateSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long,
    /** Wall clock time in epoch millis. */
    val time: Long,
    val bpm: Int,
)

data class HeartRateSummary(val avg: Int?, val max: Int?)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("activityId")],
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long,
    /** Incremented on every resume so pauses split the route into separate segments. */
    val segment: Int,
    val time: Long,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    val accuracy: Float?,
    val speed: Float?,
)

/** Health Connect sync state of an activity: exported from Guru or imported from another app. */
@Entity(
    tableName = "health_connect_sync",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("hcSessionId")],
)
data class HealthSyncEntity(
    @PrimaryKey val activityId: Long,
    /** [HealthSyncEntity.EXPORTED] or [HealthSyncEntity.IMPORTED]. */
    val direction: String,
    /** [HealthSyncEntity.SYNCED] or [HealthSyncEntity.FAILED]. */
    val status: String,
    /** Comma separated [com.madeso.guru.domain.HealthDataType] names that were written or read. */
    val types: String = "",
    /** Comma separated `TYPE:recordId` pairs of records Guru wrote, used to remove them again. */
    val recordIds: String = "",
    /** Health Connect id of the exercise session. */
    val hcSessionId: String? = null,
    /** App that recorded an imported activity. */
    val sourceApp: String? = null,
    val syncedAt: Long,
    val error: String? = null,
    /** When the user last asked Health Connect for an imported workout's route; null if never. */
    val routeRequestedAt: Long? = null,
    /** Health Connect exercise type an imported workout had in the source app. */
    val sourceExerciseType: Int? = null,
    /** Title the source app gave an imported workout, if any. */
    val sourceTitle: String? = null,
    /** Session the route of a combined workout came from, when it isn't [hcSessionId]; Get route asks for this one. */
    val routeSessionId: String? = null,
    /** Data a combined workout took from other apps than [sourceApp] ([com.madeso.guru.domain.HealthSync.encodeParts]). */
    val sourceParts: String? = null,
    /** Device and recording method an imported workout came from ([com.madeso.guru.domain.HealthImport.deviceLabel]). */
    val sourceDevice: String? = null,
) {
    companion object {
        const val EXPORTED = "EXPORTED"
        const val IMPORTED = "IMPORTED"
        const val SYNCED = "SYNCED"
        const val FAILED = "FAILED"
    }
}

/** An error or exception recorded for the troubleshooting screen. Not linked to other tables. */
@Entity(tableName = "error_log", indices = [Index("time")])
data class ErrorLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val source: String,
    val message: String,
    val exception: String? = null,
    val stackTrace: String? = null,
    val details: String? = null,
) {
    fun toReport() = ErrorReport(id, time, source, message, exception, stackTrace, details)
}

/** One Health Connect sync run (an export, import or removal), kept for the sync history screen. */
@Entity(tableName = "sync_runs", indices = [Index("startedAt")])
data class SyncRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** [com.madeso.guru.domain.SyncOperation] name. */
    val operation: String,
    /** [com.madeso.guru.domain.SyncTrigger] name. */
    val trigger: String,
    val startedAt: Long,
    val finishedAt: Long,
    /** Error that stopped the whole run, e.g. a missing permission. */
    val error: String? = null,
    /** Sessions an import skipped because they were already in Guru. */
    val skipped: Int = 0,
    /** Run this one reverted. */
    val revertOf: Long? = null,
    /** Run that reverted this one. */
    val revertedBy: Long? = null,
)

/** What a sync run did to one activity. The activity isn't a foreign key, so history outlives deletions. */
@Entity(
    tableName = "sync_run_items",
    foreignKeys = [
        ForeignKey(
            entity = SyncRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["runId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("runId")],
)
data class SyncRunItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val runId: Long = 0,
    val activityId: Long?,
    /** Type and start of the activity when the run happened, so deleted activities can still be described. */
    /** [ActivityType] name. */
    val activityType: String?,
    val activityStart: Long?,
    /** [com.madeso.guru.domain.SyncAction] name. */
    val action: String,
    /** Comma separated [com.madeso.guru.domain.HealthDataType] names. */
    val types: String = "",
    /** Error for a failed item, or the reason an item was skipped. */
    val message: String? = null,
    /** Something that worked but needs the user's attention, e.g. an import that fell back to Other. */
    val warning: String? = null,
)

data class SyncRunWithItems(
    @Embedded val run: SyncRunEntity,
    @Relation(parentColumn = "id", entityColumn = "runId")
    val items: List<SyncRunItemEntity>,
)

/** Weather during an activity, looked up from Open-Meteo or entered by hand. */
@Entity(
    tableName = "activity_weather",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class ActivityWeatherEntity(
    @PrimaryKey val activityId: Long,
    /** WMO weather code. */
    val weatherCode: Int? = null,
    val temperatureC: Double? = null,
    val feelsLikeC: Double? = null,
    val windSpeedMps: Double? = null,
    val windGustMps: Double? = null,
    val windDirectionDegrees: Int? = null,
    /** [com.madeso.guru.domain.WeatherSource] name. */
    val source: String,
    val updatedAt: Long,
) {
    fun toWeather() = com.madeso.guru.domain.ActivityWeather(
        code = weatherCode,
        temperatureC = temperatureC,
        feelsLikeC = feelsLikeC,
        windSpeedMps = windSpeedMps,
        windGustMps = windGustMps,
        windDirectionDegrees = windDirectionDegrees,
        source = com.madeso.guru.domain.WeatherSource.entries.firstOrNull { it.name == source }
            ?: com.madeso.guru.domain.WeatherSource.MANUAL,
    )
}

/** A map area downloaded for offline use; its tiles are in the osmdroid archive [fileName] in the map folder. */
@Entity(tableName = "offline_areas")
data class OfflineAreaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val providerId: String,
    val providerName: String,
    val tileUrl: String,
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double,
    val minZoom: Int,
    val maxZoom: Int,
    val tileCount: Long,
    val downloadedTiles: Long = 0,
    val failedTiles: Long = 0,
    val sizeBytes: Long = 0,
    /** [OfflineAreaEntity.DOWNLOADING], [COMPLETE], [FAILED] or [CANCELLED]. */
    val status: String,
    val updatedAt: Long,
    val fileName: String,
) {
    companion object {
        const val DOWNLOADING = "DOWNLOADING"
        const val COMPLETE = "COMPLETE"
        const val FAILED = "FAILED"
        const val CANCELLED = "CANCELLED"
    }
}

/** A kind of interval section, such as Run or Walk. */
@Entity(tableName = "interval_types")
data class IntervalTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** ARGB color of the section on the interval bar. */
    val color: Int,
    /** [com.madeso.guru.domain.DisplayIcon] id, or null for none. */
    val icon: String? = null,
    /** Spoken when a section of this type starts, if voice prompts are on. */
    val prompt: String? = null,
)

@Entity(tableName = "interval_programs")
data class IntervalProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    /** True for a plan event's own interval, which isn't listed with the other intervals. */
    @ColumnInfo(defaultValue = "0") val hidden: Boolean = false,
)

/** One section of an interval program; either [durationMs] or [distanceMeters] is set. */
@Entity(
    tableName = "interval_sections",
    foreignKeys = [
        ForeignKey(entity = IntervalProgramEntity::class, parentColumns = ["id"], childColumns = ["programId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = IntervalTypeEntity::class, parentColumns = ["id"], childColumns = ["typeId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("programId"), Index("typeId")],
)
data class IntervalSectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long = 0,
    val position: Int,
    val typeId: Long?,
    val durationMs: Long? = null,
    val distanceMeters: Double? = null,
    val minHeartRate: Int? = null,
    val maxHeartRate: Int? = null,
    /** Seconds per km. */
    val minPace: Double? = null,
    val maxPace: Double? = null,
    /** Show the pace target as a speed. */
    @ColumnInfo(defaultValue = "0") val paceAsSpeed: Boolean = false,
)

data class IntervalProgramWithSections(
    @Embedded val program: IntervalProgramEntity,
    @Relation(parentColumn = "id", entityColumn = "programId")
    val sections: List<IntervalSectionEntity>,
)

/** A section done during an activity, for the interval table on its page. Names are copied, so edits don't change history. */
@Entity(
    tableName = "activity_intervals",
    foreignKeys = [
        ForeignKey(entity = ActivityEntity::class, parentColumns = ["id"], childColumns = ["activityId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("activityId")],
)
data class ActivityIntervalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activityId: Long,
    val position: Int,
    val name: String,
    val color: Int,
    val startTime: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    val avgHeartRate: Int? = null,
    /** False for the section that was still running when the activity ended. */
    val completed: Boolean = true,
)

/** A training plan: weeks of events. Followed when [startEpochDay] (the first day of week 1) is set. */
@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    /** Number of weeks, so empty weeks can exist. */
    val weeks: Int = 1,
    val startEpochDay: Long? = null,
    /** Offer today's events as start presets while following. */
    @ColumnInfo(defaultValue = "1") val autoPresets: Boolean = true,
    /** Where suggested weekdays were moved when following, [com.madeso.guru.domain.PlanDays] encoded; null keeps them. */
    val dayChoices: String? = null,
)

/**
 * One event in week [week] (1-based) of a plan: on [dayOfWeek] (ISO, 1 = Monday) at an optional [timeMinutes],
 * or, without a day, [timesPerWeek] times any day of the week. [intervalProgramId] is the event's own hidden
 * interval.
 */
@Entity(
    tableName = "plan_events",
    foreignKeys = [
        ForeignKey(entity = PlanEntity::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(
            entity = IntervalProgramEntity::class,
            parentColumns = ["id"],
            childColumns = ["intervalProgramId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("planId"), Index("intervalProgramId")],
)
data class PlanEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val week: Int,
    val position: Int = 0,
    val title: String? = null,
    /** [com.madeso.guru.domain.ActivityType] name. */
    val activityType: String,
    val dayOfWeek: Int? = null,
    val timeMinutes: Int? = null,
    val timesPerWeek: Int = 1,
    val intervalProgramId: Long? = null,
    val notes: String = "",
)

/**
 * What happened to occurrence [occurrence] of an event while following: done (with the activity, when tracked
 * from the plan) or skipped. Missed isn't stored; it follows from the date.
 */
@Entity(
    tableName = "plan_event_logs",
    foreignKeys = [
        ForeignKey(entity = PlanEntity::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PlanEventEntity::class, parentColumns = ["id"], childColumns = ["eventId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ActivityEntity::class, parentColumns = ["id"], childColumns = ["activityId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("planId"), Index(value = ["eventId", "occurrence"], unique = true), Index("activityId")],
)
data class PlanEventLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val eventId: Long,
    val occurrence: Int,
    /** [com.madeso.guru.domain.PlanEventStatus] name. */
    val status: String,
    val activityId: Long? = null,
    val at: Long,
)

data class PlanWithDetails(
    @Embedded val plan: PlanEntity,
    @Relation(parentColumn = "id", entityColumn = "planId") val events: List<PlanEventEntity>,
    @Relation(parentColumn = "id", entityColumn = "planId") val logs: List<PlanEventLogEntity>,
)

/**
 * Activity [activityId], imported from Health Connect, may be the same workout as [otherActivityId], which was
 * already in Guru. Nothing is merged until the user compares them; dismissing deletes the row.
 */
@Entity(
    tableName = "activity_duplicates",
    primaryKeys = ["activityId", "otherActivityId"],
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["otherActivityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("otherActivityId")],
)
data class ActivityDuplicateEntity(
    val activityId: Long,
    val otherActivityId: Long,
    val overlapPercent: Int,
    val foundAt: Long,
)

/**
 * Health Connect workout [hcSessionId] that was merged into activity [activityId], so an import doesn't bring
 * it back. Deleting the activity deletes the row, like the sync row of an imported activity.
 */
@Entity(
    tableName = "merged_sessions",
    foreignKeys = [
        ForeignKey(
            entity = ActivityEntity::class,
            parentColumns = ["id"],
            childColumns = ["activityId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("activityId")],
)
data class MergedSessionEntity(
    @PrimaryKey val hcSessionId: String,
    val activityId: Long,
    val app: String?,
    val mergedAt: Long,
)

/** A user-editable activity category; [position] orders the categories. */
@Entity(tableName = "activity_categories")
data class ActivityCategoryEntity(
    @PrimaryKey val key: String,
    val label: String,
    val icon: String,
    val position: Int,
)

/**
 * A user-editable activity type. [key] is what activities, presets and plans store and never changes; [formula]
 * is an [com.madeso.guru.domain.EnergyFormula] name and [exerciseType] the Health Connect type it is exported as.
 */
@Entity(tableName = "activity_types")
data class ActivityTypeEntity(
    @PrimaryKey val key: String,
    val label: String,
    val categoryKey: String,
    val icon: String,
    val met: Double,
    val showsSpeed: Boolean,
    val countsSteps: Boolean,
    val formula: String,
    val exerciseType: Int,
    val position: Int,
)

/** The Guru type a Health Connect exercise type is imported as, when the user chose one. */
@Entity(tableName = "health_connect_type_map")
data class HealthConnectTypeMapEntity(
    @PrimaryKey val exerciseType: Int,
    val activityType: String,
)

/** A time estimation profile: speed used to estimate how long a route takes, with its breaks (see `domain/TimeEstimates.kt`). */
@Entity(tableName = "time_estimate_profiles")
data class TimeEstimateProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** [com.madeso.guru.domain.DisplayIcon] id; null shows the default icon. */
    val icon: String? = null,
    val speedMetersPerSecond: Double,
)

/** One break of a time estimation profile, in the order the user listed them. */
@Entity(
    tableName = "time_estimate_breaks",
    foreignKeys = [
        ForeignKey(
            entity = TimeEstimateProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profileId")],
)
data class TimeEstimateBreakEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val position: Int,
    /** [com.madeso.guru.domain.BreakRepeat] name. */
    val repeat: String,
    /** [com.madeso.guru.domain.BreakBasis] name. */
    val basis: String,
    /** Seconds of moving time or meters, by [basis]. */
    val amount: Double,
    val lengthSeconds: Int,
)

/** A profile with its breaks. */
data class TimeEstimateProfileWithBreaks(
    @Embedded val profile: TimeEstimateProfileEntity,
    @Relation(parentColumn = "id", entityColumn = "profileId") val breaks: List<TimeEstimateBreakEntity>,
)

package com.madeso.guru.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.madeso.guru.domain.ActivityType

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

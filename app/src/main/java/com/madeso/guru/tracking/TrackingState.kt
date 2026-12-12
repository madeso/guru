package com.madeso.guru.tracking

import android.os.SystemClock
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.BodyProfile
import com.madeso.guru.domain.Energy
import com.madeso.guru.domain.GpsFix
import com.madeso.guru.domain.HeartRateEnergy
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.RouteFollowStatus
import com.madeso.guru.domain.PlannedSection
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.SatelliteCounts
import com.madeso.guru.domain.SensorReadings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TrackingState {
    data object Idle : TrackingState

    /**
     * Counting down before an activity of [type] starts: [remaining] seconds of [total] left, 0 showing "Go".
     * The service already runs in the foreground, so locking the screen or leaving the app doesn't stop it.
     */
    data class Countdown(val type: ActivityType, val remaining: Int, val total: Int) : TrackingState

    data class Active(
        val activityId: Long,
        val type: ActivityType,
        val startTime: Long,
        val paused: Boolean,
        /** Active time accumulated before the current running stretch. */
        val accumulatedMs: Long,
        /** [SystemClock.elapsedRealtime] when tracking last started/resumed, null while paused. */
        val resumedAtElapsed: Long?,
        val segment: Int,
        val distanceMeters: Double,
        val points: List<RoutePoint>,
        /** Latest fix from the location provider, null before the first one and while paused. */
        val fix: GpsFix? = null,
        /** GNSS satellites, null when the platform doesn't report them (e.g. before the first status). */
        val satellites: SatelliteCounts? = null,
        /** Null when no heart rate sensor is used for this activity. */
        val heartRate: HeartRateStatus? = null,
        /** Steps while not paused, null when the step counter is not used. */
        val steps: Int? = null,
        /** Steps per minute over the last minute; null without the step counter or while not walking. */
        val cadence: Int? = null,
        /** Readings of the phone's environment sensors; only shown, not stored. */
        val sensors: SensorReadings = SensorReadings(),
        /** The interval being followed, if any. */
        val interval: IntervalStatus? = null,
        /** The goal set when starting, for an activity without an interval. */
        val goal: GoalStatus? = null,
        /** Body data captured at start for calorie estimates. */
        val profile: BodyProfile = BodyProfile(),
        val heartRateEnergy: HeartRateEnergy = HeartRateEnergy.ZERO,
        /** Planned route being followed, drawn on the live map. */
        val route: PlannedRoute? = null,
        /** Where the user is on [route]; null before the first fix or without a route. */
        val routeStatus: RouteFollowStatus? = null,
    ) : TrackingState {
        val lastAccuracy: Float? get() = fix?.accuracyMeters

        fun elapsedMs(now: Long = SystemClock.elapsedRealtime()): Long =
            accumulatedMs + (resumedAtElapsed?.let { now - it } ?: 0L)

        fun calories(now: Long = SystemClock.elapsedRealtime()): Double =
            Energy.calories(type, profile, elapsedMs(now), distanceMeters, heartRateEnergy)
    }
}

/**
 * Following an interval: [index] is the current section ([IntervalPlan.sections] size once all are done), and
 * [progress] is the active time and distance since it started.
 */
data class IntervalStatus(
    val plan: IntervalPlan,
    val index: Int,
    val progress: Intervals.Progress,
    val sectionStartElapsed: Long,
    val sectionStartDistance: Double,
    val sectionStartTime: Long,
) {
    val finished: Boolean get() = index >= plan.sections.size
    val current: PlannedSection? get() = plan.sections.getOrNull(index)
}

/** A start screen goal while tracking; [reached] once its time and distance were. */
data class GoalStatus(val goal: ActivityGoal, val reached: Boolean = false)

/** The Bluetooth heart rate sensor: its latest reading, and the average and max of the stored (not paused) samples. */
data class HeartRateStatus(
    val sensorName: String,
    val connected: Boolean = false,
    val bpm: Int? = null,
    val averageBpm: Int? = null,
    val maxBpm: Int? = null,
)

class TrackingStateHolder {
    private val mutableState = MutableStateFlow<TrackingState>(TrackingState.Idle)
    val state: StateFlow<TrackingState> = mutableState.asStateFlow()

    internal var value: TrackingState
        get() = mutableState.value
        set(v) {
            mutableState.value = v
        }
}

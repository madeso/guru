package com.madeso.guru.tracking

import android.os.SystemClock
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.RoutePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TrackingState {
    data object Idle : TrackingState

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
        val lastAccuracy: Float?,
        /** Null when no heart rate sensor is used for this activity. */
        val heartRate: HeartRateStatus? = null,
    ) : TrackingState {
        fun elapsedMs(now: Long = SystemClock.elapsedRealtime()): Long =
            accumulatedMs + (resumedAtElapsed?.let { now - it } ?: 0L)
    }
}

data class HeartRateStatus(val sensorName: String, val connected: Boolean = false, val bpm: Int? = null)

class TrackingStateHolder {
    private val mutableState = MutableStateFlow<TrackingState>(TrackingState.Idle)
    val state: StateFlow<TrackingState> = mutableState.asStateFlow()

    internal var value: TrackingState
        get() = mutableState.value
        set(v) {
            mutableState.value = v
        }
}

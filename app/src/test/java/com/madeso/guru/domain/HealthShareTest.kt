package com.madeso.guru.domain

import androidx.health.connect.client.records.ExerciseSessionRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class HealthShareTest {
    private val session = HealthDataType.SESSION
    private val route = HealthDataType.ROUTE

    @Test
    fun shareState() {
        assertEquals(ShareState.OFF, HealthSync.shareState(route, setOf(session), setOf(session, route)))
        assertEquals(ShareState.NOT_ALLOWED, HealthSync.shareState(route, setOf(session, route), setOf(session)))
        assertEquals(ShareState.NEEDS_SESSIONS, HealthSync.shareState(route, setOf(session, route), setOf(route)))
        assertEquals(ShareState.SHARED, HealthSync.shareState(route, setOf(session, route), setOf(session, route)))
        assertEquals(ShareState.SHARED, HealthSync.shareState(session, setOf(session), setOf(session)))
    }

    @Test
    fun toggleKeepsSessionsIncluded() {
        assertEquals(setOf(session, route), HealthSync.toggle(emptySet(), route, on = true))
        assertEquals(setOf(session), HealthSync.toggle(setOf(session, route), route, on = false))
        assertEquals(emptySet<HealthDataType>(), HealthSync.toggle(setOf(session, route), session, on = false))
    }

    @Test
    fun exerciseTypesFromOtherApps() {
        assertEquals("Walking", HealthSync.exerciseTypeName(ExerciseSessionRecord.EXERCISE_TYPE_WALKING))
        assertEquals("Running treadmill", HealthSync.exerciseTypeName(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL))
        assertEquals("Health Connect exercise type 999", HealthSync.exerciseTypeName(999))
        assertEquals(ActivityType.RUN, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
        assertEquals(ActivityType.WALK, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_WALKING))
        assertEquals(ActivityType.CYCLE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_BIKING))
        assertEquals(ActivityType.HIKE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_HIKING))
        assertEquals(ActivityType.ICE_SKATE, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_ICE_SKATING))
        assertEquals(ActivityType.OTHER, HealthSync.activityType(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL))
    }

    @Test
    fun importWarningOnlyForOther() {
        assertEquals(null, HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_RUNNING))
        assertEquals(
            "Guru has no type matching \"Swimming pool\", so it was imported as Other",
            HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL),
        )
        assertEquals(
            "The source app didn't say what kind of workout this was, so it was imported as Other",
            HealthSync.importWarning(ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT),
        )
    }

    @Test
    fun warningsShowInRunStatusAndSummary() {
        assertEquals(SyncStatus.WARNINGS, SyncHistory.status(listOf(SyncAction.IMPORTED), null, warnings = 1))
        assertEquals(SyncStatus.SUCCESS, SyncHistory.status(listOf(SyncAction.IMPORTED), null, warnings = 0))
        assertEquals(SyncStatus.PARTIAL, SyncHistory.status(listOf(SyncAction.IMPORTED, SyncAction.FAILED), null, warnings = 1))
        assertEquals("2 imported, 1 warning", SyncHistory.summary(listOf(SyncAction.IMPORTED, SyncAction.IMPORTED), warnings = 1))
    }
}

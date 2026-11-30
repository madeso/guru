package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityGoalTest {
    private val goal = ActivityGoal(timeMs = 1_800_000, distanceMeters = 5000.0)

    @Test
    fun isReached_needsEveryEnd() {
        assertFalse(ActivityGoals.isReached(goal, 1_800_000, 4999.0))
        assertFalse(ActivityGoals.isReached(goal, 1_799_999, 5000.0))
        assertTrue(ActivityGoals.isReached(goal, 1_800_000, 5000.0))
        assertTrue(ActivityGoals.isReached(ActivityGoal(distanceMeters = 5000.0), 0, 5001.0))
    }

    @Test
    fun isReached_neverWithoutTimeOrDistance() {
        assertFalse(ActivityGoals.isReached(ActivityGoal(heartRate = TargetRange(140.0, 160.0)), 10_000_000, 99_999.0))
    }

    @Test
    fun encodeDecode_roundTrip() {
        val full = ActivityGoal(1_800_000, 5000.0, TargetRange(140.0, null), TargetRange(144.0, 180.0), paceAsSpeed = true)
        assertEquals(full, ActivityGoals.decode(ActivityGoals.encode(full)))
        assertEquals(goal, ActivityGoals.decode(ActivityGoals.encode(goal)))
    }

    @Test
    fun decode_nothingSetOrMalformed_isNull() {
        assertNull(ActivityGoals.decode(ActivityGoals.encode(ActivityGoal())))
        assertNull(ActivityGoals.decode("garbage"))
        assertNull(ActivityGoals.decode(null))
    }

    @Test
    fun hoursMinutes_roundTrip() {
        assertEquals(5_400_000L, ActivityGoals.parseHoursMinutes("1:30"))
        assertEquals("1:30", ActivityGoals.hoursMinutesInput(5_400_000))
        assertEquals("0:45", ActivityGoals.hoursMinutesInput(2_700_000))
        assertNull(ActivityGoals.parseHoursMinutes(""))
        assertNull(ActivityGoals.parseHoursMinutes("0:00"))
    }
}

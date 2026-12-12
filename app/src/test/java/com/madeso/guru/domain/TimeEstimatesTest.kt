package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeEstimatesTest {
    private val fourKmh = 4.0 / 3.6

    @Test
    fun movingOnly() {
        val e = TimeEstimates.estimate(TimeEstimateProfile(name = "Walk", speedMetersPerSecond = fourKmh), 8_000.0)!!
        assertEquals(7_200, e.movingSeconds)
        assertEquals(0, e.breakCount)
        assertEquals(7_200, e.totalSeconds)
    }

    @Test
    fun timeBreaksFallOnlyBeforeTheEnd() {
        val profile = TimeEstimateProfile(name = "Hike", speedMetersPerSecond = fourKmh, breakEveryMinutes = 60, timeBreakSeconds = 600)
        // Exactly two hours of moving: one break at the hour, none at the finish.
        assertEquals(1, TimeEstimates.estimate(profile, 8_000.0)!!.breakCount)
        // A little more: the second hour mark is passed.
        val e = TimeEstimates.estimate(profile, 8_100.0)!!
        assertEquals(2, e.breakCount)
        assertEquals(1_200, e.breakSeconds)
        // Less than an hour: no breaks.
        assertEquals(0, TimeEstimates.estimate(profile, 3_000.0)!!.breakCount)
    }

    @Test
    fun distanceAndFixedBreaksAddUp() {
        val profile = TimeEstimateProfile(
            name = "Ride",
            speedMetersPerSecond = 5.0,
            breakEveryMeters = 5_000.0,
            distanceBreakSeconds = 300,
            fixedBreaks = 1,
            fixedBreakSeconds = 1_800,
        )
        val e = TimeEstimates.estimate(profile, 12_000.0)!!
        assertEquals(2_400, e.movingSeconds)
        assertEquals(3, e.breakCount)
        assertEquals(2 * 300 + 1_800L, e.breakSeconds)
        assertEquals(2_400 + 2_400L, e.totalSeconds)
    }

    @Test
    fun fixedBreaksEvenForAnEmptyRoute() {
        val profile = TimeEstimateProfile(name = "x", speedMetersPerSecond = 1.0, breakEveryMinutes = 1, timeBreakSeconds = 60, fixedBreaks = 2, fixedBreakSeconds = 60)
        val e = TimeEstimates.estimate(profile, 0.0)!!
        assertEquals(2, e.breakCount)
        assertEquals(120, e.totalSeconds)
    }

    @Test
    fun invalidSpeedHasNoEstimate() {
        assertNull(TimeEstimates.estimate(TimeEstimateProfile(name = "x", speedMetersPerSecond = 0.0), 1_000.0))
    }

    @Test
    fun speedRoundTrip() {
        val mps = TimeEstimates.parseSpeed("4,5", UnitSystem.METRIC)!!
        assertEquals(1.25, mps, 1e-9)
        assertEquals("4.5", TimeEstimates.speedInput(mps, UnitSystem.METRIC))
        assertEquals("10", TimeEstimates.speedInput(TimeEstimates.parseSpeed("10", UnitSystem.IMPERIAL)!!, UnitSystem.IMPERIAL))
        assertNull(TimeEstimates.parseSpeed("0", UnitSystem.METRIC))
    }

    @Test
    fun formatting() {
        assertEquals("2 h 35 min", TimeEstimates.formatTotal(2 * 3600 + 35 * 60L))
        assertEquals("40 min", TimeEstimates.formatTotal(40 * 60L))
        assertEquals("1 h 15 min", TimeEstimates.formatLength(75 * 60L))
        assertEquals("45 s", TimeEstimates.formatLength(45))
        assertEquals("10 min every 1 h", TimeEstimates.describe(
            TimeEstimateProfile(name = "x", speedMetersPerSecond = fourKmh, breakEveryMinutes = 60, timeBreakSeconds = 600),
            UnitSystem.METRIC,
        ).substringAfter(" • "))
    }
}

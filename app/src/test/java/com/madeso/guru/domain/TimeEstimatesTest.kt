package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeEstimatesTest {
    private val fourKmh = 4.0 / 3.6
    private fun profile(vararg breaks: PlannedBreak, speed: Double = fourKmh) =
        TimeEstimateProfile(name = "x", speedMetersPerSecond = speed, breaks = breaks.toList())

    @Test
    fun movingOnly() {
        val e = TimeEstimates.estimate(profile(), 8_000.0)!!
        assertEquals(7_200, e.movingSeconds)
        assertEquals(0, e.breakCount)
        assertEquals(7_200, e.totalSeconds)
    }

    @Test
    fun everyHourFallsOnlyBeforeTheEnd() {
        val p = profile(PlannedBreak(BreakRepeat.EVERY, BreakBasis.TIME, 3_600.0, 600))
        // Exactly two hours of moving: one break at the hour, none at the finish.
        assertEquals(1, TimeEstimates.estimate(p, 8_000.0)!!.breakCount)
        val e = TimeEstimates.estimate(p, 8_100.0)!!
        assertEquals(2, e.breakCount)
        assertEquals(1_200, e.breakSeconds)
        assertEquals(0, TimeEstimates.estimate(p, 3_000.0)!!.breakCount)
    }

    @Test
    fun atBreaksCountOnceWhenReached() {
        val p = profile(
            PlannedBreak(BreakRepeat.AT, BreakBasis.TIME, 3 * 3_600.0, 1_800),
            PlannedBreak(BreakRepeat.AT, BreakBasis.DISTANCE, 5_000.0, 300),
        )
        // 4 km: one hour, neither reached.
        assertEquals(0, TimeEstimates.estimate(p, 4_000.0)!!.breakCount)
        // 8 km: two hours, past 5 km only.
        assertEquals(300, TimeEstimates.estimate(p, 8_000.0)!!.breakSeconds)
        // 16 km: four hours, both.
        val e = TimeEstimates.estimate(p, 16_000.0)!!
        assertEquals(2, e.breakCount)
        assertEquals(2_100, e.breakSeconds)
        // At 0 is at the start, so any route has it.
        assertEquals(1, TimeEstimates.estimate(profile(PlannedBreak(BreakRepeat.AT, BreakBasis.DISTANCE, 0.0, 60)), 100.0)!!.breakCount)
    }

    @Test
    fun everyDistanceAndFixedAddUp() {
        val p = profile(
            PlannedBreak(BreakRepeat.EVERY, BreakBasis.DISTANCE, 5_000.0, 300),
            PlannedBreak(BreakRepeat.FIXED, lengthSeconds = 1_800),
            speed = 5.0,
        )
        val e = TimeEstimates.estimate(p, 12_000.0)!!
        assertEquals(2_400, e.movingSeconds)
        assertEquals(3, e.breakCount)
        assertEquals(2 * 300 + 1_800L, e.breakSeconds)
    }

    @Test
    fun fixedBreaksEvenForAnEmptyRoute() {
        val p = profile(
            PlannedBreak(BreakRepeat.EVERY, BreakBasis.TIME, 60.0, 60),
            PlannedBreak(BreakRepeat.FIXED, lengthSeconds = 60),
            PlannedBreak(BreakRepeat.FIXED, lengthSeconds = 60),
            speed = 1.0,
        )
        val e = TimeEstimates.estimate(p, 0.0)!!
        assertEquals(2, e.breakCount)
        assertEquals(120, e.totalSeconds)
    }

    @Test
    fun invalidSpeedHasNoEstimate() {
        assertNull(TimeEstimates.estimate(profile(speed = 0.0), 1_000.0))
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
        assertEquals(
            "4 km/h • 10 min every 1 h • 30 min at 3 h • 5 min at 10 km • 30 min fixed",
            TimeEstimates.describe(
                profile(
                    PlannedBreak(BreakRepeat.EVERY, BreakBasis.TIME, 3_600.0, 600),
                    PlannedBreak(BreakRepeat.AT, BreakBasis.TIME, 3 * 3_600.0, 1_800),
                    PlannedBreak(BreakRepeat.AT, BreakBasis.DISTANCE, 10_000.0, 300),
                    PlannedBreak(BreakRepeat.FIXED, lengthSeconds = 1_800),
                ),
                UnitSystem.METRIC,
            ),
        )
    }
}

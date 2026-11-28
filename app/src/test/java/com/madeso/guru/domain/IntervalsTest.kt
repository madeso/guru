package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntervalsTest {
    private fun time(minutes: Double) = SectionGoal.Time((minutes * 60_000).toLong())

    @Test
    fun barWeights_allTimed_byTime() {
        val w = Intervals.barWeights(listOf(time(4.0), time(1.0)))
        assertEquals(0.8f, w[0], 1e-4f)
        assertEquals(0.2f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_allDistance_byDistance() {
        val w = Intervals.barWeights(listOf(SectionGoal.Distance(300.0), SectionGoal.Distance(100.0)))
        assertEquals(0.75f, w[0], 1e-4f)
        assertEquals(0.25f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_mixed_convertsDistanceAtNominalPace() {
        // 1 km at 6:00/km counts as 6 minutes, next to 2 minutes.
        val w = Intervals.barWeights(listOf(SectionGoal.Distance(1000.0), time(2.0)))
        assertEquals(0.75f, w[0], 1e-4f)
        assertEquals(0.25f, w[1], 1e-4f)
    }

    @Test
    fun barWeights_emptyOrZero() {
        assertTrue(Intervals.barWeights(emptyList()).isEmpty())
        assertEquals(listOf(0.5f, 0.5f), Intervals.barWeights(listOf(SectionGoal.Time(0), SectionGoal.Time(0))))
    }

    @Test
    fun progress_timeGoal() {
        val goal = time(2.0)
        val half = Intervals.Progress(60_000, 500.0)
        assertFalse(Intervals.isDone(goal, half))
        assertEquals(0.5f, Intervals.fraction(goal, half), 1e-4f)
        assertEquals("01:00 left", Intervals.remaining(goal, half, UnitSystem.METRIC))
        assertTrue(Intervals.isDone(goal, Intervals.Progress(120_000, 0.0)))
        assertEquals("00:00 left", Intervals.remaining(goal, Intervals.Progress(130_000, 0.0), UnitSystem.METRIC))
    }

    @Test
    fun progress_distanceGoal() {
        val goal = SectionGoal.Distance(400.0)
        val p = Intervals.Progress(999_000, 80.0)
        assertFalse(Intervals.isDone(goal, p))
        assertEquals(0.2f, Intervals.fraction(goal, p), 1e-4f)
        assertEquals("320 m left", Intervals.remaining(goal, p, UnitSystem.METRIC))
        assertTrue(Intervals.isDone(goal, Intervals.Progress(0, 400.0)))
    }

    @Test
    fun status_againstRange() {
        val range = TargetRange(140.0, 160.0)
        assertEquals(TargetStatus.BELOW, Intervals.status(130.0, range))
        assertEquals(TargetStatus.IN_RANGE, Intervals.status(150.0, range))
        assertEquals(TargetStatus.ABOVE, Intervals.status(170.0, range))
        assertEquals(TargetStatus.IN_RANGE, Intervals.status(500.0, TargetRange(min = 140.0)))
        assertNull(Intervals.status(null, range))
        assertNull(Intervals.status(150.0, TargetRange()))
    }

    @Test
    fun parseTime_formats() {
        assertEquals(90_000L, Intervals.parseTime("1:30"))
        assertEquals(3_723_000L, Intervals.parseTime("1:02:03"))
        assertEquals(240_000L, Intervals.parseTime("4"))
        assertEquals(90_000L, Intervals.parseTime("1,5"))
        assertNull(Intervals.parseTime("1:75"))
        assertNull(Intervals.parseTime("0"))
        assertNull(Intervals.parseTime("abc"))
        assertNull(Intervals.parseTime(""))
    }

    @Test
    fun pace_parseAndFormat() {
        assertEquals(330.0, Intervals.parsePace("5:30", UnitSystem.METRIC)!!, 1e-9)
        val perKm = Intervals.parsePace("8:00", UnitSystem.IMPERIAL)!!
        assertEquals(480 / 1.609344, perKm, 1e-9)
        assertEquals("8:00 /mi", Intervals.formatPace(perKm, UnitSystem.IMPERIAL))
        assertEquals("5:30 /km", Intervals.formatPace(330.0, UnitSystem.METRIC))
    }

    @Test
    fun paceSecondsPerKm_needsDistance() {
        assertNull(Intervals.paceSecondsPerKm(60_000, 10.0))
        assertEquals(300.0, Intervals.paceSecondsPerKm(150_000, 500.0)!!, 1e-9)
    }

    @Test
    fun announcement_onlyNonBlankPrompt() {
        val section = PlannedSection("Run", 0, "Run!", time(1.0), TargetRange(), TargetRange())
        assertEquals("Run!", Intervals.announcement(section))
        assertNull(Intervals.announcement(section.copy(prompt = " ")))
        assertNull(Intervals.announcement(section.copy(prompt = null)))
    }
}

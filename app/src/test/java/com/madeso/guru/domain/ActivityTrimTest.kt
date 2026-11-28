package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityTrimTest {
    // A straight line north, one point a minute, about 111 m apart (0.001° latitude).
    private fun line(segment: Int, minutes: IntRange) =
        minutes.map { TimedPoint(it * 60_000L, 59.0 + it * 0.001, 18.0, segment) }

    @Test
    fun noPausesScalesByTime() {
        val points = line(0, 0..10)
        val result = ActivityTrim.trim(0, 600_000, 600_000, 1_000.0, points, 120_000, 480_000)
        assertEquals(120_000, result.start)
        assertEquals(480_000, result.end)
        assertEquals(360_000, result.durationMs)
        assertEquals(0.6, result.activeFraction, 1e-9)
        assertEquals(600.0, result.distanceMeters, 1e-6)
    }

    @Test
    fun pausesDontCountAsActiveTime() {
        // Active 0-4 min, paused 4-6, active 6-10: 8 minutes of 10 were tracked.
        val points = line(0, 0..4) + line(1, 6..10)
        val intervals = ActivityTrim.activeIntervals(0, 600_000, points)
        assertEquals(480_000, ActivityTrim.activeMillis(intervals, 0, 600_000))
        // Cutting everything before 5 min removes 4 active minutes, not 5.
        val result = ActivityTrim.trim(0, 600_000, 480_000, 800.0, points, 300_000, 600_000)
        assertEquals(240_000, result.durationMs)
        assertEquals(0.5, result.activeFraction, 1e-9)
    }

    @Test
    fun rangeIsClampedToTheActivity() {
        val result = ActivityTrim.trim(0, 600_000, 600_000, 1_000.0, line(0, 0..10), -5_000, 900_000)
        assertEquals(0, result.start)
        assertEquals(600_000, result.end)
        assertEquals(600_000, result.durationMs)
    }

    @Test
    fun withoutPointsTheWholeActivityIsActive() {
        val result = ActivityTrim.trim(0, 600_000, 600_000, 1_000.0, emptyList(), 0, 300_000)
        assertEquals(300_000, result.durationMs)
        assertEquals(500.0, result.distanceMeters, 1e-9)
    }
}

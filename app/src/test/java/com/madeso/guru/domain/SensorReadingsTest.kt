package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SensorReadingsTest {
    @Test
    fun barometricAltitude() {
        assertEquals(0.0, Barometer.altitudeMeters(1013.25), 0.01)
        // About 8.3 m per hPa near sea level.
        assertEquals(83.0, Barometer.altitudeMeters(1003.25), 1.5)
    }

    @Test
    fun ascentIgnoresNoiseAndDescents() {
        val counter = AscentCounter(thresholdMeters = 2.0)
        listOf(100.0, 101.0, 100.5, 101.5, 103.0, 102.0, 106.0, 90.0, 95.0).forEach(counter::add)
        // 100 -> 103 (3 m), a dip to 102 -> 106 (4 m), down to 90, then 90 -> 95 (5 m); the wobbles below 2 m don't count.
        assertEquals(12.0, counter.ascentMeters, 1e-9)
    }

    @Test
    fun climbingWhilePausedIsNotCounted() {
        val counter = AscentCounter(thresholdMeters = 2.0)
        counter.add(100.0)
        counter.restart()
        counter.add(150.0)
        counter.add(151.0)
        assertEquals(0.0, counter.ascentMeters, 1e-9)
    }

    @Test
    fun cadence() {
        val meter = CadenceMeter(windowMs = 60_000)
        assertNull(meter.add(0, 1_000))
        assertNull(meter.add(5_000, 1_014))
        // 40 steps in 15 s is 160 steps per minute.
        assertEquals(160, meter.add(15_000, 1_040))
        // A minute without steps: no longer walking.
        assertNull(meter.current(90_000))
    }

    @Test
    fun cadenceStatsSkipStandingStill() {
        val stats = CadenceStats()
        listOf(160, null, null, 170, 150, null).forEach(stats::add)
        assertEquals(160, stats.average)
        assertEquals(170, stats.max)
        assertNull(CadenceStats().average)
    }
}

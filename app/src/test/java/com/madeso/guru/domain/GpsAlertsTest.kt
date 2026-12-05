package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GpsAlertsTest {
    @Test
    fun nothingBeforeTheFirstFix() {
        val watch = GpsSignalWatch(10_000)
        assertNull(watch.check(60_000, null))
    }

    @Test
    fun lostOnceThenRegainedOnce() {
        val watch = GpsSignalWatch(10_000)
        assertNull(watch.check(5_000, 0))
        assertEquals(GpsSignalEvent.LOST, watch.check(10_001, 0))
        assertNull(watch.check(30_000, 0))
        assertEquals(GpsSignalEvent.REGAINED, watch.check(31_000, 30_500))
        assertNull(watch.check(32_000, 31_500))
    }

    @Test
    fun resetForgetsTheLostSignal() {
        val watch = GpsSignalWatch(10_000)
        assertEquals(GpsSignalEvent.LOST, watch.check(20_000, 0))
        watch.reset()
        assertNull(watch.check(21_000, 20_500))
    }

    @Test
    fun lostTakesAtLeastTwoGpsIntervals() {
        assertEquals(20_000, GpsAlerts.lostAfterMs(20, 5))
        assertEquals(60_000, GpsAlerts.lostAfterMs(20, 30))
    }

    @Test
    fun customSeconds() {
        assertEquals(45, GpsAlerts.parseSeconds(" 45 "))
        assertNull(GpsAlerts.parseSeconds("4"))
        assertNull(GpsAlerts.parseSeconds("601"))
        assertEquals("45 s", GpsAlerts.secondsLabel(45))
        assertEquals("1 min", GpsAlerts.secondsLabel(60))
        assertEquals("90 s", GpsAlerts.secondsLabel(90))
    }
}

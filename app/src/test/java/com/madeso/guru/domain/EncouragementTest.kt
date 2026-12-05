package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncouragementTest {
    private val stats = EncouragementStats(
        activity = "Run",
        elapsedMs = 16 * 60_000L + 20_000L,
        meters = 3000.0,
        lapMs = 5 * 60_000L + 30_000L,
        lapMeters = 1000.0,
        heartRate = 152,
        averageHeartRate = 147,
        calories = 230.6,
    )

    @Test
    fun fillsInTheValues() {
        assertEquals(
            "3 kilometers, 16 minutes 20 seconds. Pace 5 minutes 30 seconds per kilometer, heart rate 152. Go Run!",
            Encouragement.render("{distance}, {time}. Pace {lap_pace}, heart rate {heart_rate}. Go {activity}!", stats),
        )
        assertEquals("231 calories", Encouragement.render("{calories} calories", stats))
    }

    @Test
    fun bracketsDropPartsWithUnknownValues() {
        val noSensor = stats.copy(heartRate = null)
        assertEquals("3 kilometers. Keep it up!", Encouragement.render("{distance}. [Heart rate {heart_rate}.] Keep it up!", noSensor))
        assertEquals("3 kilometers. Heart rate 152. Keep it up!", Encouragement.render("{distance}. [Heart rate {heart_rate}.] Keep it up!", stats))
    }

    @Test
    fun unknownValuesOutsideBracketsAreSaidAsNothing() {
        assertEquals("Heart rate.", Encouragement.render("Heart rate {heart_rate} .", stats.copy(heartRate = null)))
        assertEquals("x", Encouragement.render("x {nope}", stats))
    }

    @Test
    fun paceAndSpeedNeedSomeDistance() {
        assertNull(Encouragement.pace(60_000, 5.0, UnitSystem.METRIC))
        assertEquals("6 minutes per kilometer", Encouragement.pace(6 * 60_000L, 1000.0, UnitSystem.METRIC))
        assertEquals("10 kilometers per hour", Encouragement.speed(6 * 60_000L, 1000.0, UnitSystem.METRIC))
        assertEquals("6 miles per hour", Encouragement.speed(10 * 60_000L, 1609.344, UnitSystem.IMPERIAL))
    }

    @Test
    fun distancesInTheUsersUnits() {
        assertEquals("0.5 km", Encouragement.distanceLabel(500, UnitSystem.METRIC))
        assertEquals("0.25 mi", Encouragement.distanceLabel(402, UnitSystem.IMPERIAL))
        assertEquals("1 mi", Encouragement.distanceLabel(1609, UnitSystem.IMPERIAL))
        assertEquals("Off", Encouragement.distanceLabel(0, UnitSystem.METRIC))
        assertEquals(1500, Encouragement.parseDistance("1,5", UnitSystem.METRIC))
        assertEquals(3219, Encouragement.parseDistance("2", UnitSystem.IMPERIAL))
        assertNull(Encouragement.parseDistance("0", UnitSystem.METRIC))
        assertNull(Encouragement.parseDistance("abc", UnitSystem.METRIC))
    }

    @Test
    fun scheduleFiresOncePerMarkEvenWhenSeveralPass() {
        val schedule = EncouragementSchedule(1000.0, 0)
        assertFalse(schedule.due(60_000, 999.0))
        assertTrue(schedule.due(61_000, 1000.0))
        assertFalse(schedule.due(62_000, 1500.0))
        // A jump past two marks gives one encouragement, and the next is at the following mark.
        assertTrue(schedule.due(63_000, 3100.0))
        assertFalse(schedule.due(64_000, 3900.0))
        assertTrue(schedule.due(65_000, 4000.0))
    }

    @Test
    fun scheduleCombinesDistanceAndTime() {
        val schedule = EncouragementSchedule(1000.0, 5 * 60_000L)
        assertTrue(schedule.due(5 * 60_000L, 900.0))
        assertTrue(schedule.due(5 * 60_000L + 1_000, 1000.0))
        assertFalse(schedule.due(6 * 60_000L, 1100.0))
        assertFalse(EncouragementSchedule(0.0, 0).enabled)
    }

    @Test
    fun lapsCoverTheStretchSinceThePreviousOne() {
        val schedule = EncouragementSchedule(1000.0, 0)
        assertEquals(300_000L to 1000.0, schedule.lap(300_000, 1000.0))
        assertEquals(330_000L to 1000.0, schedule.lap(630_000, 2000.0))
    }

    @Test
    fun theDefaultTextReadsWell() {
        assertEquals(
            "3 kilometers, 16 minutes 20 seconds. Average pace 5 minutes 27 seconds per kilometer. Heart rate 152. Keep it up!",
            Encouragement.render(Encouragement.DEFAULT_TEXT, stats),
        )
        assertEquals(
            "3 kilometers, 16 minutes 20 seconds. Average pace 5 minutes 27 seconds per kilometer. Keep it up!",
            Encouragement.render(Encouragement.DEFAULT_TEXT, stats.copy(heartRate = null)),
        )
    }
}

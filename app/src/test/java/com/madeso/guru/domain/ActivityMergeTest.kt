package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityMergeTest {
    private fun info(points: Int = 0, samples: Int = 0, distance: Double = 0.0, steps: Int? = null, weather: Boolean = false) =
        MergeInfo(points, samples, null, distance, steps, null, null, null, weather)

    @Test
    fun defaultTakesEachPartFromTheSideThatHasMoreOfIt() {
        val recorded = info(points = 500, samples = 10, distance = 5_000.0, weather = true)
        val watch = info(samples = 900, distance = 5_100.0, steps = 6_000)
        val choice = ActivityMerge.defaultChoice(recorded, watch)
        assertEquals(MergeSide.FIRST, choice[MergePart.BASE])
        assertEquals(MergeSide.FIRST, choice[MergePart.ROUTE])
        assertEquals(MergeSide.SECOND, choice[MergePart.HEART_RATE])
        assertEquals(MergeSide.SECOND, choice[MergePart.STEPS])
        assertEquals(MergeSide.FIRST, choice[MergePart.WEATHER])
        // Neither has calories, so they stay with the kept one.
        assertEquals(MergeSide.SECOND, ActivityMerge.defaultChoice(recorded, watch, keep = MergeSide.SECOND)[MergePart.CALORIES])
    }

    @Test
    fun sourcesAreTheSidesWithDataOrBothWhenNeitherHasIt() {
        val a = info(points = 10)
        val b = info()
        assertEquals(setOf(MergeSide.FIRST), ActivityMerge.sources(MergePart.ROUTE, a, b))
        assertEquals(setOf(MergeSide.FIRST, MergeSide.SECOND), ActivityMerge.sources(MergePart.STEPS, a, b))
    }

    @Test
    fun timeDifferences() {
        assertEquals("Starts 2 min 10 s later", ActivityMerge.startDifference(0, 130_000))
        assertEquals("Ends 1 h 4 min earlier", ActivityMerge.endDifference(3_840_000, 0))
        assertEquals("Starts at the same time", ActivityMerge.startDifference(0, 900))
        assertEquals("45 s", ActivityMerge.timeSpan(45_000))
    }
}
package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevationProfileTest {
    /** Points going north about 11 m apart, with the given heights. */
    private fun track(heights: List<Double?>, segmentAt: Int = Int.MAX_VALUE) =
        heights.mapIndexed { i, h -> ElevationInput(i * 0.0001, 0.0, if (i >= segmentAt) 1 else 0, h) }

    @Test
    fun needsTwoHeightsAndSomeDistance() {
        assertNull(ElevationProfiles.build(track(listOf(10.0, null, null))))
        assertNull(ElevationProfiles.build(listOf(ElevationInput(0.0, 0.0, 0, 1.0), ElevationInput(0.0, 0.0, 0, 2.0))))
    }

    @Test
    fun steadyClimbIsCounted() {
        // 1 km up 100 m in 100 steps.
        val profile = ElevationProfiles.build(track((0..100).map { it.toDouble() }))!!
        // Smoothing flattens the very ends a little.
        assertTrue(profile.climbMeters in 90.0..100.0)
        assertEquals(0.0, profile.descentMeters, 1e-9)
        assertEquals(1_112.0, profile.totalDistanceMeters, 5.0)
    }

    @Test
    fun noiseIsNotClimbing() {
        val profile = ElevationProfiles.build(track((0..200).map { if (it % 2 == 0) 100.0 else 104.0 }))!!
        assertEquals(0.0, profile.climbMeters, 1e-9)
        assertEquals(0.0, profile.descentMeters, 1e-9)
    }

    @Test
    fun pauseGapIsNotDistance() {
        val heights = List(10) { 50.0 }
        val one = ElevationProfiles.build(track(heights))!!
        val split = ElevationProfiles.build(track(heights, segmentAt = 5))!!
        assertTrue(split.totalDistanceMeters < one.totalDistanceMeters)
    }

    @Test
    fun longTracksAreDownsampled() {
        val profile = ElevationProfiles.build(track((0..5_000).map { (it % 100).toDouble() }))!!
        assertTrue(profile.samples.size <= ElevationProfiles.MAX_SAMPLES + 1)
        assertEquals(profile.totalDistanceMeters, profile.at(1e9).distanceMeters, 1e-9)
        assertEquals(0.0, profile.at(-5.0).distanceMeters, 1e-9)
    }
}

class TimelineTest {
    private val times = listOf(1_000L, 2_000L, 4_000L)
    private fun nearest(t: Long) = Timeline.nearest(times.size, t) { times[it] }

    @org.junit.Test
    fun picksTheClosest() {
        org.junit.Assert.assertEquals(0, nearest(0))
        org.junit.Assert.assertEquals(0, nearest(1_400))
        org.junit.Assert.assertEquals(1, nearest(1_600))
        org.junit.Assert.assertEquals(1, nearest(2_900))
        org.junit.Assert.assertEquals(2, nearest(3_100))
        org.junit.Assert.assertEquals(2, nearest(9_000))
        org.junit.Assert.assertEquals(-1, Timeline.nearest(0, 5) { 0 })
    }
}

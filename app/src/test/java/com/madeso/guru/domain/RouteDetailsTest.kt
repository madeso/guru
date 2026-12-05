package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteDetailsTest {
    // About 111 m per 0.001 degrees of latitude.
    private val a = LatLon(59.0, 18.0)
    private val b = LatLon(59.01, 18.0)
    private val c = LatLon(59.01, 18.02)

    @Test
    fun loopEndsNearStart() {
        val shape = RouteDetails.shape(listOf(a, b, c, LatLon(59.0002, 18.0)), emptyList())
        assertTrue(shape.isLoop)
        assertEquals(4, shape.pointCount)
    }

    @Test
    fun oneWayRouteReportsGapAndExtent() {
        val shape = RouteDetails.shape(listOf(a, b, c), emptyList())
        assertFalse(shape.isLoop)
        assertEquals(Geo.distanceMeters(59.0, 18.0, 59.01, 18.02), shape.startToEndMeters, 0.01)
        assertEquals(shape.startToEndMeters, shape.farthestFromStartMeters, 0.01)
        assertEquals(1112.0, shape.heightMeters, 2.0)
        assertEquals(1145.0, shape.widthMeters, 5.0)
    }

    @Test
    fun emptyRouteIsAllZero() {
        val shape = RouteDetails.shape(emptyList(), emptyList())
        assertEquals(0.0, shape.distanceMeters, 0.0)
        assertFalse(shape.isLoop)
    }

    @Test
    fun segmentsAreGroupedByKindAndRouting() {
        val segments = listOf(
            RouteSegment(SegmentKind.TAP, Routing.FOOT, listOf(b), listOf(a, b)),
            RouteSegment(SegmentKind.TAP, Routing.FOOT, listOf(c), listOf(b, c)),
            RouteSegment(SegmentKind.DRAW, Routing.NONE, listOf(c, a), listOf(c, a)),
            RouteSegment(SegmentKind.TRACK, Routing.BIKE, listOf(a, b), listOf(a, b)),
        )
        val summaries = RouteDetails.shape(listOf(a, b, c, a), segments).segments
        assertEquals(3, summaries.size)
        val tapped = summaries.single { it.kind == SegmentKind.TAP }
        assertEquals(2, tapped.count)
        assertEquals("Tapped, foot", tapped.label)
        assertEquals("From a track", summaries.single { it.kind == SegmentKind.TRACK }.label)
        // Largest first.
        assertEquals(summaries.sortedByDescending { it.distanceMeters }, summaries)
    }

    @Test
    fun runStats() {
        val type = ActivityType("RUN")
        val runs = listOf(
            RouteRun(3, type, startTime = 3_000, durationMs = 1_500_000, distanceMeters = 5_000.0),
            RouteRun(2, type, startTime = 2_000, durationMs = 1_200_000, distanceMeters = 5_100.0),
            RouteRun(1, type, startTime = 1_000, durationMs = 1_800_000, distanceMeters = 4_900.0),
            RouteRun(4, type, startTime = 4_000, durationMs = 0, distanceMeters = 0.0),
        )
        val stats = RouteDetails.runStats(runs)!!
        assertEquals(3, stats.count)
        assertEquals(2L, stats.fastest.id)
        assertEquals(1L, stats.slowest.id)
        assertEquals(1_500_000L, stats.averageDurationMs)
        assertEquals(15_000.0, stats.totalDistanceMeters, 0.0)
        assertEquals(1L, stats.first.id)
        assertEquals(3L, stats.last.id)
        assertNull(RouteDetails.runStats(emptyList()))
    }
}

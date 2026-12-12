package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMatchingTest {
    // About 111 m per 0.001° of latitude; near the equator longitude is about the same.
    private fun line(vararg lat: Double, lon: Double = 0.0) = lat.map { LatLon(it, lon) }

    /** A straight 2.2 km route going north. */
    private val route = line(0.0, 0.01, 0.02)

    @Test
    fun sameTrackMatchesFully() {
        val match = RouteMatching.analyze(route, listOf(route))!!
        assertEquals(1.0, match.score(25.0), 1e-9)
    }

    @Test
    fun parallelTrackDependsOnTolerance() {
        // 0.0004° east is about 44 m away.
        val match = RouteMatching.analyze(route, listOf(line(0.0, 0.02, lon = 0.0004)))!!
        assertEquals(0.0, match.score(25.0), 1e-9)
        assertEquals(1.0, match.score(50.0), 1e-9)
    }

    @Test
    fun halfTheRouteScoresBetweenCoverageAndPrecision() {
        val match = RouteMatching.analyze(route, listOf(line(0.0, 0.01)))!!
        assertEquals(0.5, match.coverage(25.0), 0.03)
        assertEquals(1.0, match.onRoute(25.0), 1e-9)
        assertEquals(2 * 0.5 / 1.5, match.score(25.0), 0.03)
    }

    @Test
    fun farAwayTrackIsSkipped() {
        assertNull(RouteMatching.analyze(route, listOf(line(1.0, 1.01))))
    }

    @Test
    fun crossingTrackScoresLow() {
        val crossing = listOf(LatLon(0.01, -0.01), LatLon(0.01, 0.01))
        val match = RouteMatching.analyze(route, listOf(crossing))!!
        assertTrue(match.score(50.0) < 0.1)
    }

    @Test
    fun directionOfTheTrack() {
        assertEquals(MatchDirection.FORWARD, RouteMatching.analyze(route, listOf(route))!!.direction)
        val reverse = RouteMatching.analyze(route, listOf(route.reversed()))!!
        assertEquals(MatchDirection.REVERSE, reverse.direction)
        // Reversed, it matches just as well.
        assertEquals(1.0, reverse.score(25.0), 1e-9)
        // Up and back down again.
        assertEquals(MatchDirection.BOTH, RouteMatching.analyze(route, listOf(line(0.0, 0.02, 0.0)))!!.direction)
    }

    @Test
    fun outAndBackRouteFollowedFromEitherEnd() {
        // North 1.1 km and back: the same ground both ways, so the direction is simply the route's.
        val outAndBack = line(0.0, 0.01, 0.0)
        assertEquals(MatchDirection.FORWARD, RouteMatching.analyze(outAndBack, listOf(outAndBack))!!.direction)
    }
}

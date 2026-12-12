package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteFollowingTest {
    // Near the equator, 0.001° is about 111 m both ways.
    private val d = 0.001

    /** North 555 m, then east 555 m: one right turn. */
    private val rightTurn = listOf(LatLon(0.0, 0.0), LatLon(5 * d, 0.0), LatLon(5 * d, 5 * d))

    /** North, then west: one left turn. */
    private val leftTurn = listOf(LatLon(0.0, 0.0), LatLon(5 * d, 0.0), LatLon(5 * d, -5 * d))

    @Test
    fun findsTurnsAndTheirSide() {
        val right = RouteGuide(rightTurn).turns.single()
        assertFalse(right.left)
        assertEquals(555.0, right.alongMeters, 20.0)
        assertTrue(RouteGuide(leftTurn).turns.single().left)
        assertTrue(RouteGuide(listOf(LatLon(0.0, 0.0), LatLon(10 * d, 0.0))).turns.isEmpty())
    }

    @Test
    fun walkingTheRouteAnnouncesTheTurnOnce() {
        val follower = RouteFollower(RouteGuide(rightTurn), 40.0, 50.0)
        val alerts = mutableListOf<RouteAlert>()
        var last: RouteFollowStatus? = null
        // Every ~11 m up the first leg, heading north.
        for (i in 0..50) {
            val (status, alert) = follower.update(LatLon(i * d / 10, 0.0), 0.0, 5f)!!
            alert?.let(alerts::add)
            last = status
        }
        assertEquals(listOf(RouteAlert.TURN_RIGHT), alerts)
        assertEquals(555.0, last!!.alongMeters, 5.0)
        assertEquals(555.0, last.coveredMeters, 15.0)
        assertEquals(555.0, last.remainingMeters, 15.0)
    }

    @Test
    fun leavingAndComingBack() {
        val follower = RouteFollower(RouteGuide(rightTurn), 40.0, 50.0)
        follower.update(LatLon(d, 0.0), 0.0, 5f)
        // 100 m east of the route: off after two fixes.
        assertNull(follower.update(LatLon(1.1 * d, 0.9 * d), 0.0, 5f)!!.second)
        val (off, alert) = follower.update(LatLon(1.2 * d, 0.9 * d), 0.0, 5f)!!
        assertEquals(RouteAlert.OFF_ROUTE, alert)
        assertFalse(off.onRoute)
        assertEquals(100.0, off.offRouteMeters, 5.0)
        // 30 m away isn't back yet (back within 24 m), 10 m is.
        assertNull(follower.update(LatLon(1.3 * d, 0.27 * d), 0.0, 5f)!!.second)
        assertEquals(RouteAlert.BACK_ON_ROUTE, follower.update(LatLon(1.4 * d, 0.09 * d), 0.0, 5f)!!.second)
    }

    @Test
    fun nothingBeforeReachingTheRoute() {
        val follower = RouteFollower(RouteGuide(rightTurn), 40.0, 50.0)
        val (status, alert) = follower.update(LatLon(0.0, 3 * d), 0.0, 5f)!!
        assertFalse(status.joined)
        assertNull(alert)
        assertNull(follower.update(LatLon(0.0, 3.1 * d), 0.0, 5f)!!.second)
    }

    @Test
    fun turningRoundIsWrongWayAndSkipsTurns() {
        val follower = RouteFollower(RouteGuide(rightTurn), 40.0, 50.0)
        // North up the first leg settles the direction.
        for (i in 0..20) follower.update(LatLon(i * d / 10, 0.0), 0.0, 5f)
        // Then heading south: against the route, and the right turn ahead isn't announced.
        val (status, alert) = follower.update(LatLon(1.95 * d, 0.0), 180.0, 5f)!!
        assertTrue(status.wrongWay)
        assertFalse(status.reversed)
        assertNull(alert)
    }

    @Test
    fun followingInReverseMirrorsTheRoute() {
        val follower = RouteFollower(RouteGuide(rightTurn), 40.0, 50.0)
        val alerts = mutableListOf<RouteAlert>()
        var last: RouteFollowStatus? = null
        // From the end west along the second leg, then south down the first: the turn is a left one.
        for (i in 50 downTo 0) {
            val (status, alert) = follower.update(LatLon(5 * d, i * d / 10), 270.0, 5f)!!
            alert?.let(alerts::add)
            last = status
        }
        for (i in 49 downTo 30) {
            val (status, alert) = follower.update(LatLon(i * d / 10, 0.0), 180.0, 5f)!!
            alert?.let(alerts::add)
            last = status
        }
        assertEquals(listOf(RouteAlert.TURN_LEFT), alerts)
        val status = last!!
        assertTrue(status.reversed)
        assertTrue(status.directionKnown)
        assertFalse(status.wrongWay)
        // 555 m west plus 222 m south, counted from the end; the rest is left.
        assertEquals(777.0, status.alongMeters, 15.0)
        assertEquals(333.0, status.remainingMeters, 15.0)
        assertEquals(777.0, status.coveredMeters, 30.0)
        assertNull(status.nextTurn)
    }

    @Test
    fun turningRoundForGoodFollowsTheOtherWay() {
        val straight = listOf(LatLon(0.0, 0.0), LatLon(10 * d, 0.0))
        val follower = RouteFollower(RouteGuide(straight), 40.0, 50.0)
        for (i in 0..40) follower.update(LatLon(i * d / 10, 0.0), 0.0, 5f)
        var status: RouteFollowStatus? = null
        // Back south for 50 m: still the route's direction, going the wrong way.
        for (i in 39 downTo 35) status = follower.update(LatLon(i * d / 10, 0.0), 180.0, 5f)!!.first
        assertTrue(status!!.wrongWay)
        assertFalse(status.reversed)
        // After more than 100 m it is followed in reverse.
        for (i in 34 downTo 20) status = follower.update(LatLon(i * d / 10, 0.0), 180.0, 5f)!!.first
        assertTrue(status!!.reversed)
        assertFalse(status.wrongWay)
        assertEquals(222.0, status.remainingMeters, 15.0)
    }

    @Test
    fun aLoopCanBeStartedEitherWay() {
        // A square loop, 555 m a side, clockwise from the south-west corner.
        val loop = listOf(LatLon(0.0, 0.0), LatLon(5 * d, 0.0), LatLon(5 * d, 5 * d), LatLon(0.0, 5 * d), LatLon(0.0, 0.0))
        val follower = RouteFollower(RouteGuide(loop), 40.0, 50.0)
        var status: RouteFollowStatus? = null
        // Counter-clockwise: east along the south side first.
        for (i in 0..30) status = follower.update(LatLon(0.0, i * d / 10), 90.0, 5f)!!.first
        assertTrue(status!!.reversed)
        assertEquals(333.0, status.alongMeters, 15.0)
        assertEquals(333.0, status.coveredMeters, 30.0)
    }

    @Test
    fun outAndBackKeepsTheLegBeingFollowed() {
        // North 555 m and straight back.
        val route = listOf(LatLon(0.0, 0.0), LatLon(5 * d, 0.0), LatLon(0.0, 0.0))
        val follower = RouteFollower(RouteGuide(route), 40.0, 50.0)
        for (i in 0..50) follower.update(LatLon(i * d / 10, 0.0), 0.0, 5f)
        var status: RouteFollowStatus? = null
        for (i in 49 downTo 30) status = follower.update(LatLon(i * d / 10, 0.0), 180.0, 5f)!!.first
        // On the way back, so past the far end rather than near the start.
        assertTrue(status!!.alongMeters > 555.0)
        assertFalse(status.wrongWay)
    }

    @Test
    fun renderingAndTimeLeft() {
        assertEquals("Turn left in 50 meters", RouteFollowing.render("Turn left in {distance}", 47.0, UnitSystem.METRIC))
        assertEquals("Back on the route", RouteFollowing.render("Back on the route", null, UnitSystem.METRIC))
        assertEquals(1_000_000L, RouteFollowing.timeLeftMs(2_000.0, 2.0))
        assertNull(RouteFollowing.timeLeftMs(2_000.0, 0.1))
    }
}

package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PointEditingTest {
    // A straight line east along the equator, points about 111 m apart (0.001° longitude).
    private val line = (0..10).map { LatLon(0.0, it * 0.001) }

    @Test
    fun falloffIsSmooth() {
        assertEquals(1.0, PointEditing.falloff(0.0, 100.0), 1e-9)
        assertEquals(0.5, PointEditing.falloff(50.0, 100.0), 1e-9)
        assertEquals(0.0, PointEditing.falloff(100.0, 100.0), 1e-9)
        assertEquals(0.0, PointEditing.falloff(150.0, 100.0), 1e-9)
    }

    @Test
    fun plainMoveOnlyMovesThePoint() {
        val moved = PointEditing.move(line, 5, LatLon(0.001, 0.005))
        assertEquals(LatLon(0.001, 0.005), moved[5])
        assertEquals(line.filterIndexed { i, _ -> i != 5 }, moved.filterIndexed { i, _ -> i != 5 })
    }

    @Test
    fun proportionalMovePullsNeighboursLikeAString() {
        // Pull the middle point north by 0.001°, reaching about 3 points (333 m) each way.
        val moved = PointEditing.move(line, 5, LatLon(0.001, 0.005), radius = 333.0)
        assertEquals(0.001, moved[5].latitude, 1e-12)
        // Neighbours follow less the further they are, symmetric on both sides.
        assertTrue(moved[4].latitude in 0.0005..0.001)
        assertTrue(moved[3].latitude in 0.0..moved[4].latitude)
        assertEquals(moved[4].latitude, moved[6].latitude, 1e-12)
        // Beyond the reach nothing moves, and longitudes stay as they were (the pull was north only).
        assertEquals(0.0, moved[0].latitude, 1e-12)
        assertEquals(0.0, moved[10].latitude, 1e-12)
        moved.forEachIndexed { i, p -> assertEquals(line[i].longitude, p.longitude, 1e-12) }
    }

    @Test
    fun insertionFindsTheNearestPiece() {
        val (after, point) = PointEditing.insertion(line, LatLon(0.0002, 0.0035))!!
        assertEquals(3, after)
        assertEquals(0.0, point.latitude, 1e-12)
        assertEquals(0.0035, point.longitude, 1e-9)
        assertEquals(12, PointEditing.insert(line, after, point).size)
        assertEquals(point, PointEditing.insert(line, after, point)[4])
        assertNull(PointEditing.insertion(listOf(LatLon(0.0, 0.0)), LatLon(1.0, 1.0)))
    }

    @Test
    fun delete() {
        assertEquals(10, PointEditing.delete(line, 0).size)
        assertEquals(line, PointEditing.delete(line, 42))
    }
}

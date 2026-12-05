package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartPresetsLastTest {
    private val walk = ActivityType("WALK")
    private fun typeOf(name: String) = walk.takeIf { name == it.name }

    @Test
    fun lastSelectionRoundTrips() {
        val selection = StartSelection(walk, routeId = 4, gearIds = setOf(3, 1), intervalId = 9)
        assertEquals(selection, StartPresets.decodeLast(StartPresets.encodeLast(selection), ::typeOf))
        val empty = StartSelection(walk, routeId = null, gearIds = emptySet())
        assertEquals(empty, StartPresets.decodeLast(StartPresets.encodeLast(empty), ::typeOf))
    }

    @Test
    fun nothingKeptOrADeletedTypeGivesNull() {
        assertNull(StartPresets.decodeLast(null, ::typeOf))
        assertNull(StartPresets.decodeLast("garbage", ::typeOf))
        val gone = StartPresets.encodeLast(StartSelection(ActivityType("CUSTOM_1"), null, emptySet()))
        assertNull(StartPresets.decodeLast(gone, ::typeOf))
    }
}

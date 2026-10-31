package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class StartPresetsTest {
    @Test
    fun gearIds_roundTripAndIgnoreJunk() {
        assertEquals("1,5,12", StartPresets.encodeGearIds(listOf(12L, 1L, 5L)))
        assertEquals(setOf(1L, 5L, 12L), StartPresets.decodeGearIds("1,5,12"))
        assertEquals(emptySet<Long>(), StartPresets.decodeGearIds(""))
        assertEquals(setOf(3L), StartPresets.decodeGearIds("x, 3,"))
    }

    @Test
    fun iconFromUnknownName_fallsBackToActivity() {
        assertEquals(PresetIcon.STAR, PresetIcon.fromName("STAR"))
        assertEquals(PresetIcon.ACTIVITY, PresetIcon.fromName("REMOVED_ICON"))
        assertEquals(PresetIcon.ACTIVITY, PresetIcon.fromName(null))
    }

    @Test
    fun resolve_keepsWhatExists() {
        val resolved = StartPresets.resolve(ActivityType.RUN, 4, setOf(1, 2), setOf(4, 5), setOf(1, 2, 3))
        assertEquals(StartSelection(ActivityType.RUN, 4, setOf(1, 2)), resolved.selection)
        assertEquals(emptyList<String>(), resolved.warnings)
    }

    @Test
    fun resolve_dropsMissingRouteAndUnavailableGear() {
        val resolved = StartPresets.resolve(ActivityType.CYCLE, 9, setOf(1, 2, 7), setOf(4), setOf(1))
        assertEquals(StartSelection(ActivityType.CYCLE, null, setOf(1)), resolved.selection)
        assertEquals(listOf("Route no longer exists", "2 gear items unavailable"), resolved.warnings)
    }
}

package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun legacyIcons_mapToExistingDisplayIconsOrTheActivityIcon() {
        val ids = java.io.File("src/main/assets/display_icons.tsv").readLines().map { it.substringBefore('\t') }.toSet()
        for ((name, id) in StartPresets.LEGACY_ICONS) {
            if (name == "ACTIVITY") assertEquals(null, StartPresets.icon(id)) else assertTrue("$name -> $id", id in ids)
        }
    }

    @Test
    fun resolve_keepsWhatExists() {
        val goal = ActivityGoal(timeMs = 1_800_000)
        val resolved = StartPresets.resolve(
            StartSelection(ActivityType.RUN, 4, setOf(1, 2), goal = goal, countdownSeconds = 5),
            setOf(4, 5),
            setOf(1, 2, 3),
        )
        assertEquals(StartSelection(ActivityType.RUN, 4, setOf(1, 2), goal = goal, countdownSeconds = 5), resolved.selection)
        assertEquals(emptyList<String>(), resolved.warnings)
    }

    @Test
    fun resolve_dropsMissingRouteIntervalAndUnavailableGear() {
        val resolved = StartPresets.resolve(
            StartSelection(ActivityType.CYCLE, 9, setOf(1, 2, 7), intervalId = 3),
            setOf(4),
            setOf(1),
            existingIntervalIds = setOf(8),
        )
        assertEquals(StartSelection(ActivityType.CYCLE, null, setOf(1)), resolved.selection)
        assertEquals(listOf("Route no longer exists", "Interval no longer exists", "2 gear items unavailable"), resolved.warnings)
    }

    @Test
    fun resolve_dropsGoalWhenAnIntervalIsUsed() {
        val resolved = StartPresets.resolve(
            StartSelection(ActivityType.RUN, null, emptySet(), intervalId = 3, goal = ActivityGoal(timeMs = 60_000)),
            emptySet(),
            emptySet(),
            existingIntervalIds = setOf(3),
        )
        assertEquals(3L, resolved.selection.intervalId)
        assertEquals(null, resolved.selection.goal)
    }
}
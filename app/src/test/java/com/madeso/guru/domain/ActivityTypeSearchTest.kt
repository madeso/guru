package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityTypeSearchTest {
    @Test
    fun blankQueryListsEveryTypeUnderItsCategory() {
        val groups = ActivityType.search("  ")
        assertEquals(ActivityCategory.entries, groups.map { it.first })
        assertEquals(ActivityType.entries.size, groups.sumOf { it.second.size })
    }

    @Test
    fun matchesWordPrefixesIgnoringCase() {
        val groups = ActivityType.search("TAB ten")
        assertEquals(listOf(ActivityCategory.OTHER to listOf(ActivityType.TABLE_TENNIS)), groups)
    }

    @Test
    fun categoryNameMatchesItsTypes() {
        val groups = ActivityType.search("winter")
        assertEquals(listOf(ActivityCategory.WINTER), groups.map { it.first })
        assertEquals(ActivityType.inCategory(ActivityCategory.WINTER), groups.single().second)
    }

    @Test
    fun accentsAreIgnored() {
        assertTrue(ActivityType.search("yóga").single().second.contains(ActivityType.YOGA))
    }

    @Test
    fun noMatchGivesNoGroups() {
        assertEquals(emptyList<Pair<ActivityCategory, List<ActivityType>>>(), ActivityType.search("zzzz"))
    }

    @Test
    fun fromName() {
        assertEquals(ActivityType.RUN, ActivityType.fromName("RUN"))
        assertEquals(null, ActivityType.fromName("NOPE"))
    }
}

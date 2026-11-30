package com.madeso.guru.domain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ActivityTypeSearchTest {
    @After
    fun restore() {
        ActivityTypes.catalog = BuiltInActivityTypes.catalog
    }

    @Test
    fun blankQueryListsEveryTypeUnderItsCategory() {
        val groups = ActivityType.search("  ")
        assertEquals(BuiltInActivityTypes.categories, groups.map { it.first })
        assertEquals(ActivityType.entries.size, groups.sumOf { it.second.size })
    }

    @Test
    fun matchesWordPrefixesIgnoringCase() {
        val groups = ActivityType.search("TAB ten")
        assertEquals(listOf(ActivityTypes.catalog.category(BuiltInActivityTypes.OTHER) to listOf(ActivityType.TABLE_TENNIS)), groups)
    }

    @Test
    fun categoryNameMatchesItsTypes() {
        val winter = ActivityTypes.catalog.category(BuiltInActivityTypes.WINTER)
        val groups = ActivityType.search("winter")
        assertEquals(listOf(winter), groups.map { it.first })
        assertEquals(ActivityType.inCategory(winter), groups.single().second)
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

    @Test
    fun customTypesShowUpAndDeletedOnesFallBack() {
        val custom = ActivityTypeInfo("CUSTOM_1", "Kayak", BuiltInActivityTypes.OTHER, "kayaking", 5.0, true, false, exerciseType = 0)
        ActivityTypes.catalog = ActivityTypeCatalog(
            BuiltInActivityTypes.categories,
            BuiltInActivityTypes.types.filter { it.key != ActivityType.YOGA.name } + custom,
        )
        assertEquals("Kayak", ActivityType("CUSTOM_1").label)
        assertTrue(ActivityType.search("kay").single().second.contains(ActivityType("CUSTOM_1")))
        assertFalse(ActivityType.YOGA.exists)
        assertEquals(ActivityType.OTHER, ActivityType.YOGA.orFallback())
        assertEquals("Yoga", ActivityType.YOGA.label)
    }

    @Test
    fun fallbackAndDefaultWithoutBuiltIns() {
        val only = ActivityTypeInfo("CUSTOM_1", "Kayak", "CATEGORY_1", "kayaking", 5.0, true, false, exerciseType = 0)
        ActivityTypes.catalog = ActivityTypeCatalog(listOf(ActivityCategory("CATEGORY_1", "Water")), listOf(only))
        assertEquals(ActivityType("CUSTOM_1"), ActivityType.fallback)
        assertEquals(ActivityType("CUSTOM_1"), ActivityType.defaultFor())
        assertEquals("Water", ActivityType.RUN.category.label)
    }

    @Test
    fun typesFollowCategoryOrder() {
        val catalog = ActivityTypeCatalog(
            BuiltInActivityTypes.categories.reversed(),
            BuiltInActivityTypes.types,
        )
        assertEquals(BuiltInActivityTypes.OTHER, catalog.infos.first().categoryKey)
        assertEquals(BuiltInActivityTypes.FOOT, catalog.infos.last().categoryKey)
    }

    @Test
    fun builtInIconsExist() {
        val ids = File("src/main/assets/display_icons.tsv").readLines().map { it.substringBefore('\t') }.toSet()
        val icons = BuiltInActivityTypes.types.map { it.icon } + BuiltInActivityTypes.categories.map { it.icon }
        assertEquals(emptyList<String>(), icons.filter { it !in ids })
    }
}
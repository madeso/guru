package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DisplayIconTest {
    private val sample = DisplayIcons.parse(
        """
        directions_run	maps	27000	jogging person running
        pool	places,social	900	swim swimming water
        alarm	action	500	clock time

        """.trimIndent(),
    )

    @Test
    fun fromStored_blankIsNone() {
        assertNull(DisplayIcon.fromStored(null))
        assertNull(DisplayIcon.fromStored("  "))
        assertEquals(DisplayIcon("pool"), DisplayIcon.fromStored("pool"))
        assertEquals("Directions run", DisplayIcon("directions_run").label)
    }

    @Test
    fun parse_readsColumns() {
        assertEquals(3, sample.size)
        assertEquals(listOf("places", "social"), sample[1].categories)
        assertEquals(900, sample[1].popularity)
        assertEquals(listOf("swim", "swimming", "water"), sample[1].tags)
    }

    @Test
    fun matches_prefixOfIdWordsOrTags() {
        val run = sample[0]
        assertTrue(DisplayIcons.matches(run, "run"))
        assertTrue(DisplayIcons.matches(run, "jog"))
        assertTrue(DisplayIcons.matches(run, "Directions Run"))
        assertFalse(DisplayIcons.matches(run, "swim"))
        assertFalse(DisplayIcons.matches(run, "unning"))
    }

    @Test
    fun group_suggestedFirstThenCategoryOrder() {
        val groups = DisplayIcons.group(sample)
        assertEquals(listOf(DisplayIcons.SUGGESTED, "social", "places", "maps", "action"), groups.map { it.category })
        assertEquals(listOf("directions_run", "pool"), groups[0].icons.map { it.icon.id })
        assertEquals("Suggested", groups[0].label)
    }

    @Test
    fun group_filtersByQueryAndCategory() {
        val swim = DisplayIcons.group(sample, "swim")
        assertEquals(listOf(DisplayIcons.SUGGESTED, "social", "places"), swim.map { it.category })
        assertTrue(swim.all { g -> g.icons.all { it.icon.id == "pool" } })
        assertEquals(listOf("action"), DisplayIcons.group(sample, "", "action").map { it.category })
        assertTrue(DisplayIcons.group(sample, "nothing-like-this").isEmpty())
    }

    @Test
    fun legacyUpdateSql_mapsOnlyKnownNames() {
        val sql = DisplayIcons.legacyUpdateSql("gear", "icon", mapOf("KIND" to null, "SWIM" to "pool"))
        assertEquals(
            "UPDATE `gear` SET `icon` = CASE `icon` WHEN 'KIND' THEN NULL WHEN 'SWIM' THEN 'pool' END WHERE `icon` IN ('KIND', 'SWIM')",
            sql,
        )
    }

    @Test
    fun catalog_hasSuggestedAndLegacyIcons() {
        val catalog = DisplayIcons.parse(File("src/main/assets/display_icons.tsv").readText())
        assertTrue(catalog.size > 2000)
        val ids = catalog.map { it.icon.id }.toSet()
        val needed = DisplayIcons.SUGGESTED_IDS + DisplayIcons.LEGACY_GEAR.values.filterNotNull() + DisplayIcons.LEGACY_INTERVAL.values.filterNotNull()
        assertEquals(emptyList<String>(), needed.filterNot { it in ids })
        assertTrue(catalog.all { info -> info.categories.all { it in DisplayIcons.CATEGORY_LABELS } })
    }
}

package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class HomeAgainTest {
    private val minute = 60_000L

    @Test
    fun networkNamesLoseAndroidsQuotes() {
        assertEquals("Home", HomeAgain.normalizeSsid("\"Home\""))
        assertEquals("Home", HomeAgain.normalizeSsid(" Home "))
        assertNull(HomeAgain.normalizeSsid("<unknown ssid>"))
        assertNull(HomeAgain.normalizeSsid("\"\""))
        assertNull(HomeAgain.normalizeSsid(null))
    }

    @Test
    fun stopsOnlyAtHomeAfterTheMinutes() {
        val homes = listOf("Home")
        assertNull(HomeAgain.reachedHome(homes, "\"Home\"", 14 * minute, 15))
        assertEquals("Home", HomeAgain.reachedHome(homes, "\"Home\"", 15 * minute, 15))
        assertNull(HomeAgain.reachedHome(homes, "\"Cafe\"", 60 * minute, 15))
        assertNull(HomeAgain.reachedHome(homes, null, 60 * minute, 15))
        assertNull(HomeAgain.reachedHome(emptyList(), "\"Home\"", 60 * minute, 15))
        assertEquals(15, HomeAgain.DEFAULT_MINUTES)
    }

    @Test
    fun anyOfSeveralHomes() {
        val homes = listOf("Home", "Cabin")
        assertEquals("Cabin", HomeAgain.reachedHome(homes, "\"Cabin\"", 20 * minute, 15))
        assertEquals("Home", HomeAgain.reachedHome(homes, "Home", 20 * minute, 15))
        assertNull(HomeAgain.reachedHome(homes, "\"Office\"", 20 * minute, 15))
    }

    @Test
    fun addingHomesKeepsThemUniqueAndSorted() {
        assertEquals(listOf("Cabin", "Home"), HomeAgain.withHome(listOf("Home"), "\"Cabin\""))
        assertEquals(listOf("Home"), HomeAgain.withHome(listOf("Home"), "Home"))
        assertEquals(listOf("Home"), HomeAgain.withHome(listOf("Home"), "<unknown ssid>"))
    }

    @Test
    fun actions() {
        assertEquals(HomeAgainAction.COMPLETE_NOTIFY, HomeAgainAction.DEFAULT)
        assertEquals("notifies you", HomeAgainAction.NOTIFY.description)
        assertEquals("pauses tracking and notifies you", HomeAgainAction.PAUSE_NOTIFY.description)
        assertEquals("completes and saves the activity", HomeAgainAction.COMPLETE.description)
        // Each action does exactly one of nothing, pausing or completing.
        HomeAgainAction.entries.forEach { assertFalse(it.pauses && it.completes) }
    }
}

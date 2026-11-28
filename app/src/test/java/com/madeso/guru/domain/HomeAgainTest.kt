package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertFalse(HomeAgain.shouldStop("Home", "\"Home\"", 14 * minute, 15))
        assertTrue(HomeAgain.shouldStop("Home", "\"Home\"", 15 * minute, 15))
        assertFalse(HomeAgain.shouldStop("Home", "\"Cafe\"", 60 * minute, 15))
        assertFalse(HomeAgain.shouldStop("Home", null, 60 * minute, 15))
        assertFalse(HomeAgain.shouldStop(null, "\"Home\"", 60 * minute, 15))
        assertEquals(15, HomeAgain.DEFAULT_MINUTES)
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

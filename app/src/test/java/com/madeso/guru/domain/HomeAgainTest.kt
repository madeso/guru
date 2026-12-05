package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class HomeAgainTest {
    private val minute = 60_000L

    @Test
    fun customMinutesAreWholeMinutesFromOne() {
        assertEquals(1, HomeAgain.parseMinutes("1"))
        assertEquals(7, HomeAgain.parseMinutes(" 7 "))
        assertNull(HomeAgain.parseMinutes("0"))
        assertNull(HomeAgain.parseMinutes("2.5"))
        assertNull(HomeAgain.parseMinutes(""))
        assertNull(HomeAgain.parseMinutes((HomeAgain.MAX_MINUTES + 1).toString()))
    }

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
    fun inRangeAlsoCountsScannedNetworks() {
        val homes = listOf("Home")
        val nearby = listOf("\"Cafe\"", "\"Home\"")
        assertNull(HomeAgain.reachedHome(homes, null, 20 * minute, 15, HomeAgainTrigger.CONNECTED, nearby))
        assertEquals("Home", HomeAgain.reachedHome(homes, null, 20 * minute, 15, HomeAgainTrigger.IN_RANGE, nearby))
        assertNull(HomeAgain.reachedHome(homes, null, 10 * minute, 15, HomeAgainTrigger.IN_RANGE, nearby))
    }

    @Test
    fun nearbyNamesAreFreshAndStrongestFirst() {
        val sightings = listOf(
            WifiSighting("\"Weak\"", -80, 1_000),
            WifiSighting("\"Strong\"", -40, 1_000),
            WifiSighting("\"Old\"", -30, HomeAgain.SCAN_MAX_AGE_MS + 1),
            WifiSighting("\"\"", -20, 0),
            WifiSighting("\"Strong\"", -60, 0),
        )
        assertEquals(listOf("Strong", "Weak"), HomeAgain.nearbyNames(sightings))
    }

    @Test
    fun rememberedNetworksAreNewestFirstAndCapped() {
        val known = HomeAgain.remember(listOf("A", "B"), "\"B\"")
        assertEquals(listOf("B", "A"), known)
        assertEquals(listOf("C", "B"), HomeAgain.remember(known, "C", max = 2))
        assertEquals(known, HomeAgain.decodeNames(HomeAgain.encodeNames(known)))
        assertEquals(emptyList<String>(), HomeAgain.decodeNames(null))
    }

    @Test
    fun choicesListConnectedThenNearbyThenRemembered() {
        val choices = HomeAgain.choices("\"Home\"", listOf("Cafe", "Home"), listOf("Cabin", "Cafe"), listOf("Cabin"))
        assertEquals(listOf("Home", "Cafe", "Cabin"), choices.map { it.name })
        assertEquals(WifiChoice("Home", connected = true, inRange = true, remembered = false, isHome = false), choices[0])
        assertEquals(WifiChoice("Cafe", connected = false, inRange = true, remembered = true, isHome = false), choices[1])
        assertEquals(WifiChoice("Cabin", connected = false, inRange = false, remembered = true, isHome = true), choices[2])
    }

    @Test
    fun olderActionsCarryTheirNotification() {
        assertEquals(HomeAgainAction.COMPLETE to HomeAgainNotify.ONCE, HomeAgain.readSettings(null, null))
        assertEquals(HomeAgainAction.PAUSE to HomeAgainNotify.ONCE, HomeAgain.readSettings("PAUSE_NOTIFY", null))
        assertEquals(HomeAgainAction.COMPLETE to HomeAgainNotify.NEVER, HomeAgain.readSettings("COMPLETE", null))
        assertEquals(HomeAgainAction.NOTIFY to HomeAgainNotify.ONCE, HomeAgain.readSettings("NOTIFY", null))
        assertEquals(HomeAgainAction.PAUSE to HomeAgainNotify.REPEAT, HomeAgain.readSettings("PAUSE_NOTIFY", "REPEAT"))
    }

    @Test
    fun descriptions() {
        assertEquals(
            "keeps tracking and notifies you every 2 min until you pause or complete it",
            HomeAgain.describe(HomeAgainAction.NOTIFY, HomeAgainNotify.REPEAT, 120),
        )
        assertEquals(
            "pauses tracking and notifies you every 30 s until you complete it",
            HomeAgain.describe(HomeAgainAction.PAUSE, HomeAgainNotify.REPEAT, 30),
        )
        assertEquals("completes and saves the activity and notifies you", HomeAgain.describe(HomeAgainAction.COMPLETE, HomeAgainNotify.REPEAT, 30))
        assertEquals("completes and saves the activity", HomeAgain.describe(HomeAgainAction.COMPLETE, HomeAgainNotify.NEVER, 30))
        assertEquals("45 s", HomeAgain.durationLabel(45))
    }

    @Test
    fun repeatingDependsOnTheAction() {
        // Keep tracking: until paused or completed.
        assertTrue(HomeAgain.keepReminding(HomeAgainAction.NOTIFY, active = true, paused = false))
        assertFalse(HomeAgain.keepReminding(HomeAgainAction.NOTIFY, active = true, paused = true))
        assertFalse(HomeAgain.keepReminding(HomeAgainAction.NOTIFY, active = false, paused = false))
        // Pause: until completed, also while paused or after resuming.
        assertTrue(HomeAgain.keepReminding(HomeAgainAction.PAUSE, active = true, paused = true))
        assertTrue(HomeAgain.keepReminding(HomeAgainAction.PAUSE, active = true, paused = false))
        assertFalse(HomeAgain.keepReminding(HomeAgainAction.PAUSE, active = false, paused = false))
        // Complete: not applicable.
        assertFalse(HomeAgain.keepReminding(HomeAgainAction.COMPLETE, active = true, paused = false))
        assertEquals(HomeAgainNotify.ONCE, HomeAgain.effectiveNotify(HomeAgainAction.COMPLETE, HomeAgainNotify.REPEAT))
        assertEquals(HomeAgainNotify.REPEAT, HomeAgain.effectiveNotify(HomeAgainAction.PAUSE, HomeAgainNotify.REPEAT))
        assertEquals(listOf(HomeAgainNotify.NEVER, HomeAgainNotify.ONCE), HomeAgainNotify.choicesFor(HomeAgainAction.COMPLETE))
        assertEquals("Repeatedly, until completed", HomeAgainNotify.REPEAT.labelFor(HomeAgainAction.PAUSE))
    }

    @Test
    fun actions() {
        assertEquals(HomeAgainAction.CHOICES, HomeAgainAction.CHOICES.map { it.base })
        // Each action does exactly one of nothing, pausing or completing.
        HomeAgainAction.entries.forEach { assertFalse(it.pauses && it.completes) }
    }
}
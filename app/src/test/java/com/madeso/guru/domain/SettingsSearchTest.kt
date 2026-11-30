package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {
    private val entries = listOf(
        SearchEntry("Show week numbers", "App › Calendar", listOf("calendar"), 1),
        SearchEntry("Week starts on", "App › General", listOf("monday", "sunday"), 2),
        SearchEntry("Theme", "App › General", listOf("dark mode"), 3),
        SearchEntry("Look up weather for activities", "Tracking › Weather", listOf("open-meteo"), 4),
    )

    private fun find(query: String) = SettingsSearch.search(query, entries).map { it.value }

    @Test
    fun titleStartingWithQueryComesFirst() {
        assertEquals(listOf(2, 1), find("week"))
    }

    @Test
    fun everyWordMustMatchSomewhere_caseAndPunctuationIgnored() {
        assertEquals(listOf(1), find("CALENDAR week"))
        assertEquals(listOf(4), find("open meteo"))
        assertEquals(listOf(3), find("dark"))
        assertTrue(find("dark weather").isEmpty())
    }

    @Test
    fun blankQueryMatchesNothing() {
        assertTrue(find("  ").isEmpty())
    }
}

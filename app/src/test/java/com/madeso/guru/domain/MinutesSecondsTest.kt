package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MinutesSecondsTest {
    @Test
    fun splitsStoredTexts() {
        assertEquals("" to "", MinutesSeconds.split(""))
        assertEquals("1" to "30", MinutesSeconds.split("1:30"))
        assertEquals("5" to "00", MinutesSeconds.split("05:00"))
        assertEquals("0" to "45", MinutesSeconds.split("00:45"))
        assertEquals("65" to "00", MinutesSeconds.split("1:05:00"))
        assertEquals("5" to "", MinutesSeconds.split("5"))
    }

    @Test
    fun joinsBoxes() {
        assertEquals("", MinutesSeconds.join("", ""))
        assertEquals("1:30", MinutesSeconds.join("1", "30"))
        assertEquals("5:00", MinutesSeconds.join("5", ""))
        assertEquals("0:05", MinutesSeconds.join("", "5"))
        assertEquals(90_000L, Intervals.parseTime(MinutesSeconds.join("1", "30")))
        assertEquals(3_900_000L, Intervals.parseTime(MinutesSeconds.join("65", "0")))
    }

    @Test
    fun roundTripsWithoutChanging() {
        for (text in listOf("1:30", "0:05", "12:00")) {
            val (m, s) = MinutesSeconds.split(text)
            assertEquals(text, MinutesSeconds.join(m, s))
        }
    }

    @Test
    fun checksSeconds() {
        assertTrue(MinutesSeconds.secondsValid(""))
        assertTrue(MinutesSeconds.secondsValid("59"))
        assertFalse(MinutesSeconds.secondsValid("60"))
    }
}

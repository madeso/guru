package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartCountdownsTest {
    @Test
    fun customSecondsAreWholeSecondsUpToTheMaximum() {
        assertEquals(7, StartCountdowns.parse(" 7 "))
        assertEquals(StartCountdowns.MAX_SECONDS, StartCountdowns.parse(StartCountdowns.MAX_SECONDS.toString()))
        assertNull(StartCountdowns.parse("0"))
        assertNull(StartCountdowns.parse("${StartCountdowns.MAX_SECONDS + 1}"))
        assertNull(StartCountdowns.parse("2.5"))
        assertNull(StartCountdowns.parse(""))
    }

    @Test
    fun aCustomValueIsOfferedAmongTheSuggestions() {
        assertEquals(StartCountdowns.OPTIONS, StartCountdowns.choices(5))
        assertEquals(StartCountdowns.OPTIONS, StartCountdowns.choices(null))
        assertEquals(listOf(0, 3, 5, 7, 10, 30, 60), StartCountdowns.choices(7))
    }

    @Test
    fun labels() {
        assertEquals("Off", StartCountdowns.label(0))
        assertEquals("45 s", StartCountdowns.label(45))
        assertEquals("60 s", StartCountdowns.label(60))
        assertEquals("1:30", StartCountdowns.label(90))
    }
}

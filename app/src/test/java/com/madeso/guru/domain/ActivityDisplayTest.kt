package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class ActivityDisplayTest {
    @Test
    fun timeOfDay() {
        assertEquals(TimeOfDay.MORNING, TimeOfDay.of(LocalTime.of(7, 0)))
        assertEquals(TimeOfDay.MIDDAY, TimeOfDay.of(LocalTime.of(12, 15)))
        assertEquals(TimeOfDay.AFTERNOON, TimeOfDay.of(LocalTime.of(15, 0)))
        assertEquals(TimeOfDay.EVENING, TimeOfDay.of(LocalTime.of(19, 30)))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(LocalTime.of(23, 0)))
        assertEquals(TimeOfDay.NIGHT, TimeOfDay.of(LocalTime.of(3, 0)))
    }

    @Test
    fun titles() {
        val seven = LocalTime.of(7, 0)
        assertEquals("Run", ActivityDisplay.title(ActivityType.RUN, seven, null, ActivityRowSettings()))
        assertEquals("Morning run", ActivityDisplay.title(ActivityType.RUN, seven, null, ActivityRowSettings(timeOfDay = true)))
        assertEquals("Morning HIIT", ActivityDisplay.title(ActivityType.HIIT, seven, null, ActivityRowSettings(timeOfDay = true)))
        // A followed route's name wins when asked for.
        assertEquals("River loop", ActivityDisplay.title(ActivityType.RUN, seven, "River loop", ActivityRowSettings(timeOfDay = true)))
        assertEquals("Run", ActivityDisplay.title(ActivityType.RUN, seven, "River loop", ActivityRowSettings(routeName = false)))
    }
}

package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class TrackingNotificationTextTest {
    private val km = Formatters.distance(3_420.0, UnitSystem.METRIC, Locale.getDefault())

    @Test
    fun tracking() {
        assertEquals("$km • 142 bpm", TrackingNotificationText.text(false, true, 3_420.0, 142, UnitSystem.METRIC))
        assertEquals(km, TrackingNotificationText.text(false, true, 3_420.0, null, UnitSystem.METRIC))
    }

    @Test
    fun pausedAndWaiting() {
        assertEquals("Paused • $km", TrackingNotificationText.text(true, true, 3_420.0, null, UnitSystem.METRIC))
        assertEquals("Waiting for GPS • $km", TrackingNotificationText.text(false, false, 3_420.0, null, UnitSystem.METRIC))
    }
}

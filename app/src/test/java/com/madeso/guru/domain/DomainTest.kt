package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class GeoTest {
    @Test
    fun distanceMeters_oneDegreeOfLatitude() {
        assertEquals(111_195.0, Geo.distanceMeters(0.0, 0.0, 1.0, 0.0), 1.0)
    }

    @Test
    fun routeDistance_ignoresGapsBetweenSegments() {
        val points = listOf(
            RoutePoint(0.0, 0.0, segment = 0),
            RoutePoint(0.001, 0.0, segment = 0),
            // Paused and moved far away; the jump must not be counted.
            RoutePoint(1.0, 1.0, segment = 1),
            RoutePoint(1.001, 1.0, segment = 1),
        )
        assertEquals(2 * 111.195, Geo.routeDistanceMeters(points), 0.01)
    }
}

class FormattersTest {
    @Test
    fun duration_formatsMinutesAndHours() {
        assertEquals("00:00", Formatters.duration(-5))
        assertEquals("05:07", Formatters.duration(307_999))
        assertEquals("1:01:01", Formatters.duration(3_661_000))
    }

    @Test
    fun distance_convertsUnits() {
        assertEquals("5.00 km", Formatters.distance(5000.0, UnitSystem.METRIC, Locale.US))
        assertEquals("1.00 mi", Formatters.distance(1609.344, UnitSystem.IMPERIAL, Locale.US))
    }

    @Test
    fun pace_perKmAndMile() {
        assertEquals("5:30 /km", Formatters.pace(5 * 60_000L + 30_000L, 1000.0, UnitSystem.METRIC))
        assertEquals("8:00 /mi", Formatters.pace(8 * 60_000L, 1609.344, UnitSystem.IMPERIAL))
        assertEquals("--:-- /km", Formatters.pace(60_000L, 0.0, UnitSystem.METRIC))
    }

    @Test
    fun speed_perHour() {
        assertEquals("20.0 km/h", Formatters.speed(3_600_000L, 20_000.0, UnitSystem.METRIC, Locale.US))
        assertEquals("0.0 mph", Formatters.speed(0L, 100.0, UnitSystem.IMPERIAL, Locale.US))
    }
}

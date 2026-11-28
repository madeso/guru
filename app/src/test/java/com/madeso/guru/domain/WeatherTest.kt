package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class WeatherTest {
    @Test
    fun wmoCodesGroupIntoConditions() {
        assertEquals(WeatherCondition.CLEAR, WeatherCondition.fromCode(0))
        assertEquals(WeatherCondition.RAIN, WeatherCondition.fromCode(81))
        assertEquals(WeatherCondition.SNOW, WeatherCondition.fromCode(85))
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherCondition.fromCode(99))
        assertNull(WeatherCondition.fromCode(42))
        assertNull(WeatherCondition.fromCode(null))
        // The code stored for a hand-picked condition maps back to it.
        WeatherCondition.entries.forEach { assertEquals(it, WeatherCondition.fromCode(it.code)) }
    }

    @Test
    fun temperaturesAndWindInBothUnits() {
        assertEquals("8°C", WeatherFormat.temperature(8.4, UnitSystem.METRIC))
        assertEquals("47°F", WeatherFormat.temperature(8.4, UnitSystem.IMPERIAL))
        assertEquals("6 m/s", WeatherFormat.windSpeed(6.2, UnitSystem.METRIC, Locale.ROOT))
        assertEquals("14 mph", WeatherFormat.windSpeed(6.2, UnitSystem.IMPERIAL, Locale.ROOT))
        assertEquals(10.0, WeatherFormat.parseTemperature("50", UnitSystem.IMPERIAL)!!, 1e-9)
        assertEquals(-3.5, WeatherFormat.parseTemperature("-3,5", UnitSystem.METRIC)!!, 1e-9)
        assertNull(WeatherFormat.parseWindSpeed("-1", UnitSystem.METRIC))
    }

    @Test
    fun windLine() {
        val weather = ActivityWeather(windSpeedMps = 5.0, windGustMps = 9.0, windDirectionDegrees = 315)
        assertTrue(WeatherFormat.wind(weather, UnitSystem.METRIC)!!.startsWith("Wind 5 m/s from NW, gusts 9"))
        assertNull(WeatherFormat.wind(ActivityWeather(), UnitSystem.METRIC))
    }

    @Test
    fun requestRoundsThePositionAndPicksTheApi() {
        val now = Instant.parse("2026-11-28T12:00:00Z")
        val recent = OpenMeteo.url(59.329323, 18.068581, Instant.parse("2026-11-20T08:30:00Z"), now)
        assertTrue(recent.startsWith("https://api.open-meteo.com/v1/forecast?latitude=59.33&longitude=18.07"))
        assertTrue(recent.contains("start_date=2026-11-20&end_date=2026-11-20"))
        assertTrue(recent.contains("apparent_temperature"))
        val old = OpenMeteo.url(59.33, 18.07, Instant.parse("2025-06-01T08:00:00Z"), now)
        assertTrue(old.startsWith("https://archive-api.open-meteo.com/v1/archive?"))
    }

    @Test
    fun closestHour() {
        val times = listOf("2026-11-20T07:00", "2026-11-20T08:00", "2026-11-20T09:00")
        assertEquals(1, OpenMeteo.closestHour(times, Instant.parse("2026-11-20T08:20:00Z")))
        assertEquals(2, OpenMeteo.closestHour(times, Instant.parse("2026-11-20T08:40:00Z")))
        assertNull(OpenMeteo.closestHour(emptyList(), Instant.parse("2026-11-20T08:40:00Z")))
    }
}

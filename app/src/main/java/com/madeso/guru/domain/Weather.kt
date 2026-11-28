package com.madeso.guru.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Weather conditions, grouped from the WMO weather codes Open-Meteo reports. [code] is the WMO code stored
 * when the condition is entered by hand.
 */
enum class WeatherCondition(val label: String, val code: Int, private val codes: Set<Int>) {
    CLEAR("Clear", 0, setOf(0)),
    MAINLY_CLEAR("Mainly clear", 1, setOf(1)),
    PARTLY_CLOUDY("Partly cloudy", 2, setOf(2)),
    OVERCAST("Overcast", 3, setOf(3)),
    FOG("Fog", 45, setOf(45, 48)),
    DRIZZLE("Drizzle", 51, setOf(51, 53, 55, 56, 57)),
    RAIN("Rain", 63, setOf(61, 63, 65, 66, 67, 80, 81, 82)),
    SNOW("Snow", 73, setOf(71, 73, 75, 77, 85, 86)),
    THUNDERSTORM("Thunderstorm", 95, setOf(95, 96, 99)),
    ;

    companion object {
        fun fromCode(code: Int?): WeatherCondition? = code?.let { c -> entries.firstOrNull { c in it.codes } }
    }
}

/** Where an activity's weather came from. Persisted by [name]. */
enum class WeatherSource { OPEN_METEO, MANUAL }

/** Weather during an activity. Every value is optional, since hand-entered weather may be partial. */
data class ActivityWeather(
    val code: Int? = null,
    val temperatureC: Double? = null,
    /** Apparent temperature: what the temperature felt like with wind and humidity. */
    val feelsLikeC: Double? = null,
    val windSpeedMps: Double? = null,
    val windGustMps: Double? = null,
    /** Direction the wind blows from, degrees clockwise from north. */
    val windDirectionDegrees: Int? = null,
    val source: WeatherSource = WeatherSource.MANUAL,
) {
    val condition: WeatherCondition? get() = WeatherCondition.fromCode(code)

    val isEmpty: Boolean
        get() = code == null && temperatureC == null && feelsLikeC == null && windSpeedMps == null
}

object WeatherFormat {
    fun temperature(celsius: Double, units: UnitSystem): String =
        if (units == UnitSystem.METRIC) "${celsius.roundToInt()}°C" else "${(celsius * 9 / 5 + 32).roundToInt()}°F"

    /** m/s for metric, mph for imperial. */
    fun windSpeed(mps: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String =
        if (units == UnitSystem.METRIC) {
            String.format(locale, "%.0f m/s", mps)
        } else {
            String.format(locale, "%.0f mph", mps * 2.236936)
        }

    fun temperatureUnit(units: UnitSystem): String = if (units == UnitSystem.METRIC) "°C" else "°F"

    fun windUnit(units: UnitSystem): String = if (units == UnitSystem.METRIC) "m/s" else "mph"

    /** Converts typed input in [units] back to Celsius. */
    fun parseTemperature(text: String, units: UnitSystem): Double? {
        val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        return if (units == UnitSystem.METRIC) value else (value - 32) * 5 / 9
    }

    fun parseWindSpeed(text: String, units: UnitSystem): Double? {
        val value = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 } ?: return null
        return if (units == UnitSystem.METRIC) value else value / 2.236936
    }

    /** A temperature or wind for an edit field, in [units], without decimals. */
    fun temperatureInput(celsius: Double?, units: UnitSystem): String =
        celsius?.let { if (units == UnitSystem.METRIC) it else it * 9 / 5 + 32 }?.roundToInt()?.toString().orEmpty()

    fun windInput(mps: Double?, units: UnitSystem): String =
        mps?.let { if (units == UnitSystem.METRIC) it else it * 2.236936 }?.roundToInt()?.toString().orEmpty()

    /** E.g. "Wind 5 m/s from NW, gusts 9 m/s". */
    fun wind(weather: ActivityWeather, units: UnitSystem): String? {
        val speed = weather.windSpeedMps ?: return null
        return buildString {
            append("Wind ").append(windSpeed(speed, units))
            weather.windDirectionDegrees?.let { append(" from ").append(GpsInfo.compass(it.toFloat())) }
            weather.windGustMps?.takeIf { it > speed }?.let { append(", gusts ").append(windSpeed(it, units)) }
        }
    }
}

/** Requests to the free Open-Meteo API (no key or account). */
object OpenMeteo {
    const val ATTRIBUTION = "Weather data by Open-Meteo.com"
    private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
    private const val ARCHIVE_URL = "https://archive-api.open-meteo.com/v1/archive"

    /** The forecast API keeps about three months of past days; older dates come from the archive. */
    private val FORECAST_HISTORY: Duration = Duration.ofDays(80)

    const val HOURLY = "temperature_2m,apparent_temperature,weather_code,wind_speed_10m,wind_gusts_10m,wind_direction_10m"

    /** Rounds to two decimals (about 1 km) so the exact route is never sent. */
    fun round(coordinate: Double): String = String.format(Locale.ROOT, "%.2f", coordinate)

    /** Hourly weather for the UTC day of [time] at the rounded position. */
    fun url(latitude: Double, longitude: Double, time: Instant, now: Instant): String {
        val day = time.atOffset(ZoneOffset.UTC).toLocalDate()
        val base = if (Duration.between(time, now) > FORECAST_HISTORY) ARCHIVE_URL else FORECAST_URL
        return "$base?latitude=${round(latitude)}&longitude=${round(longitude)}&hourly=$HOURLY" +
            "&wind_speed_unit=ms&timezone=GMT&start_date=$day&end_date=$day"
    }

    /** Index of the hourly time (ISO local times in GMT, e.g. "2026-11-28T14:00") closest to [time]. */
    fun closestHour(times: List<String>, time: Instant): Int? = times.withIndex()
        .mapNotNull { (index, text) ->
            runCatching { LocalDateTime.parse(text).toInstant(ZoneOffset.UTC) }.getOrNull()?.let { index to it }
        }
        .minByOrNull { (_, hour) -> abs(Duration.between(hour, time).toMinutes()) }
        ?.first
}

package com.madeso.guru.data

import com.madeso.guru.data.db.ActivityDao
import com.madeso.guru.data.db.ActivityWeatherEntity
import com.madeso.guru.data.db.WeatherDao
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.OpenMeteo
import com.madeso.guru.domain.WeatherSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Weather for activities. Looking it up is opt-in ([com.madeso.guru.data.settings.AppSettings.weatherEnabled]):
 * the activity's first GPS position, rounded to about 1 km, and its time are sent to Open-Meteo. Weather
 * can also be entered by hand, which needs no network.
 */
class WeatherRepository(
    private val dao: WeatherDao,
    private val activityDao: ActivityDao,
    private val settings: SettingsRepository,
    private val errorLog: ErrorLogRepository,
    private val userAgent: String,
) {
    fun observe(activityId: Long): Flow<ActivityWeather?> = dao.observe(activityId).map { it?.toWeather() }

    /** Weather of every activity that has some, by activity id. */
    fun observeAll(): Flow<Map<Long, ActivityWeather>> =
        dao.observeAll().map { list -> list.associate { it.activityId to it.toWeather() } }

    /** Looks up the weather of a just finished activity when the user turned the lookup on. */
    suspend fun onActivityFinished(activityId: Long) {
        if (settings.current().weatherEnabled) fetch(activityId)
    }

    /** Looks up and stores the weather during [activityId]; returns an error message or null. */
    suspend fun fetch(activityId: Long): String? {
        if (!settings.current().weatherEnabled) return "Weather lookup is turned off in Settings"
        val activity = activityDao.get(activityId) ?: return "Activity not found"
        val position = activityDao.getPoints(activityId).firstOrNull() ?: return "No GPS position to look up the weather for"
        // The middle of the activity represents it best.
        val time = Instant.ofEpochMilli(activity.startTime + activity.durationMs / 2)
        val url = OpenMeteo.url(position.latitude, position.longitude, time, Instant.now())
        return try {
            val weather = request(url, time) ?: return "Open-Meteo has no weather for this time and place"
            save(activityId, weather.copy(source = WeatherSource.OPEN_METEO))
            null
        } catch (e: Exception) {
            errorLog.record("Weather lookup", e, details = "Activity $activityId")
            "Could not look up the weather: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    suspend fun save(activityId: Long, weather: ActivityWeather) {
        if (weather.isEmpty) {
            dao.delete(activityId)
            return
        }
        dao.upsert(
            ActivityWeatherEntity(
                activityId = activityId,
                weatherCode = weather.code,
                temperatureC = weather.temperatureC,
                feelsLikeC = weather.feelsLikeC,
                windSpeedMps = weather.windSpeedMps,
                windGustMps = weather.windGustMps,
                windDirectionDegrees = weather.windDirectionDegrees,
                source = weather.source.name,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun clear(activityId: Long) = dao.delete(activityId)

    private suspend fun request(url: String, time: Instant): ActivityWeather? = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw java.io.IOException("Open-Meteo answered ${connection.responseCode}")
            }
            val hourly = JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getJSONObject("hourly")
            val times = hourly.getJSONArray("time").let { array -> List(array.length()) { array.getString(it) } }
            val index = OpenMeteo.closestHour(times, time) ?: return@withContext null
            fun value(name: String): Double? = hourly.optJSONArray(name)?.number(index)
            ActivityWeather(
                code = value("weather_code")?.toInt(),
                temperatureC = value("temperature_2m"),
                feelsLikeC = value("apparent_temperature"),
                windSpeedMps = value("wind_speed_10m"),
                windGustMps = value("wind_gusts_10m"),
                windDirectionDegrees = value("wind_direction_10m")?.toInt(),
            ).takeIf { !it.isEmpty }
        } finally {
            connection.disconnect()
        }
    }

    /** The number at [index], or null for a missing or null value. */
    private fun JSONArray.number(index: Int): Double? =
        if (index >= length() || isNull(index)) null else optDouble(index).takeIf { !it.isNaN() }

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}

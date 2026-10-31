package com.madeso.guru.routing

import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PolylineCodec
import com.madeso.guru.domain.Routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Snaps lines to paths and roads with an OSRM server. Only used when the user picks a routing
 * profile in the planner, since it sends the drawn points to [baseUrl].
 */
class OsrmRouter(
    private val userAgent: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
) {
    /**
     * Matches a freehand line to the road network (falling back to routing through the points)
     * and returns the snapped line, or null when the server can't be used.
     */
    suspend fun match(routing: Routing, points: List<LatLon>, radiusMeters: Double): List<LatLon>? {
        val profile = routing.profile ?: return null
        if (points.size < 2) return null
        val radius = String.format(Locale.ROOT, "%.0f", radiusMeters)
        val radiuses = List(points.size) { radius }.joinToString(";")
        return request(profile, "match", points, "&gaps=ignore&tidy=true&radiuses=$radiuses", "matchings")
            ?: route(routing, points)
    }

    /** Routes through [points] in order and returns the route line, or null on failure. */
    suspend fun route(routing: Routing, points: List<LatLon>): List<LatLon>? {
        val profile = routing.profile ?: return null
        if (points.size < 2) return null
        return request(profile, "route", points, "", "routes")
    }

    private suspend fun request(
        profile: String,
        service: String,
        points: List<LatLon>,
        extra: String,
        resultKey: String,
    ): List<LatLon>? = withContext(Dispatchers.IO) {
        val coordinates = points.joinToString(";") {
            String.format(Locale.ROOT, "%.6f,%.6f", it.longitude, it.latitude)
        }
        val url = URL("$baseUrl/routed-$profile/$service/v1/$profile/$coordinates?overview=full&geometries=polyline6$extra")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", userAgent)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return@withContext null
            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (json.optString("code") != "Ok") return@withContext null
            val results = json.optJSONArray(resultKey) ?: return@withContext null
            // "route" may return alternatives (use the first); "match" may split into several matchings.
            val count = if (resultKey == "routes") minOf(1, results.length()) else results.length()
            val line = (0 until count).flatMap { i ->
                PolylineCodec.decode(results.getJSONObject(i).getString("geometry"))
            }
            line.takeIf { it.size >= 2 }
        } catch (_: java.io.IOException) {
            null
        } catch (_: org.json.JSONException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://routing.openstreetmap.de"
        const val HOST = "routing.openstreetmap.de"
        private const val TIMEOUT_MS = 15_000
    }
}

package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.roundToInt

/** The latest position reported by the location provider, whether or not it was recorded. */
data class GpsFix(
    val latitude: Double,
    val longitude: Double,
    /** Horizontal accuracy (68% radius) in meters. */
    val accuracyMeters: Float?,
    val altitudeMeters: Double? = null,
    val verticalAccuracyMeters: Float? = null,
    val speedMetersPerSecond: Float? = null,
    val bearingDegrees: Float? = null,
    /** E.g. "gps" or "fused". */
    val provider: String? = null,
    /** Monotonic time of the fix in milliseconds, comparable to `SystemClock.elapsedRealtime()`. */
    val elapsedRealtimeMs: Long,
    /** False when the fix was too inaccurate to be added to the track. */
    val recorded: Boolean = true,
)

/** GNSS satellites in view and used in the latest fix. */
data class SatelliteCounts(val used: Int, val visible: Int)

/** Formats GPS details for the overlay on the live map. */
object GpsInfo {
    private const val FEET_PER_METER = 3.28084

    fun rows(
        fix: GpsFix?,
        satellites: SatelliteCounts?,
        units: UnitSystem,
        nowElapsedMs: Long,
        locale: Locale = Locale.getDefault(),
    ): List<Pair<String, String>> = buildList {
        if (fix == null) {
            add("Status" to "Waiting for GPS…")
        } else {
            add("Accuracy" to (fix.accuracyMeters?.let { "±" + length(it.toDouble(), units) } ?: "Unknown"))
            add("Status" to if (fix.recorded) "Recording" else "Too inaccurate, not recorded")
            add("Position" to String.format(locale, "%.5f, %.5f", fix.latitude, fix.longitude))
            fix.altitudeMeters?.let { altitude ->
                val vertical = fix.verticalAccuracyMeters?.let { " ±" + length(it.toDouble(), units) }.orEmpty()
                add("Altitude" to length(altitude, units) + vertical)
            }
            fix.speedMetersPerSecond?.let { add("Speed" to speed(it.toDouble(), units, locale)) }
            fix.bearingDegrees?.let { add("Bearing" to "${it.roundToInt()}° ${compass(it)}") }
            add("Fix age" to age(nowElapsedMs - fix.elapsedRealtimeMs))
            fix.provider?.let { add("Provider" to it) }
        }
        satellites?.let { add("Satellites" to "${it.used} used / ${it.visible} visible") }
    }

    /** Whole meters, or feet for imperial units. */
    fun length(meters: Double, units: UnitSystem): String =
        if (units == UnitSystem.METRIC) "${meters.roundToInt()} m" else "${(meters * FEET_PER_METER).roundToInt()} ft"

    fun speed(metersPerSecond: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String {
        val perHour = metersPerSecond * 3600 / Formatters.metersPerUnit(units)
        return String.format(locale, "%.1f %s", perHour, Formatters.speedUnitLabel(units))
    }

    /** Eight-point compass direction for [degrees] clockwise from north. */
    fun compass(degrees: Float): String {
        val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val normalized = ((degrees % 360) + 360) % 360
        return names[((normalized + 22.5f) / 45f).toInt() % names.size]
    }

    fun age(ms: Long): String = when {
        ms < 1_000 -> "now"
        ms < 60_000 -> "${ms / 1000} s"
        else -> "${ms / 60_000} min"
    }
}

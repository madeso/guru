package com.madeso.guru.domain

import java.util.Locale

enum class UnitSystem { METRIC, IMPERIAL }

object Formatters {
    private const val METERS_PER_KM = 1000.0
    private const val METERS_PER_MILE = 1609.344

    fun metersPerUnit(units: UnitSystem): Double =
        if (units == UnitSystem.METRIC) METERS_PER_KM else METERS_PER_MILE

    fun distanceUnitLabel(units: UnitSystem): String = if (units == UnitSystem.METRIC) "km" else "mi"

    fun speedUnitLabel(units: UnitSystem): String = if (units == UnitSystem.METRIC) "km/h" else "mph"

    fun duration(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0) / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
        }
    }

    fun distance(meters: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String =
        String.format(locale, "%.2f %s", meters / metersPerUnit(units), distanceUnitLabel(units))

    /** Pace as time per km/mile, or a placeholder if there is not enough data. */
    fun pace(durationMs: Long, meters: Double, units: UnitSystem): String {
        val unitLabel = distanceUnitLabel(units)
        if (meters < 1.0 || durationMs <= 0) return "--:-- /$unitLabel"
        val msPerUnit = durationMs / (meters / metersPerUnit(units))
        val totalSeconds = Math.round(msPerUnit / 1000.0)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.ROOT, "%d:%02d /%s", minutes, seconds, unitLabel)
    }

    fun speed(durationMs: Long, meters: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String {
        val value = if (durationMs <= 0) 0.0 else meters / metersPerUnit(units) / (durationMs / 3_600_000.0)
        return String.format(locale, "%.1f %s", value, speedUnitLabel(units))
    }

    fun paceOrSpeed(type: ActivityType, durationMs: Long, meters: Double, units: UnitSystem): String =
        if (type.showsSpeed) speed(durationMs, meters, units) else pace(durationMs, meters, units)
}

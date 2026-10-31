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

    /** Totals that can span many hours, e.g. "125 h 3 min" or "45 min". */
    fun totalDuration(ms: Long): String {
        val totalMinutes = ms.coerceAtLeast(0) / 60_000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (hours > 0) "$hours h $minutes min" else "$minutes min"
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

    fun steps(count: Int, locale: Locale = Locale.getDefault()): String = String.format(locale, "%,d", count)

    fun calories(kcal: Double, locale: Locale = Locale.getDefault()): String =
        String.format(locale, "%,d kcal", Math.round(kcal))

    fun water(ml: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String = when {
        units == UnitSystem.IMPERIAL -> String.format(locale, "%.1f fl oz", ml / ML_PER_US_FL_OZ)
        ml < 1000 -> String.format(locale, "%d ml", Math.round(ml / 10) * 10)
        else -> String.format(locale, "%.2f l", ml / 1000)
    }

    fun weight(kg: Double, units: UnitSystem, locale: Locale = Locale.getDefault()): String =
        if (units == UnitSystem.METRIC) {
            String.format(locale, "%.1f", kg)
        } else {
            String.format(locale, "%.1f", kg / KG_PER_LB)
        }

    fun weightUnitLabel(units: UnitSystem): String = if (units == UnitSystem.METRIC) "kg" else "lb"

    fun weightToKg(value: Double, units: UnitSystem): Double =
        if (units == UnitSystem.METRIC) value else value * KG_PER_LB

    private const val ML_PER_US_FL_OZ = 29.5735
    private const val KG_PER_LB = 0.45359237
}

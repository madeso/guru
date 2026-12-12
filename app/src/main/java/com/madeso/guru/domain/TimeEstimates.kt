package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * How someone covers a route, used to estimate how long it takes: a moving [speedMetersPerSecond] plus breaks.
 * Breaks come every [breakEveryMinutes] of moving time (each [timeBreakSeconds] long), every [breakEveryMeters]
 * (each [distanceBreakSeconds] long), and [fixedBreaks] times whatever the length (each [fixedBreakSeconds] long,
 * e.g. lunch). A zero or null interval turns that kind of break off.
 */
data class TimeEstimateProfile(
    val id: Long = 0,
    val name: String,
    /** [DisplayIcon] id; null shows [TimeEstimates.DEFAULT_ICON]. */
    val icon: String? = null,
    val speedMetersPerSecond: Double,
    val breakEveryMinutes: Int? = null,
    val timeBreakSeconds: Int = 0,
    val breakEveryMeters: Double? = null,
    val distanceBreakSeconds: Int = 0,
    val fixedBreaks: Int = 0,
    val fixedBreakSeconds: Int = 0,
)

/** The estimated time for a distance: moving time plus [breakCount] breaks taking [breakSeconds] in all. */
data class TimeEstimate(val movingSeconds: Long, val breakCount: Int, val breakSeconds: Long) {
    val totalSeconds: Long get() = movingSeconds + breakSeconds
    val totalMs: Long get() = totalSeconds * 1000
}

object TimeEstimates {
    /** Shown for profiles without their own icon. */
    val DEFAULT_ICON = DisplayIcon("schedule")

    /**
     * Estimates [distanceMeters] with [profile]. Breaks fall at whole multiples of the time or distance interval
     * reached *before* the end, so 10 km with a break every 5 km has one break, and the fixed breaks are always
     * added. Breaks every so many minutes count moving time only, so a break doesn't bring the next one closer.
     */
    fun estimate(profile: TimeEstimateProfile, distanceMeters: Double): TimeEstimate? {
        if (profile.speedMetersPerSecond <= 0 || distanceMeters < 0 || distanceMeters.isNaN()) return null
        val moving = distanceMeters / profile.speedMetersPerSecond
        val timeBreaks = profile.breakEveryMinutes?.takeIf { it > 0 }?.let { marksBefore(moving, it * 60.0) } ?: 0
        val distanceBreaks = profile.breakEveryMeters?.takeIf { it > 0 }?.let { marksBefore(distanceMeters, it) } ?: 0
        val fixed = profile.fixedBreaks.coerceAtLeast(0)
        val breakSeconds = timeBreaks.toLong() * profile.timeBreakSeconds.coerceAtLeast(0) +
            distanceBreaks.toLong() * profile.distanceBreakSeconds.coerceAtLeast(0) +
            fixed.toLong() * profile.fixedBreakSeconds.coerceAtLeast(0)
        return TimeEstimate(moving.roundToLong(), timeBreaks + distanceBreaks + fixed, breakSeconds)
    }

    /** Whole multiples of [every] strictly between 0 and [total]. */
    private fun marksBefore(total: Double, every: Double): Int =
        if (total <= 0) 0 else (ceil(total / every - EPSILON).toInt() - 1).coerceAtLeast(0)

    private const val EPSILON = 1e-9

    /** A speed in km/h (or mph in [units]) as meters per second; null unless it is positive. */
    fun parseSpeed(text: String, units: UnitSystem): Double? {
        val value = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() } ?: return null
        return value * Formatters.metersPerUnit(units) / 3600.0
    }

    /** A speed for an edit field, with at most one decimal, e.g. "4.5" or "18". */
    fun speedInput(metersPerSecond: Double, units: UnitSystem): String {
        val value = Math.round(metersPerSecond * 3600.0 / Formatters.metersPerUnit(units) * 10.0) / 10.0
        return if (value == Math.floor(value)) value.toLong().toString() else String.format(Locale.ROOT, "%.1f", value)
    }

    fun formatSpeed(metersPerSecond: Double, units: UnitSystem): String =
        speedInput(metersPerSecond, units) + " " + Formatters.speedUnitLabel(units)

    /** A break length such as "10 min", "1 h 15 min" or "45 s". */
    fun formatLength(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = s % 3600 / 60
        val rest = s % 60
        return buildList {
            if (h > 0) add("$h h")
            if (m > 0) add("$m min")
            if (rest > 0 || (h == 0L && m == 0L)) add("$rest s")
        }.joinToString(" ")
    }

    /** An estimated total such as "2 h 35 min" or "40 min", rounded to the minute. */
    fun formatTotal(seconds: Long): String {
        val minutes = (seconds.coerceAtLeast(0) + 30) / 60
        return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
    }

    /** One line describing the profile, e.g. "4.5 km/h • 10 min every 60 min • 1 × 30 min". */
    fun describe(profile: TimeEstimateProfile, units: UnitSystem): String = buildList {
        add(formatSpeed(profile.speedMetersPerSecond, units))
        profile.breakEveryMinutes?.takeIf { it > 0 && profile.timeBreakSeconds > 0 }?.let {
            add("${formatLength(profile.timeBreakSeconds.toLong())} every ${formatLength(it * 60L)}")
        }
        profile.breakEveryMeters?.takeIf { it > 0 && profile.distanceBreakSeconds > 0 }?.let {
            add("${formatLength(profile.distanceBreakSeconds.toLong())} every ${GearWear.formatDistanceInput(it, units)} ${Formatters.distanceUnitLabel(units)}")
        }
        if (profile.fixedBreaks > 0) add("${profile.fixedBreaks} × ${formatLength(profile.fixedBreakSeconds.toLong())}")
    }.joinToString(" • ")

    /** What a breakdown says under the total, e.g. "3:20 moving • 3 breaks, 50 min". */
    fun breakdown(estimate: TimeEstimate): String =
        "${formatTotal(estimate.movingSeconds)} moving" + when (estimate.breakCount) {
            0 -> " • no breaks"
            1 -> " • 1 break, ${formatTotal(estimate.breakSeconds)}"
            else -> " • ${estimate.breakCount} breaks, ${formatTotal(estimate.breakSeconds)}"
        }

    /** Example profiles offered when there are none yet. */
    val EXAMPLES: List<TimeEstimateProfile> = listOf(
        TimeEstimateProfile(
            name = "Walk",
            icon = "directions_walk",
            speedMetersPerSecond = 5.0 / 3.6,
        ),
        TimeEstimateProfile(
            name = "Hike",
            icon = "hiking",
            speedMetersPerSecond = 4.0 / 3.6,
            breakEveryMinutes = 60,
            timeBreakSeconds = 10 * 60,
            fixedBreaks = 1,
            fixedBreakSeconds = 30 * 60,
        ),
        TimeEstimateProfile(
            name = "Easy ride",
            icon = "directions_bike",
            speedMetersPerSecond = 18.0 / 3.6,
            breakEveryMeters = 25_000.0,
            distanceBreakSeconds = 5 * 60,
        ),
    )
}

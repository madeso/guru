package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToLong

/** How a break repeats. Stored by name: never rename. */
enum class BreakRepeat(val label: String) {
    /** At every whole multiple of the amount, before the end. */
    EVERY("Every"),

    /** Once, when the amount is reached before the end. */
    AT("At"),

    /** Once, however long the route is (e.g. lunch); the amount isn't used. */
    FIXED("Fixed"),
}

/** What a break's amount measures. Stored by name: never rename. */
enum class BreakBasis(val label: String) { TIME("Time"), DISTANCE("Distance") }

/**
 * One kind of break in a profile, [lengthSeconds] long. [amount] is seconds of moving time for [BreakBasis.TIME]
 * and meters for [BreakBasis.DISTANCE]; [BreakRepeat.FIXED] breaks ignore it.
 */
data class PlannedBreak(
    val repeat: BreakRepeat,
    val basis: BreakBasis = BreakBasis.TIME,
    val amount: Double = 0.0,
    val lengthSeconds: Int,
)

/** How someone covers a route, used to estimate how long it takes: a moving [speedMetersPerSecond] plus [breaks]. */
data class TimeEstimateProfile(
    val id: Long = 0,
    val name: String,
    /** [DisplayIcon] id; null shows [TimeEstimates.DEFAULT_ICON]. */
    val icon: String? = null,
    val speedMetersPerSecond: Double,
    val breaks: List<PlannedBreak> = emptyList(),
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
     * Estimates [distanceMeters] with [profile]. Every and at breaks only count when their mark is reached *before*
     * the end, so 10 km with a break every 5 km has one; fixed breaks always count. Time marks count moving time
     * only, so a break doesn't bring the next one closer.
     */
    fun estimate(profile: TimeEstimateProfile, distanceMeters: Double): TimeEstimate? {
        if (profile.speedMetersPerSecond <= 0 || distanceMeters < 0 || distanceMeters.isNaN()) return null
        val moving = distanceMeters / profile.speedMetersPerSecond
        var count = 0
        var seconds = 0L
        for (b in profile.breaks) {
            val total = if (b.basis == BreakBasis.TIME) moving else distanceMeters
            val times = when (b.repeat) {
                BreakRepeat.EVERY -> if (b.amount > 0) marksBefore(total, b.amount) else 0
                BreakRepeat.AT -> if (b.amount >= 0 && b.amount < total) 1 else 0
                BreakRepeat.FIXED -> 1
            }
            count += times
            seconds += times.toLong() * b.lengthSeconds.coerceAtLeast(0)
        }
        return TimeEstimate(moving.roundToLong(), count, seconds)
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

    /** A break's amount, e.g. "1 h" or "5 km". */
    fun formatAmount(b: PlannedBreak, units: UnitSystem): String = when (b.basis) {
        BreakBasis.TIME -> formatLength(b.amount.roundToLong())
        BreakBasis.DISTANCE -> "${GearWear.formatDistanceInput(b.amount, units)} ${Formatters.distanceUnitLabel(units)}"
    }

    /** One break, e.g. "10 min every 1 h", "30 min at 3 h" or "30 min fixed". */
    fun describe(b: PlannedBreak, units: UnitSystem): String {
        val length = formatLength(b.lengthSeconds.toLong())
        return when (b.repeat) {
            BreakRepeat.EVERY -> "$length every ${formatAmount(b, units)}"
            BreakRepeat.AT -> "$length at ${formatAmount(b, units)}"
            BreakRepeat.FIXED -> "$length fixed"
        }
    }

    /** One line describing the profile, e.g. "4.5 km/h • 10 min every 1 h • 30 min at 3 h". */
    fun describe(profile: TimeEstimateProfile, units: UnitSystem): String =
        (listOf(formatSpeed(profile.speedMetersPerSecond, units)) + profile.breaks.map { describe(it, units) }).joinToString(" • ")

    /** What a breakdown says under the total, e.g. "3 h 20 min moving • 3 breaks, 50 min". */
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
            breaks = listOf(
                PlannedBreak(BreakRepeat.EVERY, BreakBasis.TIME, 60 * 60.0, 10 * 60),
                PlannedBreak(BreakRepeat.AT, BreakBasis.TIME, 3 * 60 * 60.0, 30 * 60),
            ),
        ),
        TimeEstimateProfile(
            name = "Easy ride",
            icon = "directions_bike",
            speedMetersPerSecond = 18.0 / 3.6,
            breaks = listOf(PlannedBreak(BreakRepeat.EVERY, BreakBasis.DISTANCE, 25_000.0, 5 * 60)),
        ),
    )
}

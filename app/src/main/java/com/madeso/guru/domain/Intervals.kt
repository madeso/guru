package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.roundToInt

/** What ends an interval section: a time or a distance. */
sealed interface SectionGoal {
    data class Time(val ms: Long) : SectionGoal
    data class Distance(val meters: Double) : SectionGoal
}

/** A target range; either end may be open. */
data class TargetRange(val min: Double? = null, val max: Double? = null) {
    val isSet: Boolean get() = min != null || max != null
}

/** Where a live value is relative to its target. */
enum class TargetStatus { BELOW, IN_RANGE, ABOVE }

/** One section of an interval as tracking uses it. */
data class PlannedSection(
    val name: String,
    val color: Int,
    val prompt: String?,
    val goal: SectionGoal,
    /** Beats per minute. */
    val heartRate: TargetRange = TargetRange(),
    /** Seconds per kilometer. */
    val pace: TargetRange = TargetRange(),
    /** Show and say [pace] as a speed (km/h or mph) instead. */
    val paceAsSpeed: Boolean = false,
)

/** An interval ready to track: its name and sections in order. */
data class IntervalPlan(val id: Long, val name: String, val sections: List<PlannedSection>)

object Intervals {
    /**
     * A nominal pace used only to draw distance sections next to time sections on the interval bar (6:00/km);
     * intervals of only one kind are drawn by their own unit.
     */
    const val NOMINAL_SECONDS_PER_KM = 360.0

    /**
     * Share of each section in the whole interval, for the colored bar under its name: by time when all sections
     * are timed, by distance when all are distances, otherwise by time with distances at [NOMINAL_SECONDS_PER_KM].
     */
    fun barWeights(goals: List<SectionGoal>): List<Float> {
        if (goals.isEmpty()) return emptyList()
        val allDistance = goals.all { it is SectionGoal.Distance }
        val sizes = goals.map { goal ->
            when (goal) {
                is SectionGoal.Time -> goal.ms / 1000.0
                is SectionGoal.Distance -> if (allDistance) goal.meters else goal.meters / 1000 * NOMINAL_SECONDS_PER_KM
            }
        }
        val total = sizes.sum()
        return if (total <= 0) goals.map { 1f / goals.size } else sizes.map { (it / total).toFloat() }
    }

    /** How far into a section is: elapsed active time and distance since it started. */
    data class Progress(val elapsedMs: Long, val meters: Double)

    fun isDone(goal: SectionGoal, progress: Progress): Boolean = when (goal) {
        is SectionGoal.Time -> progress.elapsedMs >= goal.ms
        is SectionGoal.Distance -> progress.meters >= goal.meters
    }

    /** Fraction of the section done, 0 to 1. */
    fun fraction(goal: SectionGoal, progress: Progress): Float = when (goal) {
        is SectionGoal.Time -> if (goal.ms <= 0) 1f else (progress.elapsedMs.toFloat() / goal.ms).coerceIn(0f, 1f)
        is SectionGoal.Distance -> if (goal.meters <= 0) 1f else (progress.meters / goal.meters).toFloat().coerceIn(0f, 1f)
    }

    /** E.g. "1:23 left" or "320 m left". */
    fun remaining(goal: SectionGoal, progress: Progress, units: UnitSystem): String = when (goal) {
        is SectionGoal.Time -> Formatters.duration((goal.ms - progress.elapsedMs).coerceAtLeast(0)) + " left"
        is SectionGoal.Distance -> formatDistance((goal.meters - progress.meters).coerceAtLeast(0.0), units) + " left"
    }

    /** E.g. "4:00" or "400 m" / "1.5 km". */
    fun describe(goal: SectionGoal, units: UnitSystem): String = when (goal) {
        is SectionGoal.Time -> Formatters.duration(goal.ms)
        is SectionGoal.Distance -> formatDistance(goal.meters, units)
    }

    /** Short distances in meters (or yards), longer ones in km (or miles). */
    fun formatDistance(meters: Double, units: UnitSystem): String = when {
        units == UnitSystem.IMPERIAL && meters < 1609.344 -> "${(meters * 1.0936133).roundToInt()} yd"
        units == UnitSystem.METRIC && meters < 1000 -> "${meters.roundToInt()} m"
        else -> Formatters.distance(meters, units)
    }

    fun status(value: Double?, target: TargetRange): TargetStatus? {
        if (value == null || !target.isSet) return null
        return when {
            target.min != null && value < target.min -> TargetStatus.BELOW
            target.max != null && value > target.max -> TargetStatus.ABOVE
            else -> TargetStatus.IN_RANGE
        }
    }

    /** Pace in seconds per km over [meters] in [ms]; null until there is enough to say. */
    fun paceSecondsPerKm(ms: Long, meters: Double): Double? = if (meters < 20 || ms <= 0) null else ms / 1000.0 / (meters / 1000)

    /** "m:ss" per km (or per mile) for a pace in seconds per km. */
    fun formatPace(secondsPerKm: Double, units: UnitSystem): String {
        val perUnit = if (units == UnitSystem.METRIC) secondsPerKm else secondsPerKm * 1.609344
        val total = perUnit.roundToInt()
        return String.format(Locale.ROOT, "%d:%02d /%s", total / 60, total % 60, Formatters.distanceUnitLabel(units))
    }

    /** Parses "m:ss" or plain minutes into milliseconds; null when it isn't a positive time. */
    fun parseTime(text: String): Long? {
        val t = text.trim()
        val parts = t.split(':')
        val ms = when (parts.size) {
            1 -> parts[0].replace(',', '.').toDoubleOrNull()?.let { (it * 60_000).toLong() }
            2 -> {
                val m = parts[0].toLongOrNull()
                val s = parts[1].toLongOrNull()
                if (m == null || s == null || s !in 0..59) null else (m * 60 + s) * 1000
            }
            3 -> {
                val h = parts[0].toLongOrNull()
                val m = parts[1].toLongOrNull()
                val s = parts[2].toLongOrNull()
                if (h == null || m == null || s == null || m !in 0..59 || s !in 0..59) null else ((h * 60 + m) * 60 + s) * 1000
            }
            else -> null
        }
        return ms?.takeIf { it > 0 }
    }

    /** Speed in km/h (or mph) for a pace in seconds per km. */
    fun speed(secondsPerKm: Double, units: UnitSystem): Double {
        val kmh = 3600.0 / secondsPerKm
        return if (units == UnitSystem.METRIC) kmh else kmh / 1.609344
    }

    /** E.g. "12.5 km/h" for a pace in seconds per km. */
    fun formatSpeed(secondsPerKm: Double, units: UnitSystem): String =
        speedInput(secondsPerKm, units) + " " + Formatters.speedUnitLabel(units)

    /** A speed with at most one decimal, e.g. "12.5" or "20". */
    fun speedInput(secondsPerKm: Double, units: UnitSystem): String {
        val rounded = (speed(secondsPerKm, units) * 10).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.ROOT, "%.1f", rounded)
    }

    /** Parses a speed in km/h (or mph in [units]) into seconds per km; null unless it is positive. */
    fun parseSpeed(text: String, units: UnitSystem): Double? {
        val value = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        val kmh = if (units == UnitSystem.METRIC) value else value * 1.609344
        return 3600.0 / kmh
    }

    /** The pace, or speed when [asSpeed], for display. */
    fun formatPaceOrSpeed(secondsPerKm: Double, units: UnitSystem, asSpeed: Boolean): String =
        if (asSpeed) formatSpeed(secondsPerKm, units) else formatPace(secondsPerKm, units)

    /** A pace target as shown in lists, e.g. "5:00-5:30 /km" or "20-25 km/h"; null when unset. */
    fun describeTarget(target: TargetRange, units: UnitSystem, asSpeed: Boolean): String? {
        val min = target.min
        val max = target.max
        if (min == null && max == null) return null
        if (!asSpeed) {
            val unit = " /" + Formatters.distanceUnitLabel(units)
            fun p(v: Double) = formatPace(v, units).removeSuffix(unit)
            return when {
                min != null && max != null -> "${p(min)}-${p(max)}$unit"
                min != null -> "no faster than ${p(min)}$unit"
                else -> "no slower than ${p(max!!)}$unit"
            }
        }
        // The fastest pace is the highest speed.
        val unit = " " + Formatters.speedUnitLabel(units)
        return when {
            min != null && max != null -> "${speedInput(max, units)}-${speedInput(min, units)}$unit"
            max != null -> "at least ${speedInput(max, units)}$unit"
            else -> "at most ${speedInput(min!!, units)}$unit"
        }
    }

    /** Parses a pace "m:ss" (per km or mile in [units]) into seconds per km. */
    fun parsePace(text: String, units: UnitSystem): Double? {
        val ms = parseTime(text) ?: return null
        val perUnit = ms / 1000.0
        return if (units == UnitSystem.METRIC) perUnit else perUnit / 1.609344
    }
}

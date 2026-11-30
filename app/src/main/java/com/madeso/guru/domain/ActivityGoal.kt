package com.madeso.guru.domain

/**
 * A goal for an activity without an interval: a time and/or distance to reach, and optional heart rate and pace
 * ranges to stay in. Pace is seconds per km (min = fastest), shown as a speed when [paceAsSpeed].
 */
data class ActivityGoal(
    val timeMs: Long? = null,
    val distanceMeters: Double? = null,
    val heartRate: TargetRange = TargetRange(),
    val pace: TargetRange = TargetRange(),
    val paceAsSpeed: Boolean = false,
) {
    val isSet: Boolean get() = hasEnd || heartRate.isSet || pace.isSet

    /** Whether there is a time or distance to reach. */
    val hasEnd: Boolean get() = timeMs != null || distanceMeters != null
}

/** What happens once the time and distance of a goal are reached. Stored by name, so never rename constants. */
enum class GoalReachedAction(val label: String) {
    KEEP_GOING("Keep tracking"),
    PAUSE("Pause"),
    COMPLETE("Complete the activity"),
}

object ActivityGoals {
    const val DEFAULT_SPEECH = "Goal reached"

    /** Reached when every set end (time, distance) is; a goal without one is never reached. */
    fun isReached(goal: ActivityGoal, elapsedMs: Long, meters: Double): Boolean =
        goal.hasEnd &&
            (goal.timeMs == null || elapsedMs >= goal.timeMs) &&
            (goal.distanceMeters == null || meters >= goal.distanceMeters)

    fun timeFraction(goal: ActivityGoal, elapsedMs: Long): Float? =
        goal.timeMs?.let { if (it <= 0) 1f else (elapsedMs.toFloat() / it).coerceIn(0f, 1f) }

    fun distanceFraction(goal: ActivityGoal, meters: Double): Float? =
        goal.distanceMeters?.let { if (it <= 0) 1f else (meters / it).toFloat().coerceIn(0f, 1f) }

    /** Parses "h:mm", as typed in hours and minutes boxes, into milliseconds; null unless positive. */
    fun parseHoursMinutes(text: String): Long? = text.trim().takeIf { it.isNotEmpty() }?.let { Intervals.parseTime("$it:00") }

    /** "h:mm" for a time in hours and minutes boxes. */
    fun hoursMinutesInput(ms: Long): String {
        val minutes = ms / 60_000
        return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
    }

    /** E.g. "30:00 · 5 km · HR 140–160 · 5:00-5:30 /km". */
    fun describe(goal: ActivityGoal, units: UnitSystem): String = listOfNotNull(
        goal.timeMs?.let(Formatters::duration),
        goal.distanceMeters?.let { Intervals.formatDistance(it, units) },
        heartRateText(goal.heartRate)?.let { "HR $it" },
        Intervals.describeTarget(goal.pace, units, goal.paceAsSpeed),
    ).joinToString(" · ")

    private fun heartRateText(target: TargetRange): String? {
        val min = target.min?.toInt()
        val max = target.max?.toInt()
        return when {
            min != null && max != null -> "$min–$max"
            min != null -> "≥ $min"
            max != null -> "≤ $max"
            else -> null
        }
    }

    private const val FIELD = '\u001F'

    /** Stored with control characters, since org.json is stubbed in unit tests. Fields that aren't set are empty. */
    fun encode(goal: ActivityGoal): String = listOf(
        goal.timeMs?.toString(),
        goal.distanceMeters?.let(::number),
        goal.heartRate.min?.let(::number),
        goal.heartRate.max?.let(::number),
        goal.pace.min?.let(::number),
        goal.pace.max?.let(::number),
        if (goal.paceAsSpeed) "1" else "0",
    ).joinToString(FIELD.toString()) { it.orEmpty() }

    /** Null for nothing stored, a malformed value, or a goal with nothing set. */
    fun decode(text: String?): ActivityGoal? {
        if (text.isNullOrEmpty()) return null
        val f = text.split(FIELD)
        if (f.size < 7) return null
        fun d(i: Int) = f[i].toDoubleOrNull()?.takeIf { it > 0 }
        val goal = ActivityGoal(
            timeMs = f[0].toLongOrNull()?.takeIf { it > 0 },
            distanceMeters = d(1),
            heartRate = TargetRange(d(2), d(3)),
            pace = TargetRange(d(4), d(5)),
            paceAsSpeed = f[6] == "1",
        )
        return goal.takeIf { it.isSet }
    }

    private fun number(value: Double): String = value.toString()
}

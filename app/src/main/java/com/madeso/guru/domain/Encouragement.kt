package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * A value encouragement can say, written as `{key}` in the text. Keys are stored in the user's text, so never
 * change them.
 */
enum class EncouragementValue(val key: String, val label: String, val description: String) {
    DISTANCE("distance", "Distance", "E.g. 3 kilometers"),
    TIME("time", "Time", "Active time, e.g. 16 minutes 20 seconds"),
    PACE("pace", "Average pace", "Over the whole activity, e.g. 5 minutes 27 seconds per kilometer"),
    LAP_PACE("lap_pace", "Pace since last time", "Since the previous encouragement, e.g. the last kilometer"),
    SPEED("speed", "Average speed", "Over the whole activity, e.g. 11 kilometers per hour"),
    LAP_SPEED("lap_speed", "Speed since last time", "Since the previous encouragement"),
    HEART_RATE("heart_rate", "Heart rate", "The latest reading, e.g. 152"),
    AVERAGE_HEART_RATE("avg_heart_rate", "Average heart rate", "Over the whole activity"),
    CALORIES("calories", "Calories", "Estimated so far, e.g. 230"),
    ACTIVITY("activity", "Activity type", "E.g. Run"),
    ;

    val placeholder: String get() = "{$key}"
}

/** What an encouragement can mention. [lapMs] and [lapMeters] cover the stretch since the previous one. */
data class EncouragementStats(
    val activity: String,
    val elapsedMs: Long,
    val meters: Double,
    val lapMs: Long,
    val lapMeters: Double,
    val heartRate: Int? = null,
    val averageHeartRate: Int? = null,
    val calories: Double? = null,
    val units: UnitSystem = UnitSystem.METRIC,
)

/**
 * Encouragement: spoken (and/or a sound) every so far and/or every so long while tracking. The text is the
 * user's, with `{value}` placeholders ([EncouragementValue]); a part in square brackets is left out when a value
 * in it isn't known, e.g. `[heart rate {heart_rate}]` without a heart rate sensor.
 */
object Encouragement {
    const val DEFAULT_TEXT = "{distance}, {time}. Average pace {pace}. [Heart rate {heart_rate}.] Keep it up!"

    /** Suggested distances in meters; metric shows them in km, imperial uses miles. */
    val DISTANCE_OPTIONS_METRIC = listOf(500, 1000, 2000, 5000)
    val DISTANCE_OPTIONS_IMPERIAL = listOf(402, 805, 1609, 3219)
    const val DEFAULT_DISTANCE_METERS = 1000

    /** Suggested times; 0 means off. */
    val MINUTE_OPTIONS = listOf(1, 5, 10, 15, 30)
    const val DEFAULT_MINUTES = 0

    const val MAX_MINUTES = 24 * 60
    private const val MAX_KILOMETERS = 1000.0
    private const val METERS_PER_MILE = 1609.344

    /** Paces over less than this aren't said; they would be meaningless. */
    private const val MIN_PACE_METERS = 10.0

    private val BRACKETS = Regex("""\[([^\[\]]*)]""")
    private val PLACEHOLDER = Regex("""\{([a-z_]+)\}""")

    fun distanceOptions(units: UnitSystem) = if (units == UnitSystem.METRIC) DISTANCE_OPTIONS_METRIC else DISTANCE_OPTIONS_IMPERIAL

    /** E.g. "every 1 km", "0.5 mi"; 0 is off. */
    fun distanceLabel(meters: Int, units: UnitSystem): String {
        if (meters <= 0) return "Off"
        val value = if (units == UnitSystem.METRIC) meters / 1000.0 else meters / METERS_PER_MILE
        return trimmed(value) + if (units == UnitSystem.METRIC) " km" else " mi"
    }

    /** The distance as typed in the custom dialog, in km or miles. */
    fun distanceInput(meters: Int, units: UnitSystem): String =
        trimmed(if (units == UnitSystem.METRIC) meters / 1000.0 else meters / METERS_PER_MILE)

    /** A custom distance in km or miles (decimal point or comma) as meters; null unless above 0 and at most 1000. */
    fun parseDistance(text: String, units: UnitSystem): Int? {
        val value = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (value <= 0 || value > MAX_KILOMETERS) return null
        val meters = (value * if (units == UnitSystem.METRIC) 1000.0 else METERS_PER_MILE).roundToInt()
        return meters.takeIf { it >= 1 }
    }

    fun minutesLabel(minutes: Int): String = if (minutes <= 0) "Off" else "$minutes min"

    /** A custom time in whole minutes, 1 to [MAX_MINUTES]. */
    fun parseMinutes(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..MAX_MINUTES }

    /** What the settings say, e.g. "every 1 km and every 5 min". */
    fun describe(distanceMeters: Int, minutes: Int, units: UnitSystem): String = listOfNotNull(
        distanceMeters.takeIf { it > 0 }?.let { "every " + distanceLabel(it, units) },
        minutes.takeIf { it > 0 }?.let { "every " + minutesLabel(it) },
    ).joinToString(" and ").ifEmpty { "never (no distance or time set)" }

    fun value(value: EncouragementValue, stats: EncouragementStats, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? = when (value) {
        EncouragementValue.DISTANCE -> Speech.distance(stats.meters, stats.units, phrases)
        EncouragementValue.TIME -> Speech.duration(stats.elapsedMs, phrases)
        EncouragementValue.PACE -> pace(stats.elapsedMs, stats.meters, stats.units, phrases)
        EncouragementValue.LAP_PACE -> pace(stats.lapMs, stats.lapMeters, stats.units, phrases)
        EncouragementValue.SPEED -> speed(stats.elapsedMs, stats.meters, stats.units, phrases)
        EncouragementValue.LAP_SPEED -> speed(stats.lapMs, stats.lapMeters, stats.units, phrases)
        EncouragementValue.HEART_RATE -> stats.heartRate?.toString()
        EncouragementValue.AVERAGE_HEART_RATE -> stats.averageHeartRate?.toString()
        EncouragementValue.CALORIES -> stats.calories?.takeIf { it > 0 }?.roundToInt()?.toString()
        EncouragementValue.ACTIVITY -> stats.activity
    }

    /**
     * [text] with its placeholders filled in. Bracketed parts are kept (without the brackets) only when every
     * value in them is known; an unknown placeholder outside brackets is said as nothing.
     */
    fun render(text: String, stats: EncouragementStats, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String {
        fun valueOf(key: String): String? =
            EncouragementValue.entries.firstOrNull { it.key == key }?.let { value(it, stats, phrases) }?.trim()?.takeIf { it.isNotEmpty() }

        fun fill(part: String): String? {
            var missing = false
            val filled = PLACEHOLDER.replace(part) { match ->
                valueOf(match.groupValues[1]) ?: run {
                    missing = true
                    ""
                }
            }
            return filled.takeUnless { missing }
        }

        val withOptional = BRACKETS.replace(text) { match -> fill(match.groupValues[1]) ?: "" }
        val filled = PLACEHOLDER.replace(withOptional) { match -> valueOf(match.groupValues[1]).orEmpty() }
        return filled
            .replace(Regex("""\s+"""), " ")
            .replace(Regex("""\s+([,.!?])"""), "$1")
            .trim()
    }

    /** E.g. "5 minutes 27 seconds per kilometer"; null for (almost) no distance. */
    fun pace(ms: Long, meters: Double, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? {
        if (meters < MIN_PACE_METERS || ms <= 0) return null
        val unitMeters = if (units == UnitSystem.METRIC) 1000.0 else METERS_PER_MILE
        val perUnitMs = (ms / meters * unitMeters).roundToLong()
        val unit = phrases[if (units == UnitSystem.METRIC) SpeechPhrase.PACE_UNIT_METRIC else SpeechPhrase.PACE_UNIT_IMPERIAL]
        return Speech.duration(perUnitMs, phrases) + " per " + unit
    }

    /** E.g. "11.5 kilometers per hour"; null for (almost) no distance. */
    fun speed(ms: Long, meters: Double, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? {
        if (meters < MIN_PACE_METERS || ms <= 0) return null
        val unitMeters = if (units == UnitSystem.METRIC) 1000.0 else METERS_PER_MILE
        val perHour = meters / unitMeters / (ms / 3_600_000.0)
        val unit = phrases[if (units == UnitSystem.METRIC) SpeechPhrase.SPEED_UNIT_METRIC else SpeechPhrase.SPEED_UNIT_IMPERIAL]
        return trimmed((perHour * 10).roundToInt() / 10.0) + " " + unit
    }

    /** An example for the settings preview: 3 km (or 2 miles) in about 16 minutes. */
    fun sample(units: UnitSystem, activity: String = "Run"): EncouragementStats {
        val meters = if (units == UnitSystem.METRIC) 3000.0 else 2 * METERS_PER_MILE
        val lap = if (units == UnitSystem.METRIC) 1000.0 else METERS_PER_MILE
        return EncouragementStats(
            activity = activity,
            elapsedMs = (meters * 0.327).roundToLong() * 1000,
            meters = meters,
            lapMs = (lap * 0.318).roundToLong() * 1000,
            lapMeters = lap,
            heartRate = 152,
            averageHeartRate = 147,
            calories = 231.0,
            units = units,
        )
    }

    private fun trimmed(value: Double): String {
        val rounded = (value * 100).roundToInt() / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.ROOT, "%.2f", rounded).trimEnd('0')
    }
}

/**
 * Decides when to encourage: every [distanceStepMeters] of distance and/or every [timeStepMs] of active time
 * (0 turns either off). Marks passed together, or skipped while no check ran, give one encouragement.
 */
class EncouragementSchedule(private val distanceStepMeters: Double, private val timeStepMs: Long) {
    private var nextMeters = distanceStepMeters
    private var nextMs = timeStepMs
    private var lapStartMs = 0L
    private var lapStartMeters = 0.0

    val enabled: Boolean get() = distanceStepMeters > 0 || timeStepMs > 0

    /** Whether a mark was passed at [elapsedMs] and [meters]; if so the next marks move past them. */
    fun due(elapsedMs: Long, meters: Double): Boolean {
        var due = false
        if (distanceStepMeters > 0 && meters >= nextMeters) {
            due = true
            while (nextMeters <= meters) nextMeters += distanceStepMeters
        }
        if (timeStepMs > 0 && elapsedMs >= nextMs) {
            due = true
            while (nextMs <= elapsedMs) nextMs += timeStepMs
        }
        return due
    }

    /** The time and distance since the previous call (or the start); starts the next stretch. */
    fun lap(elapsedMs: Long, meters: Double): Pair<Long, Double> {
        val lap = (elapsedMs - lapStartMs) to (meters - lapStartMeters)
        lapStartMs = elapsedMs
        lapStartMeters = meters
        return lap
    }
}

package com.madeso.guru.domain

import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** A value an announcement can say. Stored by [name], so never rename or remove constants. */
enum class SpeechParam(val label: String, val description: String) {
    PROMPT("Section prompt", "The spoken prompt of the section's type"),
    SECTION("Section name", "E.g. Run or Walk"),
    GOAL("Goal", "E.g. 4 minutes or 400 meters"),
    NUMBER("Section number", "E.g. section 3"),
    COUNT("Number of sections", "E.g. of 8"),
    LEFT("Sections left", "E.g. 5 sections left, including this one"),
    HEART_RATE("Heart rate target", "E.g. heart rate 140 to 160"),
    PACE("Pace target", "E.g. pace 5 minutes to 5 minutes 30 seconds per kilometer, or speed 20 to 25 kilometers per hour"),
    NEXT("Next section", "E.g. then Walk; nothing on the last section"),
    INTERVAL("Interval name", "The name of the interval program"),
}

/** One entry of an announcement pattern: a value, or text the user typed. */
sealed interface SpeechPart {
    data class Text(val text: String) : SpeechPart
    data class Param(val param: SpeechParam) : SpeechPart
}

/** Everything an announcement of a new section can mention. [index] is 0-based. */
data class SectionAnnouncement(
    val interval: String,
    val section: PlannedSection,
    val index: Int,
    val count: Int,
    val next: PlannedSection?,
    val units: UnitSystem,
)

object Speech {
    /** What older versions said: the section prompt only. */
    val DEFAULT_PATTERN: List<SpeechPart> = listOf(SpeechPart.Param(SpeechParam.PROMPT))

    const val DEFAULT_TEST_TEXT = "This is how Guru sounds while you train."
    const val MIN_RATE = 0.5f
    const val MAX_RATE = 2f

    private const val PART = '\u001E'
    private const val TEXT = 'T'
    private const val PARAM = 'P'

    /** Encoded with control characters, since org.json is stubbed in unit tests. */
    fun encode(parts: List<SpeechPart>): String = parts.joinToString(PART.toString()) {
        when (it) {
            is SpeechPart.Text -> TEXT + it.text.replace(PART, ' ')
            is SpeechPart.Param -> PARAM + it.param.name
        }
    }

    /** Null (never saved) is the default pattern; unknown values are left out. */
    fun decode(text: String?): List<SpeechPart> {
        if (text == null) return DEFAULT_PATTERN
        if (text.isEmpty()) return emptyList()
        return text.split(PART).mapNotNull { entry ->
            when (entry.firstOrNull()) {
                TEXT -> SpeechPart.Text(entry.drop(1))
                PARAM -> SpeechParam.entries.firstOrNull { it.name == entry.drop(1) }?.let { SpeechPart.Param(it) }
                else -> null
            }
        }
    }

    /** The entries that say something, separated by a space. Empty when nothing is said. */
    fun render(parts: List<SpeechPart>, announcement: SectionAnnouncement): String = parts.mapNotNull {
        when (it) {
            is SpeechPart.Text -> it.text
            is SpeechPart.Param -> value(it.param, announcement)
        }?.trim()?.takeIf { text -> text.isNotEmpty() }
    }.joinToString(" ")

    fun value(param: SpeechParam, a: SectionAnnouncement): String? = when (param) {
        SpeechParam.PROMPT -> a.section.prompt
        SpeechParam.SECTION -> a.section.name
        SpeechParam.GOAL -> goal(a.section.goal, a.units)
        SpeechParam.NUMBER -> "section ${a.index + 1}"
        SpeechParam.COUNT -> "of ${a.count}"
        SpeechParam.LEFT -> (a.count - a.index).let { if (it == 1) "last section" else "$it sections left" }
        SpeechParam.HEART_RATE -> heartRate(a.section.heartRate)
        SpeechParam.PACE -> pace(a.section.pace, a.units, a.section.paceAsSpeed)
        SpeechParam.NEXT -> a.next?.let { "then ${it.name}" }
        SpeechParam.INTERVAL -> a.interval
    }

    fun goal(goal: SectionGoal, units: UnitSystem): String = when (goal) {
        is SectionGoal.Time -> duration(goal.ms)
        is SectionGoal.Distance -> distance(goal.meters, units)
    }

    /** E.g. "1 hour 5 minutes", "4 minutes 30 seconds" or "45 seconds". */
    fun duration(ms: Long): String {
        val total = (ms / 1000.0).roundToLong().coerceAtLeast(0)
        val parts = listOfNotNull(
            (total / 3600).takeIf { it > 0 }?.let { count(it, "hour") },
            (total / 60 % 60).takeIf { it > 0 }?.let { count(it, "minute") },
            (total % 60).takeIf { it > 0 || total == 0L }?.let { count(it, "second") },
        )
        return parts.joinToString(" ")
    }

    /** E.g. "400 meters", "1.5 kilometers", "800 yards" or "2 miles". */
    fun distance(meters: Double, units: UnitSystem): String = when {
        units == UnitSystem.METRIC && meters < 1000 -> count(meters.roundToInt().toLong(), "meter")
        units == UnitSystem.METRIC -> decimal(meters / 1000, "kilometer")
        meters < 1609.344 -> count((meters * 1.0936133).roundToInt().toLong(), "yard")
        else -> decimal(meters / 1609.344, "mile")
    }

    fun heartRate(target: TargetRange): String? {
        val min = target.min?.roundToInt()
        val max = target.max?.roundToInt()
        return when {
            min != null && max != null -> "heart rate $min to $max"
            min != null -> "heart rate above $min"
            max != null -> "heart rate below $max"
            else -> null
        }
    }

    /** Paces are seconds per km; min is the fastest. With [asSpeed] it is said as a speed. */
    fun pace(target: TargetRange, units: UnitSystem, asSpeed: Boolean = false): String? {
        if (asSpeed) return speed(target, units)
        val unit = if (units == UnitSystem.METRIC) "kilometer" else "mile"
        fun spoken(secondsPerKm: Double) =
            duration(((if (units == UnitSystem.METRIC) secondsPerKm else secondsPerKm * 1.609344) * 1000).roundToLong())
        val min = target.min
        val max = target.max
        return when {
            min != null && max != null -> "pace ${spoken(min)} to ${spoken(max)} per $unit"
            min != null -> "pace no faster than ${spoken(min)} per $unit"
            max != null -> "pace no slower than ${spoken(max)} per $unit"
            else -> null
        }
    }

    /** E.g. "speed 20 to 25 kilometers per hour"; the fastest pace (min) is the highest speed. */
    fun speed(target: TargetRange, units: UnitSystem): String? {
        val unit = if (units == UnitSystem.METRIC) "kilometers per hour" else "miles per hour"
        val low = target.max?.let { Intervals.speedInput(it, units) }
        val high = target.min?.let { Intervals.speedInput(it, units) }
        return when {
            low != null && high != null -> "speed $low to $high $unit"
            low != null -> "speed above $low $unit"
            high != null -> "speed below $high $unit"
            else -> null
        }
    }

    private fun count(n: Long, unit: String) = if (n == 1L) "1 $unit" else "$n ${unit}s"

    private fun decimal(value: Double, unit: String): String {
        val rounded = (value * 10).roundToInt() / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.ROOT, "%.1f", rounded)
        return if (text == "1") "1 $unit" else "$text ${unit}s"
    }

    /** An example used to preview a pattern. */
    fun sample(units: UnitSystem): SectionAnnouncement {
        val run = PlannedSection(
            name = "Run",
            color = 0,
            prompt = "Run now",
            goal = SectionGoal.Time(4 * 60_000),
            heartRate = TargetRange(150.0, 165.0),
            pace = TargetRange(300.0, 330.0),
        )
        val walk = PlannedSection(name = "Walk", color = 0, prompt = "Walk", goal = SectionGoal.Time(90_000))
        return SectionAnnouncement("4 times 4 minutes", run, index = 2, count = 8, next = walk, units = units)
    }
}

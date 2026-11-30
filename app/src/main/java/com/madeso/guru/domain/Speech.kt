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

/** Which part of the voice settings a [SpeechPhrase] is listed under. */
enum class SpeechPhraseGroup(val label: String) {
    SECTIONS("Sections"),
    TARGETS("Targets"),
    UNITS("Units"),
}

/**
 * A configurable piece of spoken text. `{name}` in the text is replaced by the matching [placeholders]
 * value. Stored by [name], so never rename or remove constants.
 */
enum class SpeechPhrase(
    val label: String,
    val default: String,
    val group: SpeechPhraseGroup,
    val placeholders: List<String> = emptyList(),
) {
    SECTION_NUMBER("Section number", "section {number}", SpeechPhraseGroup.SECTIONS, listOf("number")),
    SECTION_COUNT("Number of sections", "of {count}", SpeechPhraseGroup.SECTIONS, listOf("count")),
    SECTIONS_LEFT("Sections left", "{left} sections left", SpeechPhraseGroup.SECTIONS, listOf("left")),
    LAST_SECTION("Last section", "last section", SpeechPhraseGroup.SECTIONS),
    NEXT("Next section", "then {name}", SpeechPhraseGroup.SECTIONS, listOf("name")),
    DONE("Interval done", "Interval done", SpeechPhraseGroup.SECTIONS),
    HEART_RATE_RANGE("Heart rate range", "heart rate {min} to {max}", SpeechPhraseGroup.TARGETS, listOf("min", "max")),
    HEART_RATE_ABOVE("Heart rate, minimum only", "heart rate above {min}", SpeechPhraseGroup.TARGETS, listOf("min")),
    HEART_RATE_BELOW("Heart rate, maximum only", "heart rate below {max}", SpeechPhraseGroup.TARGETS, listOf("max")),
    PACE_RANGE("Pace range", "pace {fastest} to {slowest} per {unit}", SpeechPhraseGroup.TARGETS, listOf("fastest", "slowest", "unit")),
    PACE_FASTEST("Pace, fastest only", "pace no faster than {fastest} per {unit}", SpeechPhraseGroup.TARGETS, listOf("fastest", "unit")),
    PACE_SLOWEST("Pace, slowest only", "pace no slower than {slowest} per {unit}", SpeechPhraseGroup.TARGETS, listOf("slowest", "unit")),
    SPEED_RANGE("Speed range", "speed {low} to {high} {unit}", SpeechPhraseGroup.TARGETS, listOf("low", "high", "unit")),
    SPEED_ABOVE("Speed, minimum only", "speed above {low} {unit}", SpeechPhraseGroup.TARGETS, listOf("low", "unit")),
    SPEED_BELOW("Speed, maximum only", "speed below {high} {unit}", SpeechPhraseGroup.TARGETS, listOf("high", "unit")),
    HOUR("1 hour", "{n} hour", SpeechPhraseGroup.UNITS, listOf("n")),
    HOURS("Hours", "{n} hours", SpeechPhraseGroup.UNITS, listOf("n")),
    MINUTE("1 minute", "{n} minute", SpeechPhraseGroup.UNITS, listOf("n")),
    MINUTES("Minutes", "{n} minutes", SpeechPhraseGroup.UNITS, listOf("n")),
    SECOND("1 second", "{n} second", SpeechPhraseGroup.UNITS, listOf("n")),
    SECONDS("Seconds", "{n} seconds", SpeechPhraseGroup.UNITS, listOf("n")),
    METER("1 meter", "{n} meter", SpeechPhraseGroup.UNITS, listOf("n")),
    METERS("Meters", "{n} meters", SpeechPhraseGroup.UNITS, listOf("n")),
    KILOMETER("1 kilometer", "{n} kilometer", SpeechPhraseGroup.UNITS, listOf("n")),
    KILOMETERS("Kilometers", "{n} kilometers", SpeechPhraseGroup.UNITS, listOf("n")),
    YARD("1 yard", "{n} yard", SpeechPhraseGroup.UNITS, listOf("n")),
    YARDS("Yards", "{n} yards", SpeechPhraseGroup.UNITS, listOf("n")),
    MILE("1 mile", "{n} mile", SpeechPhraseGroup.UNITS, listOf("n")),
    MILES("Miles", "{n} miles", SpeechPhraseGroup.UNITS, listOf("n")),
    PACE_UNIT_METRIC("Pace unit, metric", "kilometer", SpeechPhraseGroup.UNITS),
    PACE_UNIT_IMPERIAL("Pace unit, imperial", "mile", SpeechPhraseGroup.UNITS),
    SPEED_UNIT_METRIC("Speed unit, metric", "kilometers per hour", SpeechPhraseGroup.UNITS),
    SPEED_UNIT_IMPERIAL("Speed unit, imperial", "miles per hour", SpeechPhraseGroup.UNITS),
    ;

    /** Placeholders the text doesn't use; worth pointing out, since that value is then never said. */
    fun missingPlaceholders(text: String): List<String> = placeholders.filter { "{$it}" !in text }
}

/** The user's texts for [SpeechPhrase]s; phrases not in [overrides] use their default. */
data class SpeechPhrases(val overrides: Map<SpeechPhrase, String> = emptyMap()) {
    operator fun get(phrase: SpeechPhrase): String = overrides[phrase] ?: phrase.default

    fun format(phrase: SpeechPhrase, vararg values: Pair<String, Any>): String =
        values.fold(get(phrase)) { text, (key, value) -> text.replace("{$key}", value.toString()) }

    /** Sets [phrase] to [text]; the default text removes the override. */
    fun with(phrase: SpeechPhrase, text: String): SpeechPhrases =
        SpeechPhrases(if (text == phrase.default) overrides - phrase else overrides + (phrase to text))

    companion object {
        val DEFAULT = SpeechPhrases()
    }
}

/** The example section the voice settings preview, which the user can change. Paces are seconds per km. */
data class SpeechSample(
    val interval: String = "4 times 4 minutes",
    val section: String = "Run",
    val prompt: String = "Run now",
    /** A time goal, or a distance goal when null. */
    val goalMs: Long? = 4 * 60_000L,
    val goalMeters: Double = 400.0,
    val minHeartRate: Int? = 150,
    val maxHeartRate: Int? = 165,
    val fastestPace: Double? = 300.0,
    val slowestPace: Double? = 330.0,
    val paceAsSpeed: Boolean = false,
    /** 1-based. */
    val number: Int = 3,
    val count: Int = 8,
    /** Blank on the last section. */
    val next: String = "Walk",
) {
    fun announcement(units: UnitSystem): SectionAnnouncement {
        val count = count.coerceAtLeast(1)
        val section = PlannedSection(
            name = section,
            color = 0,
            prompt = prompt,
            goal = goalMs?.let { SectionGoal.Time(it) } ?: SectionGoal.Distance(goalMeters),
            heartRate = TargetRange(minHeartRate?.toDouble(), maxHeartRate?.toDouble()),
            pace = TargetRange(fastestPace, slowestPace),
            paceAsSpeed = paceAsSpeed,
        )
        val next = next.trim().takeIf { it.isNotEmpty() }?.let { PlannedSection(name = it, color = 0, prompt = it, goal = SectionGoal.Time(60_000)) }
        return SectionAnnouncement(interval, section, number.coerceIn(1, count) - 1, count, next, units)
    }
}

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
    fun render(parts: List<SpeechPart>, announcement: SectionAnnouncement, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String = parts.mapNotNull {
        when (it) {
            is SpeechPart.Text -> it.text
            is SpeechPart.Param -> value(it.param, announcement, phrases)
        }?.trim()?.takeIf { text -> text.isNotEmpty() }
    }.joinToString(" ")

    fun value(param: SpeechParam, a: SectionAnnouncement, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? = when (param) {
        SpeechParam.PROMPT -> a.section.prompt
        SpeechParam.SECTION -> a.section.name
        SpeechParam.GOAL -> goal(a.section.goal, a.units, phrases)
        SpeechParam.NUMBER -> phrases.format(SpeechPhrase.SECTION_NUMBER, "number" to a.index + 1)
        SpeechParam.COUNT -> phrases.format(SpeechPhrase.SECTION_COUNT, "count" to a.count)
        SpeechParam.LEFT -> (a.count - a.index).let {
            if (it == 1) phrases[SpeechPhrase.LAST_SECTION] else phrases.format(SpeechPhrase.SECTIONS_LEFT, "left" to it)
        }
        SpeechParam.HEART_RATE -> heartRate(a.section.heartRate, phrases)
        SpeechParam.PACE -> pace(a.section.pace, a.units, a.section.paceAsSpeed, phrases)
        SpeechParam.NEXT -> a.next?.let { phrases.format(SpeechPhrase.NEXT, "name" to it.name) }
        SpeechParam.INTERVAL -> a.interval
    }

    fun goal(goal: SectionGoal, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String = when (goal) {
        is SectionGoal.Time -> duration(goal.ms, phrases)
        is SectionGoal.Distance -> distance(goal.meters, units, phrases)
    }

    /** E.g. "1 hour 5 minutes", "4 minutes 30 seconds" or "45 seconds". */
    fun duration(ms: Long, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String {
        val total = (ms / 1000.0).roundToLong().coerceAtLeast(0)
        val parts = listOfNotNull(
            (total / 3600).takeIf { it > 0 }?.let { count(it, SpeechPhrase.HOUR, SpeechPhrase.HOURS, phrases) },
            (total / 60 % 60).takeIf { it > 0 }?.let { count(it, SpeechPhrase.MINUTE, SpeechPhrase.MINUTES, phrases) },
            (total % 60).takeIf { it > 0 || total == 0L }?.let { count(it, SpeechPhrase.SECOND, SpeechPhrase.SECONDS, phrases) },
        )
        return parts.joinToString(" ")
    }

    /** E.g. "400 meters", "1.5 kilometers", "800 yards" or "2 miles". */
    fun distance(meters: Double, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String = when {
        units == UnitSystem.METRIC && meters < 1000 -> count(meters.roundToInt().toLong(), SpeechPhrase.METER, SpeechPhrase.METERS, phrases)
        units == UnitSystem.METRIC -> decimal(meters / 1000, SpeechPhrase.KILOMETER, SpeechPhrase.KILOMETERS, phrases)
        meters < 1609.344 -> count((meters * 1.0936133).roundToInt().toLong(), SpeechPhrase.YARD, SpeechPhrase.YARDS, phrases)
        else -> decimal(meters / 1609.344, SpeechPhrase.MILE, SpeechPhrase.MILES, phrases)
    }

    fun heartRate(target: TargetRange, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? {
        val min = target.min?.roundToInt()
        val max = target.max?.roundToInt()
        return when {
            min != null && max != null -> phrases.format(SpeechPhrase.HEART_RATE_RANGE, "min" to min, "max" to max)
            min != null -> phrases.format(SpeechPhrase.HEART_RATE_ABOVE, "min" to min)
            max != null -> phrases.format(SpeechPhrase.HEART_RATE_BELOW, "max" to max)
            else -> null
        }
    }

    /** Paces are seconds per km; min is the fastest. With [asSpeed] it is said as a speed. */
    fun pace(target: TargetRange, units: UnitSystem, asSpeed: Boolean = false, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? {
        if (asSpeed) return speed(target, units, phrases)
        val unit = phrases[if (units == UnitSystem.METRIC) SpeechPhrase.PACE_UNIT_METRIC else SpeechPhrase.PACE_UNIT_IMPERIAL]
        fun spoken(secondsPerKm: Double) =
            duration(((if (units == UnitSystem.METRIC) secondsPerKm else secondsPerKm * 1.609344) * 1000).roundToLong(), phrases)
        val min = target.min
        val max = target.max
        return when {
            min != null && max != null ->
                phrases.format(SpeechPhrase.PACE_RANGE, "fastest" to spoken(min), "slowest" to spoken(max), "unit" to unit)
            min != null -> phrases.format(SpeechPhrase.PACE_FASTEST, "fastest" to spoken(min), "unit" to unit)
            max != null -> phrases.format(SpeechPhrase.PACE_SLOWEST, "slowest" to spoken(max), "unit" to unit)
            else -> null
        }
    }

    /** E.g. "speed 20 to 25 kilometers per hour"; the fastest pace (min) is the highest speed. */
    fun speed(target: TargetRange, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String? {
        val unit = phrases[if (units == UnitSystem.METRIC) SpeechPhrase.SPEED_UNIT_METRIC else SpeechPhrase.SPEED_UNIT_IMPERIAL]
        val low = target.max?.let { Intervals.speedInput(it, units) }
        val high = target.min?.let { Intervals.speedInput(it, units) }
        return when {
            low != null && high != null -> phrases.format(SpeechPhrase.SPEED_RANGE, "low" to low, "high" to high, "unit" to unit)
            low != null -> phrases.format(SpeechPhrase.SPEED_ABOVE, "low" to low, "unit" to unit)
            high != null -> phrases.format(SpeechPhrase.SPEED_BELOW, "high" to high, "unit" to unit)
            else -> null
        }
    }

    private fun count(n: Long, one: SpeechPhrase, many: SpeechPhrase, phrases: SpeechPhrases) =
        phrases.format(if (n == 1L) one else many, "n" to n)

    private fun decimal(value: Double, one: SpeechPhrase, many: SpeechPhrase, phrases: SpeechPhrases): String {
        val rounded = (value * 10).roundToInt() / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.ROOT, "%.1f", rounded)
        return phrases.format(if (text == "1") one else many, "n" to text)
    }

    /** An example used to preview a pattern. */
    fun sample(units: UnitSystem): SectionAnnouncement = SpeechSample().announcement(units)

    private const val ENTRY = '\u001E'
    private const val FIELD = '\u001F'

    /** Only the changed phrases, as `NAME<US>text` entries. */
    fun encodePhrases(phrases: SpeechPhrases): String = phrases.overrides.entries.joinToString(ENTRY.toString()) { (phrase, text) ->
        phrase.name + FIELD + text.replace(ENTRY, ' ').replace(FIELD, ' ')
    }

    /** Unknown phrase names are left out. */
    fun decodePhrases(text: String?): SpeechPhrases = SpeechPhrases(
        text.orEmpty().split(ENTRY).mapNotNull { entry ->
            val name = entry.substringBefore(FIELD, "")
            SpeechPhrase.entries.firstOrNull { it.name == name }?.let { it to entry.substringAfter(FIELD) }
        }.toMap(),
    )

    fun encodeSample(s: SpeechSample): String = listOf(
        s.interval, s.section, s.prompt, s.goalMs, s.goalMeters, s.minHeartRate, s.maxHeartRate,
        s.fastestPace, s.slowestPace, s.paceAsSpeed, s.number, s.count, s.next,
    ).joinToString(FIELD.toString()) { it?.toString()?.replace(FIELD, ' ').orEmpty() }

    /** Null or an unreadable value gives the default sample. */
    fun decodeSample(text: String?): SpeechSample {
        val f = text?.split(FIELD)?.takeIf { it.size >= 13 } ?: return SpeechSample()
        val d = SpeechSample()
        return SpeechSample(
            interval = f[0],
            section = f[1],
            prompt = f[2],
            goalMs = f[3].toLongOrNull(),
            goalMeters = f[4].toDoubleOrNull() ?: d.goalMeters,
            minHeartRate = f[5].toIntOrNull(),
            maxHeartRate = f[6].toIntOrNull(),
            fastestPace = f[7].toDoubleOrNull(),
            slowestPace = f[8].toDoubleOrNull(),
            paceAsSpeed = f[9].toBoolean(),
            number = f[10].toIntOrNull() ?: d.number,
            count = f[11].toIntOrNull() ?: d.count,
            next = f[12],
        )
    }
}

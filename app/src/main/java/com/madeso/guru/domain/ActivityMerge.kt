package com.madeso.guru.domain

import kotlin.math.abs

/** One of the two activities being compared or merged. */
enum class MergeSide { FIRST, SECOND;

    val other: MergeSide get() = if (this == FIRST) SECOND else FIRST
}

/** A kind of data a merge takes from one of the two activities. */
enum class MergePart(val label: String) {
    /** The activity that is kept: its type, times, gear, plan link and Health Connect link. */
    BASE("Activity kept (type and times)"),
    ROUTE("GPS track"),
    HEART_RATE("Heart rate"),
    DISTANCE("Distance"),
    STEPS("Steps"),
    CALORIES("Calories"),
    SENSORS("Ascent and cadence"),
    WEATHER("Weather"),
}

/** What one activity of a potential duplicate pair has, for choosing what to merge. */
data class MergeInfo(
    val points: Int,
    val heartRateSamples: Int,
    val avgHeartRate: Int?,
    val distanceMeters: Double,
    val steps: Int?,
    val calories: Double?,
    val ascentMeters: Double?,
    val avgCadence: Int?,
    val hasWeather: Boolean,
) {
    fun has(part: MergePart): Boolean = when (part) {
        MergePart.BASE -> true
        MergePart.ROUTE -> points > 0
        MergePart.HEART_RATE -> heartRateSamples > 0 || avgHeartRate != null
        MergePart.DISTANCE -> distanceMeters > 0
        MergePart.STEPS -> steps != null
        MergePart.CALORIES -> calories != null
        MergePart.SENSORS -> ascentMeters != null || avgCadence != null
        MergePart.WEATHER -> hasWeather
    }

    /** How much of [part] there is, to prefer the richer copy. */
    fun amount(part: MergePart): Double = when (part) {
        MergePart.ROUTE -> points.toDouble()
        MergePart.HEART_RATE -> heartRateSamples.toDouble()
        MergePart.DISTANCE -> distanceMeters
        MergePart.STEPS -> steps?.toDouble() ?: 0.0
        MergePart.CALORIES -> calories ?: 0.0
        else -> if (has(part)) 1.0 else 0.0
    }
}

object ActivityMerge {
    /** Orange and blue: told apart by most colour vision deficiencies. */
    val DEFAULT_COLORS: Pair<Int, Int> = 0xFFE65100.toInt() to 0xFF1565C0.toInt()

    /** Colours offered for the compare map's lines. */
    val PALETTE: List<Int> = listOf(
        0xFFE65100, 0xFF1565C0, 0xFF2E7D32, 0xFFC62828, 0xFF6A1B9A, 0xFF00838F, 0xFFF9A825, 0xFF212121,
    ).map { it.toInt() }

    /** The sides [part] can be taken from: those that have it, or both when neither does. */
    fun sources(part: MergePart, first: MergeInfo, second: MergeInfo): Set<MergeSide> {
        val sides = buildSet {
            if (first.has(part)) add(MergeSide.FIRST)
            if (second.has(part)) add(MergeSide.SECOND)
        }
        return sides.ifEmpty { setOf(MergeSide.FIRST, MergeSide.SECOND) }
    }

    /**
     * A proposed merge: [keep] is kept, and every other part comes from the side that has it, the one with
     * more of it (more GPS points, more heart rate samples) when both do, and otherwise from [keep].
     */
    fun defaultChoice(first: MergeInfo, second: MergeInfo, keep: MergeSide = MergeSide.FIRST): Map<MergePart, MergeSide> =
        MergePart.entries.associateWith { part ->
            if (part == MergePart.BASE) return@associateWith keep
            val kept = if (keep == MergeSide.FIRST) first else second
            val other = if (keep == MergeSide.FIRST) second else first
            when {
                !other.has(part) -> keep
                !kept.has(part) -> keep.other
                other.amount(part) > kept.amount(part) -> keep.other
                else -> keep
            }
        }

    /** E.g. "Starts 2 min 10 s later" for [second] compared to [first]; "Starts at the same time" within a second. */
    fun startDifference(first: Long, second: Long): String = difference("Starts", first, second)

    /** Like [startDifference] for the end times. */
    fun endDifference(first: Long, second: Long): String = difference("Ends", first, second)

    private fun difference(what: String, first: Long, second: Long): String {
        val diff = second - first
        if (abs(diff) < 1_000) return "$what at the same time"
        return "$what ${timeSpan(abs(diff))} ${if (diff > 0) "later" else "earlier"}"
    }

    /** E.g. "1 h 4 min", "2 min 10 s", "45 s". */
    fun timeSpan(ms: Long): String {
        val total = ms / 1_000
        val hours = total / 3_600
        val minutes = total % 3_600 / 60
        val seconds = total % 60
        return when {
            hours > 0 -> if (minutes > 0) "$hours h $minutes min" else "$hours h"
            minutes > 0 -> if (seconds > 0) "$minutes min $seconds s" else "$minutes min"
            else -> "$seconds s"
        }
    }

    /** What merging does, for the confirmation: one line per part, given the activities' names. */
    fun summary(choice: Map<MergePart, MergeSide>, names: Pair<String, String>): List<String> {
        fun name(side: MergeSide) = if (side == MergeSide.FIRST) names.first else names.second
        val keep = choice[MergePart.BASE] ?: MergeSide.FIRST
        return buildList {
            add("${name(keep)} is kept and ${name(keep.other)} is deleted.")
            MergePart.entries.filter { it != MergePart.BASE }.forEach { part ->
                add("${part.label} from ${name(choice[part] ?: keep)}")
            }
            add("Gear of both is kept.")
        }
    }
}

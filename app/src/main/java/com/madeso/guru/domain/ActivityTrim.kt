package com.madeso.guru.domain

/** A GPS point with its time, for trimming. [segment] changes after every pause. */
data class TimedPoint(val time: Long, val latitude: Double, val longitude: Double, val segment: Int)

/** An activity's totals after trimming it to [start]..[end]. */
data class TrimResult(
    val start: Long,
    val end: Long,
    val durationMs: Long,
    val distanceMeters: Double,
    /** Kept fraction of the active time, used to scale totals that only exist as a sum (steps, imported calories). */
    val activeFraction: Double,
)

/**
 * Trimming an activity's start and end. Totals are scaled rather than recomputed, so they stay consistent
 * with how they were measured while tracking (GPS jitter filtering, pauses).
 */
object ActivityTrim {
    /** Trims shorter than this are refused, so an activity can't be trimmed to nothing. */
    const val MIN_LENGTH_MS = 60_000L

    /**
     * Times when tracking was running: each segment from its first to its last point, with the first stretched
     * back to [start] and the last forward to [end], since tracking ran before the first fix and after the last.
     * Gaps between segments are pauses. Without points the whole activity counts as active.
     */
    fun activeIntervals(start: Long, end: Long, points: List<TimedPoint>): List<LongRange> {
        val spans = points.groupBy { it.segment }.values
            .map { segment -> segment.minOf { it.time }..segment.maxOf { it.time } }
            .sortedBy { it.first }
        if (spans.isEmpty()) return listOf(start..end)
        return spans.mapIndexed { index, span ->
            val first = if (index == 0) minOf(start, span.first) else span.first
            val last = if (index == spans.lastIndex) maxOf(end, span.last) else span.last
            first..last
        }
    }

    /** Milliseconds of [intervals] inside [from]..[to]. */
    fun activeMillis(intervals: List<LongRange>, from: Long, to: Long): Long = intervals.sumOf { range ->
        (minOf(range.last, to) - maxOf(range.first, from)).coerceAtLeast(0)
    }

    /** Length of the path through [points] inside [from]..[to], not joining across pauses. */
    fun pathMeters(points: List<TimedPoint>, from: Long = Long.MIN_VALUE, to: Long = Long.MAX_VALUE): Double =
        points.filter { it.time in from..to }
            .zipWithNext()
            .filter { (a, b) -> a.segment == b.segment }
            .sumOf { (a, b) -> Geo.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude) }

    /**
     * Totals of an activity running [start]..[end] with [durationMs] and [distanceMeters] after trimming it to
     * [from]..[to] (clamped to the activity).
     */
    fun trim(
        start: Long,
        end: Long,
        durationMs: Long,
        distanceMeters: Double,
        points: List<TimedPoint>,
        from: Long,
        to: Long,
    ): TrimResult {
        val newStart = from.coerceIn(start, end)
        val newEnd = to.coerceIn(newStart, end)
        val intervals = activeIntervals(start, end, points)
        val totalActive = activeMillis(intervals, start, end)
        val fraction = if (totalActive > 0) activeMillis(intervals, newStart, newEnd).toDouble() / totalActive else 0.0
        val fullPath = pathMeters(points)
        val distance = if (fullPath > 0) distanceMeters * pathMeters(points, newStart, newEnd) / fullPath else distanceMeters * fraction
        return TrimResult(
            start = newStart,
            end = newEnd,
            durationMs = Math.round(durationMs * fraction),
            distanceMeters = distance,
            activeFraction = fraction,
        )
    }
}

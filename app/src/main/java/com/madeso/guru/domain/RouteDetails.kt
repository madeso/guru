package com.madeso.guru.domain

/** The shape of a planned route, computed from its line and segments for the route preview. */
data class RouteShape(
    val distanceMeters: Double,
    val pointCount: Int,
    /** Straight-line distance between the first and last point. */
    val startToEndMeters: Double,
    /** Whether the route ends close to where it starts. */
    val isLoop: Boolean,
    /** The point farthest (straight line) from the start, and how far it is. */
    val farthestFromStartMeters: Double,
    /** Size of the area the route covers: west to east and south to north. */
    val widthMeters: Double,
    val heightMeters: Double,
    val segments: List<SegmentSummary>,
)

/** How much of a route was entered one way: by kind of input and routing. */
data class SegmentSummary(val kind: SegmentKind, val routing: Routing, val count: Int, val distanceMeters: Double) {
    val label: String
        get() = when (kind) {
            SegmentKind.TAP -> "Tapped"
            SegmentKind.DRAW -> "Drawn"
            SegmentKind.TRACK -> "From a track"
        } + if (kind == SegmentKind.TRACK) "" else ", ${routing.label.lowercase()}"
}

/** One finished activity that followed a route. */
data class RouteRun(val id: Long, val type: ActivityType, val startTime: Long, val durationMs: Long, val distanceMeters: Double)

/** Totals over the finished activities that followed a route. */
data class RouteRunStats(
    val count: Int,
    val fastest: RouteRun,
    val slowest: RouteRun,
    val averageDurationMs: Long,
    val totalDistanceMeters: Double,
    val totalDurationMs: Long,
    val first: RouteRun,
    val last: RouteRun,
)

object RouteDetails {
    /** A route whose end is at most this far from its start counts as a loop. */
    const val LOOP_MAX_GAP_METERS = 100.0

    fun shape(points: List<LatLon>, segments: List<RouteSegment>): RouteShape {
        val start = points.firstOrNull()
        val end = points.lastOrNull()
        val startToEnd = if (start != null && end != null) distance(start, end) else 0.0
        val farthest = if (start == null) 0.0 else points.maxOf { distance(start, it) }
        var width = 0.0
        var height = 0.0
        if (points.isNotEmpty()) {
            val minLat = points.minOf { it.latitude }
            val maxLat = points.maxOf { it.latitude }
            val minLon = points.minOf { it.longitude }
            val maxLon = points.maxOf { it.longitude }
            val midLat = (minLat + maxLat) / 2
            height = Geo.distanceMeters(minLat, minLon, maxLat, minLon)
            // Measured along the middle latitude, so it is the typical width rather than the widest edge.
            width = Geo.distanceMeters(midLat, minLon, midLat, maxLon)
        }
        val summaries = segments
            .groupBy { it.kind to (if (it.kind == SegmentKind.TRACK) Routing.NONE else it.routing) }
            .map { (key, group) ->
                SegmentSummary(key.first, key.second, group.size, group.sumOf { Geo.pathDistanceMeters(it.line) })
            }
            .sortedByDescending { it.distanceMeters }
        return RouteShape(
            distanceMeters = Geo.pathDistanceMeters(points),
            pointCount = points.size,
            startToEndMeters = startToEnd,
            isLoop = points.size > 2 && startToEnd <= LOOP_MAX_GAP_METERS,
            farthestFromStartMeters = farthest,
            widthMeters = width,
            heightMeters = height,
            segments = summaries,
        )
    }

    /** Statistics over [runs]; null when the route was never followed. Activities without a duration are left out. */
    fun runStats(runs: List<RouteRun>): RouteRunStats? {
        val timed = runs.filter { it.durationMs > 0 }
        if (timed.isEmpty()) return null
        return RouteRunStats(
            count = timed.size,
            fastest = timed.minBy { it.durationMs },
            slowest = timed.maxBy { it.durationMs },
            averageDurationMs = timed.sumOf { it.durationMs } / timed.size,
            totalDistanceMeters = timed.sumOf { it.distanceMeters },
            totalDurationMs = timed.sumOf { it.durationMs },
            first = timed.minBy { it.startTime },
            last = timed.maxBy { it.startTime },
        )
    }

    private fun distance(a: LatLon, b: LatLon) = Geo.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)
}

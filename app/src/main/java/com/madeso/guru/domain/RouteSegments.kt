package com.madeso.guru.domain

/** How a piece of a planned route was entered. Stored by name, so never rename constants. */
enum class SegmentKind { TAP, DRAW, TRACK }

/** How the raw input of a segment is turned into the route line. Stored by name. */
enum class Routing(val label: String, val profile: String?) {
    NONE("Straight", null),
    FOOT("Foot", "foot"),
    BIKE("Bike", "bike"),
}

/**
 * A piece of a planned route. [raw] is what the user entered (a tapped point, a freehand stroke
 * or a recorded track) and is kept so it can be converted again; [line] is the converted result
 * that becomes part of the route.
 */
data class RouteSegment(
    val kind: SegmentKind,
    val routing: Routing,
    val raw: List<LatLon>,
    val line: List<LatLon>,
)

object RouteSegments {
    /** The route line: every segment's line joined in order, without repeated points. */
    fun flatten(segments: List<RouteSegment>): List<LatLon> {
        val result = ArrayList<LatLon>()
        for (segment in segments) {
            for (p in segment.line) if (result.lastOrNull() != p) result += p
        }
        return result
    }

    /** Converts raw input to straight lines; freehand input is simplified with [toleranceMeters]. */
    fun straight(kind: SegmentKind, raw: List<LatLon>, toleranceMeters: Double): List<LatLon> =
        if (kind == SegmentKind.TAP) raw else Geo.simplify(raw, toleranceMeters)

    /**
     * Waypoints for a routing request: the end of the route so far (so the new part connects to
     * it) followed by the simplified input, evenly thinned to at most [max] points with both ends kept.
     */
    fun waypoints(previousEnd: LatLon?, raw: List<LatLon>, toleranceMeters: Double, max: Int): List<LatLon> {
        require(max >= 2)
        val points = listOfNotNull(previousEnd) + Geo.simplify(raw, toleranceMeters)
        if (points.size <= max) return points
        val step = (points.size - 1).toDouble() / (max - 1)
        return List(max) { i -> points[Math.round(i * step).toInt()] }
    }
}

/** Decoder for the Google encoded polyline format (used by OSRM's `polyline6` geometries). */
object PolylineCodec {
    fun decode(encoded: String, precision: Int = 6): List<LatLon> {
        val factor = Math.pow(10.0, precision.toDouble())
        val result = ArrayList<LatLon>()
        var index = 0
        var lat = 0L
        var lon = 0L
        while (index < encoded.length) {
            val (dLat, afterLat) = readValue(encoded, index)
            val (dLon, afterLon) = readValue(encoded, afterLat)
            index = afterLon
            lat += dLat
            lon += dLon
            result += LatLon(lat / factor, lon / factor)
        }
        return result
    }

    private fun readValue(encoded: String, start: Int): Pair<Long, Int> {
        var index = start
        var shift = 0
        var value = 0L
        while (true) {
            require(index < encoded.length) { "Truncated polyline" }
            val b = encoded[index++].code - 63
            value = value or ((b and 0x1f).toLong() shl shift)
            shift += 5
            if (b < 0x20) break
        }
        val delta = if (value and 1L != 0L) (value shr 1).inv() else value shr 1
        return delta to index
    }
}

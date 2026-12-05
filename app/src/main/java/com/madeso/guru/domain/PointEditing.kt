package com.madeso.guru.domain

import kotlin.math.cos
import kotlin.math.hypot

/** How touches on the editing map are used. */
enum class EditTool(val label: String) {
    PAN("Pan"),
    ADD("Add to end"),

    /** Planned routes only: a freehand stroke. */
    DRAW("Draw"),
    MOVE("Move"),

    /** Moving a point also pulls its neighbours along the line, less the further away they are. */
    PROPORTIONAL("Proportional"),
    INSERT("Insert"),
    DELETE("Delete"),
}

/** Colors for the points on the editing map. Persisted by [name]. */
enum class PointColor(val label: String, val argb: Int) {
    BLUE("Blue", 0xFF1565C0.toInt()),
    ORANGE("Orange", 0xFFEF6C00.toInt()),
    GREEN("Green", 0xFF2E7D32.toInt()),
    RED("Red", 0xFFC62828.toInt()),
    PURPLE("Purple", 0xFF6A1B9A.toInt()),
    BLACK("Black", 0xFF212121.toInt()),
}

/** Point drawing and proportional editing options for the editing map. */
data class PointEditSettings(
    val pointSizeDp: Float = DEFAULT_POINT_SIZE,
    val pointColor: PointColor = PointColor.BLUE,
    /** How far along the line a proportional move reaches, in meters. */
    val influenceMeters: Double = DEFAULT_INFLUENCE,
    /** The line's color while editing (ARGB); null uses the map's line color (route or tracked path). */
    val lineColor: Int? = null,
) {
    companion object {
        const val DEFAULT_POINT_SIZE = 6f
        const val MIN_POINT_SIZE = 3f
        const val MAX_POINT_SIZE = 14f
        const val DEFAULT_INFLUENCE = 100.0
        const val MIN_INFLUENCE = 10.0
        const val MAX_INFLUENCE = 1_000.0
    }
}

/** Editing a line of points: moving (also proportionally), inserting and deleting. */
object PointEditing {
    /**
     * How much a point [distance] meters along the line from the dragged one moves, from 1 (the dragged point)
     * to 0 at [radius]: a smooth falloff, so the line bends like a pulled string instead of kinking.
     */
    fun falloff(distance: Double, radius: Double): Double {
        if (radius <= 0) return if (distance == 0.0) 1.0 else 0.0
        val t = (distance / radius).coerceIn(0.0, 1.0)
        return 1 - t * t * (3 - 2 * t)
    }

    /** Meters along the line from point [index] to every point (0 for itself). */
    fun distancesAlong(points: List<LatLon>, index: Int): DoubleArray {
        val result = DoubleArray(points.size)
        for (i in index + 1 until points.size) {
            result[i] = result[i - 1] + Geo.distanceMeters(points[i - 1].latitude, points[i - 1].longitude, points[i].latitude, points[i].longitude)
        }
        for (i in index - 1 downTo 0) {
            result[i] = result[i + 1] + Geo.distanceMeters(points[i + 1].latitude, points[i + 1].longitude, points[i].latitude, points[i].longitude)
        }
        return result
    }

    /** Weights of a proportional move of point [index], for showing which points will follow. */
    fun weights(points: List<LatLon>, index: Int, radius: Double): DoubleArray =
        distancesAlong(points, index).let { d -> DoubleArray(points.size) { falloff(d[it], radius) } }

    /**
     * Moves point [index] of [original] to [target]. With a positive [radius], the other points follow by
     * [falloff] of their distance along the line, so the move fades out smoothly; with 0 only the point moves.
     * Always computed from the points as they were when the drag started, so the result doesn't drift.
     */
    fun move(original: List<LatLon>, index: Int, target: LatLon, radius: Double = 0.0): List<LatLon> {
        if (index !in original.indices) return original
        val dLat = target.latitude - original[index].latitude
        val dLon = target.longitude - original[index].longitude
        if (radius <= 0) return original.mapIndexed { i, p -> if (i == index) target else p }
        val weights = weights(original, index, radius)
        return original.mapIndexed { i, p ->
            val w = weights[i]
            if (w <= 0.0) p else LatLon(p.latitude + dLat * w, p.longitude + dLon * w)
        }
    }

    fun delete(points: List<LatLon>, index: Int): List<LatLon> =
        if (index in points.indices) points.filterIndexed { i, _ -> i != index } else points

    /**
     * Where a point tapped at [tap] goes between two neighbours: the index of the line piece (point i to i + 1)
     * nearest to the tap and the spot on that piece closest to it. Null with fewer than two points.
     */
    fun insertion(points: List<LatLon>, tap: LatLon): Pair<Int, LatLon>? {
        if (points.size < 2) return null
        // Local flat coordinates around the tap are plenty for picking a nearby piece.
        val xScale = cos(Math.toRadians(tap.latitude))
        fun x(p: LatLon) = (p.longitude - tap.longitude) * xScale
        fun y(p: LatLon) = p.latitude - tap.latitude
        var best: Pair<Int, LatLon>? = null
        var bestDistance = Double.MAX_VALUE
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            val ax = x(a)
            val ay = y(a)
            val dx = x(b) - ax
            val dy = y(b) - ay
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else ((-ax) * dx + (-ay) * dy).div(lengthSquared).coerceIn(0.0, 1.0)
            val distance = hypot(ax + t * dx, ay + t * dy)
            if (distance < bestDistance) {
                bestDistance = distance
                best = i to LatLon(a.latitude + (b.latitude - a.latitude) * t, a.longitude + (b.longitude - a.longitude) * t)
            }
        }
        return best
    }

    /** Inserts [point] after index [after]. */
    fun insert(points: List<LatLon>, after: Int, point: LatLon): List<LatLon> =
        points.toMutableList().apply { add((after + 1).coerceIn(0, size), point) }
}

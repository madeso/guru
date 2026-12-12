package com.madeso.guru.domain

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What route guidance tells the user while following a route. [id] is stored in settings keys: never change it. */
enum class RouteAlert(val id: String, val title: String, val defaultText: String, val sound: SoundUse) {
    OFF_ROUTE("off", "When you leave the route", "You have left the route", SoundUse.ROUTE_OFF),
    BACK_ON_ROUTE("back", "When you are back on the route", "Back on the route", SoundUse.ROUTE_BACK),
    TURN_LEFT("left", "Before a left turn", "Turn left in {distance}", SoundUse.ROUTE_LEFT),
    TURN_RIGHT("right", "Before a right turn", "Turn right in {distance}", SoundUse.ROUTE_RIGHT),
}

/** One alert's sound and speech; [text] may hold `{distance}`, the distance to the turn or back to the route. */
data class RouteAlertCue(val sound: Boolean = true, val voice: Boolean = true, val text: String)

/** Route guidance settings: when an alert fires and what each one does. */
data class RouteAlertSettings(
    val enabled: Boolean = true,
    /** Further than this from the route counts as having left it. */
    val offRouteMeters: Int = RouteFollowing.DEFAULT_OFF_ROUTE_METERS,
    /** How far ahead of a turn it is announced. */
    val turnWarningMeters: Int = RouteFollowing.DEFAULT_TURN_WARNING_METERS,
    val cues: Map<RouteAlert, RouteAlertCue> = RouteAlert.entries.associateWith { RouteAlertCue(text = it.defaultText) },
) {
    fun cue(alert: RouteAlert): RouteAlertCue = cues[alert] ?: RouteAlertCue(text = alert.defaultText)

    fun withCue(alert: RouteAlert, cue: RouteAlertCue) = copy(cues = cues + (alert to cue))
}

/** A bend in the route at [alongMeters]; [angleDegrees] is positive for right (clockwise) and negative for left. */
data class RouteTurn(val alongMeters: Double, val angleDegrees: Double) {
    val left: Boolean get() = angleDegrees < 0
}

/** Where the user is relative to the route they follow, as shown on the tracking screen. */
data class RouteFollowStatus(
    /** The closest point on the route and how far along the route it is. */
    val snapped: LatLon,
    val alongMeters: Double,
    val routeLengthMeters: Double,
    /** Distance from the position to [snapped]. */
    val offRouteMeters: Double,
    /** False once the user has left the route, until they are back; true before reaching it the first time. */
    val onRoute: Boolean,
    /** Whether the user has reached the route at all; nothing is announced before that. */
    val joined: Boolean,
    /** How much of the route was followed so far. */
    val coveredMeters: Double,
    val nextTurn: RouteTurn?,
    /** Going against the route's direction. */
    val wrongWay: Boolean,
) {
    val remainingMeters: Double get() = (routeLengthMeters - alongMeters).coerceAtLeast(0.0)
    val fraction: Double get() = if (routeLengthMeters <= 0) 0.0 else (alongMeters / routeLengthMeters).coerceIn(0.0, 1.0)
    val coveredFraction: Double get() = if (routeLengthMeters <= 0) 0.0 else (coveredMeters / routeLengthMeters).coerceIn(0.0, 1.0)
    val distanceToTurn: Double? get() = nextTurn?.let { it.alongMeters - alongMeters }
}

object RouteFollowing {
    const val DEFAULT_OFF_ROUTE_METERS = 40
    const val DEFAULT_TURN_WARNING_METERS = 50
    val OFF_ROUTE_OPTIONS = listOf(25, 40, 60, 100)
    val TURN_WARNING_OPTIONS = listOf(30, 50, 100, 150)

    /** Bends sharper than this, measured over [TURN_SPAN_METERS] either side, count as turns. */
    const val MIN_TURN_DEGREES = 40.0
    const val TURN_SPAN_METERS = 30.0

    /** Back on the route only once this share of the off route distance is reached, so it doesn't flicker. */
    const val BACK_SHARE = 0.6

    /** A heading this far from the route's direction is going the wrong way. */
    const val WRONG_WAY_DEGREES = 120.0

    /** Below this speed the GPS bearing is unreliable. */
    const val MIN_HEADING_SPEED = 1.0f

    /** "Turn left in {distance}" with the distance rounded to 10 m (or 10 ft) and spoken in [units]. */
    fun render(text: String, distanceMeters: Double?, units: UnitSystem, phrases: SpeechPhrases = SpeechPhrases.DEFAULT): String {
        if (distanceMeters == null) return text.replace("{distance}", "").replace(Regex("\\s+"), " ").trim()
        val rounded = if (units == UnitSystem.METRIC) {
            (distanceMeters / 10).roundToInt() * 10.0
        } else {
            (distanceMeters * FEET_PER_METER / 10).roundToInt() * 10 / FEET_PER_METER
        }
        return text.replace("{distance}", Speech.distance(rounded.coerceAtLeast(0.0), units, phrases))
    }

    /** Estimated time left at [speedMetersPerSecond], or null without a usable speed. */
    fun timeLeftMs(remainingMeters: Double, speedMetersPerSecond: Double?): Long? =
        speedMetersPerSecond?.takeIf { it >= MIN_ESTIMATE_SPEED }?.let { (remainingMeters / it * 1000).toLong() }

    private const val MIN_ESTIMATE_SPEED = 0.3
    private const val FEET_PER_METER = 3.28084

    /** Smallest difference between two bearings, 0 to 180. */
    fun bearingDifference(a: Double, b: Double): Double = abs(normalize(a - b))

    /** An angle in (-180, 180]. */
    fun normalize(degrees: Double): Double {
        var d = degrees % 360
        if (d > 180) d -= 360
        if (d <= -180) d += 360
        return d
    }
}

/** A route prepared for following: flat coordinates, distance along each point, and its turns. */
class RouteGuide(route: List<LatLon>) {
    private val origin = route.firstOrNull() ?: LatLon(0.0, 0.0)
    private val metersPerDegree = Math.toRadians(1.0) * 6_371_008.8
    private val xScale = cos(Math.toRadians(origin.latitude)) * metersPerDegree
    private val xs = DoubleArray(route.size) { (route[it].longitude - origin.longitude) * xScale }
    private val ys = DoubleArray(route.size) { (route[it].latitude - origin.latitude) * metersPerDegree }
    private val along = DoubleArray(route.size)

    init {
        for (i in 1 until route.size) along[i] = along[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
    }

    val lengthMeters: Double = along.lastOrNull() ?: 0.0
    val isEmpty: Boolean = route.isEmpty()
    val turns: List<RouteTurn> = findTurns()

    /** The closest point on the route, how far from it, and the route's bearing there. */
    data class Located(val alongMeters: Double, val offMeters: Double, val snapped: LatLon, val bearingDegrees: Double?)

    /**
     * The closest point on the route to [position]. With [near], legs from [behind] before to [ahead] after it are
     * preferred while one is within [maxOff], so an out-and-back or crossing route keeps the part being followed.
     */
    fun locate(position: LatLon, near: Double? = null, behind: Double = 150.0, ahead: Double = 400.0, maxOff: Double = Double.MAX_VALUE): Located? {
        if (isEmpty) return null
        val px = (position.longitude - origin.longitude) * xScale
        val py = (position.latitude - origin.latitude) * metersPerDegree
        if (xs.size == 1) return Located(0.0, hypot(px - xs[0], py - ys[0]), origin, null)
        var best: Located? = null
        var bestWindow: Located? = null
        for (i in 1 until xs.size) {
            val ax = xs[i - 1]
            val ay = ys[i - 1]
            val dx = xs[i] - ax
            val dy = ys[i] - ay
            val l2 = dx * dx + dy * dy
            val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
            val sx = ax + t * dx
            val sy = ay + t * dy
            val off = hypot(px - sx, py - sy)
            val a = along[i - 1] + t * (along[i] - along[i - 1])
            val located = Located(a, off, unproject(sx, sy), if (l2 == 0.0) null else bearing(dx, dy))
            if (best == null || off < best.offMeters) best = located
            if (near != null && along[i] >= near - behind && along[i - 1] <= near + ahead && (bestWindow == null || off < bestWindow.offMeters)) {
                bestWindow = located
            }
        }
        return bestWindow?.takeIf { it.offMeters <= maxOff } ?: best
    }

    private fun unproject(x: Double, y: Double) = LatLon(origin.latitude + y / metersPerDegree, origin.longitude + x / xScale)

    /**
     * Turns: the route is sampled every 10 m and the change of direction over [RouteFollowing.TURN_SPAN_METERS]
     * before and after each sample measured; each run of samples bending the same way by at least
     * [RouteFollowing.MIN_TURN_DEGREES] is one turn, placed where it bends most.
     */
    private fun findTurns(): List<RouteTurn> {
        if (lengthMeters < 2 * RouteFollowing.TURN_SPAN_METERS) return emptyList()
        val count = (lengthMeters / SAMPLE).toInt() + 1
        val sx = DoubleArray(count)
        val sy = DoubleArray(count)
        var leg = 1
        for (k in 0 until count) {
            val d = k * SAMPLE
            while (leg < along.lastIndex && along[leg] < d) leg++
            val span = along[leg] - along[leg - 1]
            val t = if (span == 0.0) 0.0 else ((d - along[leg - 1]) / span).coerceIn(0.0, 1.0)
            sx[k] = xs[leg - 1] + t * (xs[leg] - xs[leg - 1])
            sy[k] = ys[leg - 1] + t * (ys[leg] - ys[leg - 1])
        }
        val k = (RouteFollowing.TURN_SPAN_METERS / SAMPLE).toInt()
        val changes = DoubleArray(count)
        for (i in k until count - k) {
            val inX = sx[i] - sx[i - k]
            val inY = sy[i] - sy[i - k]
            val outX = sx[i + k] - sx[i]
            val outY = sy[i + k] - sy[i]
            if (inX == 0.0 && inY == 0.0 || outX == 0.0 && outY == 0.0) continue
            changes[i] = RouteFollowing.normalize(bearing(outX, outY) - bearing(inX, inY))
        }
        val turns = mutableListOf<RouteTurn>()
        var i = 0
        while (i < count) {
            if (abs(changes[i]) < RouteFollowing.MIN_TURN_DEGREES) {
                i++
                continue
            }
            val sign = changes[i] > 0
            var peak = i
            while (i < count && abs(changes[i]) >= RouteFollowing.MIN_TURN_DEGREES && (changes[i] > 0) == sign) {
                if (abs(changes[i]) > abs(changes[peak])) peak = i
                i++
            }
            turns += RouteTurn(peak * SAMPLE, changes[peak])
        }
        return turns
    }

    private companion object {
        const val SAMPLE = 10.0
        fun hypot(dx: Double, dy: Double) = sqrt(dx * dx + dy * dy)

        /** Clockwise from north, 0 to 360. */
        fun bearing(dx: Double, dy: Double): Double = (Math.toDegrees(atan2(dx, dy)) + 360) % 360
    }
}

/**
 * Follows the user along a route fix by fix: where they are on it, how much of it they followed, whether they
 * left it (with hysteresis, and only after reaching it once), and which turn comes next, returning the alerts due.
 */
class RouteFollower(private val guide: RouteGuide, private val offRouteMeters: Double, private val turnWarningMeters: Double) {
    private var lastAlong: Double? = null
    private var lastPosition: LatLon? = null
    private var onRoute = true
    private var joined = false
    private var farCount = 0
    private var covered = 0.0
    private var wrongWay = false
    private val announced = mutableSetOf<Int>()

    /**
     * Moves to [position]. [headingDegrees] is the direction of travel when known (moving fast enough); [accuracyMeters]
     * keeps a poor fix from changing on or off route. Returns the new status and the alerts to give, at most one.
     */
    fun update(position: LatLon, headingDegrees: Double?, accuracyMeters: Float?): Pair<RouteFollowStatus, RouteAlert?>? {
        val near = lastAlong
        val located = guide.locate(position, near = near, maxOff = offRouteMeters) ?: return null
        val moved = lastPosition?.let { Geo.distanceMeters(it.latitude, it.longitude, position.latitude, position.longitude) }
        val reliable = accuracyMeters == null || accuracyMeters <= offRouteMeters
        var alert: RouteAlert? = null

        if (headingDegrees != null && located.bearingDegrees != null) {
            wrongWay = RouteFollowing.bearingDifference(headingDegrees, located.bearingDegrees) > RouteFollowing.WRONG_WAY_DEGREES
        }
        if (reliable) {
            val backWithin = offRouteMeters * RouteFollowing.BACK_SHARE
            when {
                !joined -> if (located.offMeters <= backWithin) {
                    joined = true
                    onRoute = true
                }
                onRoute && located.offMeters > offRouteMeters -> {
                    // Two fixes in a row, so a single stray fix doesn't count.
                    farCount++
                    if (farCount >= 2) {
                        onRoute = false
                        alert = RouteAlert.OFF_ROUTE
                    }
                }
                onRoute -> farCount = 0
                located.offMeters <= backWithin -> {
                    onRoute = true
                    farCount = 0
                    alert = RouteAlert.BACK_ON_ROUTE
                    // Turns passed while away aren't announced any more.
                    guide.turns.forEachIndexed { i, turn -> if (turn.alongMeters <= located.alongMeters) announced += i }
                }
            }
        }

        if (joined && onRoute && near != null && moved != null) {
            val step = located.alongMeters - near
            // Only forward progress that the movement explains; jumps to another part of the route don't count.
            if (step > 0 && step <= moved * 1.5 + 10) covered = (covered + step).coerceAtMost(guide.lengthMeters)
        }

        val nextIndex = guide.turns.indexOfFirst { it.alongMeters > located.alongMeters }
        val next = guide.turns.getOrNull(nextIndex)
        if (alert == null && joined && onRoute && !wrongWay && next != null && nextIndex !in announced &&
            next.alongMeters - located.alongMeters <= turnWarningMeters
        ) {
            announced += nextIndex
            alert = if (next.left) RouteAlert.TURN_LEFT else RouteAlert.TURN_RIGHT
        }

        lastAlong = located.alongMeters
        lastPosition = position
        val status = RouteFollowStatus(
            snapped = located.snapped,
            alongMeters = located.alongMeters,
            routeLengthMeters = guide.lengthMeters,
            offRouteMeters = located.offMeters,
            onRoute = onRoute,
            joined = joined,
            coveredMeters = covered,
            nextTurn = next,
            wrongWay = wrongWay && onRoute,
        )
        return status to alert
    }

    /** After a pause the next fix may be far away, so movement isn't compared across it. */
    fun pause() {
        lastPosition = null
        farCount = 0
    }
}

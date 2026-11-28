package com.madeso.guru.domain

import kotlin.math.pow
import kotlin.math.roundToInt

/** Live readings from the phone's own sensors, shown while tracking. Null values: no such sensor or no data yet. */
data class SensorReadings(
    /** Metres climbed since the start, from the barometer. */
    val ascentMeters: Double? = null,
    val temperatureC: Double? = null,
    val humidityPercent: Double? = null,
)

/** Ascent and cadence as stored with an activity. */
data class SensorTotals(val ascentMeters: Double? = null, val avgCadence: Int? = null, val maxCadence: Int? = null)

/**
 * Average and max of cadence readings taken at a steady interval while moving. Readings of null (not walking)
 * are skipped, so standing at a crossing doesn't lower the average.
 */
class CadenceStats {
    private var sum = 0L
    private var count = 0
    var max: Int? = null
        private set

    fun add(cadence: Int?) {
        if (cadence == null || cadence <= 0) return
        sum += cadence
        count++
        max = maxOf(max ?: cadence, cadence)
    }

    val average: Int? get() = if (count > 0) Math.round(sum.toDouble() / count).toInt() else null
}

object Barometer {
    private const val SEA_LEVEL_HPA = 1013.25

    /** Altitude above sea level for [pressureHpa] in the standard atmosphere; good for differences, not absolutes. */
    fun altitudeMeters(pressureHpa: Double): Double = 44_330.0 * (1 - (pressureHpa / SEA_LEVEL_HPA).pow(1 / 5.255))
}

/**
 * Sums climbing from a stream of altitudes. Barometer noise and slow weather drift are ignored by only counting
 * a climb once it exceeds [thresholdMeters] above the lowest point since the last counted climb.
 */
class AscentCounter(private val thresholdMeters: Double = 2.0) {
    var ascentMeters: Double = 0.0
        private set
    private var reference: Double? = null

    fun add(altitudeMeters: Double) {
        val ref = reference
        when {
            ref == null || altitudeMeters < ref -> reference = altitudeMeters
            altitudeMeters - ref >= thresholdMeters -> {
                ascentMeters += altitudeMeters - ref
                reference = altitudeMeters
            }
        }
    }

    /** Forgets the last altitude, e.g. after a pause, so climbing while paused isn't counted. */
    fun restart() {
        reference = null
    }
}

/** Steps per minute over the last [windowMs] of step counter samples. */
class CadenceMeter(private val windowMs: Long = 60_000) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    /** Adds the cumulative step count at [timeMs] and returns the cadence, or null until there is enough data. */
    fun add(timeMs: Long, totalSteps: Long): Int? {
        samples.addLast(timeMs to totalSteps)
        while (samples.size > 1 && timeMs - samples.first().first > windowMs) samples.removeFirst()
        return current(timeMs)
    }

    fun current(timeMs: Long): Int? {
        val first = samples.firstOrNull() ?: return null
        val last = samples.last()
        val span = last.first - first.first
        // A few seconds of data gives jumpy values; stale data means the user stopped walking.
        if (span < MIN_SPAN_MS || timeMs - last.first > windowMs) return null
        return ((last.second - first.second) * 60_000.0 / span).roundToInt()
    }

    fun clear() = samples.clear()

    private companion object {
        const val MIN_SPAN_MS = 10_000L
    }
}

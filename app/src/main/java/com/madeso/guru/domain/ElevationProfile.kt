package com.madeso.guru.domain

/** A track point's position, pause segment and GPS altitude, as stored. */
data class ElevationInput(val latitude: Double, val longitude: Double, val segment: Int, val altitude: Double?, val time: Long = 0)

/** Height [altitudeMeters] at [distanceMeters] along the activity, recorded at [time] (epoch millis). */
data class ElevationSample(val distanceMeters: Double, val altitudeMeters: Double, val time: Long = 0)

/** A smoothed height profile over distance, with its range and the climbing and descending it adds up to. */
data class ElevationProfile(
    val samples: List<ElevationSample>,
    val minMeters: Double,
    val maxMeters: Double,
    val climbMeters: Double,
    val descentMeters: Double,
) {
    val totalDistanceMeters: Double get() = samples.last().distanceMeters

    /** The sample closest to [distanceMeters]. */
    fun at(distanceMeters: Double): ElevationSample {
        var lo = 0
        var hi = samples.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (samples[mid].distanceMeters < distanceMeters) lo = mid + 1 else hi = mid
        }
        val before = samples.getOrNull(lo - 1)
        val after = samples[lo]
        return if (before != null && distanceMeters - before.distanceMeters < after.distanceMeters - distanceMeters) before else after
    }

    /** The sample recorded closest to [time]. */
    fun atTime(time: Long): ElevationSample = samples[Timeline.nearest(samples.size, time) { samples[it].time }]
}

object ElevationProfiles {
    /** GPS heights are noisy, so each is averaged with its neighbours within this distance either way. */
    const val SMOOTHING_METERS = 50.0

    /** Changes smaller than this are noise and don't count as climbing or descending. */
    const val CLIMB_THRESHOLD_METERS = 3.0

    /** At most this many samples are kept for drawing. */
    const val MAX_SAMPLES = 400

    private const val MIN_SAMPLES = 2

    /**
     * Builds the profile from [points] in recorded order. Distance runs along the track like the activity's
     * distance, not counting the gaps between pause segments; points without altitude are left out. Null when fewer
     * than two points have an altitude or the track has no length.
     */
    fun build(points: List<ElevationInput>): ElevationProfile? {
        val raw = ArrayList<ElevationSample>()
        var distance = 0.0
        var previous: ElevationInput? = null
        for (point in points) {
            val prev = previous
            if (prev != null && prev.segment == point.segment) {
                distance += Geo.distanceMeters(prev.latitude, prev.longitude, point.latitude, point.longitude)
            }
            previous = point
            val altitude = point.altitude?.takeIf { it.isFinite() } ?: continue
            raw += ElevationSample(distance, altitude, point.time)
        }
        // Too few heights, or no distance to draw them over.
        if (raw.size < MIN_SAMPLES || raw.last().distanceMeters <= 0.0) return null
        val smoothed = smooth(raw)
        val (climb, descent) = climbAndDescent(smoothed)
        return ElevationProfile(
            samples = downsample(smoothed),
            minMeters = smoothed.minOf { it.altitudeMeters },
            maxMeters = smoothed.maxOf { it.altitudeMeters },
            climbMeters = climb,
            descentMeters = descent,
        )
    }

    /** Averages each height with those within [SMOOTHING_METERS] along the track, in one sliding pass. */
    private fun smooth(samples: List<ElevationSample>): List<ElevationSample> {
        val out = ArrayList<ElevationSample>(samples.size)
        var start = 0
        var end = 0
        var sum = 0.0
        for (sample in samples) {
            while (end < samples.size && samples[end].distanceMeters <= sample.distanceMeters + SMOOTHING_METERS) {
                sum += samples[end].altitudeMeters
                end++
            }
            while (samples[start].distanceMeters < sample.distanceMeters - SMOOTHING_METERS) {
                sum -= samples[start].altitudeMeters
                start++
            }
            out += ElevationSample(sample.distanceMeters, sum / (end - start), sample.time)
        }
        return out
    }

    /** Climbing and descending, counting a change only once it passes [CLIMB_THRESHOLD_METERS] from the last turn. */
    private fun climbAndDescent(samples: List<ElevationSample>): Pair<Double, Double> {
        var climb = 0.0
        var descent = 0.0
        var reference = samples.first().altitudeMeters
        for (sample in samples) {
            val change = sample.altitudeMeters - reference
            if (change >= CLIMB_THRESHOLD_METERS) {
                climb += change
                reference = sample.altitudeMeters
            } else if (change <= -CLIMB_THRESHOLD_METERS) {
                descent -= change
                reference = sample.altitudeMeters
            }
        }
        return climb to descent
    }

    /** Keeps at most [MAX_SAMPLES], evenly spread over the distance, always with the first and last. */
    private fun downsample(samples: List<ElevationSample>): List<ElevationSample> {
        if (samples.size <= MAX_SAMPLES) return samples
        val total = samples.last().distanceMeters
        val step = total / (MAX_SAMPLES - 1)
        val out = ArrayList<ElevationSample>(MAX_SAMPLES)
        var next = 0.0
        for (sample in samples) {
            if (sample.distanceMeters >= next) {
                out += sample
                next = sample.distanceMeters + step
            }
        }
        if (out.last() != samples.last()) out += samples.last()
        return out
    }
}

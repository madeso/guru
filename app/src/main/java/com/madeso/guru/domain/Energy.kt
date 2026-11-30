package com.madeso.guru.domain

enum class Sex(val label: String) { FEMALE("Female"), MALE("Male") }

/** Body data used for energy estimates. Heart rate based calories need [age] and [sex]. */
data class BodyProfile(
    val weightKg: Double = DEFAULT_WEIGHT_KG,
    val age: Int? = null,
    val sex: Sex? = null,
) {
    companion object {
        const val DEFAULT_WEIGHT_KG = 70.0
    }
}

/** Calories burned by heart rate over [coveredMs] of the activity. */
data class HeartRateEnergy(val kcal: Double, val coveredMs: Long) {
    operator fun plus(other: HeartRateEnergy) = HeartRateEnergy(kcal + other.kcal, coveredMs + other.coveredMs)

    companion object {
        val ZERO = HeartRateEnergy(0.0, 0)
    }
}

/**
 * Rough calorie and water loss estimates. Time covered by heart rate uses the Keytel et al. (2005)
 * equations; the rest uses MET values, with ACSM speed equations for running and walking.
 */
object Energy {
    /** Heart rate samples further apart than this are treated as a gap (sensor out of range). */
    const val MAX_HEART_RATE_GAP_MS = 10_000L

    /**
     * Sweat loss per kcal. About 80% of energy becomes heat, and evaporating 1 l of sweat removes
     * ~580 kcal; not all heat leaves through sweat, so this rounds to roughly 1 ml per kcal.
     */
    const val WATER_ML_PER_KCAL = 1.0

    private const val KJ_PER_KCAL = 4.184
    private const val MS_PER_HOUR = 3_600_000.0
    private const val MS_PER_MINUTE = 60_000.0

    fun met(type: ActivityType, durationMs: Long, distanceMeters: Double): Double {
        val seconds = durationMs / 1000.0
        if (seconds >= 60 && distanceMeters > 0) {
            val speed = distanceMeters / seconds
            val metersPerMinute = speed * 60
            when (type.info.formula) {
                EnergyFormula.RUNNING ->
                    if (speed in 1.8..7.0) return (0.2 * metersPerMinute + 3.5) / 3.5
                EnergyFormula.WALKING ->
                    if (speed in 0.5..2.2) return (0.1 * metersPerMinute + 3.5) / 3.5
                EnergyFormula.MET -> Unit
            }
        }
        return type.met
    }

    /** One MET is 1 kcal per kg per hour. */
    fun metKcal(met: Double, weightKg: Double, durationMs: Long): Double =
        met * weightKg * durationMs.coerceAtLeast(0) / MS_PER_HOUR

    /** Never below resting (1 MET), where the regression is unreliable. Null without age and sex. */
    fun heartRateKcalPerMinute(bpm: Int, profile: BodyProfile): Double? {
        val age = profile.age ?: return null
        val sex = profile.sex ?: return null
        val w = profile.weightKg
        val kj = when (sex) {
            Sex.MALE -> -55.0969 + 0.6309 * bpm + 0.1988 * w + 0.2017 * age
            Sex.FEMALE -> -20.4022 + 0.4472 * bpm - 0.1263 * w + 0.074 * age
        }
        return (kj / KJ_PER_KCAL).coerceAtLeast(w / 60.0)
    }

    /** Energy between two consecutive samples, using the earlier sample's heart rate. */
    fun heartRateInterval(fromTime: Long, bpm: Int, toTime: Long, profile: BodyProfile): HeartRateEnergy {
        val gap = toTime - fromTime
        if (gap <= 0 || gap > MAX_HEART_RATE_GAP_MS) return HeartRateEnergy.ZERO
        val perMinute = heartRateKcalPerMinute(bpm, profile) ?: return HeartRateEnergy.ZERO
        return HeartRateEnergy(perMinute * gap / MS_PER_MINUTE, gap)
    }

    /** [samples] are (time, bpm) pairs sorted by time. */
    fun heartRateEnergy(samples: List<Pair<Long, Int>>, profile: BodyProfile): HeartRateEnergy =
        samples.zipWithNext().fold(HeartRateEnergy.ZERO) { acc, (a, b) ->
            acc + heartRateInterval(a.first, a.second, b.first, profile)
        }

    fun calories(
        type: ActivityType,
        profile: BodyProfile,
        durationMs: Long,
        distanceMeters: Double,
        heartRate: HeartRateEnergy = HeartRateEnergy.ZERO,
    ): Double {
        val remaining = (durationMs - heartRate.coveredMs).coerceAtLeast(0)
        return heartRate.kcal + metKcal(met(type, durationMs, distanceMeters), profile.weightKg, remaining)
    }

    fun waterMl(kcal: Double): Double = kcal * WATER_ML_PER_KCAL
}

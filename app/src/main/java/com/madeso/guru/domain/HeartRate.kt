package com.madeso.guru.domain

object HeartRate {
    /**
     * Parses a Bluetooth "Heart Rate Measurement" characteristic (0x2A37) value.
     * Bit 0 of the flags byte selects an 8 or 16 bit little-endian heart rate.
     */
    fun parseMeasurement(value: ByteArray): Int? {
        if (value.isEmpty()) return null
        val flags = value[0].toInt()
        val bpm = if (flags and 0x01 == 0) {
            if (value.size < 2) return null
            value[1].toInt() and 0xFF
        } else {
            if (value.size < 3) return null
            (value[1].toInt() and 0xFF) or ((value[2].toInt() and 0xFF) shl 8)
        }
        return bpm.takeIf { it > 0 }
    }

    /**
     * Returns the bpm of the sample closest in time to [time] in [samples] (sorted by time),
     * or null when the closest sample is further away than [maxGapMs].
     */
    fun nearest(samples: List<Pair<Long, Int>>, time: Long, maxGapMs: Long): Int? {
        if (samples.isEmpty()) return null
        var low = 0
        var high = samples.size - 1
        while (low < high) {
            val mid = (low + high) / 2
            if (samples[mid].first < time) low = mid + 1 else high = mid
        }
        val candidates = listOfNotNull(samples.getOrNull(low), samples.getOrNull(low - 1))
        val best = candidates.minBy { kotlin.math.abs(it.first - time) }
        return best.second.takeIf { kotlin.math.abs(best.first - time) <= maxGapMs }
    }

    /**
     * Whether a sensor found in a scan is the one the user paired. Watches that share heart rate (such as
     * the Fitbit Air) advertise a private address that changes over time, so the name is matched too when
     * the address differs.
     */
    fun isSameSensor(pairedAddress: String, pairedName: String, foundAddress: String, foundName: String?): Boolean =
        foundAddress.equals(pairedAddress, ignoreCase = true) ||
            (pairedName.isNotBlank() && !pairedName.equals(pairedAddress, ignoreCase = true) && foundName == pairedName)
}

package com.madeso.guru.domain

/** What happens when the GPS signal is lost while tracking, and when it comes back. */
data class GpsAlertSettings(
    val enabled: Boolean = false,
    /** Seconds without a usable fix before the signal counts as lost; see [GpsAlerts.lostAfterMs]. */
    val lostSeconds: Int = GpsAlerts.DEFAULT_LOST_SECONDS,
    val lostSound: Boolean = true,
    val lostVoice: Boolean = true,
    val lostText: String = GpsAlerts.DEFAULT_LOST_TEXT,
    val regainedSound: Boolean = true,
    val regainedVoice: Boolean = true,
    val regainedText: String = GpsAlerts.DEFAULT_REGAINED_TEXT,
)

enum class GpsSignalEvent { LOST, REGAINED }

object GpsAlerts {
    const val DEFAULT_LOST_SECONDS = 20
    const val MIN_SECONDS = 5
    const val MAX_SECONDS = 600
    val SECONDS_OPTIONS = listOf(10, 20, 30, 60)
    const val DEFAULT_LOST_TEXT = "GPS signal lost"
    const val DEFAULT_REGAINED_TEXT = "GPS signal is back"

    /**
     * How long without a usable fix counts as lost: [seconds], but at least two GPS intervals, since with a long
     * interval the fixes are that far apart anyway.
     */
    fun lostAfterMs(seconds: Int, gpsIntervalSeconds: Int): Long = maxOf(seconds, gpsIntervalSeconds * 2) * 1_000L

    /** Whole seconds from [MIN_SECONDS] to [MAX_SECONDS], or null. */
    fun parseSeconds(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in MIN_SECONDS..MAX_SECONDS }

    fun secondsLabel(seconds: Int): String = if (seconds < 60 || seconds % 60 != 0) "$seconds s" else "${seconds / 60} min"
}

/**
 * Turns the time of the last usable fix into lost and regained events: lost once no fix came for [lostAfterMs],
 * regained at the next fix after that. Nothing happens before the first fix, so waiting for GPS at the start
 * isn't reported; [reset] (on pausing) starts over the same way.
 */
class GpsSignalWatch(private val lostAfterMs: Long) {
    private var lost = false

    /** [lastFixAt] is the monotonic time of the last usable fix, null before the first one. */
    fun check(now: Long, lastFixAt: Long?): GpsSignalEvent? {
        if (lastFixAt == null) return null
        val stale = now - lastFixAt > lostAfterMs
        return when {
            lost && !stale -> GpsSignalEvent.REGAINED.also { lost = false }
            !lost && stale -> GpsSignalEvent.LOST.also { lost = true }
            else -> null
        }
    }

    fun reset() {
        lost = false
    }
}

package com.madeso.guru.ui.common

import com.madeso.guru.heartrate.LinkState
import com.madeso.guru.heartrate.SensorDiagnostics
import org.junit.Assert.assertEquals
import org.junit.Test

class SensorDiagnosticsTextTest {
    private val now = 1_000_000_000L

    @Test
    fun agoGrowsFromSecondsToHours() {
        assertEquals("0 s ago", ago(now, now))
        assertEquals("59 s ago", ago(now - 59_000, now))
        assertEquals("2 min 5 s ago", ago(now - 125_000, now))
        assertEquals("1 h 4 min ago", ago(now - 3_840_000, now))
        // A reading stamped just after the clock read doesn't show as negative.
        assertEquals("0 s ago", ago(now + 500, now))
    }

    @Test
    fun summaryShowsStateAndLastReading() {
        assertEquals(
            "Receiving • last reading 3 s ago",
            sensorSummary(SensorDiagnostics(state = LinkState.RECEIVING, lastBpm = 72, lastReadingAt = now - 3_000), now),
        )
        assertEquals("Searching • last reading none yet", sensorSummary(SensorDiagnostics(state = LinkState.SEARCHING), now))
    }
}

package com.madeso.guru.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartScreensTest {
    private fun resolve(
        choice: StartScreen,
        lastTab: StartScreen? = null,
        recording: Boolean = false,
        trackWhileRecording: Boolean = true,
    ) = StartScreens.resolve(choice, lastTab, recording, trackWhileRecording)

    @Test
    fun tabsOpenDirectlyAndSubScreensOpenOverTheirTab() {
        for (tab in StartScreen.entries.filter { it.isTab }) {
            assertEquals(StartTarget(tab), resolve(tab))
        }
        assertEquals(StartTarget(StartScreen.ACTIVITIES, StartScreen.STATS), resolve(StartScreen.STATS))
        assertEquals(StartTarget(StartScreen.TRACK, StartScreen.PRESETS), resolve(StartScreen.PRESETS))
    }

    @Test
    fun lastUsedFallsBackToTrack() {
        assertEquals(StartTarget(StartScreen.ROUTES), resolve(StartScreen.LAST_USED, StartScreen.ROUTES))
        assertEquals(StartTarget(StartScreen.TRACK), resolve(StartScreen.LAST_USED))
        assertEquals(StartTarget(StartScreen.TRACK), resolve(StartScreen.LAST_USED, StartScreen.STATS))
        assertNull(StartScreen.tabOrNull("STATS"))
        assertEquals(StartScreen.SETTINGS, StartScreen.tabOrNull("SETTINGS"))
    }

    @Test
    fun recordingOpensTrackOnlyWhenEnabled() {
        for (choice in StartScreen.entries) {
            assertEquals(StartTarget(StartScreen.TRACK), resolve(choice, StartScreen.ROUTES, recording = true))
        }
        assertEquals(
            StartTarget(StartScreen.ACTIVITIES, StartScreen.STATS),
            resolve(StartScreen.STATS, recording = true, trackWhileRecording = false),
        )
        assertEquals(
            StartTarget(StartScreen.ROUTES),
            resolve(StartScreen.LAST_USED, StartScreen.ROUTES, recording = true, trackWhileRecording = false),
        )
    }
}

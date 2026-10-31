package com.madeso.guru.data.settings

/** Screen shown when the app is opened. */
enum class StartScreen(val label: String, val isTab: Boolean) {
    TRACK("Track", true),
    ROUTES("Routes", true),
    ACTIVITIES("Activities", true),
    SETTINGS("Settings", true),
    STATS("Stats", false),
    PRESETS("Start presets", false),
    LAST_USED("Last used tab", false),
    ;

    companion object {
        /** Bottom bar tab for a stored name, or null for anything that isn't a tab. */
        fun tabOrNull(name: String?): StartScreen? = entries.firstOrNull { it.name == name && it.isTab }
    }
}

/** A bottom bar [tab] to start on, with an optional sub-screen [overlay] opened on top of it. */
data class StartTarget(val tab: StartScreen, val overlay: StartScreen? = null) : java.io.Serializable

object StartScreens {
    /**
     * Where to open the app. While recording, [trackWhileRecording] opens Track regardless of [choice];
     * sub-screens open on top of the tab they belong to so Back leads there; an unknown last used tab
     * falls back to Track.
     */
    fun resolve(
        choice: StartScreen,
        lastTab: StartScreen?,
        recording: Boolean,
        trackWhileRecording: Boolean,
    ): StartTarget = when {
        recording && trackWhileRecording -> StartTarget(StartScreen.TRACK)
        choice == StartScreen.STATS -> StartTarget(StartScreen.ACTIVITIES, StartScreen.STATS)
        choice == StartScreen.PRESETS -> StartTarget(StartScreen.TRACK, StartScreen.PRESETS)
        choice == StartScreen.LAST_USED -> StartTarget(lastTab?.takeIf { it.isTab } ?: StartScreen.TRACK)
        else -> StartTarget(choice)
    }
}

package com.madeso.guru.ui.settings

import com.madeso.guru.domain.SearchEntry

/** Where a settings search result leads. */
sealed interface SettingsTarget {
    data class Section(val section: SettingsSection) : SettingsTarget
    data object Gear : SettingsTarget
    data object TimeEstimates : SettingsTarget
    data object ActivityTypes : SettingsTarget
    data object TypeMapping : SettingsTarget
    data object Intervals : SettingsTarget
    data object Plans : SettingsTarget
    data object Presets : SettingsTarget
    data object HealthConnect : SettingsTarget
    data object ErrorLog : SettingsTarget
    data object Melodies : SettingsTarget
}

/**
 * Everything the settings search finds: every category and the settings on each sub-screen. When adding a
 * setting to a section, add it here too.
 */
internal object SettingsIndex {
    private fun section(section: SettingsSection, group: String, vararg settings: Pair<String, List<String>>, keywords: List<String> = emptyList()) =
        listOf(SearchEntry(section.title, group, keywords, SettingsTarget.Section(section) as SettingsTarget)) +
            settings.map { (title, words) -> SearchEntry(title, "$group › ${section.title}", words, SettingsTarget.Section(section) as SettingsTarget) }

    private fun screen(title: String, group: String, target: SettingsTarget, vararg keywords: String) =
        SearchEntry(title, group, keywords.toList(), target)

    private fun s(title: String, vararg keywords: String) = title to keywords.toList()

    val entries: List<SearchEntry<SettingsTarget>> =
        section(
            SettingsSection.GENERAL, "App",
            s("Units", "metric", "imperial", "km", "miles", "kilometers"),
            s("Theme", "dark", "light", "night", "appearance"),
            s("Week starts on", "monday", "sunday", "first day"),
            s("Show week numbers in statistics", "stats", "iso"),
            s("Start screen", "open", "launch", "first tab"),
            s("Open Track while recording", "start screen", "launch"),
        ) + section(
            SettingsSection.CALENDAR, "App",
            s("Activities open as", "list", "map", "calendar", "view"),
            s("Routes open as", "list", "map", "view"),
            s("Recent weeks: weeks before this one", "calendar", "past"),
            s("Recent weeks: weeks after this one", "calendar", "future", "upcoming"),
            s("Show week numbers", "calendar"),
            s("Ghost activities", "faded", "last week", "routine", "calendar"),
        ) + section(
            SettingsSection.MAPS, "App",
            s("Map", "style", "simple", "openstreetmap", "osm"),
            s("Map providers", "tile server", "tiles", "openstreetmap", "custom", "attribution"),
            s("Offline maps", "download", "area", "mbtiles", "import", "map data", "wi-fi"),
            s("Map colors", "night", "dark", "invert", "auto"),
            s("Line colors", "track", "tracked path", "route", "gps accuracy", "position", "colour", "example"),
            s("Routing", "osrm", "server", "route planner", "url"),
        ) + section(
            SettingsSection.PROFILE, "App",
            s("Weight", "body", "kg", "pounds", "calories"),
            s("Birth year", "age", "calories"),
            s("Sex", "gender", "calories"),
            keywords = listOf("body", "calories", "water loss"),
        ) + section(
            SettingsSection.TRACKING, "Tracking",
            s("Location provider", "gps", "fused", "play services", "location manager"),
            s("Accuracy", "gps", "battery", "precise"),
            s("Update interval", "gps", "seconds", "frequency"),
            s("Keep screen on while tracking", "display", "awake"),
            s("Rotate map to direction of travel", "heading", "north", "bearing"),
            keywords = listOf("gps"),
        ) + section(
            SettingsSection.HEART_RATE, "Tracking",
            s("Find sensor", "pair", "scan", "bluetooth", "chest strap", "watch", "fitbit"),
            s("Forget sensor", "unpair", "bluetooth"),
            s("Sensor details", "diagnostics", "connection", "troubleshooting", "bluetooth"),
            keywords = listOf("hr", "bpm", "bluetooth", "pulse"),
        ) + section(
            SettingsSection.HOME_AGAIN, "Tracking",
            s("React when I get home", "home again", "wi-fi", "wifi", "auto stop"),
            s("Home Wi-Fi networks", "wifi", "ssid", "choose network", "enter name", "homes"),
            s("Remember networks I connect to", "wifi", "remembered", "forget"),
            s("I'm home", "connected", "in range", "wifi"),
            s("Stop after at least", "minutes"),
            s("When home", "pause", "complete", "action"),
            s("Notify me", "notification", "repeat"),
            s("Notify every", "notification", "seconds", "repeat"),
            s("Play a sound at each reminder", "repeat", "beep", "melody", "notification sound"),
            s("Home again reminder sound", "repeat", "beep", "melody", "notification sound", "tune", "music"),
            keywords = listOf("wifi", "wi-fi", "automatic"),
        ) + section(
            SettingsSection.GPS_ALERTS, "Tracking",
            s("Alert when the GPS signal is lost or back", "gps lost", "signal", "tunnel", "no fix"),
            s("Lost after", "seconds", "timeout"),
            s("GPS lost sound", "beep", "melody", "notification sound"),
            s("GPS back sound", "regained", "beep", "melody", "notification sound"),
            s("What is said", "tts", "speak", "voice"),
            keywords = listOf("gps", "signal", "lost", "regained", "back", "alert"),
        ) + section(
            SettingsSection.ROUTE_GUIDANCE, "Tracking",
            s("Guide along routes", "follow", "navigation", "turn by turn"),
            s("Off route after", "distance", "left the route"),
            s("Announce turns", "turn left", "turn right", "distance"),
            s("Left the route sound", "off route", "beep", "melody"),
            s("Back on route sound", "rejoin", "beep", "melody"),
            s("Turn sounds", "left", "right", "beep", "melody"),
            keywords = listOf("route", "follow", "navigation", "turn", "off route", "tts", "speak"),
        ) + section(
            SettingsSection.WEATHER, "Tracking",
            s("Look up weather for activities", "open-meteo", "temperature", "wind"),
        ) + listOf(
            screen("Activity types", "Training", SettingsTarget.ActivityTypes, "categories", "sports", "custom", "met", "calories", "icon"),
            screen("Health Connect mapping", "Training › Activity types", SettingsTarget.TypeMapping, "exercise type", "import", "export", "activity type"),
            screen("Gear", "Training", SettingsTarget.Gear, "shoes", "bike", "equipment", "distance"),
            screen("Time estimates", "Training", SettingsTarget.TimeEstimates, "route", "duration", "speed", "breaks", "profile", "how long"),
            screen("Intervals", "Training", SettingsTarget.Intervals, "programs", "section types", "workout"),
        ) + section(
            SettingsSection.VOICE, "Training",
            s("Speech rate", "tts", "text-to-speech", "speed"),
            s("Pitch", "tts", "text-to-speech"),
            s("Engine, voice and language", "tts", "text-to-speech"),
            s("Text to test", "tts", "speak", "test"),
            s("Speak at each new section", "intervals", "tts"),
            s("Play a sound at each new section", "intervals", "beep", "test"),
            s("Interval sound", "melody", "notification sound", "beep", "tune", "music"),
            s("What is said", "pattern", "intervals", "announcement"),
            s("Preview data", "example", "sample", "preview"),
            s("Wording", "phrases", "values", "units", "translate", "language"),
            keywords = listOf("tts", "text-to-speech", "speech", "speak"),
        ) + section(
            SettingsSection.GOALS, "Training",
            s("Show a notification", "goal reached"),
            s("Play a sound", "goal reached", "beep"),
            s("Goal sound", "melody", "notification sound", "beep", "tune", "music"),
            s("Speak", "goal reached", "tts", "what is said"),
            s("Then", "goal reached", "keep tracking", "pause", "complete"),
            s("Remember the last goal", "target", "next time"),
            keywords = listOf("target", "time", "distance", "pace", "speed"),
        ) + section(
            SettingsSection.ENCOURAGEMENT, "Training",
            s("Encourage me while tracking", "feedback", "motivation", "cheer"),
            s("Every distance", "kilometer", "mile", "split", "lap"),
            s("Every time", "minutes"),
            s("Play a sound", "beep"),
            s("Encouragement sound", "melody", "notification sound", "beep", "tune", "music"),
            s("Speak", "tts", "what is said", "text", "placeholders"),
            keywords = listOf("encouragement", "voice", "feedback", "announce", "pace", "split", "lap"),
        ) + listOf(
            screen("Melodies", "Training", SettingsTarget.Melodies, "melody", "song", "synth", "piano roll", "tune", "music", "random melody", "sound"),
            screen("Training plans", "Training", SettingsTarget.Plans, "plan", "5k", "weeks", "schedule"),
            screen("Start presets", "Training", SettingsTarget.Presets, "preset", "quick start"),
            screen("Health Connect", "Sharing and data", SettingsTarget.HealthConnect, "sync", "import", "export", "google", "fitbit", "sync history", "duplicate", "merge", "potential duplicate", "already in guru"),
        ) + section(
            SettingsSection.DATA, "Sharing and data",
            s("Export all activities (GPX)", "backup", "gpx"),
            s("Delete all data", "reset", "erase", "clear"),
        ) + listOf(
            screen("Error log", "Sharing and data", SettingsTarget.ErrorLog, "troubleshooting", "crash", "bug", "errors"),
        )
}

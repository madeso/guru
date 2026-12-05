package com.madeso.guru.domain

/**
 * What "Home again" does to the activity on reaching home. Persisted by [name]. Older versions combined it
 * with notifying ([notifies]), which is now [HomeAgainNotify]; the combined constants are only read ([base]).
 */
enum class HomeAgainAction(val label: String, val pauses: Boolean, val completes: Boolean, val notifies: Boolean) {
    NOTIFY("Keep tracking", pauses = false, completes = false, notifies = true),
    PAUSE("Pause tracking", pauses = true, completes = false, notifies = false),
    PAUSE_NOTIFY("Pause tracking", pauses = true, completes = false, notifies = true),
    COMPLETE("Complete the activity", pauses = false, completes = true, notifies = false),
    COMPLETE_NOTIFY("Complete the activity", pauses = false, completes = true, notifies = true),
    ;

    /** The action without the old built-in notification. */
    val base: HomeAgainAction
        get() = when (this) {
            PAUSE_NOTIFY -> PAUSE
            COMPLETE_NOTIFY -> COMPLETE
            else -> this
        }

    /** E.g. "pauses tracking", for the setting's description. */
    val description: String
        get() = when {
            pauses -> "pauses tracking"
            completes -> "completes and saves the activity"
            else -> "keeps tracking"
        }

    companion object {
        val DEFAULT = COMPLETE

        /** The choices offered in settings. */
        val CHOICES = listOf(NOTIFY, PAUSE, COMPLETE)
    }
}

/**
 * How often "Home again" notifies. Persisted by [name]. [REPEAT] reminds until the activity is paused or
 * completed when tracking goes on, and until it is completed when it was paused; it doesn't apply when the
 * activity is completed on getting home (see [HomeAgain.effectiveNotify]).
 */
enum class HomeAgainNotify(val label: String) {
    NEVER("Never"),
    ONCE("Once, on getting home"),
    REPEAT("Repeatedly"),
    ;

    /** The label for [action], saying when repeating stops. */
    fun labelFor(action: HomeAgainAction): String = when {
        this != REPEAT -> label
        action.pauses -> "Repeatedly, until completed"
        else -> "Repeatedly, until paused or completed"
    }

    companion object {
        val DEFAULT = ONCE

        /** The choices offered for [action]: completing ends the activity, so there is nothing to repeat for. */
        fun choicesFor(action: HomeAgainAction): List<HomeAgainNotify> =
            if (action.completes) listOf(NEVER, ONCE) else entries
    }
}

/** What counts as being home. Persisted by [name]. */
enum class HomeAgainTrigger(val label: String, val description: String) {
    CONNECTED(
        "When the phone connects to it",
        "Safest: the phone only joins a network it has saved, so someone else's network with the same name " +
            "doesn't trigger it.",
    ),
    IN_RANGE(
        "When it's in range",
        "Reacts as soon as Wi-Fi scans see the network, before the phone connects. Any network with the same " +
            "name triggers it, and Wi-Fi (or Wi-Fi scanning in Location settings) must be on.",
    ),
    ;

    companion object {
        val DEFAULT = CONNECTED
    }
}

/** A network seen in a Wi-Fi scan: its raw name, signal strength (dBm) and how long ago it was seen. */
data class WifiSighting(val ssid: String?, val level: Int, val ageMs: Long)

/** A network offered when choosing home networks. */
data class WifiChoice(
    val name: String,
    val connected: Boolean,
    val inRange: Boolean,
    val remembered: Boolean,
    val isHome: Boolean,
)

/**
 * "Home again": reacting ([HomeAgainAction]) when the phone joins (or sees, [HomeAgainTrigger]) the home Wi-Fi,
 * but only after the activity has been tracked for a while, so starting at home doesn't trigger it right away.
 */
object HomeAgain {
    const val DEFAULT_MINUTES = 15
    /** Suggested minimum tracking times; any other whole number of minutes can be entered as a custom value. */
    val MINUTE_OPTIONS = listOf(1, 3, 5, 10)
    const val MAX_MINUTES = 24 * 60

    /** A custom minimum tracking time, or null when [text] isn't a whole number from 1 to [MAX_MINUTES]. */
    fun parseMinutes(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 1..MAX_MINUTES }

    const val DEFAULT_NOTIFY_SECONDS = 60
    val NOTIFY_SECONDS_OPTIONS = listOf(15, 30, 60, 120, 300, 600)

    /** Networks remembered from connections, offered when choosing home networks. */
    const val MAX_REMEMBERED = 10

    /** Scan results older than this don't count as in range. */
    const val SCAN_MAX_AGE_MS = 2 * 60_000L

    /** Android reports names in quotes, and a placeholder when it may not reveal the network. */
    private const val UNKNOWN_SSID = "<unknown ssid>"

    private const val SEPARATOR = '\u001F'

    /** The network name without Android's quotes; null when not on Wi-Fi or the name is hidden. */
    fun normalizeSsid(raw: String?): String? {
        val name = raw?.trim()?.removeSurrounding("\"")?.trim()
        return name?.takeIf { it.isNotEmpty() && it != UNKNOWN_SSID }
    }

    /**
     * The home network the phone is on (or, for [HomeAgainTrigger.IN_RANGE], sees in [inRange]), when the
     * activity has been tracked at least [minutes] (active time); otherwise null.
     */
    fun reachedHome(
        homeSsids: Collection<String>,
        currentSsid: String?,
        trackedMs: Long,
        minutes: Int,
        trigger: HomeAgainTrigger = HomeAgainTrigger.CONNECTED,
        inRange: Collection<String> = emptyList(),
    ): String? {
        if (trackedMs < minutes * 60_000L) return null
        val homes = homeSsids.mapNotNull { normalizeSsid(it) }.toSet()
        normalizeSsid(currentSsid)?.takeIf { it in homes }?.let { return it }
        if (trigger != HomeAgainTrigger.IN_RANGE) return null
        return inRange.firstNotNullOfOrNull { raw -> normalizeSsid(raw)?.takeIf { it in homes } }
    }

    /** [homes] with [name] added (normalized, without duplicates), sorted for display. */
    fun withHome(homes: Collection<String>, name: String?): List<String> {
        val home = normalizeSsid(name) ?: return homes.sorted()
        return (homes + home).distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    /** [known] with [name] moved first (newest first), keeping at most [max]. */
    fun remember(known: List<String>, name: String?, max: Int = MAX_REMEMBERED): List<String> {
        val network = normalizeSsid(name) ?: return known
        return (listOf(network) + known.filter { it != network }).take(max)
    }

    fun encodeNames(names: List<String>): String = names.joinToString(SEPARATOR.toString())

    fun decodeNames(raw: String?): List<String> =
        raw.orEmpty().split(SEPARATOR).mapNotNull { normalizeSsid(it) }.distinct()

    /** Names of the networks in [sightings] seen within [maxAgeMs], strongest first. */
    fun nearbyNames(sightings: List<WifiSighting>, maxAgeMs: Long = SCAN_MAX_AGE_MS): List<String> =
        sightings.filter { it.ageMs in 0..maxAgeMs }
            .sortedByDescending { it.level }
            .mapNotNull { normalizeSsid(it.ssid) }
            .distinct()

    /** Networks to choose homes from: the connected one, then those in range, then remembered ones. */
    fun choices(
        connected: String?,
        inRange: List<String>,
        remembered: List<String>,
        homes: Collection<String>,
    ): List<WifiChoice> {
        val current = normalizeSsid(connected)
        val nearby = inRange.mapNotNull { normalizeSsid(it) }.toSet()
        val known = remembered.mapNotNull { normalizeSsid(it) }.toSet()
        val homeSet = homes.mapNotNull { normalizeSsid(it) }.toSet()
        val names = (listOfNotNull(current) + inRange + remembered).mapNotNull { normalizeSsid(it) }.distinct()
        return names.map {
            WifiChoice(it, connected = it == current, inRange = it in nearby, remembered = it in known, isHome = it in homeSet)
        }
    }

    /**
     * The action and notification settings from stored names. Older versions stored no notification setting
     * and folded notifying into the action, so it is derived from that (the old default notified).
     */
    fun readSettings(storedAction: String?, storedNotify: String?): Pair<HomeAgainAction, HomeAgainNotify> {
        val action = HomeAgainAction.entries.find { it.name == storedAction } ?: HomeAgainAction.COMPLETE_NOTIFY
        val notify = HomeAgainNotify.entries.find { it.name == storedNotify }
            ?: if (action.notifies) HomeAgainNotify.ONCE else HomeAgainNotify.NEVER
        return action.base to notify
    }

    /** [notify] as it applies to [action]: repeating after completing the activity is notifying once. */
    fun effectiveNotify(action: HomeAgainAction, notify: HomeAgainNotify): HomeAgainNotify =
        if (notify == HomeAgainNotify.REPEAT && action.completes) HomeAgainNotify.ONCE else notify

    /**
     * Whether [HomeAgainNotify.REPEAT] reminds again. The activity must still be tracked (completing ends it);
     * after pausing on getting home it reminds until completed, otherwise only until paused.
     */
    fun keepReminding(action: HomeAgainAction, active: Boolean, paused: Boolean): Boolean =
        active && !action.completes && (action.pauses || !paused)

    /** E.g. "completes and saves the activity and notifies you once", for the setting's description. */
    fun describe(action: HomeAgainAction, notify: HomeAgainNotify, seconds: Int): String {
        val every = "notifies you every ${durationLabel(seconds)}"
        val notifying = when (effectiveNotify(action, notify)) {
            HomeAgainNotify.NEVER -> null
            HomeAgainNotify.ONCE -> "notifies you"
            HomeAgainNotify.REPEAT ->
                if (action.pauses) "$every until you complete it" else "$every until you pause or complete it"
        }
        return when {
            notifying != null -> "${action.description} and $notifying"
            action.pauses || action.completes -> action.description
            else -> "does nothing (turn on notifications below)"
        }
    }

    fun durationLabel(seconds: Int): String =
        if (seconds >= 60 && seconds % 60 == 0) "${seconds / 60} min" else "$seconds s"
}
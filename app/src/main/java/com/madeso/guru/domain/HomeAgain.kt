package com.madeso.guru.domain

/** What "Home again" does on reaching home. Persisted by [name]. */
enum class HomeAgainAction(val label: String, val pauses: Boolean, val completes: Boolean, val notifies: Boolean) {
    NOTIFY("Only notify me", pauses = false, completes = false, notifies = true),
    PAUSE("Pause", pauses = true, completes = false, notifies = false),
    PAUSE_NOTIFY("Pause and notify me", pauses = true, completes = false, notifies = true),
    COMPLETE("Complete the activity", pauses = false, completes = true, notifies = false),
    COMPLETE_NOTIFY("Complete and notify me", pauses = false, completes = true, notifies = true),
    ;

    /** E.g. "pauses tracking and notifies you", for the setting's description. */
    val description: String
        get() = listOfNotNull(
            "pauses tracking".takeIf { pauses },
            "completes and saves the activity".takeIf { completes },
            "notifies you".takeIf { notifies },
        ).joinToString(" and ")

    companion object {
        val DEFAULT = COMPLETE_NOTIFY
    }
}

/**
 * "Home again": reacting ([HomeAgainAction]) when the phone joins the home Wi-Fi, but only after the activity
 * has been tracked for a while, so starting at home doesn't trigger it right away.
 */
object HomeAgain {
    const val DEFAULT_MINUTES = 15
    val MINUTE_OPTIONS = listOf(5, 10, 15, 20, 30, 45, 60)

    /** Android reports names in quotes, and a placeholder when it may not reveal the network. */
    private const val UNKNOWN_SSID = "<unknown ssid>"

    /** The network name without Android's quotes; null when not on Wi-Fi or the name is hidden. */
    fun normalizeSsid(raw: String?): String? {
        val name = raw?.trim()?.removeSurrounding("\"")?.trim()
        return name?.takeIf { it.isNotEmpty() && it != UNKNOWN_SSID }
    }

    /**
     * The home network the phone is on, when it is on one of [homeSsids] and the activity has been tracked at
     * least [minutes] (active time); otherwise null.
     */
    fun reachedHome(homeSsids: Collection<String>, currentSsid: String?, trackedMs: Long, minutes: Int): String? {
        val current = normalizeSsid(currentSsid) ?: return null
        if (trackedMs < minutes * 60_000L) return null
        return current.takeIf { name -> homeSsids.any { normalizeSsid(it) == name } }
    }

    /** [homes] with [name] added (normalized, without duplicates), sorted for display. */
    fun withHome(homes: Collection<String>, name: String?): List<String> {
        val home = normalizeSsid(name) ?: return homes.sorted()
        return (homes + home).distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
    }
}

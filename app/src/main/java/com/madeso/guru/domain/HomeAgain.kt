package com.madeso.guru.domain

/**
 * "Home again": finishing an activity automatically when the phone joins the home Wi-Fi, but only after it
 * has been tracked for a while, so starting at home doesn't end it right away.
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

    /** True when the phone is on [homeSsid] and the activity has been tracked at least [minutes] (active time). */
    fun shouldStop(homeSsid: String?, currentSsid: String?, trackedMs: Long, minutes: Int): Boolean {
        val home = normalizeSsid(homeSsid) ?: return false
        val current = normalizeSsid(currentSsid) ?: return false
        return current == home && trackedMs >= minutes * 60_000L
    }
}

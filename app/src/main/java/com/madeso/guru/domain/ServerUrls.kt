package com.madeso.guru.domain

import java.net.URI
import java.net.URISyntaxException

/** Validation for the user-configurable OpenStreetMap tile and routing servers. */
object ServerUrls {
    const val DEFAULT_TILE_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png"
    const val DEFAULT_ROUTING_URL = "https://routing.openstreetmap.de"

    private val TILE_PLACEHOLDERS = listOf("{z}", "{x}", "{y}")

    /**
     * Returns a tile URL template with `{z}`, `{x}` and `{y}` placeholders, or null if [text] isn't
     * a usable http(s) URL. A plain base URL gets the standard `/{z}/{x}/{y}.png` path appended.
     */
    fun normalizeTileUrl(text: String): String? {
        val trimmed = text.trim()
        val template = if (TILE_PLACEHOLDERS.none { it in trimmed }) {
            trimmed.trimEnd('/') + "/{z}/{x}/{y}.png"
        } else {
            trimmed
        }
        if (TILE_PLACEHOLDERS.any { it !in template }) return null
        val sample = TILE_PLACEHOLDERS.fold(template) { url, placeholder -> url.replace(placeholder, "0") }
        return template.takeIf { host(sample) != null }
    }

    /** Returns the routing server base URL without a trailing slash, or null if it isn't http(s). */
    fun normalizeRoutingUrl(text: String): String? {
        val url = text.trim().trimEnd('/')
        return url.takeIf { host(it) != null }
    }

    /** The host of an http(s) [url], or null if it has none. */
    fun host(url: String): String? = try {
        val uri = URI(url)
        uri.host?.takeIf { uri.scheme?.lowercase() in setOf("http", "https") && it.isNotBlank() }
    } catch (_: URISyntaxException) {
        null
    }
}

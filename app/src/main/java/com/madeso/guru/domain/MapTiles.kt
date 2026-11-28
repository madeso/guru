package com.madeso.guru.domain

/**
 * A map tile server. [attribution] is drawn on the map whenever the provider is used; most tile
 * servers require it. Built-in providers can be edited (and reset), user-created ones deleted.
 * [allowsDownload] is set by the user for their own providers whose terms permit downloading areas.
 */
data class TileProvider(
    val id: String,
    val name: String,
    val url: String,
    val attribution: String,
    val description: String = "",
    val allowsDownload: Boolean = false,
) {
    val isBuiltIn: Boolean get() = TileProviders.isBuiltIn(id)

    /**
     * Built-in providers are community servers whose usage policies forbid bulk downloading, so only the
     * user's own providers can download areas, and only when they say the server allows it.
     */
    val canDownloadAreas: Boolean get() = !isBuiltIn && allowsDownload
}

object TileProviders {
    const val DEFAULT_ID = "osm"
    private const val OSM = "© OpenStreetMap contributors"
    private const val CUSTOM_PREFIX = "custom-"

    /** Providers usable without an API key. */
    val builtIn = listOf(
        TileProvider(
            DEFAULT_ID,
            "OpenStreetMap",
            ServerUrls.DEFAULT_TILE_URL,
            OSM,
            "The standard OpenStreetMap style.",
        ),
        TileProvider(
            "cyclosm",
            "CyclOSM",
            "https://a.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
            "$OSM, style CyclOSM, tiles OpenStreetMap France",
            "Highlights cycle lanes, bike parking and surfaces. Hosted by OpenStreetMap France.",
        ),
        TileProvider(
            "humanitarian",
            "Humanitarian",
            "https://a.tile.openstreetmap.fr/hot/{z}/{x}/{y}.png",
            "$OSM, style Humanitarian OpenStreetMap Team, tiles OpenStreetMap France",
            "Clear, high-contrast style. Hosted by OpenStreetMap France.",
        ),
        TileProvider(
            "opentopomap",
            "OpenTopoMap",
            "https://a.tile.opentopomap.org/{z}/{x}/{y}.png",
            "$OSM, SRTM | style © OpenTopoMap (CC-BY-SA)",
            "Topographic map with contour lines and hill shading; good for hiking. Zooms in less far.",
        ),
        TileProvider(
            "osm-de",
            "OpenStreetMap Germany",
            "https://tile.openstreetmap.de/{z}/{x}/{y}.png",
            "$OSM, tiles OpenStreetMap Deutschland",
            "German-style map with softer colors. Hosted by the German OpenStreetMap community.",
        ),
        TileProvider(
            "osm-fr",
            "OpenStreetMap France",
            "https://a.tile.openstreetmap.fr/osmfr/{z}/{x}/{y}.png",
            "$OSM, tiles OpenStreetMap France",
            "French-style map with more detail on shops and paths. Hosted by OpenStreetMap France.",
        ),
    )

    fun isBuiltIn(id: String): Boolean = builtIn.any { it.id == id }

    fun default(id: String): TileProvider? = builtIn.firstOrNull { it.id == id }

    /**
     * The full list: built-in providers, replaced by the user's edited version where there is one,
     * followed by the user's own providers.
     */
    fun merge(saved: List<TileProvider>): List<TileProvider> {
        val edited = saved.associateBy { it.id }
        return builtIn.map { edited[it.id] ?: it } + saved.filterNot { isBuiltIn(it.id) }
    }

    /** The provider with [id], falling back to the first one if it no longer exists. */
    fun select(all: List<TileProvider>, id: String?): TileProvider = all.firstOrNull { it.id == id } ?: all.first()

    /**
     * Stores [provider] in the user's [saved] list (replacing one with the same id). A built-in
     * provider edited back to its defaults is dropped, so it follows future default updates.
     */
    fun save(saved: List<TileProvider>, provider: TileProvider): List<TileProvider> {
        val others = saved.filterNot { it.id == provider.id }
        return if (provider == default(provider.id)) others else others + provider
    }

    fun newCustomId(existing: Collection<TileProvider>): String {
        val used = existing.filter { it.id.startsWith(CUSTOM_PREFIX) }
            .mapNotNull { it.id.removePrefix(CUSTOM_PREFIX).toIntOrNull() }
        return CUSTOM_PREFIX + ((used.maxOrNull() ?: 0) + 1)
    }

    /**
     * Converts the single tile URL stored by earlier versions: a built-in URL selects that
     * provider, anything else becomes a custom provider.
     */
    fun fromLegacyUrl(url: String, saved: List<TileProvider>): Pair<String, List<TileProvider>> {
        merge(saved).firstOrNull { it.url == url }?.let { return it.id to saved }
        val custom = TileProvider(newCustomId(saved), "Custom", url, attribution = OSM)
        return custom.id to saved + custom
    }

    // Stored as text: one provider per record, fields separated by control characters that the
    // edit dialog strips from input.
    private const val RECORD = '\u001E'
    private const val FIELD = '\u001F'

    fun encode(providers: List<TileProvider>): String = providers.joinToString(RECORD.toString()) { p ->
        listOf(p.id, p.name, p.url, p.attribution, p.description, if (p.allowsDownload) "1" else "0")
            .joinToString(FIELD.toString()) { clean(it) }
    }

    fun decode(text: String?): List<TileProvider> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.split(RECORD).mapNotNull { record ->
            val f = record.split(FIELD)
            // Providers saved before the download flag have five fields.
            if (f.size < 5 || f[0].isBlank()) null else TileProvider(f[0], f[1], f[2], f[3], f[4], allowsDownload = f.getOrNull(5) == "1")
        }
    }

    /** Removes the characters the storage format uses as separators. */
    fun clean(text: String): String = text.filterNot { it == RECORD || it == FIELD }
}

/** How map tiles are recolored on the device; works with any tile server. */
enum class MapColors(val label: String) {
    NORMAL("Normal"),
    GRAYSCALE("Gray"),
    NIGHT("Night"),

    /** Night while the app uses a dark theme, otherwise normal. */
    AUTO("Auto"),
    ;

    fun resolve(darkTheme: Boolean): MapColors = if (this == AUTO) (if (darkTheme) NIGHT else NORMAL) else this
}

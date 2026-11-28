package com.madeso.guru.domain

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** A rectangle on the map in degrees. */
data class GeoBox(val north: Double, val south: Double, val east: Double, val west: Double)

/** When the map may download tiles; otherwise it uses only what is on the phone. Persisted by [name]. */
enum class MapDataMode(val label: String, val description: String) {
    ALWAYS("Anytime", "Map tiles are downloaded whenever they aren't on the phone yet."),
    WIFI_ONLY("Only on Wi-Fi", "On mobile data, maps only show downloaded areas, map files and tiles viewed before."),
    NEVER("Never", "Maps only show downloaded areas, map files and tiles viewed before. Nothing is downloaded."),
    ;

    /** Whether tiles may be downloaded now, given whether the phone is on Wi-Fi (or Ethernet). */
    fun allowsDownload(onWifi: Boolean): Boolean = when (this) {
        ALWAYS -> true
        WIFI_ONLY -> onWifi
        NEVER -> false
    }
}

/** Slippy map tile maths (Web Mercator, as used by OpenStreetMap tile servers) for downloading areas. */
object OfflineMaps {
    /** Areas are refused above this many tiles, to keep downloads reasonable for the tile server and the phone. */
    const val MAX_TILES = 30_000
    const val MAX_ZOOM = 17
    const val DEFAULT_MAX_ZOOM = 15

    /** A rough average for planning; real tiles vary from a few to ~40 KB. */
    const val AVERAGE_TILE_BYTES = 15_000L

    private const val MAX_LATITUDE = 85.05112878

    fun tileX(longitude: Double, zoom: Int): Int {
        val n = 1 shl zoom
        return floor((longitude + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    }

    fun tileY(latitude: Double, zoom: Int): Int {
        val n = 1 shl zoom
        val lat = Math.toRadians(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE))
        return floor((1.0 - ln(tan(lat) + 1.0 / kotlin.math.cos(lat)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    }

    /** Latitude of the top edge of tile row [y]. */
    fun tileLatitude(y: Int, zoom: Int): Double = Math.toDegrees(atan(sinh(PI * (1 - 2.0 * y / (1 shl zoom)))))

    /** Inclusive tile columns and rows covering [box] at [zoom]. */
    fun tileRange(box: GeoBox, zoom: Int): Pair<IntRange, IntRange> =
        (tileX(box.west, zoom)..tileX(box.east, zoom)) to (tileY(box.north, zoom)..tileY(box.south, zoom))

    fun countTiles(box: GeoBox, minZoom: Int, maxZoom: Int): Long = (minZoom..maxZoom).sumOf { zoom ->
        val (xs, ys) = tileRange(box, zoom)
        (xs.last - xs.first + 1).toLong() * (ys.last - ys.first + 1)
    }

    /** Every tile (zoom, x, y) covering [box] from [minZoom] to [maxZoom], coarse zooms first. */
    fun tiles(box: GeoBox, minZoom: Int, maxZoom: Int): Sequence<Triple<Int, Int, Int>> = sequence {
        for (zoom in minZoom..maxZoom) {
            val (xs, ys) = tileRange(box, zoom)
            for (x in xs) for (y in ys) yield(Triple(zoom, x, y))
        }
    }

    /** E.g. "12.3 MB". */
    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> String.format(java.util.Locale.ROOT, "%.1f GB", bytes / 1e9)
        bytes >= 1_000_000 -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / 1e6)
        bytes >= 1_000 -> String.format(java.util.Locale.ROOT, "%.0f KB", bytes / 1e3)
        else -> "$bytes B"
    }
}

package com.madeso.guru.ui.map

import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.ServerUrls
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex

/** Tiles from a URL template with `{z}`, `{x}` and `{y}` placeholders. */
private class TemplateTileSource(name: String, private val template: String) :
    OnlineTileSourceBase(name, 0, MAX_ZOOM, TILE_SIZE, "", arrayOf(template)) {
    override fun getTileURLString(pMapTileIndex: Long): String = template
        .replace("{z}", MapTileIndex.getZoom(pMapTileIndex).toString())
        .replace("{x}", MapTileIndex.getX(pMapTileIndex).toString())
        .replace("{y}", MapTileIndex.getY(pMapTileIndex).toString())

    companion object {
        private const val MAX_ZOOM = 19
        private const val TILE_SIZE = 256
    }
}

/**
 * The tile source for [url]. The default keeps osmdroid's built-in OpenStreetMap source; others get
 * a name derived from the URL so their cached tiles are kept apart.
 */
internal fun tileSourceFor(url: String): ITileSource =
    if (url == ServerUrls.DEFAULT_TILE_URL) {
        TileSourceFactory.MAPNIK
    } else {
        TemplateTileSource("Custom-" + Integer.toHexString(url.hashCode()), url)
    }

/** The filter that recolors tiles for [colors] (already resolved, so never AUTO), or null for none. */
internal fun tileColorFilter(colors: MapColors): ColorFilter? = when (colors) {
    MapColors.NORMAL, MapColors.AUTO -> null
    MapColors.GRAYSCALE -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
    MapColors.NIGHT -> ColorMatrixColorFilter(nightMatrix())
}

/**
 * Inverts brightness but keeps hues (water stays blue, parks green): invert, then rotate hue by
 * 180 degrees, then dim slightly so the map isn't harsh at night.
 */
private fun nightMatrix(): ColorMatrix {
    val invert = ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    // A luminance-preserving hue rotation by 180 degrees is 2L - I, where every row of L is the luma weights.
    val luma = floatArrayOf(0.213f, 0.715f, 0.072f)
    val hue = FloatArray(20)
    for (row in 0..2) {
        for (col in 0..2) hue[row * 5 + col] = 2 * luma[col] - if (row == col) 1f else 0f
    }
    hue[18] = 1f
    return invert.apply {
        postConcat(ColorMatrix(hue))
        postConcat(ColorMatrix().apply { setScale(NIGHT_DIM, NIGHT_DIM, NIGHT_DIM, 1f) })
    }
}

private const val NIGHT_DIM = 0.85f

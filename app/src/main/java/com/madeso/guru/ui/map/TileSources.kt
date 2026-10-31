package com.madeso.guru.ui.map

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

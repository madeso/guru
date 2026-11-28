package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineMapsTest {
    @Test
    fun tileNumbersMatchTheSlippyMapScheme() {
        // Stockholm at zoom 10 is tile 563/301.
        assertEquals(563, OfflineMaps.tileX(18.0686, 10))
        assertEquals(301, OfflineMaps.tileY(59.3293, 10))
        assertEquals(0, OfflineMaps.tileX(-180.0, 3))
        assertEquals(7, OfflineMaps.tileX(179.99, 3))
        assertEquals(59.3293, OfflineMaps.tileLatitude(OfflineMaps.tileY(59.3293, 16), 16), 0.01)
    }

    @Test
    fun countingTilesOverZooms() {
        val box = GeoBox(north = 59.34, south = 59.32, east = 18.09, west = 18.05)
        // Every zoom covers at least one tile, and counts grow with detail.
        assertEquals(1, OfflineMaps.countTiles(box, 0, 0))
        val count = OfflineMaps.countTiles(box, 0, 15)
        assertTrue(count > 16)
        assertEquals(count, OfflineMaps.tiles(box, 0, 15).count().toLong())
        assertTrue(OfflineMaps.countTiles(box, 0, 17) < OfflineMaps.MAX_TILES)
    }

    @Test
    fun mapDataModes() {
        assertTrue(MapDataMode.ALWAYS.allowsDownload(onWifi = false))
        assertFalse(MapDataMode.WIFI_ONLY.allowsDownload(onWifi = false))
        assertTrue(MapDataMode.WIFI_ONLY.allowsDownload(onWifi = true))
        assertFalse(MapDataMode.NEVER.allowsDownload(onWifi = true))
    }

    @Test
    fun onlyOwnProvidersThatAllowItCanDownload() {
        assertFalse(TileProviders.builtIn.any { it.copy(allowsDownload = true).canDownloadAreas })
        val own = TileProvider("custom-1", "Mine", "https://tiles.example/{z}/{x}/{y}.png", "© me", allowsDownload = true)
        assertTrue(own.canDownloadAreas)
        assertFalse(own.copy(allowsDownload = false).canDownloadAreas)
        // The flag survives storage, and providers saved before it existed read as not allowed.
        assertEquals(listOf(own), TileProviders.decode(TileProviders.encode(listOf(own))))
        assertFalse(TileProviders.decode("custom-2\u001FOld\u001Fhttps://x/{z}/{x}/{y}.png\u001F©\u001F").single().allowsDownload)
    }

    @Test
    fun sizes() {
        assertEquals("15 KB", OfflineMaps.formatBytes(15_000))
        assertEquals("12.3 MB", OfflineMaps.formatBytes(12_300_000))
    }
}

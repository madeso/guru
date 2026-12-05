package com.madeso.guru.domain

/**
 * Colours of what maps draw over the tiles, as ARGB ints; null keeps the default. [track] is the recorded
 * path (default: the theme colour on the simple map, blue on map tiles, lighter at night), [route] the
 * planned route drawn under it (default orange, always drawn translucent) and [accuracy] the current
 * position with its GPS accuracy circle (default: the theme colour).
 */
data class MapLineColors(val track: Int? = null, val route: Int? = null, val accuracy: Int? = null) {
    companion object {
        /** The planned route's colour when none is chosen. */
        const val DEFAULT_ROUTE = 0xFFEF6C00.toInt()

        /** The planned route is drawn at this opacity, so the track on top of it stays visible. */
        const val ROUTE_ALPHA = 0xB3

        /** Colours offered for map lines: strong enough to stand out on map tiles. */
        val PALETTE: List<Int> = listOf(
            0xFF1565C0, 0xFF64B5F6, 0xFFEF6C00, 0xFFE65100, 0xFF2E7D32, 0xFF66BB6A, 0xFFC62828, 0xFFAD1457,
            0xFF6A1B9A, 0xFF00838F, 0xFFF9A825, 0xFF212121,
        ).map { it.toInt() }

        /** [color] with the planned route's opacity. */
        fun routeColor(color: Int?): Int = ((color ?: DEFAULT_ROUTE) and 0x00FFFFFF) or (ROUTE_ALPHA shl 24)
    }
}

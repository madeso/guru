package com.madeso.guru.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.ui.common.ColorDialog
import com.madeso.guru.ui.common.ColorSwatch
import com.madeso.guru.ui.map.AccuracyCircle
import com.madeso.guru.ui.map.RouteMap

/**
 * A made-up activity drawn with the current map settings (style, tile provider, map colors and line colors):
 * a planned loop, a recorded track following it with a pause, and the position with its accuracy circle.
 */
@Composable
fun MapSettingsExample(style: MapStyle, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(200.dp)) {
        RouteMap(
            points = ExampleTrack,
            style = style,
            followLatest = false,
            modifier = Modifier.fillMaxSize(),
            plannedRoute = ExampleRoute,
            interactive = false,
            position = AccuracyCircle(ExampleTrack.last().let { LatLon(it.latitude, it.longitude) }, radiusMeters = 30.0),
        )
        // Covers the map so drags scroll the settings page instead of reaching the map.
        Box(Modifier.matchParentSize().pointerInput(Unit) {})
    }
}

/** The lines and marks whose color can be set. */
private enum class MapLine(val label: String) { TRACK("Tracked path"), ROUTE("Route"), ACCURACY("GPS accuracy") }

/** Colour rows for the tracked path, the planned route and the GPS position with its accuracy circle. */
@Composable
fun MapLineColorSettings(colors: MapLineColors, style: MapStyle, mapColors: MapColors, onChange: (MapLineColors) -> Unit) {
    var picking by rememberSaveable { mutableStateOf<MapLine?>(null) }
    val theme = MaterialTheme.colorScheme.primary
    // The defaults as maps draw them (the track on tiles is blue, lighter at night).
    val trackDefault = when {
        style == MapStyle.SIMPLE -> theme
        mapColors == MapColors.NIGHT -> Color(0xFF64B5F6)
        else -> Color(0xFF1565C0)
    }
    fun current(line: MapLine) = when (line) {
        MapLine.TRACK -> colors.track
        MapLine.ROUTE -> colors.route
        MapLine.ACCURACY -> colors.accuracy
    }
    fun default(line: MapLine) = when (line) {
        MapLine.TRACK -> trackDefault
        MapLine.ROUTE -> Color(MapLineColors.DEFAULT_ROUTE)
        MapLine.ACCURACY -> theme
    }
    for (line in MapLine.entries) {
        val color = current(line)
        Row(
            Modifier.fillMaxWidth().clickable { picking = line }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(line.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                if (color == null) "Default" else "Custom",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
            ColorSwatch(color?.let(::Color) ?: default(line))
        }
    }
    picking?.let { line ->
        ColorDialog(
            title = "${line.label} color",
            palette = MapLineColors.PALETTE,
            selected = current(line),
            defaultColor = default(line),
            onDismiss = { picking = null },
            onPick = { picked ->
                // Picking the default's own color from the palette keeps following the default.
                val value = picked?.takeIf { it != default(line).toArgb() }
                onChange(
                    when (line) {
                        MapLine.TRACK -> colors.copy(track = value)
                        MapLine.ROUTE -> colors.copy(route = value)
                        MapLine.ACCURACY -> colors.copy(accuracy = value)
                    },
                )
                picking = null
            },
        )
    }
}

private const val LAT = 59.3326
private const val LON = 18.0649
private const val M_LAT = 1 / 111_320.0
private val M_LON = 1 / (111_320.0 * kotlin.math.cos(Math.toRadians(LAT)))

private fun at(east: Double, north: Double) = LatLon(LAT + north * M_LAT, LON + east * M_LON)

/** A loop of about 1.2 km. */
private val ExampleRoute: List<LatLon> = listOf(
    at(0.0, 0.0), at(120.0, 40.0), at(260.0, 30.0), at(330.0, 120.0), at(300.0, 250.0),
    at(180.0, 300.0), at(60.0, 260.0), at(-20.0, 150.0), at(0.0, 0.0),
)

/** The route followed most of the way round, wandering a little, with a pause (new segment) halfway. */
private val ExampleTrack: List<RoutePoint> = run {
    val wobble = listOf(6.0, -4.0, 8.0, -6.0, 3.0, -8.0)
    ExampleRoute.take(7).flatMapIndexed { i, p ->
        val next = ExampleRoute[i + 1]
        (0 until 3).map { step ->
            val f = step / 3.0
            val n = (i * 3 + step)
            RoutePoint(
                latitude = p.latitude + (next.latitude - p.latitude) * f + wobble[n % wobble.size] * M_LAT,
                longitude = p.longitude + (next.longitude - p.longitude) * f + wobble[(n + 2) % wobble.size] * M_LON,
                segment = if (i < 3) 0 else 1,
            )
        }
    }
}

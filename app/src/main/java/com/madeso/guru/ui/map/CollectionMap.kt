package com.madeso.guru.ui.map

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.LatLon
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Polyline
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** One activity's track or one planned route on a [CollectionMap]; [color] overrides the map's colour. */
data class MapLine(val id: Long, val points: List<LatLon>, val color: Color? = null)

/**
 * Many tracks or routes on one map; tapping a line calls [onOpen] with its id. The map zooms to all lines
 * whenever the set of lines changes. OpenStreetMap needs tiles; the simple style draws the lines offline.
 */
@Composable
fun CollectionMap(
    lines: List<MapLine>,
    style: MapStyle,
    color: Color,
    onOpen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "Nothing to show on the map",
) {
    val drawable = lines.filter { it.points.size >= 2 }
    if (drawable.isEmpty()) {
        Box(modifier.clip(MapShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Text(emptyText, Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    when (style) {
        MapStyle.OSM -> OsmCollectionMap(drawable, color, onOpen, modifier)
        MapStyle.SIMPLE -> CanvasCollectionMap(drawable, color, onOpen, modifier)
    }
}

@Composable
private fun OsmCollectionMap(lines: List<MapLine>, color: Color, onOpen: (Long) -> Unit, modifier: Modifier) {
    val mapView = rememberMapView()
    val currentOnOpen by rememberUpdatedState(onOpen)
    // Refit only when other lines are shown, not on every recomposition.
    val fitted = remember { mutableListOf<Int>() }
    val key = lines.map { it.id }.hashCode()
    AttributedMap(mapView, modifier) { view ->
        view.overlays.clear()
        for (line in lines) {
            view.overlays.add(
                Polyline(view).apply {
                    setPoints(line.points.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = (line.color ?: color).toArgb()
                    outlinePaint.strokeWidth = 12f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    setOnClickListener { _, _, _ ->
                        currentOnOpen(line.id)
                        true
                    }
                },
            )
        }
        if (fitted.singleOrNull() != key) {
            fitted.clear()
            fitted += key
            fitToRoute(view, lines.flatMap { line -> line.points.map { GeoPoint(it.latitude, it.longitude) } })
        }
        view.invalidate()
    }
}

@Composable
private fun CanvasCollectionMap(lines: List<MapLine>, color: Color, onOpen: (Long) -> Unit, modifier: Modifier) {
    val currentOnOpen by rememberUpdatedState(onOpen)
    val hitRadius = with(LocalDensity.current) { 32.dp.toPx() }
    val padding = with(LocalDensity.current) { 24.dp.toPx() }
    Box(modifier.clip(MapShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val all = remember(lines) { lines.flatMap { it.points } }
        // Equirectangular projection of every line into the canvas, shared by drawing and tapping.
        fun projector(width: Float, height: Float): (LatLon) -> Offset {
            val xScale = cos(Math.toRadians(all.sumOf { it.latitude } / all.size))
            val xs = all.map { it.longitude * xScale }
            val ys = all.map { it.latitude }
            val spanX = max(xs.max() - xs.min(), MIN_SPAN)
            val spanY = max(ys.max() - ys.min(), MIN_SPAN)
            val centerX = (xs.max() + xs.min()) / 2
            val centerY = (ys.max() + ys.min()) / 2
            val innerW = width - 2 * padding
            val innerH = height - 2 * padding
            val scale = min(innerW / spanX, innerH / spanY)
            return { p ->
                Offset(
                    (width / 2 + (p.longitude * xScale - centerX) * scale).toFloat(),
                    (height / 2 - (p.latitude - centerY) * scale).toFloat(),
                )
            }
        }
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(lines) {
                    detectTapGestures { tap ->
                        val project = projector(size.width.toFloat(), size.height.toFloat())
                        val nearest = lines.minByOrNull { line ->
                            line.points.minOf { val o = project(it); hypot(o.x - tap.x, o.y - tap.y) }
                        } ?: return@detectTapGestures
                        val distance = nearest.points.minOf { val o = project(it); hypot(o.x - tap.x, o.y - tap.y) }
                        if (distance <= hitRadius) currentOnOpen(nearest.id)
                    }
                },
        ) {
            val project = projector(size.width, size.height)
            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            for (line in lines) {
                val path = Path()
                line.points.forEachIndexed { i, p ->
                    val o = project(p)
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, (line.color ?: color).copy(alpha = 0.8f), style = stroke)
            }
        }
    }
}

private const val MIN_SPAN = 0.0005

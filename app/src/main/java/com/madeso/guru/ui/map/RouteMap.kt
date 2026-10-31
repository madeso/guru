package com.madeso.guru.ui.map

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.RoutePoint
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

private val MapShape = RoundedCornerShape(12.dp)
private val StartColor = Color(0xFF2E7D32)

/** Map tiles look the same in light and dark theme, so the route uses a fixed high-contrast color. */
private val OsmRouteColor = Color(0xFF1565C0)

/**
 * Shows a route either as a simple offline drawing or on OpenStreetMap tiles.
 * When [followLatest] is true the map keeps the newest point in view (live tracking).
 */
@Composable
fun RouteMap(points: List<RoutePoint>, style: MapStyle, followLatest: Boolean, modifier: Modifier = Modifier) {
    when (style) {
        MapStyle.SIMPLE -> CanvasRouteMap(points, modifier)
        MapStyle.OSM -> OsmRouteMap(points, followLatest, modifier)
    }
}

@Composable
fun CanvasRouteMap(points: List<RoutePoint>, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val endColor = MaterialTheme.colorScheme.error
    Box(modifier.clip(MapShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (points.isEmpty()) {
            Text(
                "No GPS points yet",
                Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Box
        }
        Canvas(Modifier.fillMaxSize().padding(24.dp)) {
            // Equirectangular projection is accurate enough for the small area of a single activity.
            val xScale = cos(Math.toRadians(points.sumOf { it.latitude } / points.size))
            val xs = points.map { it.longitude * xScale }
            val ys = points.map { it.latitude }
            val spanX = max(xs.max() - xs.min(), MIN_SPAN_DEGREES)
            val spanY = max(ys.max() - ys.min(), MIN_SPAN_DEGREES)
            val centerX = (xs.max() + xs.min()) / 2
            val centerY = (ys.max() + ys.min()) / 2
            val scale = min(size.width / spanX, size.height / spanY)
            fun project(i: Int) = Offset(
                (size.width / 2 + (xs[i] - centerX) * scale).toFloat(),
                (size.height / 2 - (ys[i] - centerY) * scale).toFloat(),
            )

            val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            var path: Path? = null
            for (i in points.indices) {
                val p = project(i)
                if (i == 0 || points[i].segment != points[i - 1].segment) {
                    path?.let { drawPath(it, lineColor, style = stroke) }
                    path = Path().apply { moveTo(p.x, p.y) }
                } else {
                    path?.lineTo(p.x, p.y)
                }
            }
            path?.let { drawPath(it, lineColor, style = stroke) }
            drawCircle(StartColor, radius = 6.dp.toPx(), center = project(0))
            drawCircle(endColor, radius = 6.dp.toPx(), center = project(points.lastIndex))
        }
    }
}

private const val MIN_SPAN_DEGREES = 0.0005

private class OsmViewState {
    var fitted = false
}

@Composable
fun OsmRouteMap(points: List<RoutePoint>, followLatest: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(DEFAULT_ZOOM)
        }
    }
    val viewState = remember { OsmViewState() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }
    val lineColor = OsmRouteColor.toArgb()

    AndroidView(factory = { mapView }, modifier = modifier.clip(MapShape)) { view ->
        view.overlays.clear()
        for (segment in points.groupBy { it.segment }.values) {
            view.overlays.add(
                Polyline(view).apply {
                    setPoints(segment.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = lineColor
                    outlinePaint.strokeWidth = 14f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    // Route is display-only; don't show the default info window on tap.
                    setOnClickListener { _, _, _ -> true }
                },
            )
        }
        if (points.isNotEmpty()) {
            val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }
            if (followLatest) {
                view.controller.setCenter(geoPoints.last())
            } else if (!viewState.fitted) {
                viewState.fitted = true
                fitToRoute(view, geoPoints)
            }
        }
        view.invalidate()
    }
}

private const val DEFAULT_ZOOM = 17.0

private fun fitToRoute(view: MapView, points: List<GeoPoint>) {
    val box = BoundingBox.fromGeoPointsSafe(points)
    if (points.size < 2 || box.latitudeSpan == 0.0 || box.longitudeSpanWithDateLine == 0.0) {
        view.controller.setZoom(DEFAULT_ZOOM)
        view.controller.setCenter(points.first())
        return
    }
    val fit = { view.zoomToBoundingBox(box.increaseByScale(1.3f), false) }
    if (view.width > 0 && view.height > 0) fit() else view.addOnFirstLayoutListener { _, _, _, _, _ -> fit() }
}

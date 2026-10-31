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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.ServerUrls
import kotlinx.coroutines.flow.MutableStateFlow
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

internal val MapShape = RoundedCornerShape(12.dp)
private val StartColor = Color(0xFF2E7D32)

/** Map tiles look the same in light and dark theme, so the route uses a fixed high-contrast color. */
private val OsmRouteColor = Color(0xFF1565C0)

/** Planned routes are drawn wide and translucent beneath the recorded track. */
internal val PlannedRouteColor = Color(0xB3EF6C00)

/**
 * Shows a route either as a simple offline drawing or on OpenStreetMap tiles.
 * When [followLatest] is true the map keeps the newest point in view (live tracking).
 * [plannedRoute] is drawn beneath the recorded track.
 */
@Composable
fun RouteMap(
    points: List<RoutePoint>,
    style: MapStyle,
    followLatest: Boolean,
    modifier: Modifier = Modifier,
    plannedRoute: List<LatLon> = emptyList(),
) {
    when (style) {
        MapStyle.SIMPLE -> CanvasRouteMap(points, modifier, plannedRoute)
        MapStyle.OSM -> OsmRouteMap(points, followLatest, modifier, plannedRoute)
    }
}

@Composable
fun CanvasRouteMap(points: List<RoutePoint>, modifier: Modifier = Modifier, plannedRoute: List<LatLon> = emptyList()) {
    val lineColor = MaterialTheme.colorScheme.primary
    val endColor = MaterialTheme.colorScheme.error
    Box(modifier.clip(MapShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (points.isEmpty() && plannedRoute.isEmpty()) {
            Text(
                "No GPS points yet",
                Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Box
        }
        Canvas(Modifier.fillMaxSize().padding(24.dp)) {
            // Equirectangular projection is accurate enough for the small area of a single activity.
            val all = points.map { LatLon(it.latitude, it.longitude) } + plannedRoute
            val xScale = cos(Math.toRadians(all.sumOf { it.latitude } / all.size))
            val xs = all.map { it.longitude * xScale }
            val ys = all.map { it.latitude }
            val spanX = max(xs.max() - xs.min(), MIN_SPAN_DEGREES)
            val spanY = max(ys.max() - ys.min(), MIN_SPAN_DEGREES)
            val centerX = (xs.max() + xs.min()) / 2
            val centerY = (ys.max() + ys.min()) / 2
            val scale = min(size.width / spanX, size.height / spanY)
            fun project(p: LatLon) = Offset(
                (size.width / 2 + (p.longitude * xScale - centerX) * scale).toFloat(),
                (size.height / 2 - (p.latitude - centerY) * scale).toFloat(),
            )
            fun project(i: Int) = project(LatLon(points[i].latitude, points[i].longitude))

            if (plannedRoute.isNotEmpty()) {
                val planned = Path()
                plannedRoute.forEachIndexed { i, p ->
                    val o = project(p)
                    if (i == 0) planned.moveTo(o.x, o.y) else planned.lineTo(o.x, o.y)
                }
                drawPath(
                    planned,
                    PlannedRouteColor,
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            if (points.isEmpty()) return@Canvas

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
    var fittedWithPlan = false
}

/** An osmdroid [MapView] tied to the composition's lifecycle, using the tile server from settings. */
@Composable
internal fun rememberMapView(): MapView {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tileUrlFlow = remember(context) {
        (context.applicationContext as? GuruApplication)?.container?.tileServerUrl
            ?: MutableStateFlow(ServerUrls.DEFAULT_TILE_URL)
    }
    val tileUrl by tileUrlFlow.collectAsStateWithLifecycle()
    val mapView = remember {
        MapView(context).apply {
            // Show nothing from the default server if the configured one isn't known yet.
            tileUrlFlow.value?.let { setTileSource(tileSourceFor(it)) } ?: setUseDataConnection(false)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(DEFAULT_ZOOM)
        }
    }
    LaunchedEffect(mapView, tileUrl) {
        val url = tileUrl ?: return@LaunchedEffect
        val source = tileSourceFor(url)
        if (mapView.tileProvider.tileSource.name() != source.name()) mapView.setTileSource(source)
        mapView.setUseDataConnection(true)
    }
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
    return mapView
}

@Composable
fun OsmRouteMap(
    points: List<RoutePoint>,
    followLatest: Boolean,
    modifier: Modifier = Modifier,
    plannedRoute: List<LatLon> = emptyList(),
) {
    val mapView = rememberMapView()
    val viewState = remember { OsmViewState() }
    val lineColor = OsmRouteColor.toArgb()

    AndroidView(factory = { mapView }, modifier = modifier.clip(MapShape)) { view ->
        view.overlays.clear()
        if (plannedRoute.isNotEmpty()) {
            view.overlays.add(
                Polyline(view).apply {
                    setPoints(plannedRoute.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = PlannedRouteColor.toArgb()
                    outlinePaint.strokeWidth = 22f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.strokeJoin = Paint.Join.ROUND
                    setOnClickListener { _, _, _ -> true }
                },
            )
        }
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
            } else if (!viewState.fitted || (plannedRoute.isNotEmpty() && !viewState.fittedWithPlan)) {
                // Refit once if the planned route arrives after the track.
                viewState.fitted = true
                viewState.fittedWithPlan = plannedRoute.isNotEmpty()
                fitToRoute(view, geoPoints + plannedRoute.map { GeoPoint(it.latitude, it.longitude) })
            }
        } else if (plannedRoute.isNotEmpty() && !viewState.fitted) {
            // Before the first GPS fix, show the whole planned route.
            viewState.fitted = true
            viewState.fittedWithPlan = true
            fitToRoute(view, plannedRoute.map { GeoPoint(it.latitude, it.longitude) })
        }
        view.invalidate()
    }
}

internal const val DEFAULT_ZOOM = 17.0

internal fun fitToRoute(view: MapView, points: List<GeoPoint>) {
    val raw = BoundingBox.fromGeoPointsSafe(points)
    // longitudeSpanWithDateLine reports 360 when east == west, so measure the span directly.
    val lonSpan = raw.lonEast - raw.lonWest
    if (points.size < 2 || (raw.latitudeSpan == 0.0 && lonSpan == 0.0)) {
        view.controller.setZoom(DEFAULT_ZOOM)
        view.controller.setCenter(points.first())
        return
    }
    // Pad straight horizontal/vertical routes so both axes have a usable span.
    val latPad = maxOf(0.0, MIN_SPAN_DEGREES - raw.latitudeSpan) / 2
    val lonPad = maxOf(0.0, MIN_SPAN_DEGREES - lonSpan) / 2
    val box = BoundingBox(raw.latNorth + latPad, raw.lonEast + lonPad, raw.latSouth - latPad, raw.lonWest - lonPad)
    val fit = { view.zoomToBoundingBox(box.increaseByScale(1.3f), false) }
    if (view.width > 0 && view.height > 0) fit() else view.addOnFirstLayoutListener { _, _, _, _, _ -> fit() }
}

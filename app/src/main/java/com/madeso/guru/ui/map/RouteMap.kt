package com.madeso.guru.ui.map

import android.graphics.Paint
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.MapColors
import com.madeso.guru.domain.MapLineColors
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.TileProvider
import com.madeso.guru.domain.TileProviders
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import org.osmdroid.views.overlay.Polyline
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min

val MapShape = RoundedCornerShape(12.dp)
private val StartColor = Color(0xFF2E7D32)

/** The default track colour on tiles: high contrast, lighter when the tiles are recolored for night. */
private val OsmRouteColor = Color(0xFF1565C0)
private val OsmNightRouteColor = Color(0xFF64B5F6)

/** The map line colours from settings. */
@Composable
internal fun rememberMapLineColors(): MapLineColors {
    val context = LocalContext.current
    val flow = remember(context) {
        (context.applicationContext as? GuruApplication)?.container?.mapLineColors ?: MutableStateFlow(MapLineColors())
    }
    return flow.collectAsStateWithLifecycle().value
}

/**
 * The tracked path's color for [style]: the one chosen in settings (unless not [chosen]), else the theme color on
 * the simple map and blue on tiles, lighter with night colors.
 */
@Composable
fun rememberTrackColor(style: MapStyle, chosen: Boolean = true): Color =
    rememberMapLineColors().track?.takeIf { chosen }?.let(::Color) ?: when (style) {
    MapStyle.SIMPLE -> MaterialTheme.colorScheme.primary
    MapStyle.OSM -> if (rememberMapColors() == MapColors.NIGHT) OsmNightRouteColor else OsmRouteColor
}

/** Planned routes are drawn wide and translucent beneath the recorded track, in the colour from settings. */
@Composable
fun rememberRouteColor(): Color = Color(MapLineColors.routeColor(rememberMapLineColors().route))

/**
 * Shows a route either as a simple offline drawing or on OpenStreetMap tiles.
 * When [followLatest] is true the map keeps the newest point in view (live tracking).
 * [plannedRoute] is drawn beneath the recorded track.
 * A non-[interactive] map can't be panned or zoomed. [edgeToEdge] maps are drawn without rounded
 * corners and keep their content clear of the system bars. Changing [fitRequest] zooms the map back
 * to the whole route. [position] draws the current position with its accuracy circle; a following map
 * centers on it. [emptyText] is shown by the simple map when there is nothing to draw, and
 * [overlayPadding] keeps the tile attribution clear of controls floating over the map. A non-null [bearing]
 * (degrees clockwise from north) turns the map so that direction points up. [connector] draws a dashed line
 * between two points, such as from the position to the closest point on the followed route.
 */
@Composable
fun RouteMap(
    points: List<RoutePoint>,
    style: MapStyle,
    followLatest: Boolean,
    modifier: Modifier = Modifier,
    plannedRoute: List<LatLon> = emptyList(),
    interactive: Boolean = true,
    edgeToEdge: Boolean = false,
    fitRequest: Int = 0,
    position: AccuracyCircle? = null,
    emptyText: String = "No GPS points yet",
    overlayPadding: PaddingValues = PaddingValues(),
    bearing: Float? = null,
    onUserPan: (() -> Unit)? = null,
    connector: Pair<LatLon, LatLon>? = null,
) {
    when (style) {
        MapStyle.SIMPLE -> CanvasRouteMap(points, modifier, plannedRoute, edgeToEdge, position, emptyText, bearing, connector)
        MapStyle.OSM -> OsmRouteMap(
            points,
            followLatest,
            modifier,
            plannedRoute,
            interactive,
            edgeToEdge,
            fitRequest,
            position,
            overlayPadding,
            bearing,
            onUserPan,
            connector,
        )
    }
}

/** The current position and the radius it is accurate to, in meters. */
data class AccuracyCircle(val center: LatLon, val radiusMeters: Double)

private const val METERS_PER_DEGREE_LATITUDE = 111_320.0

@Composable
fun CanvasRouteMap(
    points: List<RoutePoint>,
    modifier: Modifier = Modifier,
    plannedRoute: List<LatLon> = emptyList(),
    edgeToEdge: Boolean = false,
    position: AccuracyCircle? = null,
    emptyText: String = "No GPS points yet",
    bearing: Float? = null,
    connector: Pair<LatLon, LatLon>? = null,
) {
    val colors = rememberMapLineColors()
    val lineColor = colors.track?.let(::Color) ?: MaterialTheme.colorScheme.primary
    val positionColor = colors.accuracy?.let(::Color) ?: MaterialTheme.colorScheme.primary
    val plannedRouteColor = rememberRouteColor()
    val endColor = MaterialTheme.colorScheme.error
    val shape = if (edgeToEdge) RectangleShape else MapShape
    val insets = if (edgeToEdge) Modifier.systemBarsPadding() else Modifier
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (points.isEmpty() && plannedRoute.isEmpty() && position == null) {
            Text(
                emptyText,
                Modifier.align(Alignment.Center).padding(24.dp),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Box
        }
        // Turning the whole drawing keeps the direction of travel up.
        Canvas(Modifier.fillMaxSize().then(insets).graphicsLayer { rotationZ = -(bearing ?: 0f) }.padding(24.dp)) {
            // Equirectangular projection is accurate enough for the small area of a single activity.
            // The accuracy circle is not fitted, so a poor fix does not shrink the route.
            val all = points.map { LatLon(it.latitude, it.longitude) } + plannedRoute + listOfNotNull(position?.center) +
                listOfNotNull(connector?.first, connector?.second)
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
                    plannedRouteColor,
                    style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            if (points.isNotEmpty()) {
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
            connector?.let { (from, to) ->
                drawLine(
                    positionColor,
                    project(from),
                    project(to),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
            }
            position?.let {
                val center = project(it.center)
                val radius = (it.radiusMeters / METERS_PER_DEGREE_LATITUDE * scale).toFloat()
                drawCircle(positionColor.copy(alpha = 0.15f), radius = radius, center = center)
                drawCircle(positionColor.copy(alpha = 0.6f), radius = radius, center = center, style = Stroke(1.5.dp.toPx()))
                drawCircle(Color.White, radius = 7.dp.toPx(), center = center)
                drawCircle(positionColor, radius = 5.dp.toPx(), center = center)
            }
        }
    }
}

private const val MIN_SPAN_DEGREES = 0.0005

private class OsmViewState {
    var fitted = false
    var fittedWithPlan = false
    var fitRequest = 0
}

/** The map colors from settings, with Auto resolved against the current app theme. */
@Composable
internal fun rememberMapColors(): MapColors {
    val context = LocalContext.current
    val flow = remember(context) {
        (context.applicationContext as? GuruApplication)?.container?.mapColors ?: MutableStateFlow(MapColors.NORMAL)
    }
    val colors by flow.collectAsStateWithLifecycle()
    return colors.resolve(darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f)
}

/** The selected tile provider from settings; null until settings are loaded. */
@Composable
internal fun rememberTileProviderFlow(): StateFlow<TileProvider?> {
    val context = LocalContext.current
    return remember(context) {
        (context.applicationContext as? GuruApplication)?.container?.tileProvider
            ?: MutableStateFlow(TileProviders.builtIn.first())
    }
}

/** The tile provider's attribution, drawn in the corner of the map as most tile servers require. */
@Composable
internal fun MapAttribution(modifier: Modifier = Modifier) {
    val provider by rememberTileProviderFlow().collectAsStateWithLifecycle()
    val text = provider?.attribution?.takeIf { it.isNotBlank() } ?: return
    Text(
        text,
        modifier = modifier
            .padding(4.dp)
            .background(Color.White.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
            .padding(horizontal = 4.dp, vertical = 1.dp),
        color = Color(0xFF333333),
        fontSize = 10.sp,
        lineHeight = 12.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * An OpenStreetMap view with the tile provider's attribution in the bottom corner. [edgeToEdge] maps
 * have square corners and keep the attribution above the navigation bar.
 */
@Composable
internal fun AttributedMap(
    mapView: MapView,
    modifier: Modifier,
    edgeToEdge: Boolean = false,
    overlayPadding: PaddingValues = PaddingValues(),
    update: (MapView) -> Unit,
) {
    Box(modifier.clip(if (edgeToEdge) RectangleShape else MapShape)) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize(), update = update)
        MapAttribution(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(overlayPadding)
                .then(if (edgeToEdge) Modifier.navigationBarsPadding() else Modifier),
        )
    }
}

/**
 * An osmdroid [MapView] tied to the composition's lifecycle, using the tile provider and map colors
 * from settings.
 */
@Composable
internal fun rememberMapView(): MapView {
    val context = LocalContext.current
    val mapColors = rememberMapColors()
    val lifecycleOwner = LocalLifecycleOwner.current
    val providerFlow = rememberTileProviderFlow()
    val tileUrl = providerFlow.collectAsStateWithLifecycle().value?.url
    val mapView = remember {
        MapView(context).apply {
            // Show nothing from the default server if the configured one isn't known yet.
            providerFlow.value?.let { setTileSource(tileSourceFor(it.url)) } ?: setUseDataConnection(false)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(DEFAULT_ZOOM)
        }
    }
    // Offline maps: without permission to download, the map only uses downloaded areas, map files and the cache.
    val downloadsAllowedFlow = remember(context) {
        (context.applicationContext as? GuruApplication)?.container?.mapDownloadsAllowed ?: MutableStateFlow(true)
    }
    val downloadsAllowed by downloadsAllowedFlow.collectAsStateWithLifecycle()
    LaunchedEffect(mapView, tileUrl, downloadsAllowed) {
        val url = tileUrl ?: return@LaunchedEffect
        val source = tileSourceFor(url)
        if (mapView.tileProvider.tileSource.name() != source.name()) mapView.setTileSource(source)
        mapView.setUseDataConnection(downloadsAllowed)
        mapView.invalidate()
    }
    LaunchedEffect(mapView, mapColors) {
        mapView.overlayManager.tilesOverlay.setColorFilter(tileColorFilter(mapColors))
        mapView.invalidate()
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
    interactive: Boolean = true,
    edgeToEdge: Boolean = false,
    fitRequest: Int = 0,
    position: AccuracyCircle? = null,
    overlayPadding: PaddingValues = PaddingValues(),
    bearing: Float? = null,
    onUserPan: (() -> Unit)? = null,
    connector: Pair<LatLon, LatLon>? = null,
) {
    val mapView = rememberMapView()
    val currentOnUserPan by rememberUpdatedState(onUserPan)
    // Report a one-finger drag, so a screen that follows the position can stop doing so. Pinching only
    // zooms, which keeps following.
    DisposableEffect(mapView) {
        val slop = ViewConfiguration.get(mapView.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var multiTouch = false
        var reported = false
        mapView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    multiTouch = false
                    reported = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> multiTouch = true
                MotionEvent.ACTION_MOVE -> if (!multiTouch && !reported &&
                    abs(event.x - downX) + abs(event.y - downY) > slop
                ) {
                    reported = true
                    currentOnUserPan?.invoke()
                }
            }
            false
        }
        onDispose { mapView.setOnTouchListener(null) }
    }
    val colors = rememberMapLineColors()
    val positionColor = colors.accuracy ?: MaterialTheme.colorScheme.primary.toArgb()
    val viewState = remember { OsmViewState() }
    val lineColor = colors.track ?: (if (rememberMapColors() == MapColors.NIGHT) OsmNightRouteColor else OsmRouteColor).toArgb()
    val plannedRouteColor = rememberRouteColor().toArgb()
    // A preview has no zoom gestures; the screen showing it covers it so touches never reach it.
    LaunchedEffect(mapView, interactive) {
        mapView.setMultiTouchControls(interactive)
        mapView.isClickable = interactive
    }

    AttributedMap(mapView, modifier, edgeToEdge, overlayPadding) { view ->
        view.mapOrientation = -(bearing ?: 0f)
        view.overlays.clear()
        if (plannedRoute.isNotEmpty()) {
            view.overlays.add(
                Polyline(view).apply {
                    setPoints(plannedRoute.map { GeoPoint(it.latitude, it.longitude) })
                    outlinePaint.color = plannedRouteColor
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
        connector?.let { (from, to) ->
            view.overlays.add(
                Polyline(view).apply {
                    setPoints(listOf(GeoPoint(from.latitude, from.longitude), GeoPoint(to.latitude, to.longitude)))
                    outlinePaint.color = positionColor
                    outlinePaint.strokeWidth = 8f
                    outlinePaint.strokeCap = Paint.Cap.ROUND
                    outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(24f, 18f), 0f)
                    setOnClickListener { _, _, _ -> true }
                },
            )
        }
        position?.let { view.overlays.add(PositionOverlay(it, positionColor)) }
        val refit = fitRequest != viewState.fitRequest
        viewState.fitRequest = fitRequest
        if (refit) {
            viewState.fitted = false
            viewState.fittedWithPlan = false
        }
        if (points.isNotEmpty()) {
            val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }
            if (followLatest) {
                view.controller.setCenter(position?.let { GeoPoint(it.center.latitude, it.center.longitude) } ?: geoPoints.last())
            } else if (!viewState.fitted || (plannedRoute.isNotEmpty() && !viewState.fittedWithPlan)) {
                // Refit once if the planned route arrives after the track.
                viewState.fitted = true
                viewState.fittedWithPlan = plannedRoute.isNotEmpty()
                fitToRoute(view, geoPoints + plannedRoute.map { GeoPoint(it.latitude, it.longitude) })
            }
        } else if (followLatest && position != null) {
            // Before the first recorded point, follow the fix.
            view.controller.setCenter(GeoPoint(position.center.latitude, position.center.longitude))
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

/** Draws the current position as a dot inside its translucent accuracy circle. */
private class PositionOverlay(private val position: AccuracyCircle, color: Int) : Overlay() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 40
    }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        alpha = 150
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = android.graphics.Color.WHITE }

    override fun draw(canvas: android.graphics.Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection
        val center = projection.toPixels(GeoPoint(position.center.latitude, position.center.longitude), null)
        // Measure the radius by projecting a point that far north, which also accounts for the latitude.
        val edgeLatitude = position.center.latitude + position.radiusMeters / METERS_PER_DEGREE_LATITUDE
        val edge = projection.toPixels(GeoPoint(edgeLatitude, position.center.longitude), null)
        val radius = abs(center.y - edge.y).toFloat()
        val density = mapView.resources.displayMetrics.density
        val x = center.x.toFloat()
        val y = center.y.toFloat()
        canvas.drawCircle(x, y, radius, fill)
        canvas.drawCircle(x, y, radius, outline)
        canvas.drawCircle(x, y, 7 * density, halo)
        canvas.drawCircle(x, y, 5 * density, dot)
    }
}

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

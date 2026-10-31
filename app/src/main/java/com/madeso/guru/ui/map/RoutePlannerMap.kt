package com.madeso.guru.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import com.madeso.guru.domain.LatLon
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot

/**
 * Editable OpenStreetMap for planning a route. In tap mode a tap appends a point; in draw mode a
 * finger stroke is shown as drawn and handed over when the finger lifts, together with a
 * simplification tolerance matching the zoom (two fingers still pan and zoom the map).
 */
@Composable
fun RoutePlannerMap(
    points: List<LatLon>,
    drawMode: Boolean,
    initialCenter: LatLon?,
    onTap: (LatLon) -> Unit,
    onStroke: (points: List<LatLon>, toleranceMeters: Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mapView = rememberMapView()
    val overlay = remember(mapView) {
        PlannerOverlay(mapView.resources.displayMetrics.density).also { overlay ->
            mapView.overlays.add(overlay)
            val start = points.map { GeoPoint(it.latitude, it.longitude) }
            when {
                start.isNotEmpty() -> fitToRoute(mapView, start)
                initialCenter != null -> {
                    mapView.controller.setZoom(PLANNER_ZOOM)
                    mapView.controller.setCenter(GeoPoint(initialCenter.latitude, initialCenter.longitude))
                }
                else -> mapView.controller.setZoom(WORLD_ZOOM)
            }
        }
    }
    val lineColor = PlannedRouteColor.toArgb()

    AndroidView(factory = { mapView }, modifier = modifier.clip(MapShape)) { view ->
        overlay.points = points
        overlay.drawMode = drawMode
        overlay.onTap = onTap
        overlay.onStroke = onStroke
        overlay.lineColor = lineColor
        view.invalidate()
    }
}

private const val PLANNER_ZOOM = 15.0
private const val WORLD_ZOOM = 3.0

private class PlannerOverlay(private val density: Float) : Overlay() {
    var points: List<LatLon> = emptyList()
    var drawMode = false
    var onTap: (LatLon) -> Unit = {}
    var onStroke: (List<LatLon>, Double) -> Unit = { _, _ -> }
    var lineColor = 0

    private val stroke = mutableListOf<LatLon>()
    private var lastX = 0f
    private var lastY = 0f
    private val pixel = Point()
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = android.graphics.Color.WHITE
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        if (drawMode) return false
        onTap(toLatLon(mapView, e.x, e.y))
        return true
    }

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        if (!drawMode) return false
        if (event.pointerCount > 1) {
            // Let the map handle pinch and pan.
            stroke.clear()
            mapView.invalidate()
            return false
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stroke.clear()
                stroke += toLatLon(mapView, event.x, event.y)
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (hypot(event.x - lastX, event.y - lastY) >= MIN_STROKE_STEP_DP * density) {
                    stroke += toLatLon(mapView, event.x, event.y)
                    lastX = event.x
                    lastY = event.y
                    mapView.invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                stroke += toLatLon(mapView, event.x, event.y)
                val end = stroke.last()
                val metersPerPixel = TileSystem.GroundResolution(end.latitude, mapView.zoomLevelDouble)
                onStroke(stroke.toList(), STROKE_TOLERANCE_DP * density * metersPerPixel)
                stroke.clear()
                mapView.invalidate()
            }
            MotionEvent.ACTION_CANCEL -> stroke.clear()
        }
        return true
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection
        linePaint.color = lineColor
        linePaint.strokeWidth = LINE_WIDTH_DP * density
        drawLine(canvas, projection, points)
        drawLine(canvas, projection, stroke)
        val dotRadius = DOT_RADIUS_DP * density
        dotOutline.strokeWidth = 2 * density
        points.firstOrNull()?.let { drawDot(canvas, projection, it, START_COLOR, dotRadius) }
        if (points.size > 1) drawDot(canvas, projection, points.last(), END_COLOR, dotRadius)
    }

    private fun drawLine(canvas: Canvas, projection: Projection, line: List<LatLon>) {
        if (line.size < 2) return
        val path = Path()
        line.forEachIndexed { i, p ->
            projection.toPixels(GeoPoint(p.latitude, p.longitude), pixel)
            if (i == 0) path.moveTo(pixel.x.toFloat(), pixel.y.toFloat()) else path.lineTo(pixel.x.toFloat(), pixel.y.toFloat())
        }
        canvas.drawPath(path, linePaint)
    }

    private fun drawDot(canvas: Canvas, projection: Projection, p: LatLon, color: Int, radius: Float) {
        projection.toPixels(GeoPoint(p.latitude, p.longitude), pixel)
        dotPaint.color = color
        canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, dotPaint)
        canvas.drawCircle(pixel.x.toFloat(), pixel.y.toFloat(), radius, dotOutline)
    }

    private fun toLatLon(mapView: MapView, x: Float, y: Float): LatLon {
        val p = mapView.projection.fromPixels(x.toInt(), y.toInt())
        return LatLon(p.latitude, p.longitude)
    }

    companion object {
        private const val MIN_STROKE_STEP_DP = 6f
        /** Wobble smaller than this is removed when a stroke is converted to lines. */
        private const val STROKE_TOLERANCE_DP = 4f
        private const val LINE_WIDTH_DP = 6f
        private const val DOT_RADIUS_DP = 7f
        private const val START_COLOR = 0xFF2E7D32.toInt()
        private const val END_COLOR = 0xFFC62828.toInt()
    }
}

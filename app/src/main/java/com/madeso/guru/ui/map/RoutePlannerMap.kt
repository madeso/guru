package com.madeso.guru.ui.map

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.madeso.guru.domain.EditTool
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PointEditSettings
import com.madeso.guru.domain.PointEditing
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import kotlin.math.hypot
import kotlin.math.max

/** What the editing map reports; each tool uses some of these. */
class EditCallbacks(
    /** [EditTool.ADD]: a tap where a point should be appended. */
    val onTap: (LatLon) -> Unit = {},
    /** [EditTool.DRAW]: a finished stroke and a simplification tolerance matching the zoom. */
    val onStroke: (points: List<LatLon>, toleranceMeters: Double) -> Unit = { _, _ -> },
    /** [EditTool.MOVE] and [EditTool.PROPORTIONAL]: a drag of point [index] begins, moves and ends. */
    val onDragStart: (index: Int) -> Unit = {},
    val onDrag: (index: Int, position: LatLon) -> Unit = { _, _ -> },
    val onDragEnd: () -> Unit = {},
    /** [EditTool.INSERT]: a tap near the line; insert [point] after index [after]. */
    val onInsert: (after: Int, point: LatLon) -> Unit = { _, _ -> },
    /** [EditTool.DELETE]: a tap on point [index]. */
    val onDelete: (index: Int) -> Unit = {},
)

/**
 * Editable OpenStreetMap for routes and recorded tracks. The [tool] decides what touches do: [EditTool.PAN]
 * leaves them to the map; editing tools act on the point or line under the finger and let other touches pan
 * and zoom (two fingers always do). With an editing tool every point is drawn, in [style]'s size and color.
 */
@Composable
fun RoutePlannerMap(
    points: List<LatLon>,
    tool: EditTool,
    initialCenter: LatLon?,
    callbacks: EditCallbacks,
    modifier: Modifier = Modifier,
    style: PointEditSettings = PointEditSettings(),
    lineColor: Color = rememberRouteColor(),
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
    val lineArgb = lineColor.toArgb()

    AttributedMap(mapView, modifier) { view ->
        overlay.points = points
        overlay.tool = tool
        overlay.callbacks = callbacks
        overlay.style = style
        overlay.lineColor = lineArgb
        view.invalidate()
    }
}

private const val PLANNER_ZOOM = 15.0
private const val WORLD_ZOOM = 3.0

private class PlannerOverlay(private val density: Float) : Overlay() {
    var points: List<LatLon> = emptyList()
    var tool = EditTool.ADD
    var callbacks = EditCallbacks()
    var style = PointEditSettings()
    var lineColor = 0

    private val stroke = mutableListOf<LatLon>()
    private var lastX = 0f
    private var lastY = 0f
    private var dragIndex: Int? = null
    /** How much each point follows the dragged one, fixed when a proportional drag starts. */
    private var dragWeights: DoubleArray? = null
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

    private val editing: Boolean get() = tool != EditTool.ADD && tool != EditTool.DRAW && tool != EditTool.PAN

    /** Points and lines within this many pixels of a touch count as touched. */
    private val hitRadius: Float get() = max(HIT_RADIUS_DP * density, style.pointSizeDp * density * 2)

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        val at = toLatLon(mapView, e.x, e.y)
        when (tool) {
            EditTool.ADD -> callbacks.onTap(at)
            EditTool.INSERT -> {
                val (after, point) = PointEditing.insertion(points, at) ?: return false
                // Only taps on (or right next to) the line insert, so a stray tap doesn't add a far point.
                if (distanceInPixels(mapView, point, e.x, e.y) > hitRadius) return false
                callbacks.onInsert(after, point)
            }
            EditTool.DELETE -> callbacks.onDelete(nearestPoint(mapView, e.x, e.y) ?: return false)
            else -> return false
        }
        return true
    }

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean = when (tool) {
        EditTool.DRAW -> drawStroke(event, mapView)
        EditTool.MOVE, EditTool.PROPORTIONAL -> dragPoint(event, mapView)
        else -> false
    }

    private fun dragPoint(event: MotionEvent, mapView: MapView): Boolean {
        val index = dragIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Touches away from the points pan the map as usual.
                val hit = nearestPoint(mapView, event.x, event.y) ?: return false
                dragIndex = hit
                dragWeights = if (tool == EditTool.PROPORTIONAL) PointEditing.weights(points, hit, style.influenceMeters) else null
                callbacks.onDragStart(hit)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (index == null) return false
                callbacks.onDrag(index, toLatLon(mapView, event.x, event.y))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (index == null) return false
                dragIndex = null
                dragWeights = null
                callbacks.onDragEnd()
                mapView.invalidate()
                return true
            }
        }
        return index != null
    }

    private fun drawStroke(event: MotionEvent, mapView: MapView): Boolean {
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
                callbacks.onStroke(stroke.toList(), STROKE_TOLERANCE_DP * density * metersPerPixel)
                stroke.clear()
                mapView.invalidate()
            }
            MotionEvent.ACTION_CANCEL -> stroke.clear()
        }
        return true
    }

    /** The point closest to the touch, if within [hitRadius]. */
    private fun nearestPoint(mapView: MapView, x: Float, y: Float): Int? {
        var best: Int? = null
        var bestDistance = hitRadius
        points.forEachIndexed { i, p ->
            val distance = distanceInPixels(mapView, p, x, y)
            if (distance <= bestDistance) {
                bestDistance = distance
                best = i
            }
        }
        return best
    }

    private fun distanceInPixels(mapView: MapView, p: LatLon, x: Float, y: Float): Float {
        mapView.projection.toPixels(GeoPoint(p.latitude, p.longitude), pixel)
        return hypot(pixel.x - x, pixel.y - y)
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow) return
        val projection = mapView.projection
        linePaint.color = lineColor
        linePaint.strokeWidth = LINE_WIDTH_DP * density
        drawLine(canvas, projection, points)
        drawLine(canvas, projection, stroke)
        dotOutline.strokeWidth = 1.5f * density
        if (editing) {
            val radius = style.pointSizeDp * density
            val weights = dragWeights
            points.forEachIndexed { i, p ->
                // While pulling proportionally, points that follow are drawn larger by how much they move.
                val w = weights?.getOrNull(i) ?: 0.0
                drawDot(canvas, projection, p, style.pointColor.argb, radius * (1 + w.toFloat() * 0.6f))
            }
            dragIndex?.let { i -> points.getOrNull(i)?.let { drawDot(canvas, projection, it, DRAGGED_COLOR, radius * 1.6f) } }
        }
        val endRadius = END_DOT_RADIUS_DP * density
        points.firstOrNull()?.let { drawDot(canvas, projection, it, START_COLOR, endRadius) }
        if (points.size > 1) drawDot(canvas, projection, points.last(), END_COLOR, endRadius)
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
        private const val END_DOT_RADIUS_DP = 7f
        private const val HIT_RADIUS_DP = 24f
        private const val START_COLOR = 0xFF2E7D32.toInt()
        private const val END_COLOR = 0xFFC62828.toInt()
        private const val DRAGGED_COLOR = 0xFFFFB300.toInt()
    }
}

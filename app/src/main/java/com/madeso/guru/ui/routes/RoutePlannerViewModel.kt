package com.madeso.guru.ui.routes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PointEditSettings
import com.madeso.guru.domain.PointEditing
import com.madeso.guru.domain.RouteSegment
import com.madeso.guru.domain.RouteSegments
import com.madeso.guru.domain.Routing
import com.madeso.guru.domain.SegmentKind
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A segment being edited; [key] identifies it while a routing request is in flight. */
data class EditSegment(val key: Long, val segment: RouteSegment)

data class PlannerState(
    val loading: Boolean = false,
    val name: String = "",
    val segments: List<EditSegment> = emptyList(),
    /** How new taps and strokes are converted. */
    val routing: Routing = Routing.NONE,
    /** Keys of segments waiting for the routing server. */
    val routingKeys: Set<Long> = emptySet(),
    val canUndo: Boolean = false,
    /** True when there are changes that have not been saved. */
    val dirty: Boolean = false,
) {
    val points: List<LatLon> = RouteSegments.flatten(segments.map { it.segment })
    val distanceMeters: Double get() = Geo.pathDistanceMeters(points)
    val isRouting: Boolean get() = routingKeys.isNotEmpty()
    val canSave: Boolean get() = points.size >= 2 && !isRouting
}

class RoutePlannerViewModel(app: GuruApplication, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.routeRepository
    private val router = app.container.router
    private val settingsRepository = app.container.settingsRepository

    /** Null when planning a new route. */
    private var routeId: Long? = savedStateHandle.get<Long>(ARG_ID)?.takeIf { it >= 0 }
    val isNew: Boolean get() = routeId == null

    private val mutableState = MutableStateFlow(PlannerState(loading = routeId != null))
    val state: StateFlow<PlannerState> = mutableState.asStateFlow()

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val history = ArrayDeque<List<EditSegment>>()
    private var nextKey = 0L

    init {
        routeId?.let { id ->
            viewModelScope.launch {
                val route = repository.get(id)
                if (route == null) {
                    routeId = null
                    mutableState.value = PlannerState()
                } else {
                    val segments = repository.getSegments(id)
                    mutableState.value = PlannerState(
                        name = route.name,
                        segments = segments.map { EditSegment(nextKey++, it) },
                        routing = segments.lastOrNull { it.kind != SegmentKind.TRACK }?.routing ?: Routing.NONE,
                    )
                }
            }
        }
    }

    fun setName(name: String) = mutableState.update { it.copy(name = name, dirty = true) }

    fun setRouting(routing: Routing) = mutableState.update { it.copy(routing = routing) }

    fun setPointEdit(value: PointEditSettings) {
        viewModelScope.launch { settingsRepository.setPointEdit(value) }
    }

    fun addTap(point: LatLon) = add(SegmentKind.TAP, listOf(point), toleranceMeters = 0.0)

    /** Adds a finished freehand stroke; [toleranceMeters] is about a few pixels at the current zoom. */
    fun addStroke(points: List<LatLon>, toleranceMeters: Double) {
        if (points.size < 2) {
            points.firstOrNull()?.let(::addTap)
            return
        }
        add(SegmentKind.DRAW, points, toleranceMeters)
    }

    private fun add(kind: SegmentKind, raw: List<LatLon>, toleranceMeters: Double) {
        val current = mutableState.value
        val previousEnd = current.points.lastOrNull()
        val routing = current.routing
        // Start with straight lines; a routed line replaces them when the server answers.
        val key = nextKey++
        val segment = RouteSegment(kind, routing, raw, RouteSegments.straight(kind, raw, toleranceMeters))
        val routed = routing != Routing.NONE && (kind == SegmentKind.DRAW || previousEnd != null)
        edit(routingKey = key.takeIf { routed }) { it + EditSegment(key, segment) }
        if (!routed) return
        viewModelScope.launch {
            val baseUrl = settingsRepository.current().routingServerUrl
            val line = if (kind == SegmentKind.DRAW) {
                val waypoints = RouteSegments.waypoints(previousEnd, raw, toleranceMeters, MAX_WAYPOINTS)
                router.match(baseUrl, routing, waypoints, (toleranceMeters * 2).coerceIn(MIN_RADIUS_METERS, MAX_RADIUS_METERS))
            } else {
                router.route(baseUrl, routing, listOfNotNull(previousEnd) + raw)
            }
            val result = if (line != null) segment.copy(line = line) else segment.copy(routing = Routing.NONE)
            replace(key, result)
            if (line == null) messageChannel.trySend("Routing failed, kept straight lines")
        }
    }

    /** Swaps in a converted segment everywhere it appears, including the undo history. */
    private fun replace(key: Long, segment: RouteSegment) {
        fun List<EditSegment>.swap() = map { if (it.key == key) it.copy(segment = segment) else it }
        val snapshots = history.map { it.swap() }
        history.clear()
        history.addAll(snapshots)
        mutableState.update { it.copy(segments = it.segments.swap(), routingKeys = it.routingKeys - key) }
    }

    /** The route line when a drag started; moves are always computed from it so they don't drift. */
    private var dragBase: List<LatLon>? = null
    private var dragKey = 0L

    /**
     * Editing points works on the whole line, which then becomes one hand-edited piece (undo brings back the
     * pieces it was made of). New taps and strokes keep adding pieces after it.
     */
    private fun edited(line: List<LatLon>, key: Long = nextKey++) =
        listOf(EditSegment(key, RouteSegment(SegmentKind.TRACK, Routing.NONE, line, line)))

    fun startPointDrag() {
        val current = mutableState.value
        history.addLast(current.segments)
        if (history.size > MAX_UNDO) history.removeFirst()
        dragBase = current.points
        dragKey = nextKey++
        mutableState.update { it.copy(canUndo = true) }
    }

    /** Moves point [index] to [position]; with [proportional], points along the line follow (see [PointEditing.move]). */
    fun dragPoint(index: Int, position: LatLon, proportional: Boolean) {
        val base = dragBase ?: return
        val radius = if (proportional) settings.value.pointEdit.influenceMeters else 0.0
        val line = PointEditing.move(base, index, position, radius)
        mutableState.update { it.copy(segments = edited(line, dragKey), routingKeys = emptySet(), dirty = true) }
    }

    fun endPointDrag() {
        dragBase = null
    }

    fun deletePoint(index: Int) {
        val line = mutableState.value.points
        if (index in line.indices) edit { edited(PointEditing.delete(line, index)) }
    }

    fun insertPoint(after: Int, point: LatLon) {
        val line = mutableState.value.points
        edit { edited(PointEditing.insert(line, after, point)) }
    }

    fun clear() {
        if (mutableState.value.segments.isNotEmpty()) edit { emptyList() }
    }

    fun undo() {
        val previous = history.removeLastOrNull() ?: return
        mutableState.update {
            it.copy(
                segments = previous,
                routingKeys = it.routingKeys.filterTo(HashSet()) { key -> previous.any { s -> s.key == key } },
                canUndo = history.isNotEmpty(),
                dirty = true,
            )
        }
    }

    private fun edit(routingKey: Long? = null, change: (List<EditSegment>) -> List<EditSegment>) {
        val current = mutableState.value
        history.addLast(current.segments)
        if (history.size > MAX_UNDO) history.removeFirst()
        val segments = change(current.segments)
        mutableState.value = current.copy(
            segments = segments,
            routingKeys = (current.routingKeys + listOfNotNull(routingKey))
                .filterTo(HashSet()) { key -> segments.any { it.key == key } },
            canUndo = true,
            dirty = true,
        )
    }

    suspend fun save() {
        val s = mutableState.value
        if (!s.canSave) return
        routeId = repository.save(routeId, s.name, s.segments.map { it.segment })
        mutableState.update { it.copy(dirty = false) }
    }

    suspend fun delete() {
        routeId?.let { repository.delete(it) }
    }

    companion object {
        const val ARG_ID = "routeId"
        private const val MAX_UNDO = 100
        private const val MAX_WAYPOINTS = 50
        private const val MIN_RADIUS_METERS = 15.0
        private const val MAX_RADIUS_METERS = 50.0
        val Factory = guruViewModelFactory { app, handle -> RoutePlannerViewModel(app, handle) }
    }
}
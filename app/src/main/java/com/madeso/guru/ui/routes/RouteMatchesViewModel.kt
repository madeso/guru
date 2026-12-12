package com.madeso.guru.ui.routes

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.RouteMatch
import com.madeso.guru.domain.RouteMatching
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** An activity whose track follows the route [score] well at the current tolerance. */
data class RouteMatchRow(
    val activity: ActivityEntity,
    val score: Double,
    val coverage: Double,
    val onRoute: Double,
    /** Name of the other route the activity is linked to, if any. */
    val otherRoute: String?,
    val linkedHere: Boolean,
)

/** How far the scan of all activities has come. */
data class MatchScan(val checked: Int = 0, val total: Int = 0, val withoutGps: Int = 0, val done: Boolean = false)

/** Compares every finished activity's track with a route and links the ones the user picks. */
class RouteMatchesViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val activities = app.container.activityRepository
    private val routes = app.container.routeRepository
    val routeId: Long = checkNotNull(handle.get<Long>(RoutePreviewViewModel.ARG_ID))

    val tolerance: StateFlow<Double> = handle.getStateFlow(KEY_TOLERANCE, RouteMatching.DEFAULT_TOLERANCE)
    val minScore: StateFlow<Double> = handle.getStateFlow(KEY_MIN_SCORE, RouteMatching.DEFAULT_MIN_SCORE)

    private val _scan = MutableStateFlow(MatchScan())
    val scan: StateFlow<MatchScan> = _scan

    /** Analysed activities by id; those nowhere near the route are left out. */
    private val matches = MutableStateFlow<Map<Long, RouteMatch>>(emptyMap())

    val routeName = MutableStateFlow("")

    /** The route's line, for drawing it under a match's track. */
    val routeLine = MutableStateFlow<List<LatLon>>(emptyList())

    /** The match whose map is open in the list, if any. */
    val shownOnMap: StateFlow<Long?> = handle.getStateFlow(KEY_SHOWN, null)

    /** GPS tracks of matches shown on a map, loaded when first asked for by [loadTrack]. */
    private val _tracks = MutableStateFlow<Map<Long, List<RoutePoint>>>(emptyMap())
    val tracks: StateFlow<Map<Long, List<RoutePoint>>> = _tracks
    private val loading = mutableSetOf<Long>()

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** Matches passing the filter, best first; follows links changing. */
    val rows: StateFlow<List<RouteMatchRow>> = combine(
        activities.observeFinished(),
        routes.observeAll(),
        matches,
        tolerance,
        minScore,
    ) { all, routeList, found, tol, min ->
        val names = routeList.associate { it.id to it.name }
        all.mapNotNull { activity ->
            val match = found[activity.id] ?: return@mapNotNull null
            val score = match.score(tol)
            if (score < min || score == 0.0) return@mapNotNull null
            val other = activity.routeId?.takeIf { it != routeId }?.let { names[it]?.ifBlank { "Unnamed route" } ?: "A deleted route" }
            RouteMatchRow(activity, score, match.coverage(tol), match.onRoute(tol), other, activity.routeId == routeId)
        }.sortedByDescending { it.score }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch(Dispatchers.Default) { scanAll() }
        // An open map survives recreation; its track doesn't.
        shownOnMap.value?.let(::loadTrack)
    }

    private suspend fun scanAll() {
        val route = routes.get(routeId)
        routeName.value = route?.name.orEmpty()
        val line = route?.points.orEmpty()
        routeLine.value = line
        val all = activities.getFinished()
        _scan.value = MatchScan(total = all.size)
        if (line.isEmpty()) {
            _scan.update { it.copy(checked = all.size, done = true) }
            return
        }
        val found = mutableMapOf<Long, RouteMatch>()
        for ((index, activity) in all.withIndex()) {
            if (index % PUBLISH_EVERY == 0) matches.value = found.toMap()
            val points = activities.getPoints(activity.id)
            if (points.isEmpty()) {
                _scan.update { it.copy(checked = it.checked + 1, withoutGps = it.withoutGps + 1) }
                continue
            }
            val parts = points.groupBy { it.segment }.values.map { part -> part.map { LatLon(it.latitude, it.longitude) } }
            RouteMatching.analyze(line, parts)?.let { found[activity.id] = it }
            _scan.update { it.copy(checked = it.checked + 1) }
        }
        matches.value = found.toMap()
        _scan.update { it.copy(done = true) }
    }

    /** Opens the map of match [id] in the list, or closes it when [id] is null. */
    fun showOnMap(id: Long?) {
        handle[KEY_SHOWN] = id
        id?.let(::loadTrack)
    }

    /** Loads the track of activity [id] into [tracks], once. */
    fun loadTrack(id: Long) {
        if (id in _tracks.value || !loading.add(id)) return
        viewModelScope.launch {
            val points = activities.getPoints(id).map { RoutePoint(it.latitude, it.longitude, it.segment) }
            _tracks.update { it + (id to points) }
        }
    }

    fun setTolerance(meters: Double) {
        handle[KEY_TOLERANCE] = meters
    }

    fun setMinScore(value: Double) {
        handle[KEY_MIN_SCORE] = value
    }

    /** Links [ids] to this route, replacing any route they were linked to. */
    fun link(ids: List<Long>) {
        viewModelScope.launch { activities.setRoute(ids, routeId) }
    }

    fun unlink(id: Long) {
        viewModelScope.launch { activities.setRoute(listOf(id), null) }
    }

    companion object {
        private const val PUBLISH_EVERY = 20
        private const val KEY_TOLERANCE = "tolerance"
        private const val KEY_MIN_SCORE = "min_score"
        private const val KEY_SHOWN = "shown_on_map"
        const val ARG_ACTIVITY = "activity"
        val Factory = guruViewModelFactory { app, handle -> RouteMatchesViewModel(app, handle) }
    }
}

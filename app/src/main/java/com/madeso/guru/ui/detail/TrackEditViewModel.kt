package com.madeso.guru.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.TrackPointEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityTrim
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PointEditSettings
import com.madeso.guru.domain.PointEditing
import com.madeso.guru.domain.TimedPoint
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TrackEditState(
    val loading: Boolean = true,
    val points: List<TrackPointEntity> = emptyList(),
    val originalPathMeters: Double = 0.0,
    val canUndo: Boolean = false,
    val dirty: Boolean = false,
) {
    val line: List<LatLon> get() = points.map { LatLon(it.latitude, it.longitude) }
    val pathMeters: Double get() = ActivityTrim.pathMeters(points.map { TimedPoint(it.time, it.latitude, it.longitude, it.segment) })
}

/**
 * Edits a recorded GPS track: moving (also proportionally), deleting, inserting and appending points. Moved
 * points keep their time; inserted ones get the time between their neighbours, appended ones a second after the
 * last. Nothing is stored until [save].
 */
class TrackEditViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val activityId: Long = checkNotNull(handle.get<Long>(DetailViewModel.ARG_ID))

    private val mutableState = MutableStateFlow(TrackEditState())
    val state: StateFlow<TrackEditState> = mutableState.asStateFlow()

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val history = ArrayDeque<List<TrackPointEntity>>()
    private var dragBase: List<TrackPointEntity>? = null
    private var activityStart = 0L

    init {
        viewModelScope.launch {
            activityStart = container.activityRepository.get(activityId)?.startTime ?: System.currentTimeMillis()
            val points = container.activityRepository.getPoints(activityId)
            mutableState.value = TrackEditState(loading = false, points = points).let { it.copy(originalPathMeters = it.pathMeters) }
        }
    }

    private fun change(points: List<TrackPointEntity>) {
        history.addLast(mutableState.value.points)
        if (history.size > MAX_UNDO) history.removeFirst()
        mutableState.update { it.copy(points = points, canUndo = true, dirty = true) }
    }

    fun undo() {
        val previous = history.removeLastOrNull() ?: return
        mutableState.update { it.copy(points = previous, canUndo = history.isNotEmpty(), dirty = true) }
    }

    fun startDrag() {
        dragBase = mutableState.value.points
        history.addLast(mutableState.value.points)
        if (history.size > MAX_UNDO) history.removeFirst()
        mutableState.update { it.copy(canUndo = true) }
    }

    fun drag(index: Int, position: LatLon, proportional: Boolean) {
        val base = dragBase ?: return
        val radius = if (proportional) settings.value.pointEdit.influenceMeters else 0.0
        val moved = PointEditing.move(base.map { LatLon(it.latitude, it.longitude) }, index, position, radius)
        val points = base.mapIndexed { i, p -> p.copy(latitude = moved[i].latitude, longitude = moved[i].longitude) }
        mutableState.update { it.copy(points = points, dirty = true) }
    }

    fun endDrag() {
        dragBase = null
    }

    fun delete(index: Int) {
        val points = mutableState.value.points
        if (index in points.indices) change(points.filterIndexed { i, _ -> i != index })
    }

    /** Inserts a point between [after] and the next one, timed halfway between them. */
    fun insert(after: Int, point: LatLon) {
        val points = mutableState.value.points
        val previous = points.getOrNull(after) ?: return
        val next = points.getOrNull(after + 1)
        val inserted = previous.copy(
            id = 0,
            latitude = point.latitude,
            longitude = point.longitude,
            time = next?.let { (previous.time + it.time) / 2 } ?: (previous.time + APPEND_INTERVAL_MS),
            altitude = null,
            accuracy = null,
            speed = null,
        )
        change(points.toMutableList().apply { add(after + 1, inserted) })
    }

    /** Appends a point after the last one, a second later (or at the start when the track is empty). */
    fun append(point: LatLon) {
        val points = mutableState.value.points
        val last = points.lastOrNull()
        val added = TrackPointEntity(
            activityId = activityId,
            segment = last?.segment ?: 0,
            time = last?.let { it.time + APPEND_INTERVAL_MS } ?: activityStart,
            latitude = point.latitude,
            longitude = point.longitude,
            altitude = null,
            accuracy = null,
            speed = null,
        )
        change(points + added)
    }

    fun setPointEdit(value: PointEditSettings) {
        viewModelScope.launch { container.settingsRepository.setPointEdit(value) }
    }

    suspend fun save() {
        container.activityRepository.replaceTrack(activityId, mutableState.value.points)
        mutableState.update { it.copy(dirty = false) }
        // Not tied to this screen, which closes right after saving.
        container.appScope.launch { container.healthConnect.onActivityEdited(activityId) }
    }

    companion object {
        private const val MAX_UNDO = 100
        private const val APPEND_INTERVAL_MS = 1_000L
        val Factory = guruViewModelFactory { app, handle -> TrackEditViewModel(app, handle) }
    }
}

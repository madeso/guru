package com.madeso.guru.ui.track

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.tracking.TrackingService
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrackViewModel(private val app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val presets = app.container.startPresetRepository

    val state: StateFlow<TrackingState> = app.container.trackingState.state

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val routes: StateFlow<List<RouteEntity>> = app.container.routeRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val availableGear = app.container.gearRepository.observeUsage()
        .map { list -> list.filterNot { it.gear.retired } }

    /** Gear that can be picked when starting, i.e. everything not retired. */
    val gear: StateFlow<List<GearUsage>> = availableGear
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedType: StateFlow<ActivityType> = handle.getStateFlow(KEY_TYPE, ActivityType.RUN)
    val selectedRouteId: StateFlow<Long?> = handle.getStateFlow(KEY_ROUTE, null)
    val selectedIntervalId: StateFlow<Long?> = handle.getStateFlow(KEY_INTERVAL, null)

    /** Interval programs to pick from, with their sections' names and colors. */
    val intervals: StateFlow<List<IntervalPlan>> = combine(
        app.container.intervalRepository.observePrograms(),
        app.container.intervalRepository.observeTypes(),
    ) { programs, types ->
        val byId = types.associateBy { it.id }
        programs.map { IntervalRepository.toPlan(it, byId) }.filter { it.sections.isNotEmpty() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectInterval(id: Long?) {
        handle[KEY_INTERVAL] = id
    }
    val selectedGear: StateFlow<Set<Long>> = handle.getStateFlow(KEY_GEAR, LongArray(0))
        .map { it.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, handle.get<LongArray>(KEY_GEAR)?.toSet().orEmpty())

    /** The route to follow, for showing it on the map before starting. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedRoute: StateFlow<PlannedRoute?> = selectedRouteId
        .mapLatest { id -> id?.let { app.container.routeRepository.get(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<String?>(null)

    /** One-shot note for the user, e.g. what could not be applied from a preset. */
    val message: StateFlow<String?> = _message.asStateFlow()

    /** Bumped on every selection so a slow gear default lookup can't overwrite a newer choice. */
    private var gearRequest = 0

    init {
        if (!handle.contains(KEY_GEAR)) loadDefaultGear(selectedType.value)
    }

    /**
     * Applies presets chosen with Use. Called while the Track screen is shown, so the visible screen
     * takes the request rather than an older Track entry kept further down the back stack.
     */
    suspend fun applyPendingPresets() {
        presets.pendingUse.filterNotNull().collect { id -> applyPreset(id) }
    }

    /** Selects [type] and preselects the gear used on the latest activity of that type. */
    fun selectType(type: ActivityType) {
        if (type == selectedType.value) return
        handle[KEY_TYPE] = type
        loadDefaultGear(type)
    }

    fun selectRoute(id: Long?) {
        handle[KEY_ROUTE] = id
    }

    fun setSelectedGear(ids: Set<Long>) {
        gearRequest++
        handle[KEY_GEAR] = ids.toLongArray()
    }

    private fun loadDefaultGear(type: ActivityType) {
        val request = ++gearRequest
        viewModelScope.launch {
            val ids = app.container.gearRepository.lastUsedFor(type)
            if (request == gearRequest) handle[KEY_GEAR] = ids.toLongArray()
        }
    }

    private suspend fun applyPreset(id: Long) {
        presets.clearUse(id)
        val preset = presets.get(id) ?: run {
            _message.value = "Preset no longer exists"
            return
        }
        val routeIds = app.container.routeRepository.observeAll().first().map { it.id }.toSet()
        val gearIds = availableGear.first().map { it.gear.id }.toSet()
        val resolved = StartPresets.resolve(
            preset.type,
            preset.routeId,
            StartPresets.decodeGearIds(preset.gearIds),
            routeIds,
            gearIds,
        )
        gearRequest++
        handle[KEY_TYPE] = resolved.selection.type
        handle[KEY_ROUTE] = resolved.selection.routeId
        handle[KEY_GEAR] = resolved.selection.gearIds.toLongArray()
        _message.value = buildList {
            add("Using ${preset.name}")
            addAll(resolved.warnings)
        }.joinToString(". ")
    }

    fun messageShown() {
        _message.value = null
    }

    fun start() {
        val available = gear.value.map { it.gear.id }.toSet()
        val routeId = selectedRouteId.value?.takeIf { id -> routes.value.any { it.id == id } }
        val intervalId = selectedIntervalId.value?.takeIf { id -> intervals.value.any { it.id == id } }
        TrackingService.start(app, selectedType.value, routeId, selectedGear.value.filter { it in available }, intervalId)
    }
    fun setStartCountdownSeconds(value: Int) {
        viewModelScope.launch { app.container.settingsRepository.setStartCountdownSeconds(value) }
    }

    fun setShowGpsDetails(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setShowGpsDetails(value) }
    }

    fun pause() = TrackingService.pause(app)
    fun changeActiveType(type: ActivityType) = TrackingService.changeType(app, type)
    fun resume() = TrackingService.resume(app)
    fun stop() = TrackingService.stop(app)

    companion object {
        private const val KEY_TYPE = "type"
        private const val KEY_ROUTE = "route"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_GEAR = "gear"

        val Factory = guruViewModelFactory { app, handle -> TrackViewModel(app, handle) }
    }
}

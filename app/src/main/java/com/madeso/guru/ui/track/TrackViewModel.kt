package com.madeso.guru.ui.track

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.PendingStart
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.heartrate.SensorDiagnostics
import com.madeso.guru.domain.EventSchedule
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.Occurrence
import com.madeso.guru.domain.PlanEventRef
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.Plans
import com.madeso.guru.domain.StartPresets
import com.madeso.guru.domain.StartSelection
import com.madeso.guru.tracking.TrackingService
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TrackViewModel(private val app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val presets = app.container.startPresetRepository

    /**
     * Whether this is a new start screen rather than one restored with its saved state. Read before the
     * selections below, since [SavedStateHandle.getStateFlow] stores their defaults.
     */
    private val freshStart = !handle.contains(KEY_TYPE)

    /** Bumped on every choice made here, so restoring the last selection never overwrites a newer one. */
    private var choices = 0

    val state: StateFlow<TrackingState> = app.container.trackingState.state

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /**
     * The heart rate sensor and phone sensors, live on the start screen. Only connected while nothing is being
     * tracked, since the tracking service makes its own connection to the sensor.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val sensorReadings: StateFlow<StartSensorReadings> = combine(
        // Also during a start countdown, so the tracking service takes this connection over.
        state.map { it !is TrackingState.Active }.distinctUntilChanged(),
        // By name: a stored address change mustn't restart the connection that found it.
        settings.map { it.heartRateSensor }.distinctUntilChanged { a, b -> a?.name == b?.name },
    ) { idle, sensor -> idle to sensor }
        .flatMapLatest { (idle, sensor) ->
            if (!idle) {
                flowOf(StartSensorReadings())
            } else {
                val container = app.container
                combine(
                    StartSensors.heartRate(sensor, container.heartRateLink, container.settingsRepository),
                    StartSensors.environment(container.environmentSensors),
                ) { heartRate, environment -> environment.copy(heartRate = heartRate) }
            }
        }
        // Kept connected for a while after leaving the app: a band such as the Fitbit Air stops sharing heart
        // rate once the connection drops, so a quick look at another app would otherwise lose it.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SENSOR_KEEP_ALIVE_MS), StartSensorReadings())

    val routes: StateFlow<List<RouteEntity>> = app.container.routeRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val availableGear = app.container.gearRepository.observeUsage()
        .map { list -> list.filterNot { it.gear.retired } }

    /** Gear that can be picked when starting, i.e. everything not retired. */
    val gear: StateFlow<List<GearUsage>> = availableGear
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedType: StateFlow<ActivityType> = handle.getStateFlow(KEY_TYPE, ActivityType.defaultFor())
    val selectedRouteId: StateFlow<Long?> = handle.getStateFlow(KEY_ROUTE, null)
    val selectedIntervalId: StateFlow<Long?> = handle.getStateFlow(KEY_INTERVAL, null)

    /** The selected interval; also a plan event's own interval, which isn't in [intervals]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedInterval: StateFlow<IntervalPlan?> = selectedIntervalId
        .mapLatest { id -> id?.let { app.container.intervalRepository.plan(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The plan event occurrence this activity is for, as `[eventId, occurrence]`. */
    private val selectedPlanEventIds: StateFlow<LongArray?> = handle.getStateFlow(KEY_PLAN_EVENT, null)

    /** The plan event the activity will be linked to, with a label such as "Beginner 5K · Week 2 · Run 2/3". */
    @OptIn(ExperimentalCoroutinesApi::class)
    val selectedPlanEvent: StateFlow<Pair<PlanEventRef, String>?> = selectedPlanEventIds
        .mapLatest { ids -> ids?.takeIf { it.size == 2 }?.let { planEventLabel(PlanEventRef(it[0], it[1].toInt())) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun planEventLabel(ref: PlanEventRef): Pair<PlanEventRef, String>? {
        val repository = app.container.planRepository
        val event = repository.getEvent(ref.eventId) ?: return null
        val plan = repository.getPlan(event.planId)?.plan ?: return null
        val domain = PlanRepository.toDomain(event, PlanRepository.daysOf(plan))
        val count = (domain.schedule as? EventSchedule.PerWeek)?.times ?: 1
        val title = Plans.occurrenceTitle(Occurrence(domain, ref.occurrence, count, null, null, null, null), Locale.getDefault())
        return ref to "${plan.name} · Week ${event.week} · $title"
    }

    /** Stops linking the activity to a plan event, and drops the event's own interval. */
    fun clearPlanEvent() {
        handle[KEY_PLAN_EVENT] = null
        if (intervals.value.none { it.id == selectedIntervalId.value }) handle[KEY_INTERVAL] = null
    }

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
        rememberSelection()
    }

    /** Whether the goal came back with the saved state, rather than being loaded from settings. */
    private val goalRestored = handle.contains(KEY_GOAL)

    /** The goal for an activity without an interval: time, distance, heart rate and pace targets. */
    val selectedGoal: StateFlow<ActivityGoal?> = handle.getStateFlow(KEY_GOAL, "")
        .map { ActivityGoals.decode(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ActivityGoals.decode(handle.get<String>(KEY_GOAL)))

    /** Sets (or with null clears) the goal; with [remember] it is also kept for the next time. */
    fun setGoal(goal: ActivityGoal?, remember: Boolean) {
        handle[KEY_GOAL] = goal?.takeIf { it.isSet }?.let(ActivityGoals::encode).orEmpty()
        viewModelScope.launch { app.container.settingsRepository.setRememberedGoal(remember, goal) }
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
        if (freshStart) restoreLastSelection()
        if (!goalRestored) {
            viewModelScope.launch {
                val saved = app.container.settingsRepository.current().savedGoal
                // Unless one was set meanwhile.
                if (saved != null && handle.get<String>(KEY_GOAL).isNullOrEmpty()) handle[KEY_GOAL] = ActivityGoals.encode(saved)
            }
        }
    }

    /**
     * Applies presets chosen with Use. Called while the Track screen is shown, so the visible screen
     * takes the request rather than an older Track entry kept further down the back stack.
     */
    suspend fun applyPendingPresets() {
        presets.pendingUse.filterNotNull().collect { request ->
            when (request) {
                is PendingStart.Preset -> applyPreset(request)
                is PendingStart.PlanEvent -> applyPlanEvent(request)
            }
        }
    }

    /**
     * A new start screen (e.g. the app was reopened) shows the type, route, gear and interval chosen last time,
     * rather than the defaults or a preset used before; without a kept selection, the default type's last gear.
     */
    private fun restoreLastSelection() {
        val before = choices
        viewModelScope.launch {
            val last = StartPresets.decodeLast(app.container.settingsRepository.current().lastStartSelection)
            // A preset, plan event or the user chose something meanwhile.
            if (choices != before) return@launch
            if (last == null) {
                loadDefaultGear(selectedType.value, rememberResult = false)
                return@launch
            }
            gearRequest++
            handle[KEY_TYPE] = last.type
            handle[KEY_ROUTE] = last.routeId
            handle[KEY_GEAR] = last.gearIds.toLongArray()
            handle[KEY_INTERVAL] = last.intervalId
        }
    }

    /** Keeps the current choices for the next time the start screen is created. */
    private fun rememberSelection() {
        choices++
        // A plan event's own interval goes with the event, so it isn't kept.
        val intervalId = selectedIntervalId.value.takeIf { selectedPlanEventIds.value == null }
        val text = StartPresets.encodeLast(
            // Gear from the handle: selectedGear is derived and may not have caught up yet.
            StartSelection(selectedType.value, selectedRouteId.value, handle.get<LongArray>(KEY_GEAR)?.toSet().orEmpty(), intervalId),
        )
        app.container.appScope.launch { app.container.settingsRepository.setLastStartSelection(text) }
    }

    /** Selects [type] and preselects the gear used on the latest activity of that type. */
    fun selectType(type: ActivityType) {
        if (type == selectedType.value) return
        handle[KEY_TYPE] = type
        rememberSelection()
        loadDefaultGear(type)
    }

    fun selectRoute(id: Long?) {
        handle[KEY_ROUTE] = id
        rememberSelection()
    }

    fun setSelectedGear(ids: Set<Long>) {
        gearRequest++
        handle[KEY_GEAR] = ids.toLongArray()
        rememberSelection()
    }

    private fun loadDefaultGear(type: ActivityType, rememberResult: Boolean = true) {
        val request = ++gearRequest
        viewModelScope.launch {
            val ids = app.container.gearRepository.lastUsedFor(type)
            if (request != gearRequest) return@launch
            handle[KEY_GEAR] = ids.toLongArray()
            if (rememberResult) rememberSelection()
        }
    }

    /** Fills in a plan event's type and interval, and links the activity to it. */
    private suspend fun applyPlanEvent(request: PendingStart.PlanEvent) {
        presets.clearUse(request)
        val event = app.container.planRepository.getEvent(request.ref.eventId) ?: run {
            _message.value = "The plan event no longer exists"
            return
        }
        val type = ActivityType.fromName(event.activityType) ?: ActivityType.fallback
        if (type != selectedType.value) {
            handle[KEY_TYPE] = type
            loadDefaultGear(type)
        }
        handle[KEY_INTERVAL] = event.intervalProgramId
        handle[KEY_PLAN_EVENT] = longArrayOf(request.ref.eventId, request.ref.occurrence.toLong())
        rememberSelection()
        _message.value = planEventLabel(request.ref)?.let { "Using ${it.second}" }
    }

    private suspend fun applyPreset(request: PendingStart.Preset) {
        val id = request.id
        presets.clearUse(request)
        handle[KEY_PLAN_EVENT] = null
        val preset = presets.get(id) ?: run {
            _message.value = "Preset no longer exists"
            return
        }
        val routeIds = app.container.routeRepository.observeAll().first().map { it.id }.toSet()
        val gearIds = availableGear.first().map { it.gear.id }.toSet()
        val intervalIds = app.container.intervalRepository.observePrograms().first().map { it.program.id }.toSet()
        val resolved = StartPresets.resolve(
            StartSelection(
                type = preset.type,
                routeId = preset.routeId,
                gearIds = StartPresets.decodeGearIds(preset.gearIds),
                intervalId = preset.intervalId,
                goal = ActivityGoals.decode(preset.goal),
                countdownSeconds = preset.countdownSeconds,
                encouragement = preset.encouragement,
                encouragementDistanceMeters = preset.encouragementDistanceMeters,
                encouragementMinutes = preset.encouragementMinutes,
            ),
            routeIds,
            gearIds,
            intervalIds,
        )
        val selection = resolved.selection
        gearRequest++
        handle[KEY_TYPE] = selection.type
        handle[KEY_ROUTE] = selection.routeId
        handle[KEY_GEAR] = selection.gearIds.toLongArray()
        handle[KEY_INTERVAL] = selection.intervalId
        handle[KEY_GOAL] = selection.goal?.let(ActivityGoals::encode).orEmpty()
        selection.countdownSeconds?.let { app.container.settingsRepository.setStartCountdownSeconds(it) }
        selection.encouragement?.let { app.container.settingsRepository.setEncouragementEnabled(it) }
        if (selection.encouragement == true) {
            selection.encouragementDistanceMeters?.let { app.container.settingsRepository.setEncouragementDistanceMeters(it) }
            selection.encouragementMinutes?.let { app.container.settingsRepository.setEncouragementMinutes(it) }
        }
        rememberSelection()
        _message.value = buildList {
            add("Using ${preset.name}")
            addAll(resolved.warnings)
        }.joinToString(". ")
    }

    /**
     * The current start options for Save as preset. A plan event's own interval is left out, since it is
     * deleted with the event, and the goal is only kept without an interval.
     */
    fun presetSelection(): StartSelection {
        val intervalId = selectedIntervalId.value?.takeIf { id -> intervals.value.any { it.id == id } }
        return StartSelection(
            type = selectedType.value,
            routeId = selectedRouteId.value,
            gearIds = selectedGear.value,
            intervalId = intervalId,
            goal = selectedGoal.value.takeIf { selectedIntervalId.value == null },
        )
    }

    fun messageShown() {
        _message.value = null
    }

    fun start() {
        val available = gear.value.map { it.gear.id }.toSet()
        val routeId = selectedRouteId.value?.takeIf { id -> routes.value.any { it.id == id } }
        val intervalId = selectedInterval.value?.id
        val planEvent = selectedPlanEvent.value?.first
        // A goal is only for activities without an interval.
        val goal = selectedGoal.value.takeIf { intervalId == null }
        val countdown = settings.value.startCountdownSeconds
        TrackingService.start(
            app,
            selectedType.value,
            routeId,
            selectedGear.value.filter { it in available },
            intervalId,
            planEvent,
            goal,
            countdown,
        )
        // Only once the activity really started: a cancelled countdown keeps the selections.
        viewModelScope.launch {
            var counting = false
            val outcome = state.first { s ->
                if (s is TrackingState.Countdown) counting = true
                s is TrackingState.Active || (counting && s is TrackingState.Idle)
            }
            if (outcome !is TrackingState.Active) return@launch
            // A goal that isn't remembered is for this activity only.
            if (goal != null && !settings.value.rememberGoal) handle[KEY_GOAL] = ""
            // The occurrence is done now; the next activity starts unlinked.
            if (planEvent != null) clearPlanEvent()
        }
    }

    fun cancelCountdown() = TrackingService.cancelCountdown(app)
    fun setStartCountdownSeconds(value: Int) {
        viewModelScope.launch { app.container.settingsRepository.setStartCountdownSeconds(value) }
    }

    fun setEncouragementEnabled(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setEncouragementEnabled(value) }
    }

    val encouragementActions = EncouragementActions(::setEncouragementEnabled, ::setEncouragementDistanceMeters, ::setEncouragementMinutes)

    fun setEncouragementDistanceMeters(value: Int) {
        viewModelScope.launch { app.container.settingsRepository.setEncouragementDistanceMeters(value) }
    }

    fun setEncouragementMinutes(value: Int) {
        viewModelScope.launch { app.container.settingsRepository.setEncouragementMinutes(value) }
    }

    fun setShowGpsDetails(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setShowGpsDetails(value) }
    }
    fun setShowSensorDetails(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setShowSensorDetails(value) }
    }

    /** The heart rate sensor connection, for the sensor details panel. */
    val sensorDiagnostics: StateFlow<SensorDiagnostics> = app.container.heartRateLink.diagnostics

    fun setTrackDataView(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setTrackDataView(value) }
    }
    fun setTrackStatsCollapsed(value: Boolean) {
        viewModelScope.launch { app.container.settingsRepository.setTrackStatsCollapsed(value) }
    }

    fun pause() = TrackingService.pause(app)
    fun changeActiveType(type: ActivityType) = TrackingService.changeType(app, type)
    fun resume() = TrackingService.resume(app)
    fun stop() = TrackingService.stop(app)
    fun discard() = TrackingService.discard(app)

    companion object {
        private const val KEY_TYPE = "type"
        private const val KEY_ROUTE = "route"
        private const val KEY_INTERVAL = "interval"
        private const val KEY_PLAN_EVENT = "plan_event"
        private const val KEY_GEAR = "gear"
        private const val KEY_GOAL = "goal"

        /** How long the start screen's sensor connection outlives the screen, e.g. while in another app. */
        private const val SENSOR_KEEP_ALIVE_MS = 120_000L

        val Factory = guruViewModelFactory { app, handle -> TrackViewModel(app, handle) }
    }
}

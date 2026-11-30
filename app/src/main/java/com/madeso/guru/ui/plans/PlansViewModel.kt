package com.madeso.guru.ui.plans

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.PlanEntity
import com.madeso.guru.data.db.PlanEventEntity
import com.madeso.guru.data.db.PlanWithDetails
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.effectiveWeekStart
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.Occurrence
import com.madeso.guru.domain.PlanEventRef
import com.madeso.guru.domain.PlanEventStatus
import com.madeso.guru.domain.PlanTemplate
import com.madeso.guru.domain.Plans
import com.madeso.guru.tracking.TrackingState
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate

/** A plan in the list with where the user is in it. */
data class PlanSummary(val plan: PlanEntity, val status: String)

class PlansViewModel(app: GuruApplication) : ViewModel() {
    private val repository = app.container.planRepository

    /** Null until loaded. */
    val plans: StateFlow<List<PlanSummary>?> = repository.observePlans()
        .map { list -> list.map { PlanSummary(it.plan, status(it, LocalDate.now())) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    suspend fun create(name: String, description: String): Long = repository.createPlan(name.trim(), description.trim())

    suspend fun createFromTemplate(template: PlanTemplate): Long = repository.createFromTemplate(template)

    companion object {
        val Factory = guruViewModelFactory { app, _ -> PlansViewModel(app) }

        /** E.g. "9 weeks", "Week 3 of 9 · 1/3 done this week", "Starts next week" or "Finished". */
        fun status(details: PlanWithDetails, today: LocalDate): String {
            val weeks = details.plan.weeks
            val start = PlanRepository.startOf(details.plan) ?: return if (weeks == 1) "1 week" else "$weeks weeks"
            val week = Plans.weekOf(start, today)
            return when {
                week < 1 -> "Starts " + if (week == 0) "next week" else "on $start"
                Plans.isFinished(start, weeks, today) -> "Finished"
                else -> {
                    val (done, total) = Plans.weekProgress(PlanRepository.occurrences(details, today), week)
                    "Week $week of $weeks" + if (total > 0) " · $done/$total done this week" else ""
                }
            }
        }
    }
}

/** One plan: its weeks and occurrences, with intervals for the section bars. */
data class PlanState(
    val details: PlanWithDetails,
    val occurrences: List<Occurrence>,
    val intervals: Map<Long, IntervalPlan>,
    val today: LocalDate,
) {
    val plan: PlanEntity get() = details.plan
    val start: LocalDate? get() = PlanRepository.startOf(plan)
    val currentWeek: Int? get() = start?.let { Plans.weekOf(it, today) }

    /** The suggested weekday of each event on a day. */
    val suggestedDays: List<DayOfWeek> get() = details.events.mapNotNull { e -> e.dayOfWeek?.takeIf { it in 1..7 }?.let(DayOfWeek::of) }

    /** Where suggested weekdays were moved while following. */
    val days: Map<DayOfWeek, DayOfWeek> get() = PlanRepository.daysOf(plan)
}

class PlanViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val repository = container.planRepository
    val planId: Long = handle.get<Long>(ARG_ID) ?: 0L

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    /** Null while loading or after the plan was deleted. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<PlanState?> = repository.observePlan(planId)
        .mapLatest { details ->
            details?.let {
                val intervals = it.events.mapNotNull { e -> e.intervalProgramId }.distinct()
                    .mapNotNull { id -> container.intervalRepository.plan(id) }.associateBy { p -> p.id }
                val today = LocalDate.now()
                PlanState(it, PlanRepository.occurrences(it, today), intervals, today)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Plan events can't be started while an activity is being tracked. */
    val tracking: StateFlow<Boolean> = container.trackingState.state.map { it is TrackingState.Active }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        // Intervals of event editors left without saving.
        viewModelScope.launch { repository.cleanupIntervals() }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    /** Starts following; [days] moves suggested weekdays to the ones the user picked. */
    fun follow(nextWeek: Boolean, days: Map<DayOfWeek, DayOfWeek> = emptyMap()) = launch {
        repository.follow(planId, Plans.followStart(LocalDate.now(), settings.value.effectiveWeekStart(), nextWeek), days)
    }

    /** Moves the suggested weekdays while following; marks are kept. */
    fun setDays(days: Map<DayOfWeek, DayOfWeek>) = launch { repository.setDays(planId, days) }

    fun stopFollowing() = launch { repository.follow(planId, null) }

    fun restartWeek(week: Int) = launch {
        repository.restartWeek(planId, week, Plans.restartWeek(week, LocalDate.now(), settings.value.effectiveWeekStart()))
    }

    fun setAutoPresets(value: Boolean) = launch {
        state.value?.plan?.let { repository.updatePlan(it.copy(autoPresets = value)) }
    }

    fun rename(name: String, description: String) = launch {
        state.value?.plan?.let { repository.updatePlan(it.copy(name = name.trim(), description = description.trim())) }
    }

    fun addWeek() = launch { repository.addWeek(planId) }
    fun duplicateWeek(week: Int) = launch { repository.duplicateWeek(planId, week) }
    fun deleteWeek(week: Int) = launch { repository.deleteWeek(planId, week) }
    fun deleteEvent(id: Long) = launch { repository.deleteEvent(id) }
    fun deletePlan() = launch { repository.deletePlan(planId) }

    fun setStatus(occurrence: Occurrence, status: PlanEventStatus?) = launch {
        repository.setStatus(planId, occurrence.event.id, occurrence.index, status)
    }

    /** Finished activities, to link one to an occurrence. */
    val activities: StateFlow<List<ActivityEntity>> = container.activityRepository.observeFinished()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun link(occurrence: Occurrence, activityId: Long) = launch {
        repository.linkActivity(planId, occurrence.event.id, occurrence.index, activityId)
    }

    /** Hands the occurrence to the Track screen, like a start preset. */
    fun start(occurrence: Occurrence) = container.startPresetRepository.requestPlanUse(PlanEventRef(occurrence.event.id, occurrence.index))

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> PlanViewModel(app, handle) }
    }
}

/** Creates or edits one plan event; the draft lives in the saved state until [save]. */
class PlanEventEditorViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    private val repository = container.planRepository
    val planId: Long = handle.get<Long>(ARG_PLAN) ?: 0L
    val eventId: Long = handle.get<Long>(ARG_EVENT)?.takeIf { it > 0 } ?: 0L
    val isNew: Boolean get() = eventId == 0L
    private val week: Int = handle.get<Int>(ARG_WEEK) ?: 1

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val type: StateFlow<String> = handle.getStateFlow(KEY_TYPE, ActivityType.defaultFor().name)
    val title: StateFlow<String> = handle.getStateFlow(KEY_TITLE, "")
    val onDay: StateFlow<Boolean> = handle.getStateFlow(KEY_ON_DAY, true)
    val day: StateFlow<Int> = handle.getStateFlow(KEY_DAY, 1)
    val time: StateFlow<String> = handle.getStateFlow(KEY_TIME, "")
    val times: StateFlow<Int> = handle.getStateFlow(KEY_TIMES, 1)
    val intervalId: StateFlow<Long?> = handle.getStateFlow(KEY_INTERVAL, null)
    val notes: StateFlow<String> = handle.getStateFlow(KEY_NOTES, "")
    val loaded: StateFlow<Boolean> = handle.getStateFlow(KEY_LOADED, isNew)

    @OptIn(ExperimentalCoroutinesApi::class)
    val interval: StateFlow<IntervalPlan?> = intervalId
        .mapLatest { id -> id?.let { container.intervalRepository.plan(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Saved intervals to copy from. */
    val savedIntervals: StateFlow<List<Pair<Long, String>>> = container.intervalRepository.observePrograms()
        .map { list -> list.filter { it.sections.isNotEmpty() }.map { it.program.id to it.program.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var existing: PlanEventEntity? = null

    init {
        viewModelScope.launch {
            if (isNew) return@launch
            val event = repository.getEvent(eventId) ?: return@launch
            existing = event
            if (handle.get<Boolean>(KEY_LOADED) == true) return@launch
            handle[KEY_TYPE] = event.activityType
            handle[KEY_TITLE] = event.title.orEmpty()
            handle[KEY_ON_DAY] = event.dayOfWeek != null
            handle[KEY_DAY] = event.dayOfWeek ?: 1
            handle[KEY_TIME] = event.timeMinutes?.let(Plans::formatTime).orEmpty()
            handle[KEY_TIMES] = event.timesPerWeek
            handle[KEY_INTERVAL] = event.intervalProgramId
            handle[KEY_NOTES] = event.notes
            handle[KEY_LOADED] = true
        }
    }

    fun setType(value: ActivityType) {
        handle[KEY_TYPE] = value.name
    }

    fun setTitle(value: String) {
        handle[KEY_TITLE] = value
    }

    fun setOnDay(value: Boolean) {
        handle[KEY_ON_DAY] = value
    }

    fun setDay(value: Int) {
        handle[KEY_DAY] = value
    }

    fun setTime(value: String) {
        handle[KEY_TIME] = value
    }

    fun setTimes(value: Int) {
        handle[KEY_TIMES] = value.coerceIn(1, Plans.MAX_TIMES_PER_WEEK)
    }

    fun setNotes(value: String) {
        handle[KEY_NOTES] = value
    }

    fun setInterval(id: Long?) {
        handle[KEY_INTERVAL] = id
    }

    fun copyInterval(programId: Long) {
        viewModelScope.launch { repository.copyInterval(programId)?.let { setInterval(it) } }
    }

    /** True when the time is empty or valid. */
    fun timeValid(): Boolean = time.value.isBlank() || Plans.parseTime(time.value) != null

    suspend fun save(): Boolean {
        if (onDay.value && !timeValid()) return false
        val base = existing ?: run {
            val last = repository.getPlan(planId)?.events?.filter { it.week == week }?.maxOfOrNull { it.position } ?: -1
            PlanEventEntity(planId = planId, week = week, position = last + 1, activityType = type.value)
        }
        repository.saveEvent(
            base.copy(
                title = title.value.trim().ifBlank { null },
                activityType = type.value,
                dayOfWeek = if (onDay.value) day.value else null,
                timeMinutes = if (onDay.value) Plans.parseTime(time.value) else null,
                timesPerWeek = if (onDay.value) 1 else times.value,
                intervalProgramId = intervalId.value,
                notes = notes.value.trim(),
            ),
        )
        return true
    }

    suspend fun delete() {
        if (!isNew) repository.deleteEvent(eventId)
    }

    companion object {
        const val ARG_PLAN = "planId"
        const val ARG_EVENT = "eventId"
        const val ARG_WEEK = "week"
        private const val KEY_TYPE = "draft_type"
        private const val KEY_TITLE = "draft_title"
        private const val KEY_ON_DAY = "draft_on_day"
        private const val KEY_DAY = "draft_day"
        private const val KEY_TIME = "draft_time"
        private const val KEY_TIMES = "draft_times"
        private const val KEY_INTERVAL = "draft_interval"
        private const val KEY_NOTES = "draft_notes"
        private const val KEY_LOADED = "draft_loaded"
        val Factory = guruViewModelFactory { app, handle -> PlanEventEditorViewModel(app, handle) }
    }
}

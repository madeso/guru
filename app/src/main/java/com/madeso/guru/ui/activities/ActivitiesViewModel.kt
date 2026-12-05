package com.madeso.guru.ui.activities

import com.madeso.guru.data.db.ActivityDuplicateEntity
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.data.ErrorLogRepository
import com.madeso.guru.data.GearRepository
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.WeatherRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.db.PlanWithDetails
import com.madeso.guru.data.db.RouteEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.settings.CollectionView
import com.madeso.guru.data.settings.SettingsRepository
import com.madeso.guru.data.settings.effectiveWeekStart
import com.madeso.guru.domain.ActivityCalendar
import com.madeso.guru.domain.ActivityFilter
import com.madeso.guru.domain.ActivityFilters
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.CalendarMode
import com.madeso.guru.domain.CalendarWeek
import com.madeso.guru.domain.FilterPeriod
import com.madeso.guru.domain.FollowedPlan
import com.madeso.guru.domain.Geo
import com.madeso.guru.domain.GhostMode
import com.madeso.guru.domain.HealthStatus
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.PlanCalendar
import com.madeso.guru.domain.PlanWeekLabel
import com.madeso.guru.domain.PlannedDay
import com.madeso.guru.domain.TriFilter
import com.madeso.guru.domain.WeekStart
import com.madeso.guru.domain.shows
import com.madeso.guru.export.GpxDocument
import com.madeso.guru.export.GpxImporter
import com.madeso.guru.ui.common.ImportEvent
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.common.plural
import com.madeso.guru.ui.map.MapLine
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ActivitiesViewModel(
    activities: Flow<List<ActivityEntity>>,
    settings: Flow<AppSettings>,
    private val importer: GpxImporter,
    private val errorLog: ErrorLogRepository,
    gearRepository: GearRepository,
    weatherRepository: WeatherRepository,
    idsWithPoints: Flow<Set<Long>>,
    syncStatus: Flow<Map<Long, HealthSyncEntity>>,
    private val loadPoints: suspend (Long) -> List<LatLon>,
    private val settingsRepository: SettingsRepository,
    routes: Flow<List<RouteEntity>>,
    private val handle: SavedStateHandle,
    plans: Flow<List<PlanWithDetails>> = flowOf(emptyList()),
    duplicates: Flow<List<ActivityDuplicateEntity>> = flowOf(emptyList()),
) : ViewModel() {
    /** Activity id to the (already in Guru, imported) pair it's marked as a potential duplicate in. */
    val duplicates: StateFlow<Map<Long, Pair<Long, Long>>> = duplicates
        .map { pairs ->
            buildMap {
                for (pair in pairs) {
                    val ids = pair.otherActivityId to pair.activityId
                    putIfAbsent(pair.activityId, ids)
                    putIfAbsent(pair.otherActivityId, ids)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Weather by activity id, for the list rows. */
    val weather: StateFlow<Map<Long, ActivityWeather>> = weatherRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** All finished activities; null until the first database load completes. */
    val activities: StateFlow<List<ActivityEntity>?> = activities
        .map<List<ActivityEntity>, List<ActivityEntity>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _filter = MutableStateFlow(readFilter())

    /** What the list is narrowed to; kept in saved state so it survives process death. */
    val filter: StateFlow<ActivityFilter> = _filter.asStateFlow()

    /** All gear, retired included, to filter by. */
    val gear: StateFlow<List<GearUsage>> = gearRepository.observeUsage()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Each activity's Health Connect state, including whether an imported route was requested. */
    val healthStatuses: StateFlow<Map<Long, HealthStatus>> = combine(this.activities, syncStatus, idsWithPoints) { all, sync, points ->
        all.orEmpty().associate { activity ->
            val row = sync[activity.id]
            activity.id to HealthStatus.of(row?.direction, row?.status, activity.id in points, row?.routeRequestedAt != null)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /**
     * Where each activity came from: the app it was imported from through Health Connect, or
     * [ActivityFilters.GURU_SOURCE] for activities recorded in Guru.
     */
    val sources: StateFlow<Map<Long, String>> = combine(this.activities, syncStatus) { all, sync ->
        all.orEmpty().associate { activity ->
            val row = sync[activity.id]
            activity.id to if (row?.direction == HealthSyncEntity.IMPORTED) {
                row.sourceApp ?: "another app"
            } else {
                ActivityFilters.GURU_SOURCE
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Names of saved routes, for titling activities that followed one. */
    val routeNames: StateFlow<Map<Long, String>> = routes.map { list -> list.associate { it.id to it.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** Names of the gear each activity used. */
    val gearNames: StateFlow<Map<Long, List<String>>> = combine(gearRepository.observeUsage(), gearRepository.observeGearByActivity()) { all, byActivity ->
        val names = all.associate { it.gear.id to it.gear.name }
        byActivity.mapValues { (_, ids) -> ids.mapNotNull { names[it] }.sorted() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The activities matching [filter]; null until loaded. */
    val filtered: StateFlow<List<ActivityEntity>?> = combine(
        this.activities,
        gearRepository.observeGearByActivity(),
        _filter,
        healthStatuses,
        sources,
    ) { all, gearByActivity, filter, statuses, sources ->
        all?.let {
            ActivityFilters.apply(
                it,
                filter,
                ZoneId.systemDefault(),
                LocalDate.now(),
                type = { a -> a.type },
                startTime = { a -> a.startTime },
                gearIds = { a -> gearByActivity[a.id].orEmpty() },
                healthStatus = { a -> statuses[a.id] ?: HealthStatus.NOT_SHARED },
                source = { a -> sources[a.id] ?: ActivityFilters.GURU_SOURCE },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setFilter(filter: ActivityFilter) {
        _filter.value = filter
        saveTri(KEY_TYPES, filter.types) { it.name }
        handle[KEY_PERIOD] = filter.period.name
        handle[KEY_FROM] = filter.from?.toEpochDay() ?: NO_DATE
        handle[KEY_TO] = filter.to?.toEpochDay() ?: NO_DATE
        saveTri(KEY_GEAR, filter.gearIds) { it.toString() }
        saveTri(KEY_HEALTH, filter.healthStatuses) { it.name }
        saveTri(KEY_SOURCES, filter.sources) { it }
    }

    /** Saves a group's included and excluded values as two string arrays. */
    private fun <T> saveTri(key: String, filter: TriFilter<T>, name: (T) -> String) {
        handle[key] = filter.include.map(name).toTypedArray()
        handle[key + EXCLUDE_SUFFIX] = filter.exclude.map(name).toTypedArray()
    }

    private fun <T : Any> readTri(key: String, parse: (String) -> T?): TriFilter<T> = TriFilter(
        include = handle.get<Array<String>>(key).orEmpty().mapNotNull(parse).toSet(),
        exclude = handle.get<Array<String>>(key + EXCLUDE_SUFFIX).orEmpty().mapNotNull(parse).toSet(),
    )

    private fun readFilter() = ActivityFilter(
        types = readTri(KEY_TYPES) { ActivityType.fromName(it) },
        period = FilterPeriod.entries.firstOrNull { it.name == handle.get<String>(KEY_PERIOD) } ?: FilterPeriod.ANY,
        from = handle.get<Long>(KEY_FROM)?.takeIf { it != NO_DATE }?.let(LocalDate::ofEpochDay),
        to = handle.get<Long>(KEY_TO)?.takeIf { it != NO_DATE }?.let(LocalDate::ofEpochDay),
        gearIds = readTri(KEY_GEAR) { it.toLongOrNull() },
        healthStatuses = readTri(KEY_HEALTH) { name -> HealthStatus.entries.firstOrNull { it.name == name } },
        sources = readTri(KEY_SOURCES) { it },
    )

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val viewOverride = handle.getStateFlow<String?>(KEY_VIEW, null)

    /** List or map: the setting's default until switched from the menu. */
    val view: StateFlow<CollectionView> = combine(viewOverride, this.settings) { override, appSettings ->
        CollectionView.entries.firstOrNull { it.name == override } ?: appSettings.activitiesView
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CollectionView.LIST)

    fun setView(view: CollectionView) {
        handle[KEY_VIEW] = view.name
    }

    /** Weeks (months in month view) away from the current one. */
    private val calendarOffset = handle.getStateFlow(KEY_CALENDAR_OFFSET, 0)

    /** The matching activities laid out on the calendar, with last week's ghosts. */
    val calendar: StateFlow<CalendarState?> = combine(filtered, this.settings, calendarOffset, plans) { list, appSettings, offset, planList ->
        list ?: return@combine null
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val weekStart = appSettings.effectiveWeekStart()
        val (weeks, range) = ActivityCalendar.period(
            appSettings.calendarMode,
            today,
            offset,
            weekStart,
            appSettings.calendarPastWeeks,
            appSettings.calendarFutureWeeks,
        )
        val followed = planList.mapNotNull { details ->
            PlanRepository.startOf(details.plan)?.let { start ->
                FollowedPlan(details.plan.id, details.plan.name, details.plan.weeks, start, PlanRepository.occurrences(details, today))
            }
        }
        val (planned, planWeeks) = PlanCalendar.build(followed, weeks)
        CalendarState(
            weekNumbers = appSettings.calendarWeekNumbers,
            planned = planned,
            planWeeks = planWeeks,
            mode = appSettings.calendarMode,
            offset = offset,
            range = range,
            weekStart = weekStart,
            weeks = ActivityCalendar.build(
                list,
                weeks,
                range,
                today,
                weekStart,
                zone,
                type = { it.type },
                startTime = { it.startTime },
                distanceMeters = { it.distanceMeters },
                durationMs = { it.durationMs },
                showGhost = { type -> appSettings.ghostMode.shows(type, appSettings.ghostHiddenTypes) },
            ),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setCalendarMode(mode: CalendarMode) {
        handle[KEY_CALENDAR_OFFSET] = 0
        viewModelScope.launch { settingsRepository.setCalendarMode(mode) }
    }

    fun moveCalendar(steps: Int) {
        handle[KEY_CALENDAR_OFFSET] = calendarOffset.value + steps
    }

    fun calendarToday() {
        handle[KEY_CALENDAR_OFFSET] = 0
    }

    fun hideGhostsFor(type: ActivityType) {
        viewModelScope.launch { settingsRepository.hideGhostsFor(type) }
    }

    fun hideAllGhosts() {
        viewModelScope.launch { settingsRepository.setGhostMode(GhostMode.NONE) }
    }

    /** Simplified lines, loaded once per activity. */
    private val lineCache = java.util.concurrent.ConcurrentHashMap<Long, MapLine>()

    /** [id]'s simplified track for a row's map; empty without GPS points. */
    suspend fun line(id: Long): List<LatLon> =
        lineCache[id]?.points ?: MapLine(id, Geo.simplify(loadPoints(id), LINE_TOLERANCE_METERS)).also { lineCache[id] = it }.points

    /** The matching activities' tracks for the map view; null in the list view or while loading. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val mapLines: StateFlow<List<MapLine>?> = combine(filtered, view) { list, view ->
        list.takeIf { view == CollectionView.MAP }
    }.mapLatest { list ->
        list?.map { activity ->
            lineCache.getOrPut(activity.id) { MapLine(activity.id, Geo.simplify(loadPoints(activity.id), LINE_TOLERANCE_METERS)) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pendingImport = MutableStateFlow<GpxDocument?>(null)

    /** A picked GPX file waiting for the user to confirm the import. */
    val pendingImport: StateFlow<GpxDocument?> = _pendingImport.asStateFlow()

    private val _importEvent = MutableStateFlow<ImportEvent?>(null)
    val importEvent: StateFlow<ImportEvent?> = _importEvent.asStateFlow()

    fun readGpx(uri: Uri) = viewModelScope.launch {
        runCatching { importer.read(uri) }
            .onSuccess { document ->
                if (document.tracks.isEmpty()) {
                    _importEvent.value = ImportEvent("No tracks found in ${document.fileName}")
                } else {
                    _pendingImport.value = document
                }
            }
            .onFailure {
                errorLog.report("GPX import", it, details = uri.toString())
                _importEvent.value = ImportEvent(it.message ?: "Import failed")
            }
    }

    fun cancelImport() {
        _pendingImport.value = null
    }

    fun importActivities(fallbackType: ActivityType) {
        val document = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val result = runCatching { importer.importActivities(document, fallbackType) }.getOrElse {
                errorLog.report("GPX import", it, details = "Activities from ${document.fileName}")
                _importEvent.value = ImportEvent("Import failed")
                return@launch
            }
            val message = buildList {
                add("Imported " + plural(result.imported.size, "activity", "activities"))
                if (result.duplicates > 0) add(plural(result.duplicates, "was", "were") + " already imported")
                if (result.untimed > 0) add(plural(result.untimed, "track", "tracks") + " without timestamps skipped")
            }.joinToString(", ")
            _importEvent.value = ImportEvent(message, result.imported.singleOrNull())
        }
    }

    fun importAsRoutes() {
        val document = _pendingImport.value ?: return
        _pendingImport.value = null
        viewModelScope.launch {
            val ids = runCatching { importer.importRoutes(document) }.getOrElse {
                errorLog.report("GPX import", it, details = "Routes from ${document.fileName}")
                _importEvent.value = ImportEvent("Import failed")
                return@launch
            }
            _importEvent.value = ImportEvent("Imported " + plural(ids.size, "route", "routes") + ", see Routes")
        }
    }

    fun importEventHandled() {
        _importEvent.value = null
    }

    companion object {
        private const val KEY_TYPES = "filter_types"
        private const val KEY_PERIOD = "filter_period"
        private const val KEY_FROM = "filter_from"
        private const val KEY_TO = "filter_to"
        private const val KEY_GEAR = "filter_gear"
        private const val KEY_HEALTH = "filter_health"
        private const val KEY_SOURCES = "filter_sources"
        private const val EXCLUDE_SUFFIX = "_exclude"
        private const val KEY_VIEW = "view"
        private const val KEY_CALENDAR_OFFSET = "calendar_offset"

        /** Plenty for a map of many activities, and much lighter than every GPS point. */
        private const val LINE_TOLERANCE_METERS = 10.0
        private const val NO_DATE = Long.MIN_VALUE

        val Factory = guruViewModelFactory { app, handle ->
            ActivitiesViewModel(
                app.container.activityRepository.observeFinished(),
                app.container.settingsRepository.settings,
                app.container.gpxImporter,
                app.container.errorLog,
                app.container.gearRepository,
                app.container.weatherRepository,
                app.container.activityRepository.observeIdsWithPoints(),
                app.container.healthConnect.observeAllStatus(),
                { id -> app.container.activityRepository.getPoints(id).map { LatLon(it.latitude, it.longitude) } },
                app.container.settingsRepository,
                app.container.routeRepository.observeAll(),
                handle,
                app.container.planRepository.observePlans(),
                app.container.duplicates.observeAll(),
            )
        }
    }
}

/** What the activity calendar shows: [weeks] of the period [range] in [mode], [offset] steps from now. */
data class CalendarState(
    val mode: CalendarMode,
    val offset: Int,
    val range: ClosedRange<LocalDate>,
    val weekStart: WeekStart,
    val weeks: List<CalendarWeek<ActivityEntity>>,
    /** Show each week's number in front of it. */
    val weekNumbers: Boolean = false,
    /** Planned workouts of followed plans, by day. */
    val planned: Map<LocalDate, List<PlannedDay>> = emptyMap(),
    /** The plan weeks each calendar week (by its first day) falls in. */
    val planWeeks: Map<LocalDate, List<PlanWeekLabel>> = emptyMap(),
)

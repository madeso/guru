package com.madeso.guru.ui.detail

import com.madeso.guru.domain.ElevationInput
import com.madeso.guru.domain.ElevationProfile
import com.madeso.guru.domain.ElevationProfiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import com.madeso.guru.data.db.ActivityDuplicateEntity
import android.net.Uri
import androidx.health.connect.client.records.ExerciseRoute
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.PlanRepository
import com.madeso.guru.data.RouteRepository
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.ActivityIntervalEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.db.HeartRateSampleEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.data.toRoutePoint
import com.madeso.guru.domain.ActivityDeletion
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.DeleteChoice
import com.madeso.guru.domain.MergeChoice
import com.madeso.guru.domain.PlannedRoute
import com.madeso.guru.domain.Plans
import com.madeso.guru.domain.RoutePoint
import com.madeso.guru.domain.SyncTrigger
import com.madeso.guru.healthconnect.HealthConnectManager
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.plans.ActivityPlanInfo
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DetailViewModel(app: GuruApplication, savedStateHandle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val activityId: Long = checkNotNull(savedStateHandle.get<Long>(ARG_ID))

    val activity: StateFlow<ActivityEntity?> = container.activityRepository.observe(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val trackPoints = container.activityRepository.observePoints(activityId)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    val points: StateFlow<List<RoutePoint>> = trackPoints
        .map { points -> points.map { it.toRoutePoint() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Each of [points]' recorded time, in the same order. */
    val pointTimes: StateFlow<List<Long>> = trackPoints
        .map { points -> points.map { it.time } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Height over distance from the GPS altitudes; null without enough of them. */
    val elevation: StateFlow<ElevationProfile?> = trackPoints
        .map { points -> ElevationProfiles.build(points.map { ElevationInput(it.latitude, it.longitude, it.segment, it.altitude, it.time) }) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val heartRate: StateFlow<List<HeartRateSampleEntity>> = container.activityRepository.observeHeartRate(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The planned route followed during the activity, if it still exists. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val followedRoute: StateFlow<PlannedRoute?> = activity
        .map { it?.routeId }
        .distinctUntilChanged()
        .mapLatest { id -> id?.let { container.routeRepository.get(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Interval sections done during this activity. */
    val intervals: StateFlow<List<ActivityIntervalEntity>> = container.intervalRepository.observeActivityIntervals(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The plan event this activity was tracked for, if any. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val plan: StateFlow<ActivityPlanInfo?> = container.planRepository.observeLogForActivity(activityId)
        .mapLatest { log -> log?.let { planInfo(it.eventId, it.occurrence) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun planInfo(eventId: Long, occurrence: Int): ActivityPlanInfo? {
        val event = container.planRepository.getEvent(eventId) ?: return null
        val details = container.planRepository.getPlan(event.planId) ?: return null
        val match = PlanRepository.occurrences(details, LocalDate.now()).firstOrNull { it.event.id == eventId && it.index == occurrence } ?: return null
        val locale = Locale.getDefault()
        return ActivityPlanInfo(
            planId = details.plan.id,
            planName = details.plan.name,
            week = event.week,
            weeks = details.plan.weeks,
            title = Plans.occurrenceTitle(match, locale),
            schedule = Plans.scheduleText(match.event.schedule, locale),
            plannedDate = match.date,
            interval = event.intervalProgramId?.let { container.intervalRepository.plan(it) },
            notes = event.notes,
        )
    }

    val weather: StateFlow<ActivityWeather?> = container.weatherRepository.observe(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Looks up the weather on Open-Meteo; returns an error message or null. */
    suspend fun lookUpWeather(): String? = container.weatherRepository.fetch(activityId)

    /** Gear used during this activity with each item's total distance. */
    val gear: StateFlow<List<GearUsage>> = container.gearRepository.observeForActivity(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saves the recorded track as a planned route and returns its id. */
    suspend fun saveAsRoute(name: String): Long? {
        val track = RouteRepository.fromTrack(container.activityRepository.getPoints(activityId).map { it.toRoutePoint() })
        if (track.line.size < 2) return null
        return container.routeRepository.save(null, name, listOf(track))
    }

    /** Activities this one may duplicate, each with the other activity (null while loading or once gone). */
    val duplicates: StateFlow<List<DuplicateLink>> = container.duplicates.observeFor(activityId)
        .mapLatest { pairs ->
            pairs.map { pair ->
                val otherId = if (pair.activityId == activityId) pair.otherActivityId else pair.activityId
                DuplicateLink(pair, container.activityRepository.get(otherId))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val healthConnectAvailable: Boolean = container.healthConnect.isAvailable

    val healthSync: StateFlow<HealthSyncEntity?> = container.healthConnect.observeStatus(activityId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Returns an error message, or null when the activity was written to Health Connect. */
    suspend fun syncToHealthConnect(): String? = container.healthConnect.export(activityId)

    suspend fun removeFromHealthConnect(): String? = container.healthConnect.remove(activityId)

    /** Stores a route the user agreed to share from Health Connect; returns the number of points. */
    suspend fun saveImportedRoute(route: ExerciseRoute): Int = container.healthConnect.saveImportedRoute(activityId, route)

    /** Every app's version of this imported workout in Health Connect. */
    suspend fun sourceAlternatives(): Result<List<HealthConnectManager.SessionAlternative>> =
        runCatching { container.healthConnect.alternatives(activityId) }

    /** Switches to other copies of the workout, from one app or combined; returns an error message or null. */
    suspend fun replaceSource(choice: MergeChoice): String? = container.healthConnect.replaceSource(activityId, choice)

    /** Reads this imported workout from Health Connect again; returns an error message or null. */
    suspend fun reimport(): String? = container.healthConnect.reimport(activityId)

    /** Records that the route was asked for, so the activity list can tell "not shared" from "not requested". */
    suspend fun markRouteRequested() = container.healthConnect.markRouteRequested(activityId)

    /**
     * Deletes what [choice] asks for (see [ActivityDeletion]). Health Connect goes first, so nothing is deleted
     * in Guru when that fails. Returns an error message, or null on success.
     */
    suspend fun delete(choice: DeleteChoice): String? {
        val hc = container.healthConnect
        val link = hc.getStatus(activityId).toHealthLink()
        val c = ActivityDeletion.effective(link, choice)
        val trigger = if (c.fromGuru) SyncTrigger.ACTIVITY_DELETED else SyncTrigger.MANUAL
        if (c.fromHealthConnect) {
            hc.remove(activityId, trigger)?.let { return "Could not delete from Health Connect: $it" }
        } else if (c.unlink) {
            hc.unlink(activityId, trigger)
        }
        if (c.fromGuru) container.activityRepository.delete(activityId)
        return null
    }

    suspend fun export(uri: Uri): Boolean = container.gpxExporter.exportActivity(activityId, uri)

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> DetailViewModel(app, handle) }
    }
}

/** A potential duplicate pair seen from one of its activities, with the other one. */
data class DuplicateLink(val pair: ActivityDuplicateEntity, val other: ActivityEntity?)

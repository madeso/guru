package com.madeso.guru.ui.duplicates

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.db.ActivityDuplicateEntity
import com.madeso.guru.data.db.ActivityEntity
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.ActivityMerge
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.LatLon
import com.madeso.guru.domain.MergeInfo
import com.madeso.guru.domain.MergePart
import com.madeso.guru.domain.MergeSide
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One activity of the pair with everything the compare screen shows about it. */
data class CompareSide(
    val activity: ActivityEntity,
    val points: List<LatLon>,
    val heartRateSamples: Int,
    /** "Guru", or the app it was imported from. */
    val source: String,
    val device: String?,
    val sync: HealthSyncEntity?,
    val weather: ActivityWeather?,
) {
    val info: MergeInfo
        get() = MergeInfo(
            points = points.size,
            heartRateSamples = heartRateSamples,
            avgHeartRate = activity.avgHeartRate,
            distanceMeters = activity.distanceMeters,
            steps = activity.steps,
            calories = activity.calories,
            ascentMeters = activity.ascentMeters,
            avgCadence = activity.avgCadence,
            hasWeather = weather != null,
        )
}

/**
 * Compares potential duplicates [firstId] (the activity that was in Guru) and [secondId] (the import), and
 * merges them as the user chooses. Nothing changes until the user dismisses the mark or merges.
 */
class DuplicateCompareViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val container = app.container
    val firstId: Long = checkNotNull(handle.get<Long>(ARG_FIRST))
    val secondId: Long = checkNotNull(handle.get<Long>(ARG_SECOND))

    val settings: StateFlow<AppSettings> = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val first: StateFlow<CompareSide?> = side(firstId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val second: StateFlow<CompareSide?> = side(secondId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The mark, or null once dismissed. */
    val pair: StateFlow<ActivityDuplicateEntity?> = container.duplicates.observeFor(firstId)
        .map { list -> list.firstOrNull { it.activityId == secondId || it.otherActivityId == secondId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _choice = MutableStateFlow(handle.get<String>(KEY_CHOICE)?.let(::decode))

    /** What to take from which activity while choosing a merge; null while only comparing. */
    val choice: StateFlow<Map<MergePart, MergeSide>?> = _choice.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private fun side(id: Long): Flow<CompareSide?> = combine(
        container.activityRepository.observe(id),
        container.activityRepository.observePoints(id),
        container.activityRepository.observeHeartRate(id),
        container.healthConnect.observeStatus(id),
        container.weatherRepository.observe(id),
    ) { activity, points, heartRate, sync, weather ->
        if (activity == null) return@combine null
        CompareSide(
            activity = activity,
            points = points.map { LatLon(it.latitude, it.longitude) },
            heartRateSamples = heartRate.size,
            source = if (sync?.direction == HealthSyncEntity.IMPORTED) sync.sourceApp ?: "Health Connect" else "Guru",
            device = sync?.sourceDevice,
            sync = sync,
            weather = weather,
        )
    }

    /** Starts choosing what to keep, with [ActivityMerge.defaultChoice] proposed. */
    fun startMerge(keep: MergeSide = MergeSide.FIRST) {
        val a = first.value ?: return
        val b = second.value ?: return
        setChoice(ActivityMerge.defaultChoice(a.info, b.info, keep))
    }

    fun choose(part: MergePart, side: MergeSide) {
        if (part == MergePart.BASE) {
            startMerge(side)
            return
        }
        setChoice(_choice.value.orEmpty() + (part to side))
    }

    fun cancelMerge() = setChoice(null)

    private fun setChoice(value: Map<MergePart, MergeSide>?) {
        _choice.value = value
        handle[KEY_CHOICE] = value?.let(::encode)
    }

    fun setColors(first: Int, second: Int) {
        viewModelScope.launch { container.settingsRepository.setCompareColors(first, second) }
    }

    /** "Not a duplicate": forgets the mark. */
    suspend fun dismiss() = container.duplicates.dismiss(firstId, secondId)

    /** Merges as chosen; returns the id of the kept activity, or the error. */
    suspend fun merge(): Result<Long> {
        val chosen = _choice.value ?: return Result.failure(IllegalStateException("Nothing chosen"))
        _busy.value = true
        try {
            val error = container.duplicates.merge(firstId, secondId, chosen)
            if (error != null) return Result.failure(IllegalStateException(error))
            return Result.success(if (chosen[MergePart.BASE] == MergeSide.SECOND) secondId else firstId)
        } finally {
            _busy.value = false
        }
    }

    companion object {
        const val ARG_FIRST = "first"
        const val ARG_SECOND = "second"
        private const val KEY_CHOICE = "choice"

        private fun encode(choice: Map<MergePart, MergeSide>): String =
            choice.entries.joinToString(",") { "${it.key.name}=${it.value.name}" }

        private fun decode(value: String): Map<MergePart, MergeSide> = value.split(',').mapNotNull { entry ->
            val parts = entry.split('=')
            if (parts.size != 2) return@mapNotNull null
            val part = MergePart.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
            val side = MergeSide.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
            part to side
        }.toMap()

        val Factory = guruViewModelFactory { app, handle -> DuplicateCompareViewModel(app, handle) }
    }
}

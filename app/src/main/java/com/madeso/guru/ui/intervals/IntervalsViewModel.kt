package com.madeso.guru.ui.intervals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.db.IntervalProgramEntity
import com.madeso.guru.data.db.IntervalSectionEntity
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Interval programs and section types, for the list and the types screen. */
class IntervalsViewModel(app: GuruApplication) : ViewModel() {
    private val repository = app.container.intervalRepository
    private val settingsRepository = app.container.settingsRepository

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val types: StateFlow<List<IntervalTypeEntity>> = repository.observeTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Programs with their sections resolved to names and colors; null until loaded. */
    val programs: StateFlow<List<Pair<IntervalPlan, String>>?> = combine(repository.observePrograms(), repository.observeTypes()) { programs, types ->
        val byId = types.associateBy { it.id }
        programs.map { IntervalRepository.toPlan(it, byId) to it.program.description }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { repository.seedDefaults() }
    }

    fun saveType(type: IntervalTypeEntity) {
        viewModelScope.launch { repository.saveType(type) }
    }

    fun deleteType(id: Long) {
        viewModelScope.launch { repository.deleteType(id) }
    }

    fun setVoice(value: Boolean) {
        viewModelScope.launch { settingsRepository.setIntervalVoice(value) }
    }

    fun setSound(value: Boolean) {
        viewModelScope.launch { settingsRepository.setIntervalSound(value) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ -> IntervalsViewModel(app) }
    }
}

/** A section as typed in the editor; texts are in the display units. */
data class SectionDraft(
    val key: Long,
    val typeId: Long?,
    val byDistance: Boolean = false,
    val goal: String = "",
    val minHeartRate: String = "",
    val maxHeartRate: String = "",
    val minPace: String = "",
    val maxPace: String = "",
    /** The pace target is entered as a speed: [minSpeed] and [maxSpeed] instead of the paces. */
    val paceAsSpeed: Boolean = false,
    val minSpeed: String = "",
    val maxSpeed: String = "",
) {
    /** Switches between pace and speed, converting what was entered. */
    fun withSpeed(asSpeed: Boolean, units: UnitSystem): SectionDraft {
        if (asSpeed == paceAsSpeed) return this
        return if (asSpeed) {
            copy(
                paceAsSpeed = true,
                minSpeed = Intervals.parsePace(maxPace, units)?.let { Intervals.speedInput(it, units) }.orEmpty(),
                maxSpeed = Intervals.parsePace(minPace, units)?.let { Intervals.speedInput(it, units) }.orEmpty(),
            )
        } else {
            copy(
                paceAsSpeed = false,
                minPace = Intervals.parseSpeed(maxSpeed, units)?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty(),
                maxPace = Intervals.parseSpeed(minSpeed, units)?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty(),
            )
        }
    }

    /** Seconds per km, fastest first. */
    fun paceRange(units: UnitSystem): Pair<Double?, Double?> = if (paceAsSpeed) {
        Intervals.parseSpeed(maxSpeed, units) to Intervals.parseSpeed(minSpeed, units)
    } else {
        Intervals.parsePace(minPace, units) to Intervals.parsePace(maxPace, units)
    }
}

data class EditorState(
    val loading: Boolean = true,
    val name: String = "",
    val description: String = "",
    val sections: List<SectionDraft> = emptyList(),
)

/** Creates or edits one interval program; nothing is stored until [save]. */
class IntervalEditorViewModel(app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.intervalRepository
    private val programId: Long = handle.get<Long>(ARG_ID)?.takeIf { it > 0 } ?: 0L
    val isNew: Boolean get() = programId == 0L

    /** A plan event's own interval: kept out of the interval list. Taken from the program when editing one. */
    var hidden: Boolean = handle.get<Boolean>(ARG_HIDDEN) ?: false
        private set
    private var nextKey = 0L

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val types: StateFlow<List<IntervalTypeEntity>> = repository.observeTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val mutableState = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.seedDefaults()
            val units = app.container.settingsRepository.current().units
            val program = if (isNew) null else repository.getProgram(programId)
            program?.let { hidden = it.program.hidden }
            mutableState.value = EditorState(
                loading = false,
                name = program?.program?.name ?: handle.get<String>(ARG_NAME).orEmpty(),
                description = program?.program?.description.orEmpty(),
                sections = program?.sections?.sortedBy { it.position }?.map { toDraft(it, units) }.orEmpty(),
            )
        }
    }

    private fun toDraft(section: IntervalSectionEntity, units: UnitSystem) = SectionDraft(
        key = nextKey++,
        typeId = section.typeId,
        byDistance = section.distanceMeters != null,
        goal = section.distanceMeters?.let { formatDistanceInput(it, units) } ?: section.durationMs?.let { com.madeso.guru.domain.Formatters.duration(it) }.orEmpty(),
        minHeartRate = section.minHeartRate?.toString().orEmpty(),
        maxHeartRate = section.maxHeartRate?.toString().orEmpty(),
        minPace = section.minPace?.let { paceInput(it, units) }.orEmpty(),
        maxPace = section.maxPace?.let { paceInput(it, units) }.orEmpty(),
        paceAsSpeed = section.paceAsSpeed,
        minSpeed = section.maxPace?.let { Intervals.speedInput(it, units) }.orEmpty(),
        maxSpeed = section.minPace?.let { Intervals.speedInput(it, units) }.orEmpty(),
    )

    fun setName(value: String) = mutableState.update { it.copy(name = value) }
    fun setDescription(value: String) = mutableState.update { it.copy(description = value) }

    /**
     * Adds a section at the end and returns its key. It copies the second to last section (or the only one), so
     * alternating sections such as run, walk, run, walk take one tap each.
     */
    fun addSection(defaultTypeId: Long?): Long {
        val key = nextKey++
        mutableState.update {
            val source = it.sections.getOrNull(it.sections.size - 2) ?: it.sections.lastOrNull()
            it.copy(sections = it.sections + (source?.copy(key = key) ?: SectionDraft(key, defaultTypeId)))
        }
        return key
    }

    fun updateSection(key: Long, change: (SectionDraft) -> SectionDraft) =
        mutableState.update { s -> s.copy(sections = s.sections.map { if (it.key == key) change(it) else it }) }

    fun removeSection(key: Long) = mutableState.update { s -> s.copy(sections = s.sections.filterNot { it.key == key }) }

    fun duplicateSection(key: Long) = mutableState.update { s ->
        val index = s.sections.indexOfFirst { it.key == key }
        if (index < 0) s else s.copy(sections = s.sections.toMutableList().apply { add(index + 1, s.sections[index].copy(key = nextKey++)) })
    }

    fun moveSection(key: Long, by: Int) = mutableState.update { s ->
        val index = s.sections.indexOfFirst { it.key == key }
        val target = index + by
        if (index < 0 || target !in s.sections.indices) s else s.copy(sections = s.sections.toMutableList().apply { add(target, removeAt(index)) })
    }

    /** The section as stored, or null when its goal isn't a valid time or distance. */
    fun toEntity(draft: SectionDraft, units: UnitSystem): IntervalSectionEntity? {
        val durationMs = if (draft.byDistance) null else Intervals.parseTime(draft.goal) ?: return null
        val distance = if (draft.byDistance) parseDistance(draft.goal, units) ?: return null else null
        return IntervalSectionEntity(
            position = 0,
            typeId = draft.typeId,
            durationMs = durationMs,
            distanceMeters = distance,
            minHeartRate = draft.minHeartRate.trim().toIntOrNull(),
            maxHeartRate = draft.maxHeartRate.trim().toIntOrNull(),
            minPace = draft.paceRange(units).first,
            maxPace = draft.paceRange(units).second,
            paceAsSpeed = draft.paceAsSpeed,
        )
    }

    /** Stores the interval; returns its id, or null when the name or a section isn't valid. */
    suspend fun save(): Long? {
        val s = mutableState.value
        val units = settings.value.units
        val sections = s.sections.map { toEntity(it, units) ?: return null }
        if (s.name.isBlank() || sections.isEmpty()) return null
        return repository.saveProgram(IntervalProgramEntity(programId, s.name.trim(), s.description.trim(), hidden), sections)
    }

    suspend fun delete() {
        if (!isNew) repository.deleteProgram(programId)
    }

    companion object {
        const val ARG_ID = "id"
        const val ARG_HIDDEN = "hidden"

        /** Name for a new interval. */
        const val ARG_NAME = "name"
        val Factory = guruViewModelFactory { app, handle -> IntervalEditorViewModel(app, handle) }

        /** Distances are typed in km (or miles), e.g. "0.4" or "1.5". */
        fun parseDistance(text: String, units: UnitSystem): Double? =
            text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.times(com.madeso.guru.domain.Formatters.metersPerUnit(units))

        fun formatDistanceInput(meters: Double, units: UnitSystem): String {
            val value = meters / com.madeso.guru.domain.Formatters.metersPerUnit(units)
            return if (value == Math.floor(value)) value.toLong().toString() else String.format(java.util.Locale.ROOT, "%.3f", value).trimEnd('0').trimEnd('.')
        }

        fun paceInput(secondsPerKm: Double, units: UnitSystem): String = Intervals.formatPace(secondsPerKm, units).substringBefore(' ')
    }
}

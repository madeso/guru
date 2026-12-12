package com.madeso.guru.ui.estimates

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.GuruApplication
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.BreakBasis
import com.madeso.guru.domain.BreakRepeat
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GearWear
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.PlannedBreak
import com.madeso.guru.domain.TimeEstimateProfile
import com.madeso.guru.domain.TimeEstimates
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.HoursMinutesField
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.MinutesSecondsField
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import com.madeso.guru.ui.icons.vector
import com.madeso.guru.ui.intervals.SpeedField
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "m:ss" for a [MinutesSecondsField]; blank for 0. */
private fun lengthInput(seconds: Int): String = if (seconds <= 0) "" else "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** "h:mm" for a [HoursMinutesField]. */
private fun hoursMinutesInput(seconds: Double): String {
    val minutes = (seconds / 60).toLong()
    return "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"
}

/** Seconds of an "h:mm" amount; null when blank or invalid. */
private fun parseHoursMinutes(text: String): Double? {
    val parts = text.trim().split(':')
    if (text.isBlank() || parts.size != 2) return null
    val h = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
    val m = parts[1].ifEmpty { "0" }.toLongOrNull()?.takeIf { it in 0..59 } ?: return null
    return (h * 60 + m) * 60.0
}

/**
 * A break being edited, identified by [key] while the list is reordered: its amount as typed ("h:mm" for time, a
 * distance in [UnitSystem] units) and length "m:ss".
 */
data class BreakDraft(val key: Long, val repeat: BreakRepeat, val basis: BreakBasis, val amount: String, val length: String) {
    val lengthValid: Boolean get() = (Intervals.parseTime(length) ?: 0L) >= 1000

    fun toBreak(units: UnitSystem): PlannedBreak? {
        val lengthSeconds = Intervals.parseTime(length)?.let { (it / 1000).toInt() }?.takeIf { it > 0 } ?: return null
        if (repeat == BreakRepeat.FIXED) return PlannedBreak(repeat, basis, 0.0, lengthSeconds)
        val value = when (basis) {
            BreakBasis.TIME -> parseHoursMinutes(amount)
            BreakBasis.DISTANCE -> runCatching { GearWear.parseDistance(amount, units) }.getOrNull()
        } ?: return null
        // A break every 0 would never end; at 0 is at the start.
        if (repeat == BreakRepeat.EVERY && value <= 0) return null
        return PlannedBreak(repeat, basis, value, lengthSeconds)
    }

    companion object {
        fun of(key: Long, b: PlannedBreak, units: UnitSystem) = BreakDraft(
            key,
            b.repeat,
            b.basis,
            when {
                b.repeat == BreakRepeat.FIXED -> ""
                b.basis == BreakBasis.TIME -> hoursMinutesInput(b.amount)
                else -> GearWear.formatDistanceInput(b.amount, units)
            },
            lengthInput(b.lengthSeconds),
        )
    }
}

data class ProfileEditorState(
    val loading: Boolean = true,
    val name: String = "",
    val icon: String? = null,
    val speed: String = "",
    val breaks: List<BreakDraft> = emptyList(),
)

/** The profile open in the editor and on its break screens; nothing is stored until [save]. */
class TimeEstimateEditorViewModel(app: GuruApplication, handle: SavedStateHandle) : ViewModel() {
    private val repository = app.container.timeEstimates
    private val profileId: Long = handle.get<Long>(ARG_ID)?.takeIf { it > 0 } ?: 0L
    val isNew: Boolean get() = profileId == 0L
    private var nextKey = 0L

    val settings: StateFlow<AppSettings> = app.container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val mutableState = MutableStateFlow(ProfileEditorState())
    val state: StateFlow<ProfileEditorState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            val units = app.container.settingsRepository.current().units
            val profile = (if (isNew) null else repository.get(profileId)) ?: TimeEstimateProfile(name = "", speedMetersPerSecond = 5.0 / 3.6)
            mutableState.value = ProfileEditorState(
                loading = false,
                name = profile.name,
                icon = profile.icon,
                speed = TimeEstimates.speedInput(profile.speedMetersPerSecond, units),
                breaks = profile.breaks.map { BreakDraft.of(nextKey++, it, units) },
            )
        }
    }

    fun setName(value: String) = mutableState.update { it.copy(name = value) }
    fun setIcon(value: String?) = mutableState.update { it.copy(icon = value) }
    fun setSpeed(value: String) = mutableState.update { it.copy(speed = value) }

    /** Adds a break at the end, a copy of the last one (or ten minutes every hour), and returns its key. */
    fun addBreak(): Long {
        val key = nextKey++
        mutableState.update {
            val added = it.breaks.lastOrNull()?.copy(key = key) ?: BreakDraft(key, BreakRepeat.EVERY, BreakBasis.TIME, "1:00", "10:00")
            it.copy(breaks = it.breaks + added)
        }
        return key
    }

    fun updateBreak(key: Long, change: (BreakDraft) -> BreakDraft) =
        mutableState.update { s -> s.copy(breaks = s.breaks.map { if (it.key == key) change(it) else it }) }

    fun removeBreak(key: Long) = mutableState.update { s -> s.copy(breaks = s.breaks.filterNot { it.key == key }) }

    fun duplicateBreak(key: Long): Long {
        val copy = nextKey++
        mutableState.update { s ->
            val index = s.breaks.indexOfFirst { it.key == key }
            if (index < 0) s else s.copy(breaks = s.breaks.toMutableList().apply { add(index + 1, s.breaks[index].copy(key = copy)) })
        }
        return copy
    }

    fun moveBreak(key: Long, by: Int) = mutableState.update { s ->
        val index = s.breaks.indexOfFirst { it.key == key }
        val target = index + by
        if (index < 0 || target !in s.breaks.indices) s else s.copy(breaks = s.breaks.toMutableList().apply { add(target, removeAt(index)) })
    }

    /** The profile as it would be saved, or null while the speed or a break isn't valid. */
    fun draft(state: ProfileEditorState, units: UnitSystem): TimeEstimateProfile? {
        val speed = TimeEstimates.parseSpeed(state.speed, units) ?: return null
        val breaks = state.breaks.map { it.toBreak(units) ?: return null }
        return TimeEstimateProfile(profileId, state.name.trim(), state.icon, speed, breaks)
    }

    /** Stores the profile; false when it isn't valid. */
    suspend fun save(): Boolean {
        val profile = draft(state.value, settings.value.units)?.takeIf { it.name.isNotEmpty() } ?: return false
        repository.save(profile)
        return true
    }

    suspend fun delete() {
        if (!isNew) repository.delete(profileId)
    }

    companion object {
        const val ARG_ID = "id"
        val Factory = guruViewModelFactory { app, handle -> TimeEstimateEditorViewModel(app, handle) }
    }
}

/** Short description of a break draft for the list: what it is, or what is missing. */
private fun BreakDraft.summary(units: UnitSystem): String? = toBreak(units)?.let { b ->
    TimeEstimates.describe(b, units).replaceFirstChar { it.uppercase() }
}

/**
 * Name, icon, speed and the breaks of a time estimate profile as a list; tapping a break opens it on its own screen
 * ([onOpenBreak]). Nothing is stored until Save.
 */
@Composable
fun TimeEstimateProfileScreen(
    onDone: () -> Unit,
    onOpenBreak: (key: Long) -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: TimeEstimateEditorViewModel = viewModel(factory = TimeEstimateEditorViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val units = settings.units
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    PickedDisplayIconEffect(iconPick) { viewModel.setIcon(it?.id) }
    val draft = viewModel.draft(state, units)
    val unit = Formatters.distanceUnitLabel(units)

    Scaffold(
        topBar = {
            BackTopBar(
                if (viewModel.isNew) "New profile" else "Edit profile",
                onDone,
                menu = if (viewModel.isNew) emptyList() else listOf(MenuAction("Delete profile", Icons.Filled.Delete, destructive = true) { confirmDelete = true }),
            ) {
                TextButton(
                    onClick = { scope.launch { if (viewModel.save()) onDone() } },
                    enabled = draft != null && state.name.isNotBlank(),
                ) { Text("Save") }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(state.name, viewModel::setName, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DisplayIconField(
                        icon = DisplayIcon.fromStored(state.icon),
                        placeholder = TimeEstimates.DEFAULT_ICON.vector,
                        onChoose = { iconPick.open(DisplayIcon.fromStored(state.icon), "Use the clock icon") },
                    )
                    SpeedField("Moving speed", state.speed, units, Modifier.fillMaxWidth(), viewModel::setSpeed)
                    Text("Breaks", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    if (state.breaks.isEmpty()) {
                        Text(
                            "No breaks: the estimate is the moving time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            itemsIndexed(state.breaks, key = { _, it -> it.key }) { _, item ->
                BreakRow(item, units) { onOpenBreak(item.key) }
                HorizontalDivider(Modifier.padding(start = 56.dp))
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { onOpenBreak(viewModel.addBreak()) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("Add break")
                    }
                    Text(
                        "Breaks only count when reached before the end, so 10 $unit with a break every 5 $unit has one. " +
                            "Fixed breaks are always added.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (draft != null) {
                        val sample = 10 * Formatters.metersPerUnit(units)
                        TimeEstimates.estimate(draft, sample)?.let { estimate ->
                            Text(
                                "10 $unit takes ${TimeEstimates.formatTotal(estimate.totalSeconds)} (${TimeEstimates.breakdown(estimate)})",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${state.name.ifBlank { "profile" }}?") },
            text = { Text("Routes no longer show an estimate for this profile.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        viewModel.delete()
                        onDone()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BreakRow(draft: BreakDraft, units: UnitSystem, onClick: () -> Unit) {
    val summary = draft.summary(units)
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = {
            if (summary == null) {
                Icon(Icons.Filled.Warning, contentDescription = "Incomplete", tint = MaterialTheme.colorScheme.error)
            } else {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        },
        headlineContent = { Text(summary ?: "Incomplete break") },
        supportingContent = {
            Text(
                when (draft.repeat) {
                    BreakRepeat.EVERY -> "Repeats, by ${draft.basis.label.lowercase()}"
                    BreakRepeat.AT -> "Once, by ${draft.basis.label.lowercase()}"
                    BreakRepeat.FIXED -> "Always added"
                },
            )
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
    )
}

/**
 * One break of the profile being edited, sharing the editor's [viewModel] (and its unsaved draft). Previous and Next
 * step through the breaks.
 */
@Composable
fun TimeEstimateBreakScreen(initialKey: Long, onBack: () -> Unit, viewModel: TimeEstimateEditorViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val units = settings.units
    var key by rememberSaveable { mutableStateOf(initialKey) }
    val index = state.breaks.indexOfFirst { it.key == key }
    // Removed (or never existed): back to the profile.
    LaunchedEffect(index, state.loading) { if (!state.loading && index < 0) onBack() }
    if (index < 0) return
    val draft = state.breaks[index]
    val count = state.breaks.size

    Scaffold(
        topBar = {
            BackTopBar(
                "Break ${index + 1} of $count",
                onBack,
                menu = listOf(
                    MenuAction("Move earlier", Icons.Filled.ArrowUpward, enabled = index > 0) { viewModel.moveBreak(key, -1) },
                    MenuAction("Move later", Icons.Filled.ArrowDownward, enabled = index < count - 1) { viewModel.moveBreak(key, 1) },
                    MenuAction("Duplicate", Icons.Filled.ContentCopy) { key = viewModel.duplicateBreak(key) },
                    MenuAction("Remove break", Icons.Filled.Delete, destructive = true) {
                        // Stay on a neighbour so stepping through can go on.
                        val next = state.breaks.getOrNull(index + 1) ?: state.breaks.getOrNull(index - 1)
                        viewModel.removeBreak(key)
                        if (next != null) key = next.key else onBack()
                    },
                ),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val previous = state.breaks.getOrNull(index - 1)
                    OutlinedButton(onClick = { previous?.let { key = it.key } }, enabled = previous != null, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                        Text("Previous", maxLines = 1)
                    }
                    val next = state.breaks.getOrNull(index + 1)
                    if (next != null) {
                        OutlinedButton(onClick = { key = next.key }, modifier = Modifier.weight(1f)) {
                            Text("Next", maxLines = 1)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    } else {
                        // At the end, a new break (a copy of this one) is one tap away.
                        OutlinedButton(onClick = { key = viewModel.addBreak() }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add break", maxLines = 1)
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                draft.summary(units) ?: "Incomplete break",
                style = MaterialTheme.typography.titleMedium,
                color = if (draft.toBreak(units) == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            BreakFields(draft, draft.toBreak(units) != null, units) { change -> viewModel.updateBreak(key, change) }
        }
    }
}

/** The fields of one break: every, at or fixed; by time or distance; how much; and how long it lasts. */
@Composable
private fun BreakFields(draft: BreakDraft, valid: Boolean, units: UnitSystem, onChange: ((BreakDraft) -> BreakDraft) -> Unit) {
    // Whatever is wrong when the length is fine is the amount.
    val amountError = when {
        valid || !draft.lengthValid -> null
        draft.repeat == BreakRepeat.EVERY -> "Enter an amount above 0"
        else -> "Enter an amount"
    }
    Text("When", style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        BreakRepeat.entries.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == draft.repeat,
                onClick = { onChange { it.copy(repeat = option) } },
                shape = SegmentedButtonDefaults.itemShape(i, BreakRepeat.entries.size),
                icon = {},
            ) { Text(option.label, maxLines = 1) }
        }
    }
    Text(
        when (draft.repeat) {
            BreakRepeat.EVERY -> "Repeats, such as every hour or every 5 ${Formatters.distanceUnitLabel(units)}, as long as it falls before the end."
            BreakRepeat.AT -> "Once, such as after 3 hours or at 10 ${Formatters.distanceUnitLabel(units)}, when the route is that long."
            BreakRepeat.FIXED -> "Once, however long the route is, such as lunch."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (draft.repeat != BreakRepeat.FIXED) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            BreakBasis.entries.forEachIndexed { i, option ->
                SegmentedButton(
                    selected = option == draft.basis,
                    // The amount means something else in the other basis, so start it over.
                    onClick = {
                        if (option != draft.basis) {
                            onChange { it.copy(basis = option, amount = if (option == BreakBasis.TIME) "1:00" else "") }
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(i, BreakBasis.entries.size),
                    icon = {},
                ) { Text(option.label) }
            }
        }
        val label = if (draft.repeat == BreakRepeat.EVERY) "Every" else "At"
        when (draft.basis) {
            BreakBasis.TIME -> {
                HoursMinutesField(label, draft.amount, { value -> onChange { it.copy(amount = value) } }, Modifier.fillMaxWidth(), error = amountError)
                Text(
                    "Moving time, not counting earlier breaks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BreakBasis.DISTANCE -> OutlinedTextField(
                value = draft.amount,
                onValueChange = { text -> onChange { it.copy(amount = text.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                label = { Text(label) },
                suffix = { Text(Formatters.distanceUnitLabel(units)) },
                isError = amountError != null,
                supportingText = amountError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
    HorizontalDivider()
    MinutesSecondsField(
        "Break length",
        draft.length,
        { value -> onChange { it.copy(length = value) } },
        Modifier.fillMaxWidth(),
        error = if (draft.lengthValid) null else "Enter how long the break is",
        lastField = true,
    )
}

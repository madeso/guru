package com.madeso.guru.ui.estimates

import com.madeso.guru.ui.icons.isScreenInFront
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.TimeEstimateRepository
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GearWear
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.TimeEstimateProfile
import com.madeso.guru.domain.TimeEstimates
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MinutesSecondsField
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import com.madeso.guru.ui.icons.vector
import com.madeso.guru.ui.intervals.SpeedField
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TimeEstimatesViewModel(private val repository: TimeEstimateRepository, settings: Flow<AppSettings>) : ViewModel() {
    /** Null until the first database load completes. */
    val profiles: StateFlow<List<TimeEstimateProfile>?> = repository.observeAll()
        .map<List<TimeEstimateProfile>, List<TimeEstimateProfile>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun save(profile: TimeEstimateProfile) {
        viewModelScope.launch { repository.save(profile) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun addExamples() {
        viewModelScope.launch { repository.addAll(TimeEstimates.EXAMPLES) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            TimeEstimatesViewModel(app.container.timeEstimates, app.container.settingsRepository.settings)
        }
    }
}

/** The icon of a profile, or the default clock. */
val TimeEstimateProfile.image get() = (DisplayIcon.fromStored(icon) ?: TimeEstimates.DEFAULT_ICON).vector

/** Lists, adds, edits and deletes time estimation profiles. */
@Composable
fun TimeEstimatesScreen(
    onBack: () -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: TimeEstimatesViewModel = viewModel(factory = TimeEstimatesViewModel.Factory),
) {
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // Null: no dialog; id 0: new profile. Saved, so the dialog is still open after choosing an icon.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = { BackTopBar("Time estimates", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = 0L },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add profile") },
            )
        },
    ) { padding ->
        val list = profiles
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Column(
                Modifier.padding(padding).fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "No profiles yet.\nA profile is a speed and the breaks you take, used to estimate how long routes take.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = viewModel::addExamples) { Text("Add walk, hike and ride examples") }
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.id }) { profile ->
                    ProfileRow(profile, settings.units, onClick = { editing = profile.id })
                }
            }
        }
    }
    val toEdit = when (val id = editing) {
        null -> null
        0L -> TimeEstimateProfile(name = "", speedMetersPerSecond = 5.0 / 3.6)
        else -> profiles?.firstOrNull { it.id == id }
    }
    // Kept out of a back gesture's preview of this screen, which it would take over (see isScreenInFront).
    if (toEdit != null && isScreenInFront()) {
        ProfileEditDialog(
            profile = toEdit,
            units = settings.units,
            iconPick = iconPick,
            onDismiss = { editing = null },
            onSave = {
                viewModel.save(it)
                editing = null
            },
            onDelete = {
                viewModel.delete(toEdit.id)
                editing = null
            },
        )
    }
}

@Composable
private fun ProfileRow(profile: TimeEstimateProfile, units: UnitSystem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(profile.image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    TimeEstimates.describe(profile, units),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "m:ss" for a [MinutesSecondsField]; blank for 0. */
private fun lengthInput(seconds: Int): String = if (seconds <= 0) "" else "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** Seconds of a "m:ss" break length; 0 when blank, null when invalid. */
private fun parseLength(text: String): Int? = if (text.isBlank()) 0 else Intervals.parseTime(text)?.let { (it / 1000).toInt() }

/** A whole number of at least 0; 0 when blank, null when invalid. */
private fun parseCount(text: String): Int? = if (text.isBlank()) 0 else text.toIntOrNull()?.takeIf { it >= 0 }

@Composable
private fun ProfileEditDialog(
    profile: TimeEstimateProfile,
    units: UnitSystem,
    iconPick: DisplayIconPick,
    onDismiss: () -> Unit,
    onSave: (TimeEstimateProfile) -> Unit,
    onDelete: () -> Unit,
) {
    val isNew = profile.id == 0L
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var icon by rememberSaveable { mutableStateOf(profile.icon) }
    PickedDisplayIconEffect(iconPick) { icon = it?.id }
    var speed by rememberSaveable { mutableStateOf(TimeEstimates.speedInput(profile.speedMetersPerSecond, units)) }
    var everyMinutes by rememberSaveable { mutableStateOf(profile.breakEveryMinutes?.takeIf { it > 0 }?.toString() ?: "") }
    var timeLength by rememberSaveable { mutableStateOf(lengthInput(profile.timeBreakSeconds)) }
    var everyDistance by rememberSaveable { mutableStateOf(GearWear.formatDistanceInput(profile.breakEveryMeters, units)) }
    var distanceLength by rememberSaveable { mutableStateOf(lengthInput(profile.distanceBreakSeconds)) }
    var fixedCount by rememberSaveable { mutableStateOf(profile.fixedBreaks.takeIf { it > 0 }?.toString() ?: "") }
    var fixedLength by rememberSaveable { mutableStateOf(lengthInput(profile.fixedBreakSeconds)) }
    var confirmDelete by remember { mutableStateOf(false) }

    val speedValue = TimeEstimates.parseSpeed(speed, units)
    val minutesValue = parseCount(everyMinutes)
    val timeLengthValue = parseLength(timeLength)
    val distanceValue = runCatching { GearWear.parseDistance(everyDistance, units) }
    val distanceLengthValue = parseLength(distanceLength)
    val fixedCountValue = parseCount(fixedCount)
    val fixedLengthValue = parseLength(fixedLength)
    val draft = if (
        speedValue != null && minutesValue != null && timeLengthValue != null && distanceValue.isSuccess &&
        distanceLengthValue != null && fixedCountValue != null && fixedLengthValue != null
    ) {
        profile.copy(
            name = name.trim(),
            icon = icon,
            speedMetersPerSecond = speedValue,
            breakEveryMinutes = minutesValue.takeIf { it > 0 },
            timeBreakSeconds = timeLengthValue,
            breakEveryMeters = distanceValue.getOrNull()?.takeIf { it > 0 },
            distanceBreakSeconds = distanceLengthValue,
            fixedBreaks = fixedCountValue,
            fixedBreakSeconds = fixedLengthValue,
        )
    } else {
        null
    }
    val unit = Formatters.distanceUnitLabel(units)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add profile" else "Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DisplayIconField(
                    icon = DisplayIcon.fromStored(icon),
                    placeholder = TimeEstimates.DEFAULT_ICON.vector,
                    onChoose = { iconPick.open(DisplayIcon.fromStored(icon), "Use the clock icon") },
                )
                SpeedField("Moving speed", speed, units, Modifier.fillMaxWidth()) { speed = it }

                HorizontalDivider()
                Text("Breaks by time", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    NumberField("Every", everyMinutes, "min", minutesValue == null, Modifier.weight(1f)) { everyMinutes = it }
                    MinutesSecondsField("Break length", timeLength, { timeLength = it }, Modifier.weight(1.4f))
                }
                Text("Breaks by distance", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    OutlinedTextField(
                        value = everyDistance,
                        onValueChange = { text -> everyDistance = text.filter { it.isDigit() || it == '.' || it == ',' } },
                        label = { Text("Every") },
                        suffix = { Text(unit) },
                        isError = distanceValue.isFailure,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                    MinutesSecondsField("Break length", distanceLength, { distanceLength = it }, Modifier.weight(1.4f))
                }
                Text("Fixed breaks", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    NumberField("Count", fixedCount, null, fixedCountValue == null, Modifier.weight(1f)) { fixedCount = it }
                    MinutesSecondsField("Break length", fixedLength, { fixedLength = it }, Modifier.weight(1.4f), lastField = true)
                }
                Text(
                    "Breaks by time count moving time. Breaks only fall before the end, so 10 $unit with a break every 5 $unit " +
                        "has one. Fixed breaks, such as lunch, are added however long the route is.",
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
                if (!isNew) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete profile", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { draft?.let(onSave) }, enabled = draft != null && name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${profile.name}?") },
            text = { Text("Routes no longer show an estimate for this profile.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, suffix: String?, error: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter(Char::isDigit).take(4)) },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        isError = error,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/** How long [distanceMeters] takes with each profile; [onManage] opens the profiles. */
@Composable
fun TimeEstimatesList(distanceMeters: Double, profiles: List<TimeEstimateProfile>, units: UnitSystem, onManage: () -> Unit) {
    if (profiles.isEmpty()) {
        Text(
            "Add a time estimation profile, a speed and the breaks you take, to see how long this route takes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onManage) { Text("Add profile") }
        return
    }
    for (profile in profiles) {
        val estimate = TimeEstimates.estimate(profile, distanceMeters) ?: continue
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(profile.image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    TimeEstimates.breakdown(estimate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(TimeEstimates.formatTotal(estimate.totalSeconds), style = MaterialTheme.typography.titleMedium)
        }
    }
    TextButton(onClick = onManage) { Text("Edit profiles") }
}

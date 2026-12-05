package com.madeso.guru.ui.presets

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.madeso.guru.ui.settings.EncouragementFrequency
import com.madeso.guru.domain.StartCountdowns
import com.madeso.guru.ui.track.CustomCountdownDialog
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import com.madeso.guru.ui.intervals.IntervalPicker
import com.madeso.guru.ui.track.GoalDialog
import com.madeso.guru.ui.track.GoalPicker
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.gear.GearPicker
import com.madeso.guru.ui.track.ActivityTypeField
import com.madeso.guru.ui.track.ActivityTypePick
import com.madeso.guru.ui.track.PickedActivityTypeEffect
import com.madeso.guru.ui.track.RoutePicker
import kotlinx.coroutines.launch

@Composable
fun PresetEditorScreen(
    onDone: () -> Unit,
    typePick: ActivityTypePick = ActivityTypePick.None,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    onOpenIntervals: () -> Unit = {},
    viewModel: PresetEditorViewModel = viewModel(factory = PresetEditorViewModel.Factory),
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    PickedActivityTypeEffect(typePick) { type -> viewModel.update { it.copy(type = type) } }
    PickedDisplayIconEffect(iconPick) { icon -> viewModel.update { it.copy(icon = icon?.id) } }
    val intervals by viewModel.intervals.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val routes by viewModel.routes.collectAsStateWithLifecycle()
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var saving by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            BackTopBar(if (viewModel.isNew) "New preset" else "Edit preset", onDone) {
                TextButton(
                    onClick = {
                        saving = true
                        scope.launch {
                            viewModel.save()
                            Toast.makeText(context, "Saved ${draft.name.trim()}", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                    },
                    enabled = loaded && !saving && draft.name.isNotBlank(),
                ) { Text("Save") }
            }
        },
    ) { padding ->
        if (!loaded) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = draft.name,
                onValueChange = { name -> viewModel.update { it.copy(name = name) } },
                label = { Text("Name") },
                placeholder = { Text("e.g. Morning run") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Icon", style = MaterialTheme.typography.titleMedium)
            DisplayIconField(
                icon = DisplayIcon.fromStored(draft.icon),
                placeholder = draft.type.icon,
                onChoose = { iconPick.open(DisplayIcon.fromStored(draft.icon), "Use the activity type's icon") },
            )
            ActivityTypeField(selected = draft.type, onClick = { typePick.open(draft.type) })
            RoutePicker(
                routes,
                routes.firstOrNull { it.id == draft.routeId },
                settings.units,
                onSelect = { route -> viewModel.update { it.copy(routeId = route?.id) } },
            )
            IntervalPicker(
                intervals,
                intervals.firstOrNull { it.id == draft.intervalId },
                onSelect = { id -> viewModel.update { it.copy(intervalId = id) } },
                onManage = onOpenIntervals,
            )
            var goalDialog by rememberSaveable { mutableStateOf(false) }
            GoalPicker(
                draft.goal,
                settings.units,
                enabled = draft.intervalId == null,
                onEdit = { goalDialog = true },
                onClear = { viewModel.update { it.copy(goal = null) } },
            )
            if (goalDialog) {
                GoalDialog(
                    initial = draft.goal,
                    remember = false,
                    defaultSpeed = draft.type.showsSpeed,
                    units = settings.units,
                    onDismiss = { goalDialog = false },
                    onConfirm = { goal, _ ->
                        viewModel.update { it.copy(goal = goal) }
                        goalDialog = false
                    },
                    showRemember = false,
                )
            }
            GearPicker(gear, draft.gearIds, settings.units, onSelect = { ids -> viewModel.update { it.copy(gearIds = ids) } })
            PresetCountdown(draft.countdownSeconds, settings.startCountdownSeconds) { seconds ->
                viewModel.update { it.copy(countdownSeconds = seconds) }
            }
            PresetEncouragement(
                draft = draft,
                current = settings,
                onSelect = { on ->
                    viewModel.update {
                        // Turning it on starts from the current frequency, which can then be changed.
                        if (on == true) {
                            it.copy(
                                encouragement = true,
                                encouragementDistanceMeters = it.encouragementDistanceMeters ?: settings.encouragementDistanceMeters,
                                encouragementMinutes = it.encouragementMinutes ?: settings.encouragementMinutes,
                            )
                        } else {
                            it.copy(encouragement = on)
                        }
                    }
                },
                onDistance = { meters -> viewModel.update { it.copy(encouragementDistanceMeters = meters) } },
                onMinutes = { minutes -> viewModel.update { it.copy(encouragementMinutes = minutes) } },
            )
        }
    }
}

/** The countdown the preset switches to, or (null) the one currently set. */
@Composable
private fun PresetCountdown(selected: Int?, current: Int, onSelect: (Int?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Countdown", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("Keep current (${StartCountdowns.label(current).lowercase()})") },
            )
            for (seconds in StartCountdowns.choices(selected)) {
                FilterChip(
                    selected = seconds == selected,
                    onClick = { onSelect(seconds) },
                    label = { Text(StartCountdowns.label(seconds)) },
                )
            }
            var custom by rememberSaveable { mutableStateOf(false) }
            FilterChip(selected = false, onClick = { custom = true }, label = { Text("Custom…") })
            if (custom) {
                CustomCountdownDialog(selected, onDismiss = { custom = false }, onConfirm = {
                    onSelect(it)
                    custom = false
                })
            }
        }
    }
}
/**
 * Whether the preset turns encouragement on (and how often) or off, or (null) keeps the current setting. What
 * is said and the sound stay in Settings.
 */
@Composable
private fun PresetEncouragement(
    draft: PresetDraft,
    current: AppSettings,
    onSelect: (Boolean?) -> Unit,
    onDistance: (Int) -> Unit,
    onMinutes: (Int) -> Unit,
) {
    val selected = draft.encouragement
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Encouragement", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selected == null,
                onClick = { onSelect(null) },
                label = { Text("Keep current (${if (current.encouragementEnabled) "on" else "off"})") },
            )
            FilterChip(selected = selected == true, onClick = { onSelect(true) }, label = { Text("On") })
            FilterChip(selected = selected == false, onClick = { onSelect(false) }, label = { Text("Off") })
        }
        if (selected == true) {
            EncouragementFrequency(
                distanceMeters = draft.encouragementDistanceMeters ?: current.encouragementDistanceMeters,
                minutes = draft.encouragementMinutes ?: current.encouragementMinutes,
                units = current.units,
                onDistance = onDistance,
                onMinutes = onMinutes,
            )
        }
    }
}

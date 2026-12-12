package com.madeso.guru.ui.gear

import com.madeso.guru.ui.icons.PickerDialogHost
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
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
import com.madeso.guru.data.GearRepository
import com.madeso.guru.data.db.GearEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GearKind
import com.madeso.guru.domain.GearWear
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.guruViewModelFactory
import com.madeso.guru.ui.icons.DisplayIconField
import com.madeso.guru.ui.icons.DisplayIconPick
import com.madeso.guru.ui.icons.PickedDisplayIconEffect
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GearViewModel(private val repository: GearRepository, settings: Flow<AppSettings>) : ViewModel() {
    /** Null until the first database load completes. */
    val gear: StateFlow<List<GearUsage>?> = repository.observeUsage()
        .map<List<GearUsage>, List<GearUsage>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> =
        settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun save(gear: GearEntity) {
        viewModelScope.launch { repository.save(gear) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    companion object {
        val Factory = guruViewModelFactory { app, _ ->
            GearViewModel(app.container.gearRepository, app.container.settingsRepository.settings)
        }
    }
}

@Composable
fun GearScreen(
    onBack: () -> Unit,
    iconPick: DisplayIconPick = DisplayIconPick.None,
    viewModel: GearViewModel = viewModel(factory = GearViewModel.Factory),
) {
    val gear by viewModel.gear.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    // Null: no dialog; id 0: new gear. Saved, so the dialog is still open after choosing an icon.
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    Scaffold(
        topBar = { BackTopBar("Gear", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { editing = 0L },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add gear") },
            )
        },
    ) { padding ->
        val list = gear
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No gear yet.\nAdd shoes, bikes or other equipment to see how far they have been used.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(list, key = { it.gear.id }) { item ->
                    GearRow(item, settings.units, onClick = { editing = item.gear.id })
                }
            }
        }
    }
    val gearToEdit = when (val id = editing) {
        null -> null
        0L -> GearEntity(name = "", kind = GearKind.SHOES.name, createdAt = 0)
        else -> gear?.firstOrNull { it.gear.id == id }?.gear
    }
    // Hidden from a back gesture's preview, keeping its drafts (see PickerDialogHost).
    PickerDialogHost(editing) {
        if (gearToEdit != null) {
            GearEditDialog(
                gear = gearToEdit,
                units = settings.units,
                iconPick = iconPick,
                onDismiss = { editing = null },
                onSave = {
                    viewModel.save(if (it.id == 0L) it.copy(createdAt = System.currentTimeMillis()) else it)
                    editing = null
                },
                onDelete = {
                    viewModel.delete(gearToEdit.id)
                    editing = null
                },
            )
        }
    }
}

@Composable
private fun GearRow(item: GearUsage, units: UnitSystem, onClick: () -> Unit) {
    val gear = item.gear
    val wornOut = GearWear.isWornOut(item.totalDistanceMeters, gear.retireAtMeters)
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = if (gear.retired) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(gear.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildList {
                            add(item.kind.label)
                            add(if (item.activityCount == 1) "1 activity" else "${item.activityCount} activities")
                            if (gear.retired) add("Retired")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(Formatters.distance(item.totalDistanceMeters, units), style = MaterialTheme.typography.titleMedium)
            }
            val fraction = GearWear.fraction(item.totalDistanceMeters, gear.retireAtMeters)
            if (fraction != null && !gear.retired) {
                LinearProgressIndicator(
                    progress = { fraction.toFloat().coerceAtMost(1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (wornOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (wornOut) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(4.dp))
                    }
                    Text(
                        (if (wornOut) "Time to replace • " else "") +
                            "Replace at ${Formatters.distance(gear.retireAtMeters ?: 0.0, units)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (wornOut) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun GearEditDialog(
    gear: GearEntity,
    units: UnitSystem,
    iconPick: DisplayIconPick,
    onDismiss: () -> Unit,
    onSave: (GearEntity) -> Unit,
    onDelete: () -> Unit,
) {
    val isNew = gear.id == 0L
    var name by rememberSaveable { mutableStateOf(gear.name) }
    var kind by rememberSaveable { mutableStateOf(GearKind.fromName(gear.kind)) }
    var icon by rememberSaveable { mutableStateOf(gear.icon) }
    PickedDisplayIconEffect(iconPick) { icon = it?.id }
    var startDistance by rememberSaveable {
        mutableStateOf(if (isNew) "" else GearWear.formatDistanceInput(gear.startDistanceMeters, units))
    }
    var retireAt by rememberSaveable { mutableStateOf(GearWear.formatDistanceInput(gear.retireAtMeters, units)) }
    var retired by rememberSaveable { mutableStateOf(gear.retired) }
    var confirmDelete by remember { mutableStateOf(false) }

    val startMeters = runCatching { GearWear.parseDistance(startDistance, units) ?: 0.0 }.getOrNull()
    val retireMeters = runCatching { GearWear.parseDistance(retireAt, units) }
    val unit = Formatters.distanceUnitLabel(units)
    val valid = name.isNotBlank() && startMeters != null && retireMeters.isSuccess

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add gear" else "Edit gear") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    GearKind.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = option == kind,
                            onClick = { kind = option },
                            shape = SegmentedButtonDefaults.itemShape(index, GearKind.entries.size),
                        ) { Text(option.label) }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.titleSmall)
                DisplayIconField(
                    icon = DisplayIcon.fromStored(icon),
                    placeholder = kind.icon,
                    onChoose = { iconPick.open(DisplayIcon.fromStored(icon), "Use the kind's icon") },
                )
                OutlinedTextField(
                    value = startDistance,
                    onValueChange = { startDistance = it },
                    label = { Text("Used before adding") },
                    suffix = { Text(unit) },
                    isError = startMeters == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = retireAt,
                    onValueChange = { retireAt = it },
                    label = { Text("Replace at (optional)") },
                    suffix = { Text(unit) },
                    isError = retireMeters.isFailure,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!isNew) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Retired")
                            Text(
                                "Hidden when starting an activity",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = retired, onCheckedChange = { retired = it })
                    }
                    TextButton(onClick = { confirmDelete = true }) {
                        Text("Delete gear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        gear.copy(
                            name = name.trim(),
                            kind = kind.name,
                            icon = icon,
                            startDistanceMeters = startMeters ?: 0.0,
                            retireAtMeters = retireMeters.getOrNull(),
                            retired = retired,
                        ),
                    )
                },
                enabled = valid,
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${gear.name}?") },
            text = {
                Text("The gear is removed from all activities. To keep its history, mark it as retired instead.")
            },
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

package com.madeso.guru.ui.presets

import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.Encouragement
import com.madeso.guru.domain.StartCountdowns
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.icons.vector
import com.madeso.guru.ui.intervals.IntervalBar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresetsScreen(
    onBack: () -> Unit,
    onNew: () -> Unit,
    onEdit: (Long) -> Unit,
    /** Called after the preset was handed to the Track screen. */
    onUsed: () -> Unit,
    onOpenPlan: (Long) -> Unit = {},
    viewModel: PresetsViewModel = viewModel(factory = PresetsViewModel.Factory),
) {
    val presets by viewModel.presets.collectAsStateWithLifecycle()
    val tracking by viewModel.tracking.collectAsStateWithLifecycle()
    val planPresets by viewModel.planPresets.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    var selectedPlan by remember { mutableStateOf<PlanPreset?>(null) }
    var selected by remember { mutableStateOf<PresetItem?>(null) }
    var deleting by remember { mutableStateOf<PresetItem?>(null) }

    Scaffold(
        topBar = { BackTopBar("Start presets", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("New preset") },
            )
        },
    ) { padding ->
        val list = presets
        when {
            list == null -> Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            list.isEmpty() && planPresets.isEmpty() -> Box(Modifier.padding(padding).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "No presets yet.\nA preset remembers an activity type, a route to follow and gear, " +
                        "so starting a regular workout is one tap. Create one here or with " +
                        "Save as preset on the Track screen.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (planPresets.isNotEmpty()) {
                    item(key = "plans-header") { SectionHeader("Today from your plans") }
                    items(planPresets, key = { "plan-${it.ref.eventId}-${it.ref.occurrence}" }) { item ->
                        PlanPresetCard(item, onClick = { selectedPlan = item })
                    }
                    if (list.isNotEmpty()) item(key = "presets-header") { SectionHeader("Presets") }
                }
                items(list, key = { it.preset.id }) { item ->
                    PresetCard(item, units, onClick = { selected = item })
                }
            }
        }
    }

    selected?.let { item ->
        ModalBottomSheet(onDismissRequest = { selected = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(
                    item.preset.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                SheetAction(
                    Icons.Filled.PlayArrow,
                    "Use",
                    supporting = if (tracking) "Finish the current activity first" else "Fill in the Track screen",
                    enabled = !tracking,
                ) {
                    selected = null
                    viewModel.use(item.preset.id)
                    onUsed()
                }
                SheetAction(Icons.Filled.Edit, "Edit") {
                    selected = null
                    onEdit(item.preset.id)
                }
                SheetAction(Icons.Filled.Delete, "Delete", destructive = true) {
                    selected = null
                    deleting = item
                }
            }
        }
    }

    selectedPlan?.let { item ->
        ModalBottomSheet(onDismissRequest = { selectedPlan = null }) {
            Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                SheetAction(
                    Icons.Filled.PlayArrow,
                    "Use",
                    supporting = if (tracking) "Finish the current activity first" else "Fill in the Track screen and link the activity to the plan",
                    enabled = !tracking,
                ) {
                    selectedPlan = null
                    viewModel.usePlanEvent(item.ref)
                    onUsed()
                }
                SheetAction(Icons.AutoMirrored.Filled.EventNote, "Open ${item.planName}") {
                    selectedPlan = null
                    onOpenPlan(item.planId)
                }
            }
        }
    }

    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${item.preset.name}?") },
            text = { Text("The preset is removed. Activities, routes and gear are not affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.delete(item.preset.id)
                        deleting = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SheetAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    supporting: String? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        destructive -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface
    }
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            headlineColor = color,
            leadingIconColor = color,
        ),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp),
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun PlanPresetCard(item: PlanPreset, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(item.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium)
                item.interval?.let { IntervalBar(it.sections.map { s -> s.color to s.goal }, Modifier.padding(vertical = 4.dp)) }
                Text(
                    "${item.planName} · Week ${item.week}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PresetCard(item: PresetItem, units: UnitSystem, onClick: () -> Unit) {
    val preset = item.preset
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(item.icon?.vector ?: preset.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f)) {
                Text(preset.name, style = MaterialTheme.typography.titleMedium)
                val details = buildList {
                    add(preset.type.label)
                    when {
                        item.routeName != null -> add(item.routeName)
                        item.routeMissing -> add("route deleted")
                    }
                    when {
                        item.interval != null -> add(item.interval.name)
                        item.intervalMissing -> add("interval deleted")
                    }
                    item.goal?.let { add("Goal: ${ActivityGoals.describe(it, units)}") }
                    addAll(item.gearNames)
                    if (item.unavailableGear > 0) add("${item.unavailableGear} gear unavailable")
                    preset.countdownSeconds?.let { add(if (it == 0) "no countdown" else StartCountdowns.label(it) + " countdown") }
                    when (preset.encouragement) {
                        true -> add(
                            if (preset.encouragementDistanceMeters == null && preset.encouragementMinutes == null) {
                                "encouragement on"
                            } else {
                                "encourage " + Encouragement.describe(preset.encouragementDistanceMeters ?: 0, preset.encouragementMinutes ?: 0, units)
                            },
                        )
                        false -> add("no encouragement")
                        null -> {}
                    }
                }
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                item.interval?.let { IntervalBar(it.sections.map { s -> s.color to s.goal }, Modifier.padding(top = 4.dp)) }
            }
        }
    }
}

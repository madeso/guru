package com.madeso.guru.ui.intervals

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import kotlinx.coroutines.launch

/** Name, description and the sections of an interval; each section has a type, a time or distance and optional targets. */
@Composable
fun IntervalEditorScreen(onDone: () -> Unit, onSaved: (Long) -> Unit = { onDone() }, viewModel: IntervalEditorViewModel = viewModel(factory = IntervalEditorViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val types by viewModel.types.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val units = settings.units
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val byId = types.associateBy { it.id }
    val drafts = state.sections.map { draft -> draft to viewModel.toEntity(draft, units) }

    Scaffold(
        topBar = {
            BackTopBar(
                when {
                    viewModel.hidden -> "Event interval"
                    viewModel.isNew -> "New interval"
                    else -> "Edit interval"
                },
                onDone,
                menu = if (viewModel.isNew) emptyList() else listOf(MenuAction("Delete interval", Icons.Filled.Delete, destructive = true) { confirmDelete = true }),
            ) {
                TextButton(
                    onClick = {
                        scope.launch {
                            val id = viewModel.save()
                            if (id != null) onSaved(id) else Toast.makeText(context, "Give it a name and valid sections", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = state.name.isNotBlank() && drafts.isNotEmpty() && drafts.all { it.second != null },
                ) { Text("Save") }
            }
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(state.name, viewModel::setName, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            item {
                // The bar as it will look under the interval's name.
                val valid = drafts.mapNotNull { (draft, entity) -> entity?.let { (byId[draft.typeId]?.color ?: IntervalRepository.UNKNOWN_COLOR) to IntervalRepository.goal(it) } }
                if (valid.isNotEmpty()) IntervalBar(valid, height = 10.dp)
            }
            item {
                OutlinedTextField(state.description, viewModel::setDescription, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            }
            itemsIndexed(state.sections, key = { _, it -> it.key }) { index, draft ->
                SectionCard(
                    index = index,
                    count = state.sections.size,
                    draft = draft,
                    types = types,
                    units = units,
                    valid = drafts[index].second != null,
                    onChange = { change -> viewModel.updateSection(draft.key, change) },
                    onMove = { by -> viewModel.moveSection(draft.key, by) },
                    onDuplicate = { viewModel.duplicateSection(draft.key) },
                    onRemove = { viewModel.removeSection(draft.key) },
                )
            }
            item {
                OutlinedButton(onClick = { viewModel.addSection(state.sections.lastOrNull()?.typeId ?: types.firstOrNull()?.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Add section")
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete interval?") },
            text = { Text("Activities tracked with it keep their interval results.") },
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
private fun SectionCard(
    index: Int,
    count: Int,
    draft: SectionDraft,
    types: List<IntervalTypeEntity>,
    units: UnitSystem,
    valid: Boolean,
    onChange: ((SectionDraft) -> SectionDraft) -> Unit,
    onMove: (Int) -> Unit,
    onDuplicate: () -> Unit,
    onRemove: () -> Unit,
) {
    var typeMenu by remember { mutableStateOf(false) }
    val type = types.firstOrNull { it.id == draft.typeId }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${index + 1}.", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.size(8.dp))
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { typeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.size(14.dp).background(Color(type?.color ?: IntervalRepository.UNKNOWN_COLOR), CircleShape))
                        Spacer(Modifier.size(8.dp))
                        Text(type?.name ?: "Section", modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        for (option in types) {
                            DropdownMenuItem(
                                text = { Text(option.name) },
                                leadingIcon = { Box(Modifier.size(14.dp).background(Color(option.color), CircleShape)) },
                                onClick = {
                                    onChange { it.copy(typeId = option.id) }
                                    typeMenu = false
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = { onMove(-1) }, enabled = index > 0) { Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up") }
                IconButton(onClick = { onMove(1) }, enabled = index < count - 1) { Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    listOf(false to "Time", true to "Distance").forEachIndexed { i, (byDistance, label) ->
                        SegmentedButton(
                            selected = draft.byDistance == byDistance,
                            onClick = { onChange { it.copy(byDistance = byDistance, goal = "") } },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                OutlinedTextField(
                    draft.goal,
                    { value -> onChange { it.copy(goal = value) } },
                    label = { Text(if (draft.byDistance) Formatters.distanceUnitLabel(units) else "m:ss") },
                    isError = draft.goal.isNotBlank() && !valid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = if (draft.byDistance) KeyboardType.Decimal else KeyboardType.Text),
                    modifier = Modifier.weight(1f),
                )
            }
            Text("Targets (optional)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Min HR", draft.minHeartRate, Modifier.weight(1f)) { v -> onChange { it.copy(minHeartRate = v) } }
                NumberField("Max HR", draft.maxHeartRate, Modifier.weight(1f)) { v -> onChange { it.copy(maxHeartRate = v) } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaceField("Fastest pace", draft.minPace, Modifier.weight(1f)) { v -> onChange { it.copy(minPace = v) } }
                PaceField("Slowest pace", draft.maxPace, Modifier.weight(1f)) { v -> onChange { it.copy(maxPace = v) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDuplicate) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Duplicate")
                }
                TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        suffix = { Text("bpm") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun PaceField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, placeholder = { Text("m:ss") }, singleLine = true, modifier = modifier)
}

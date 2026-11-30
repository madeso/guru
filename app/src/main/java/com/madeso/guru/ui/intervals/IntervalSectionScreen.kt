package com.madeso.guru.ui.intervals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.SectionGoal
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.MinutesSecondsField

/**
 * One section of the interval being edited, sharing the editor's [viewModel] (and its unsaved draft). Previous and
 * Next step through the sections; the bar shows where this one is.
 */
@Composable
fun IntervalSectionScreen(initialKey: Long, onBack: () -> Unit, viewModel: IntervalEditorViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val types by viewModel.types.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val units = settings.units
    var key by rememberSaveable { mutableStateOf(initialKey) }
    val index = state.sections.indexOfFirst { it.key == key }
    // Removed (or never existed): back to the list.
    LaunchedEffect(index, state.loading) { if (!state.loading && index < 0) onBack() }
    if (index < 0) return
    val draft = state.sections[index]
    val count = state.sections.size
    val byId = types.associateBy { it.id }
    val drafts = state.sections.map { it to viewModel.toEntity(it, units) }
    val type = byId[draft.typeId]

    Scaffold(
        topBar = {
            BackTopBar(
                "Section ${index + 1} of $count",
                onBack,
                menu = listOf(
                    MenuAction("Move earlier", Icons.Filled.ArrowUpward, enabled = index > 0) { viewModel.moveSection(key, -1) },
                    MenuAction("Move later", Icons.Filled.ArrowDownward, enabled = index < count - 1) { viewModel.moveSection(key, 1) },
                    MenuAction("Duplicate", Icons.Filled.ContentCopy) { viewModel.duplicateSection(key) },
                    MenuAction("Remove section", Icons.Filled.Delete, destructive = true) {
                        // Stay on a neighbour so stepping through can go on.
                        val next = state.sections.getOrNull(index + 1) ?: state.sections.getOrNull(index - 1)
                        viewModel.removeSection(key)
                        if (next != null) key = next.key else onBack()
                    },
                ),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val previous = state.sections.getOrNull(index - 1)
                    OutlinedButton(onClick = { previous?.let { key = it.key } }, enabled = previous != null, modifier = Modifier.weight(1f)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                        Text(previous?.let { byId[it.typeId]?.name ?: "Section" } ?: "Previous", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val next = state.sections.getOrNull(index + 1)
                    if (next != null) {
                        OutlinedButton(onClick = { key = next.key }, modifier = Modifier.weight(1f)) {
                            Text(byId[next.typeId]?.name ?: "Section", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                        }
                    } else {
                        // At the end, Next adds a section (a copy of the second to last) and goes to it.
                        OutlinedButton(onClick = { key = viewModel.addSection(types.firstOrNull()?.id) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Add section", maxLines = 1)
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
            IntervalPositionBar(sectionBar(drafts, byId), index)
            SectionFields(draft, types, type, units, valid = drafts[index].second != null) { change -> viewModel.updateSection(key, change) }
        }
    }
}

/** The interval's colored bar with an arrow under section [current]. */
@Composable
fun IntervalPositionBar(sections: List<Pair<Int, SectionGoal>>, current: Int, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val weights = Intervals.barWeights(sections.map { it.second })
    val before = weights.take(current).sum()
    val center = (before + (weights.getOrNull(current) ?: 0f) / 2).coerceIn(0f, 1f)
    Column(modifier.fillMaxWidth()) {
        IntervalBar(sections, height = height)
        BoxWithConstraints(Modifier.fillMaxWidth().height(ARROW)) {
            Icon(
                Icons.Filled.ArrowDropUp,
                contentDescription = "Section ${current + 1} of ${sections.size}",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(ARROW).offset(x = (maxWidth * center - ARROW / 2).coerceIn(0.dp, maxWidth - ARROW)),
            )
        }
    }
}

private val ARROW = 28.dp

/** Type, time or distance, and optional heart rate and pace targets of a section. */
@Composable
private fun SectionFields(
    draft: SectionDraft,
    types: List<IntervalTypeEntity>,
    type: IntervalTypeEntity?,
    units: UnitSystem,
    valid: Boolean,
    onChange: ((SectionDraft) -> SectionDraft) -> Unit,
) {
    var typeMenu by remember { mutableStateOf(false) }
    Text("Type", style = MaterialTheme.typography.titleSmall)
    Box {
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
    Text("Length", style = MaterialTheme.typography.titleSmall)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to "Time", true to "Distance").forEachIndexed { i, (byDistance, label) ->
            SegmentedButton(
                selected = draft.byDistance == byDistance,
                onClick = { if (draft.byDistance != byDistance) onChange { it.copy(byDistance = byDistance, goal = "") } },
                shape = SegmentedButtonDefaults.itemShape(i, 2),
            ) { Text(label) }
        }
    }
    if (draft.byDistance) {
        OutlinedTextField(
            draft.goal,
            { value -> onChange { it.copy(goal = value) } },
            label = { Text("Distance (${Formatters.distanceUnitLabel(units)})") },
            isError = draft.goal.isNotBlank() && !valid,
            supportingText = if (draft.goal.isNotBlank() && !valid) {
                { Text("Enter a distance such as 0.4") }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        MinutesSecondsField(
            "Time",
            draft.goal,
            { value -> onChange { it.copy(goal = value) } },
            modifier = Modifier.fillMaxWidth(),
            error = if (draft.goal.isNotBlank() && !valid) "Enter a time longer than 0:00" else null,
        )
    }
    Text("Targets (optional)", style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField("Min HR", draft.minHeartRate, Modifier.weight(1f)) { v -> onChange { it.copy(minHeartRate = v) } }
        NumberField("Max HR", draft.maxHeartRate, Modifier.weight(1f)) { v -> onChange { it.copy(maxHeartRate = v) } }
    }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        listOf(false to "Pace (time/${Formatters.distanceUnitLabel(units)})", true to "Speed (${Formatters.speedUnitLabel(units)})")
            .forEachIndexed { i, (asSpeed, label) ->
                SegmentedButton(
                    selected = draft.paceAsSpeed == asSpeed,
                    onClick = { onChange { it.withSpeed(asSpeed, units) } },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label) }
            }
    }
    if (draft.paceAsSpeed) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeedField("Min speed", draft.minSpeed, units, Modifier.weight(1f)) { v -> onChange { it.copy(minSpeed = v) } }
            SpeedField("Max speed", draft.maxSpeed, units, Modifier.weight(1f)) { v -> onChange { it.copy(maxSpeed = v) } }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val perUnit = "/${Formatters.distanceUnitLabel(units)}"
            MinutesSecondsField("Slowest pace $perUnit", draft.maxPace, { v -> onChange { it.copy(maxPace = v) } }, Modifier.weight(1f))
            MinutesSecondsField("Fastest pace $perUnit", draft.minPace, { v -> onChange { it.copy(minPace = v) } }, Modifier.weight(1f), lastField = true)
        }
    }
}

/** A speed in km/h or mph, with one decimal allowed. */
@Composable
fun SpeedField(label: String, value: String, units: UnitSystem, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { text -> onChange(text.filter { it.isDigit() || it == '.' || it == ',' }) },
        label = { Text(label) },
        suffix = { Text(Formatters.speedUnitLabel(units)) },
        isError = value.isNotBlank() && Intervals.parseSpeed(value, units) == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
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

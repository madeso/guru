package com.madeso.guru.ui.intervals

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.IntervalRepository
import com.madeso.guru.data.db.IntervalSectionEntity
import com.madeso.guru.data.db.IntervalTypeEntity
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.SectionGoal
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.plural
import kotlinx.coroutines.launch

/**
 * Name, description and the sections of an interval as a simple list with the total at the bottom. Tapping a
 * section opens it on its own screen ([onOpenSection]); nothing is stored until Save.
 */
@Composable
fun IntervalEditorScreen(
    onDone: () -> Unit,
    onSaved: (Long) -> Unit = { onDone() },
    onOpenSection: (key: Long) -> Unit = {},
    viewModel: IntervalEditorViewModel = viewModel(factory = IntervalEditorViewModel.Factory),
) {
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
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(state.name, viewModel::setName, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(state.description, viewModel::setDescription, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
                    // The bar as it will look under the interval's name.
                    val bar = sectionBar(drafts, byId)
                    if (bar.isNotEmpty()) IntervalBar(bar, height = 10.dp)
                    Text("Sections", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            itemsIndexed(state.sections, key = { _, it -> it.key }) { index, draft ->
                SectionRow(index, draft, drafts[index].second, byId[draft.typeId], units) { onOpenSection(draft.key) }
                HorizontalDivider(Modifier.padding(start = 56.dp))
            }
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { viewModel.addSection(types.firstOrNull()?.id) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Text("Add section")
                    }
                    if (state.sections.size >= 2) {
                        Text(
                            "A new section copies the second to last one, so alternating sections are one tap each.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (drafts.isNotEmpty()) TotalSummary(drafts.map { it.second }, units)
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

/** Colors and goals for the bar; sections without a valid goal yet count as a minute, so the bar keeps every section. */
internal fun sectionBar(drafts: List<Pair<SectionDraft, IntervalSectionEntity?>>, types: Map<Long, IntervalTypeEntity>): List<Pair<Int, SectionGoal>> =
    drafts.map { (draft, entity) ->
        (types[draft.typeId]?.color ?: IntervalRepository.UNKNOWN_COLOR) to (entity?.let(IntervalRepository::goal) ?: SectionGoal.Time(PLACEHOLDER_MS))
    }

private const val PLACEHOLDER_MS = 60_000L

/** One line per section: number, color, type, goal and targets; flagged when the goal isn't valid. */
@Composable
private fun SectionRow(index: Int, draft: SectionDraft, entity: IntervalSectionEntity?, type: IntervalTypeEntity?, units: UnitSystem, onClick: () -> Unit) {
    val what = if (draft.byDistance) "distance" else "time"
    ListItem(
        leadingContent = {
            Box(Modifier.size(28.dp).background(Color(type?.color ?: IntervalRepository.UNKNOWN_COLOR), CircleShape), contentAlignment = Alignment.Center) {
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
        },
        headlineContent = { Text(type?.name ?: "Section") },
        supportingContent = {
            if (entity == null) {
                Text(if (draft.goal.isBlank()) "Set a $what" else "Invalid $what", color = MaterialTheme.colorScheme.error)
            } else {
                Text(sectionDetails(entity, units))
            }
        },
        trailingContent = {
            if (entity == null) {
                Icon(Icons.Filled.Warning, contentDescription = "Needs fixing", tint = MaterialTheme.colorScheme.error)
            } else {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
            }
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

/** E.g. "04:00 · HR 140–160 · pace 5:00–5:30 /km". */
internal fun sectionDetails(section: IntervalSectionEntity, units: UnitSystem): String = buildList {
    add(Intervals.describe(IntervalRepository.goal(section), units))
    if (section.minHeartRate != null || section.maxHeartRate != null) {
        add("HR " + range(section.minHeartRate?.toString(), section.maxHeartRate?.toString()))
    }
    if (section.paceAsSpeed && (section.minPace != null || section.maxPace != null)) {
        val min = section.maxPace?.let { Intervals.speedInput(it, units) }
        val max = section.minPace?.let { Intervals.speedInput(it, units) }
        add("speed " + range(min, max) + " " + Formatters.speedUnitLabel(units))
    } else if (section.minPace != null || section.maxPace != null) {
        val min = section.minPace?.let { IntervalEditorViewModel.paceInput(it, units) }
        val max = section.maxPace?.let { IntervalEditorViewModel.paceInput(it, units) }
        add("pace " + range(min, max) + " /" + Formatters.distanceUnitLabel(units))
    }
}.joinToString(" · ")

private fun range(min: String?, max: String?): String = when {
    min != null && max != null -> "$min–$max"
    min != null -> "≥ $min"
    else -> "≤ $max"
}

/** Number of sections and the total time and distance, e.g. "6 sections · 20:00 + 2.00 km". */
@Composable
private fun TotalSummary(sections: List<IntervalSectionEntity?>, units: UnitSystem) {
    val valid = sections.filterNotNull()
    val total = summary(valid.map(IntervalRepository::goal), units)
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.medium).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text("Total", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(plural(sections.size, "section", "sections") + if (total.isNotEmpty()) " · $total" else "", style = MaterialTheme.typography.titleMedium)
        val invalid = sections.size - valid.size
        if (invalid > 0) {
            Text(
                plural(invalid, "section needs", "sections need") + " a valid time or distance",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

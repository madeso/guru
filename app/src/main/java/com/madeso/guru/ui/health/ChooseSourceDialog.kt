package com.madeso.guru.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.domain.MergeChoice
import com.madeso.guru.domain.RouteAvailability
import com.madeso.guru.healthconnect.HealthConnectManager.SessionAlternative
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun clockTime(epochMs: Long): String = clock.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

/**
 * Lists every app's copy of an imported workout in Health Connect. "One app" switches the activity to one copy;
 * "Combine" takes each kind of data from the copy chosen for it, e.g. the route from the phone app and the heart
 * rate from the watch app. [load] reads the copies; [onChoose] applies the choice with a short description.
 */
@Composable
fun ChooseSourceDialog(
    load: suspend () -> Result<List<SessionAlternative>>,
    onChoose: (choice: MergeChoice, description: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var alternatives by remember { mutableStateOf<List<SessionAlternative>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var combine by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var merge by remember { mutableStateOf<MergeChoice?>(null) }
    LaunchedEffect(Unit) {
        load()
            .onSuccess { list ->
                alternatives = list
                val base = list.firstOrNull { it.current }?.sessionId ?: list.firstOrNull()?.sessionId
                selected = base
                if (base != null) merge = HealthSync.defaultMerge(list.map { it.toCandidate() }, base)
            }
            .onFailure { error = it.message ?: "Could not read Health Connect" }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose source") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val list = alternatives
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    list == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Reading Health Connect…", Modifier.padding(start = 12.dp))
                    }
                    list.isEmpty() -> Text("Health Connect has no other copy of this workout.")
                    else -> {
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            listOf(false to "One app", true to "Combine").forEachIndexed { index, (value, label) ->
                                SegmentedButton(
                                    selected = combine == value,
                                    onClick = { combine = value },
                                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                                ) { Text(label) }
                            }
                        }
                        Text(
                            if (combine) {
                                "Take each kind of data from the app that recorded it best. The activity keeps its gear and weather."
                            } else {
                                "Use one app's copy for everything. The activity keeps its gear and weather; its data is replaced."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (combine) {
                            merge?.let { choice -> CombineRows(list, choice) { merge = it } }
                        } else {
                            for (alternative in list) {
                                AlternativeRow(alternative, selected == alternative.sessionId) { selected = alternative.sessionId }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val list = alternatives.orEmpty()
            val choice = alternatives?.firstOrNull { it.sessionId == selected }
            val mergeChoice = merge
            if (combine) {
                TextButton(
                    onClick = {
                        mergeChoice?.let { m ->
                            onChoose(m, "Combined from " + m.usedApps(list).joinToString(" and "))
                        }
                    },
                    enabled = mergeChoice != null,
                ) { Text("Use combined") }
            } else {
                TextButton(
                    onClick = { choice?.let { onChoose(MergeChoice.single(it.sessionId), "Now using ${it.app}") } },
                    enabled = choice != null && !choice.current,
                ) { Text("Use") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun MergeChoice.usedApps(list: List<SessionAlternative>): List<String> =
    (listOf(base) + sources.values.filterNotNull()).distinct().mapNotNull { id -> list.firstOrNull { it.sessionId == id }?.app }.distinct()

@Composable
private fun AlternativeRow(alternative: SessionAlternative, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(alternative.app + if (alternative.current) " (in use)" else "", style = MaterialTheme.typography.bodyLarge)
            Text(
                "${alternative.exerciseType} • ${clockTime(alternative.start)}–${clockTime(alternative.end)} " +
                    "(${Formatters.duration(alternative.end - alternative.start)})",
                style = MaterialTheme.typography.bodySmall,
            )
            alternative.device?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                (
                    listOf(alternative.route.label) +
                        MergeChoice.MERGEABLE.filter { it != HealthDataType.ROUTE && it in alternative.types }.map { it.label }
                    ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = if (alternative.route == RouteAvailability.NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** One row per kind of data, each picking the copy it comes from. */
@Composable
private fun CombineRows(list: List<SessionAlternative>, choice: MergeChoice, onChange: (MergeChoice) -> Unit) {
    PickRow(
        label = "Workout (type and times)",
        options = list.map { it.sessionId to "${it.app} • ${it.exerciseType}" },
        selected = choice.base,
        allowNone = false,
    ) { id -> id?.let { onChange(choice.copy(base = it)) } }
    for (type in MergeChoice.MERGEABLE) {
        val having = list.filter { type in it.types }
        PickRow(
            label = type.label,
            options = having.map { alternative ->
                alternative.sessionId to alternative.app + if (type == HealthDataType.ROUTE && alternative.route == RouteAvailability.NEEDS_CONSENT) {
                    " (needs your consent)"
                } else {
                    ""
                }
            },
            selected = choice.sources[type]?.takeIf { id -> having.any { it.sessionId == id } },
            allowNone = true,
        ) { id -> onChange(choice.copy(sources = choice.sources + (type to id))) }
    }
    if (list.firstOrNull { it.sessionId == choice.sources[HealthDataType.ROUTE] }?.route == RouteAvailability.NEEDS_CONSENT) {
        Text(
            "That route needs your consent: tap Get route on the activity afterwards.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PickRow(
    label: String,
    options: List<Pair<String, String>>,
    selected: String?,
    allowNone: Boolean,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = options.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(
                    options.firstOrNull { it.first == selected }?.second ?: if (options.isEmpty()) "No app has it" else "None",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (allowNone) {
                    DropdownMenuItem(text = { Text("None") }, onClick = {
                        onSelect(null)
                        expanded = false
                    })
                }
                for ((id, name) in options) {
                    DropdownMenuItem(text = { Text(name) }, onClick = {
                        onSelect(id)
                        expanded = false
                    })
                }
            }
        }
    }
}

package com.madeso.guru.ui.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.RouteMatching
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.MenuAction
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.common.plural
import kotlin.math.roundToInt

/** Activities whose tracks follow the route, with a filter on how closely, and a way to link them to it. */
@Composable
fun RouteMatchesScreen(
    onBack: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    viewModel: RouteMatchesViewModel = viewModel(factory = RouteMatchesViewModel.Factory),
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val tolerance by viewModel.tolerance.collectAsStateWithLifecycle()
    val minScore by viewModel.minScore.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val routeName by viewModel.routeName.collectAsStateWithLifecycle()
    val unlinked = rows.filterNot { it.linkedHere }

    Scaffold(
        topBar = {
            BackTopBar(
                "Matching activities",
                onBack,
                menu = if (unlinked.isEmpty()) {
                    emptyList()
                } else {
                    listOf(
                        MenuAction("Link all ${unlinked.size} shown", Icons.Filled.Link) {
                            viewModel.link(unlinked.map { it.activity.id })
                        },
                    )
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "filter") {
                FilterCard(
                    routeName = routeName,
                    tolerance = tolerance,
                    minScore = minScore,
                    units = settings.units,
                    onTolerance = viewModel::setTolerance,
                    onMinScore = viewModel::setMinScore,
                )
            }
            item(key = "status") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!scan.done) {
                        LinearProgressIndicator(
                            progress = { if (scan.total == 0) 0f else scan.checked.toFloat() / scan.total },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        buildList {
                            add(plural(rows.size, "match", "matches"))
                            add(
                                if (scan.done) {
                                    "checked ${plural(scan.total, "activity", "activities")}"
                                } else {
                                    "checking ${scan.checked} of ${scan.total}"
                                },
                            )
                            if (scan.withoutGps > 0) add("${scan.withoutGps} without GPS skipped")
                        }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (scan.done && rows.isEmpty()) {
                item(key = "empty") {
                    Text(
                        "No activity matches this well. Lower the minimum match or allow a larger distance from the route.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            items(rows, key = { it.activity.id }) { row ->
                MatchRow(
                    row,
                    settings.units,
                    onOpen = { onOpenActivity(row.activity.id) },
                    onLink = { viewModel.link(listOf(row.activity.id)) },
                    onUnlink = { viewModel.unlink(row.activity.id) },
                )
            }
        }
    }
}

@Composable
private fun FilterCard(
    routeName: String,
    tolerance: Double,
    minScore: Double,
    units: UnitSystem,
    onTolerance: (Double) -> Unit,
    onMinScore: (Double) -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Activities whose GPS track follows ${routeName.ifBlank { "this route" }}.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text("Distance from the route", style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                RouteMatching.TOLERANCES.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == tolerance,
                        onClick = { onTolerance(option) },
                        shape = SegmentedButtonDefaults.itemShape(index, RouteMatching.TOLERANCES.size),
                    ) { Text(RouteMatching.formatTolerance(option, units)) }
                }
            }
            // Dragging updates the label at once; the list is filtered when the finger lifts.
            var dragged by remember(minScore) { mutableFloatStateOf(minScore.toFloat()) }
            Text("Minimum match: ${percent(dragged.toDouble())}", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = dragged,
                onValueChange = { dragged = (it * 20).roundToInt() / 20f },
                onValueChangeFinished = { onMinScore(dragged.toDouble()) },
                valueRange = 0.05f..1f,
                steps = 18,
            )
            Text(
                "Lower it, or allow a larger distance, to see more activities; raise it for only close matches. " +
                    "The match combines how much of the route the activity covered and how much of the activity was on the route.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun percent(value: Double) = "${(value * 100).roundToInt()}%"

@Composable
private fun MatchRow(row: RouteMatchRow, units: UnitSystem, onOpen: () -> Unit, onLink: () -> Unit, onUnlink: () -> Unit) {
    val activity = row.activity
    Card(Modifier.fillMaxWidth().clickable(onClickLabel = "Open activity", onClick = onOpen)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(activity.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(formatDateTime(activity.startTime), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${activity.type.label} • ${Formatters.distance(activity.distanceMeters, units)} • " +
                            Formatters.duration(activity.durationMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(percent(row.score), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("match", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LinearProgressIndicator(progress = { row.score.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(
                "Covers ${percent(row.coverage)} of the route • ${percent(row.onRoute)} of the activity on the route",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        row.linkedHere -> "Linked to this route"
                        row.otherRoute != null -> "Linked to ${row.otherRoute}"
                        else -> "Not linked to a route"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                if (row.linkedHere) {
                    OutlinedButton(onClick = onUnlink) { Text("Unlink") }
                } else {
                    FilledTonalButton(onClick = onLink) {
                        Text(if (row.otherRoute != null) "Link here instead" else "Link to route")
                    }
                }
            }
        }
    }
}

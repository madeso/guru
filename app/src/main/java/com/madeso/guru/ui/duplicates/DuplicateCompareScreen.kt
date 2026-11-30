package com.madeso.guru.ui.duplicates

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.domain.ActivityMerge
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.GpsInfo
import com.madeso.guru.domain.MergePart
import com.madeso.guru.domain.MergeSide
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeatherCondition
import com.madeso.guru.domain.WeatherFormat
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.map.CollectionMap
import com.madeso.guru.ui.map.MapLine
import com.madeso.guru.ui.theme.GuruTheme
import kotlinx.coroutines.launch

private const val NAME_FIRST = "A"
private const val NAME_SECOND = "B"

/**
 * Compares two potential duplicates side by side (times, data and both routes on one map) and lets the user
 * dismiss the mark or merge them, choosing per kind of data which activity it comes from.
 */
@Composable
fun DuplicateCompareScreen(
    onBack: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onMerged: (keptId: Long) -> Unit,
    viewModel: DuplicateCompareViewModel = viewModel(factory = DuplicateCompareViewModel.Factory),
) {
    val first by viewModel.first.collectAsStateWithLifecycle()
    val second by viewModel.second.collectAsStateWithLifecycle()
    val pair by viewModel.pair.collectAsStateWithLifecycle()
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmMerge by rememberSaveable { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar(if (choice == null) "Potential duplicate" else "Merge activities", onBack = {
        if (choice != null) viewModel.cancelMerge() else onBack()
    }) }) { padding ->
        val a = first
        val b = second
        if (a == null || b == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (viewModel.first.value == null && viewModel.second.value == null) CircularProgressIndicator()
                else Text("One of the activities is gone.", Modifier.padding(16.dp))
            }
            return@Scaffold
        }
        val units = settings.units
        val colors = settings.healthConnect.compareColors
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val current = choice
            if (current == null) {
                Text(
                    pair?.let { "These overlap by ${it.overlapPercent}%. Compare them, then merge them or keep both." }
                        ?: "Compare the two activities, then merge them or keep both.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                CompareMap(a, b, colors, settings.mapStyle, onColors = viewModel::setColors)
                SideHeaders(a, b, colors, onOpenActivity)
                CompareTable(a, b, units)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                viewModel.dismiss()
                                Toast.makeText(context, "Kept both activities", Toast.LENGTH_SHORT).show()
                                onBack()
                            }
                        },
                        enabled = pair != null,
                        modifier = Modifier.weight(1f),
                    ) { Text("Not a duplicate") }
                    Button(onClick = { viewModel.startMerge() }, modifier = Modifier.weight(1f)) { Text("Merge…") }
                }
            } else {
                MergeChooser(a, b, current, units, onChoose = viewModel::choose)
                MergeSummary(a, b, current)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = viewModel::cancelMerge, modifier = Modifier.weight(1f)) { Text("Back to compare") }
                    Button(onClick = { confirmMerge = true }, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text(if (busy) "Merging…" else "Merge")
                    }
                }
            }
        }
        if (confirmMerge) {
            val deleted = if (choice?.get(MergePart.BASE) == MergeSide.SECOND) NAME_FIRST else NAME_SECOND
            AlertDialog(
                onDismissRequest = { confirmMerge = false },
                title = { Text("Merge activities?") },
                text = { Text("Activity $deleted is deleted after its chosen data is moved over. This can't be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirmMerge = false
                            scope.launch {
                                viewModel.merge()
                                    .onSuccess {
                                        Toast.makeText(context, "Merged", Toast.LENGTH_SHORT).show()
                                        onMerged(it)
                                    }
                                    .onFailure { Toast.makeText(context, it.message ?: "Merge failed", Toast.LENGTH_LONG).show() }
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("Merge") }
                },
                dismissButton = { TextButton(onClick = { confirmMerge = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun CompareMap(
    a: CompareSide,
    b: CompareSide,
    colors: Pair<Int, Int>,
    style: com.madeso.guru.data.settings.MapStyle,
    onColors: (Int, Int) -> Unit,
) {
    var showFirst by rememberSaveable { mutableStateOf(true) }
    var showSecond by rememberSaveable { mutableStateOf(true) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    val lines = listOfNotNull(
        MapLine(a.activity.id, a.points, Color(colors.first)).takeIf { showFirst },
        MapLine(b.activity.id, b.points, Color(colors.second)).takeIf { showSecond },
    )
    CollectionMap(
        lines = lines,
        style = style,
        color = MaterialTheme.colorScheme.primary,
        onOpen = {},
        modifier = Modifier.fillMaxWidth().height(280.dp),
        emptyText = if (!showFirst && !showSecond) "Both routes are hidden." else "No GPS track to show.",
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LineToggle("$NAME_FIRST: ${a.points.size} GPS points", Color(colors.first), showFirst, { showFirst = it }) { picking = NAME_FIRST }
        LineToggle("$NAME_SECOND: ${b.points.size} GPS points", Color(colors.second), showSecond, { showSecond = it }) { picking = NAME_SECOND }
    }
    picking?.let { which ->
        ColorDialog(
            title = "Colour of $which",
            selected = if (which == NAME_FIRST) colors.first else colors.second,
            onDismiss = { picking = null },
            onPick = { color ->
                if (which == NAME_FIRST) onColors(color, colors.second) else onColors(colors.first, color)
                picking = null
            },
        )
    }
}

@Composable
private fun LineToggle(label: String, color: Color, shown: Boolean, onShown: (Boolean) -> Unit, onPickColor: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = shown, onCheckedChange = onShown)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Swatch(color, Modifier.clickable(onClick = onPickColor))
        TextButton(onClick = onPickColor) { Text("Colour") }
    }
}

@Composable
private fun Swatch(color: Color, modifier: Modifier = Modifier, selected: Boolean = false) {
    Box(
        modifier
            .size(28.dp)
            .background(color, CircleShape)
            .border(if (selected) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
    )
}

@Composable
private fun ColorDialog(title: String, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for (color in ActivityMerge.PALETTE) {
                    Swatch(Color(color), Modifier.size(40.dp).clickable { onPick(color) }, selected = color == selected)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SideHeaders(a: CompareSide, b: CompareSide, colors: Pair<Int, Int>, onOpen: (Long) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((side, name, color) in listOf(Triple(a, NAME_FIRST, colors.first), Triple(b, NAME_SECOND, colors.second))) {
            OutlinedCard(Modifier.weight(1f).clickable { onOpen(side.activity.id) }) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Swatch(Color(color), Modifier.size(16.dp))
                        Text(" $name: ${side.activity.type.label}", style = MaterialTheme.typography.titleSmall)
                    }
                    Text("From ${side.source}", style = MaterialTheme.typography.bodySmall)
                    side.device?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Open", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private fun weatherText(side: CompareSide, units: UnitSystem): String? = side.weather?.let { weather ->
    listOfNotNull(
        WeatherCondition.fromCode(weather.code)?.label,
        weather.temperatureC?.let { WeatherFormat.temperature(it, units) },
    ).joinToString(", ").ifEmpty { null }
}

/** Label, A's value and B's value, with an optional note under B's (e.g. how much later it starts). */
private data class CompareRow(val label: String, val first: String?, val second: String?, val note: String? = null)

private fun compareRows(a: CompareSide, b: CompareSide, units: UnitSystem): List<CompareRow> {
    val x = a.activity
    val y = b.activity
    return listOf(
        CompareRow("Type", x.type.label, y.type.label),
        CompareRow("Start", formatDateTime(x.startTime), formatDateTime(y.startTime), ActivityMerge.startDifference(x.startTime, y.startTime)),
        CompareRow(
            "End",
            x.endTime?.let(::formatDateTime),
            y.endTime?.let(::formatDateTime),
            if (x.endTime != null && y.endTime != null) ActivityMerge.endDifference(x.endTime, y.endTime) else null,
        ),
        CompareRow("Duration", Formatters.duration(x.durationMs), Formatters.duration(y.durationMs)),
        CompareRow(
            "Distance",
            Formatters.distance(x.distanceMeters, units),
            Formatters.distance(y.distanceMeters, units),
        ),
        CompareRow("GPS points", a.points.size.toString(), b.points.size.toString()),
        CompareRow("Avg heart rate", x.avgHeartRate?.let { "$it bpm" }, y.avgHeartRate?.let { "$it bpm" }),
        CompareRow("Max heart rate", x.maxHeartRate?.let { "$it bpm" }, y.maxHeartRate?.let { "$it bpm" }),
        CompareRow("Heart rate samples", a.heartRateSamples.toString(), b.heartRateSamples.toString()),
        CompareRow("Steps", x.steps?.let(Formatters::steps), y.steps?.let(Formatters::steps)),
        CompareRow("Calories", x.calories?.let(Formatters::calories), y.calories?.let(Formatters::calories)),
        CompareRow("Ascent", x.ascentMeters?.let { GpsInfo.length(it, units) }, y.ascentMeters?.let { GpsInfo.length(it, units) }),
        CompareRow("Avg cadence", x.avgCadence?.let { "$it spm" }, y.avgCadence?.let { "$it spm" }),
        CompareRow("Weather", weatherText(a, units), weatherText(b, units)),
    )
}

@Composable
private fun CompareTable(a: CompareSide, b: CompareSide, units: UnitSystem) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                Text("", Modifier.weight(1f))
                Text(NAME_FIRST, Modifier.weight(1.3f), fontWeight = FontWeight.Bold)
                Text(NAME_SECOND, Modifier.weight(1.3f), fontWeight = FontWeight.Bold)
            }
            for (row in compareRows(a, b, units)) {
                if (row.first == null && row.second == null) continue
                HorizontalDivider()
                Row {
                    Text(row.label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    Text(row.first ?: "–", Modifier.weight(1.3f), style = MaterialTheme.typography.bodySmall)
                    Column(Modifier.weight(1.3f)) {
                        Text(row.second ?: "–", style = MaterialTheme.typography.bodySmall)
                        row.note?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

/** A short value of [part] for one activity, shown on its choice button. */
private fun partValue(part: MergePart, side: CompareSide, units: UnitSystem): String {
    val activity = side.activity
    return when (part) {
        MergePart.BASE -> "${activity.type.label}, ${Formatters.duration(activity.durationMs)}"
        MergePart.ROUTE -> "${side.points.size} points"
        MergePart.HEART_RATE -> activity.avgHeartRate?.let { "avg $it bpm" } ?: "${side.heartRateSamples} samples"
        MergePart.DISTANCE -> Formatters.distance(activity.distanceMeters, units)
        MergePart.STEPS -> activity.steps?.let(Formatters::steps) ?: "none"
        MergePart.CALORIES -> activity.calories?.let(Formatters::calories) ?: "none"
        MergePart.SENSORS -> activity.ascentMeters?.let { GpsInfo.length(it, units) } ?: activity.avgCadence?.let { "$it spm" } ?: "none"
        MergePart.WEATHER -> weatherText(side, units) ?: "none"
    }
}

@Composable
private fun MergeChooser(
    a: CompareSide,
    b: CompareSide,
    choice: Map<MergePart, MergeSide>,
    units: UnitSystem,
    onChoose: (MergePart, MergeSide) -> Unit,
) {
    Text(
        "Choose which activity each kind of data comes from. Greyed out choices have no such data.",
        style = MaterialTheme.typography.bodyMedium,
    )
    for (part in MergePart.entries) {
        val sources = ActivityMerge.sources(part, a.info, b.info)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(part.label, style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf(MergeSide.FIRST to a, MergeSide.SECOND to b).forEachIndexed { index, (side, data) ->
                    SegmentedButton(
                        selected = (choice[part] ?: choice[MergePart.BASE]) == side,
                        onClick = { onChoose(part, side) },
                        enabled = side in sources,
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                    ) {
                        Text(
                            "${if (side == MergeSide.FIRST) NAME_FIRST else NAME_SECOND}: ${partValue(part, data, units)}",
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MergeSummary(a: CompareSide, b: CompareSide, choice: Map<MergePart, MergeSide>) {
    val keep = choice[MergePart.BASE] ?: MergeSide.FIRST
    val other = if (keep == MergeSide.FIRST) b else a
    val kept = if (keep == MergeSide.FIRST) a else b
    val otherName = if (keep == MergeSide.FIRST) NAME_SECOND else NAME_FIRST
    val keptName = if (keep == MergeSide.FIRST) NAME_FIRST else NAME_SECOND
    val lines = ActivityMerge.summary(choice, NAME_FIRST to NAME_SECOND) + listOfNotNull(
        "Interval results and the training plan link of $otherName move over if $keptName has none.",
        when (other.sync?.direction) {
            HealthSyncEntity.EXPORTED -> "Guru's copy of $otherName is removed from Health Connect first."
            HealthSyncEntity.IMPORTED -> "$otherName's workout from ${other.source} is remembered, so importing doesn't bring it back."
            else -> null
        },
        if (kept.sync?.direction == HealthSyncEntity.EXPORTED) {
            "$keptName's copy in Health Connect is updated if automatic sync is on."
        } else {
            null
        },
    )
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("What happens", style = MaterialTheme.typography.titleSmall)
            for (line in lines) Text("• $line", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SwatchPreview() {
    GuruTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActivityMerge.PALETTE.forEach { Swatch(Color(it), selected = it == ActivityMerge.DEFAULT_COLORS.first) }
        }
    }
}

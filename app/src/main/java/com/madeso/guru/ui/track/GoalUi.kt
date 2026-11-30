package com.madeso.guru.ui.track

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.ActivityGoal
import com.madeso.guru.domain.ActivityGoals
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.TargetRange
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.GoalStatus
import com.madeso.guru.ui.common.HoursMinutesField
import com.madeso.guru.ui.common.MinutesSecondsField
import com.madeso.guru.ui.intervals.IntervalEditorViewModel
import com.madeso.guru.ui.intervals.SpeedField
import com.madeso.guru.ui.intervals.TargetLine
import com.madeso.guru.ui.intervals.flipped
import com.madeso.guru.ui.theme.GuruTheme

/** The goal on the full start options: what it is, or None; tapping it opens [GoalDialog]. */
@Composable
fun GoalPicker(goal: ActivityGoal?, units: UnitSystem, enabled: Boolean, onEdit: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(onClick = onEdit, enabled = enabled, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Goal", style = MaterialTheme.typography.labelMedium)
                Text(
                    when {
                        !enabled -> "Not used with an interval"
                        goal == null -> "None"
                        else -> ActivityGoals.describe(goal, units)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (goal != null && enabled) {
                IconButton(onClick = onClear) { Icon(Icons.Filled.Close, contentDescription = "No goal") }
            } else {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
        }
    }
}

/**
 * Sets a goal: a time and/or distance to reach, and heart rate and pace (or speed) ranges to stay in. With
 * Remember the goal is filled in again next time.
 */
@Composable
fun GoalDialog(
    initial: ActivityGoal?,
    remember: Boolean,
    defaultSpeed: Boolean,
    units: UnitSystem,
    onDismiss: () -> Unit,
    onConfirm: (goal: ActivityGoal?, remember: Boolean) -> Unit,
    showRemember: Boolean = true,
) {
    var time by rememberSaveable { mutableStateOf(initial?.timeMs?.let(ActivityGoals::hoursMinutesInput).orEmpty()) }
    var distance by rememberSaveable { mutableStateOf(initial?.distanceMeters?.let { IntervalEditorViewModel.formatDistanceInput(it, units) }.orEmpty()) }
    var minHr by rememberSaveable { mutableStateOf(initial?.heartRate?.min?.toInt()?.toString().orEmpty()) }
    var maxHr by rememberSaveable { mutableStateOf(initial?.heartRate?.max?.toInt()?.toString().orEmpty()) }
    var asSpeed by rememberSaveable { mutableStateOf(initial?.paceAsSpeed ?: defaultSpeed) }
    var minPace by rememberSaveable { mutableStateOf(initial?.pace?.min?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty()) }
    var maxPace by rememberSaveable { mutableStateOf(initial?.pace?.max?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty()) }
    // The lowest speed is the slowest pace.
    var minSpeed by rememberSaveable { mutableStateOf(initial?.pace?.max?.let { Intervals.speedInput(it, units) }.orEmpty()) }
    var maxSpeed by rememberSaveable { mutableStateOf(initial?.pace?.min?.let { Intervals.speedInput(it, units) }.orEmpty()) }
    var keep by rememberSaveable { mutableStateOf(remember) }

    val timeMs = ActivityGoals.parseHoursMinutes(time)
    val meters = IntervalEditorViewModel.parseDistance(distance, units)
    val pace = if (asSpeed) {
        TargetRange(Intervals.parseSpeed(maxSpeed, units), Intervals.parseSpeed(minSpeed, units))
    } else {
        TargetRange(Intervals.parsePace(minPace, units), Intervals.parsePace(maxPace, units))
    }
    val goal = ActivityGoal(
        timeMs = timeMs,
        distanceMeters = meters,
        heartRate = TargetRange(minHr.toDoubleOrNull()?.takeIf { it > 0 }, maxHr.toDoubleOrNull()?.takeIf { it > 0 }),
        pace = pace,
        paceAsSpeed = asSpeed,
    )
    val invalid = (time.isNotBlank() && timeMs == null) || (distance.isNotBlank() && meters == null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Goal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Reach a time and/or distance; when both set are reached, the goal settings say what happens.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HoursMinutesField("Time", time, { time = it }, Modifier.fillMaxWidth())
                OutlinedTextField(
                    distance,
                    { text -> distance = text.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text("Distance") },
                    suffix = { Text(Formatters.distanceUnitLabel(units)) },
                    isError = distance.isNotBlank() && meters == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Stay in range (optional)", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BpmField("Min HR", minHr, Modifier.weight(1f)) { minHr = it }
                    BpmField("Max HR", maxHr, Modifier.weight(1f)) { maxHr = it }
                }
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(false to "Pace", true to "Speed").forEachIndexed { i, (speed, label) ->
                        SegmentedButton(
                            selected = asSpeed == speed,
                            onClick = {
                                if (asSpeed != speed) {
                                    // Carry over what was entered.
                                    if (speed) {
                                        minSpeed = pace.max?.let { Intervals.speedInput(it, units) }.orEmpty()
                                        maxSpeed = pace.min?.let { Intervals.speedInput(it, units) }.orEmpty()
                                    } else {
                                        minPace = pace.min?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty()
                                        maxPace = pace.max?.let { IntervalEditorViewModel.paceInput(it, units) }.orEmpty()
                                    }
                                    asSpeed = speed
                                }
                            },
                            shape = SegmentedButtonDefaults.itemShape(i, 2),
                        ) { Text(label) }
                    }
                }
                if (asSpeed) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SpeedField("Min speed", minSpeed, units, Modifier.weight(1f)) { minSpeed = it }
                        SpeedField("Max speed", maxSpeed, units, Modifier.weight(1f)) { maxSpeed = it }
                    }
                } else {
                    val perUnit = "/${Formatters.distanceUnitLabel(units)}"
                    MinutesSecondsField("Slowest pace $perUnit", maxPace, { maxPace = it }, Modifier.fillMaxWidth())
                    MinutesSecondsField("Fastest pace $perUnit", minPace, { minPace = it }, Modifier.fillMaxWidth(), lastField = true)
                }
                if (showRemember) Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = keep, onCheckedChange = { keep = it })
                    Text("Remember this goal next time", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(goal.takeIf { it.isSet }, keep) }, enabled = !invalid) { Text("Set goal") }
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onConfirm(null, keep) }) { Text("No goal") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun BpmField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.filter(Char::isDigit).take(3)) },
        label = { Text(label) },
        suffix = { Text("bpm") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

/**
 * The goal while tracking: progress towards the time and distance, and whether heart rate (now) and pace or
 * speed (over the whole activity) are in range.
 */
@Composable
fun GoalCard(status: GoalStatus, elapsedMs: Long, meters: Double, heartRate: Int?, units: UnitSystem, modifier: Modifier = Modifier) {
    val goal = status.goal
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                if (status.reached) "Goal reached" else "Goal",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (status.reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
        goal.timeMs?.let { target ->
            ProgressLine(
                "${Formatters.duration(elapsedMs.coerceAtMost(target))} of ${Formatters.duration(target)}",
                ActivityGoals.timeFraction(goal, elapsedMs) ?: 0f,
            )
        }
        goal.distanceMeters?.let { target ->
            ProgressLine(
                "${Intervals.formatDistance(meters.coerceAtMost(target), units)} of ${Intervals.formatDistance(target, units)}",
                ActivityGoals.distanceFraction(goal, meters) ?: 0f,
            )
        }
        Intervals.status(heartRate?.toDouble(), goal.heartRate)?.let { s ->
            TargetLine("Heart rate $heartRate bpm", s, below = "below target", above = "above target")
        }
        val pace = Intervals.paceSecondsPerKm(elapsedMs, meters)
        Intervals.status(pace, goal.pace)?.let { s ->
            if (goal.paceAsSpeed) {
                TargetLine("Speed ${Intervals.formatSpeed(pace!!, units)}", s.flipped(), below = "slower than target", above = "faster than target")
            } else {
                TargetLine("Pace ${Intervals.formatPace(pace!!, units)}", s, below = "faster than target", above = "slower than target")
            }
        }
    }
}

@Composable
private fun ProgressLine(label: String, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    }
}

@Preview(showBackground = true)
@Composable
private fun GoalCardPreview() {
    GuruTheme {
        GoalCard(
            GoalStatus(ActivityGoal(timeMs = 30 * 60_000L, distanceMeters = 5000.0, heartRate = TargetRange(140.0, 160.0), pace = TargetRange(300.0, 330.0))),
            elapsedMs = 12 * 60_000L,
            meters = 2300.0,
            heartRate = 152,
            units = UnitSystem.METRIC,
        )
    }
}

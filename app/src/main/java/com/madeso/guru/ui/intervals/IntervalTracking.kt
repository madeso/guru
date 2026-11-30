package com.madeso.guru.ui.intervals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.IntervalPlan
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.TargetStatus
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.tracking.IntervalStatus

/** Picks the interval to follow when starting; the colored bar shows its sections. */
@Composable
fun IntervalPicker(plans: List<IntervalPlan>, selected: IntervalPlan?, onSelect: (Long?) -> Unit, onManage: () -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Interval", style = MaterialTheme.typography.labelMedium)
                    Text(selected?.name ?: "None", style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    selected?.let { IntervalBar(it.sections.map { s -> s.color to s.goal }, Modifier.padding(top = 4.dp)) }
                }
                if (selected != null) {
                    IconButton(onClick = { onSelect(null) }) { Icon(Icons.Filled.Close, contentDescription = "No interval") }
                } else {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            }
        }
        IntervalMenu(expanded, { expanded = false }, plans, onSelect, onManage)
    }
}

/** Dropdown of interval [plans] with None first and Manage intervals last. */
@Composable
fun IntervalMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    plans: List<IntervalPlan>,
    onSelect: (Long?) -> Unit,
    onManage: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("None") }, onClick = {
            onSelect(null)
            onDismiss()
        })
        for (plan in plans) {
            DropdownMenuItem(
                text = {
                    Column {
                        Text(plan.name)
                        IntervalBar(plan.sections.map { it.color to it.goal }, Modifier.padding(top = 4.dp).size(width = 200.dp, height = 6.dp))
                    }
                },
                onClick = {
                    onSelect(plan.id)
                    onDismiss()
                },
            )
        }
        DropdownMenuItem(text = { Text("Manage intervals…") }, onClick = {
            onDismiss()
            onManage()
        })
    }
}

/**
 * The interval while tracking: the current section with its color, the time or distance left, whether heart rate
 * and pace are on target, and the sections coming up.
 */
@Composable
fun IntervalCard(status: IntervalStatus, heartRate: Int?, units: UnitSystem, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(status.plan.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        IntervalBar(status.plan.sections.map { it.color to it.goal }, current = status.index)
        val section = status.current
        if (section == null) {
            Text("Interval done", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).background(Color(section.color), CircleShape))
            Spacer(Modifier.size(8.dp))
            Text(
                "${status.index + 1}/${status.plan.sections.size}  ${section.name}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(Intervals.remaining(section.goal, status.progress, units), style = MaterialTheme.typography.titleMedium)
        }
        LinearProgressIndicator(
            progress = { Intervals.fraction(section.goal, status.progress) },
            color = Color(section.color),
            modifier = Modifier.fillMaxWidth(),
        )
        // Targets: heart rate now, and pace over the section so far.
        Intervals.status(heartRate?.toDouble(), section.heartRate)?.let { s ->
            TargetLine("Heart rate $heartRate bpm", s, below = "below target", above = "above target")
        }
        val pace = Intervals.paceSecondsPerKm(status.progress.elapsedMs, status.progress.meters)
        Intervals.status(pace, section.pace)?.let { s ->
            if (section.paceAsSpeed) {
                TargetLine("Speed ${Intervals.formatSpeed(pace!!, units)}", s.flipped(), below = "slower than target", above = "faster than target")
            } else {
                TargetLine("Pace ${Intervals.formatPace(pace!!, units)}", s, below = "faster than target", above = "slower than target")
            }
        }
        val upcoming = status.plan.sections.drop(status.index + 1).take(UPCOMING)
        if (upcoming.isNotEmpty()) {
            Text(
                "Next: " + upcoming.joinToString("  •  ") { "${it.name} ${Intervals.describe(it.goal, units)}" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val UPCOMING = 3

/** A pace below its range is a speed above it. */
internal fun TargetStatus.flipped(): TargetStatus = when (this) {
    TargetStatus.BELOW -> TargetStatus.ABOVE
    TargetStatus.IN_RANGE -> TargetStatus.IN_RANGE
    TargetStatus.ABOVE -> TargetStatus.BELOW
}

/** A live value and whether it is below, in or above its target. */
@Composable
internal fun TargetLine(label: String, status: TargetStatus, below: String, above: String) {
    val (text, color) = when (status) {
        TargetStatus.BELOW -> "▼ $below" to MaterialTheme.colorScheme.tertiary
        TargetStatus.IN_RANGE -> "✓ on target" to MaterialTheme.colorScheme.primary
        TargetStatus.ABOVE -> "▲ $above" to MaterialTheme.colorScheme.error
    }
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}

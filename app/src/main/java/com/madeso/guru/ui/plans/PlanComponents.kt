package com.madeso.guru.ui.plans

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.OccurrenceState

/** The plan event an activity is about to be tracked for, on the start card. */
@Composable
fun PlanEventChip(label: String, onClear: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Plan", style = MaterialTheme.typography.labelMedium)
                Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClear) { Icon(Icons.Filled.Close, contentDescription = "Don't link to the plan") }
        }
    }
}

/** Icon for an occurrence's state. */
val OccurrenceState?.image: ImageVector
    get() = when (this) {
        OccurrenceState.DONE -> Icons.Filled.CheckCircle
        OccurrenceState.SKIPPED -> Icons.Filled.Block
        OccurrenceState.MISSED -> Icons.Filled.ErrorOutline
        OccurrenceState.TODAY, OccurrenceState.DUE -> Icons.Filled.Today
        OccurrenceState.UPCOMING, null -> Icons.Filled.RadioButtonUnchecked
    }

/** Color for an occurrence's state. */
@Composable
fun OccurrenceState?.color(): Color = when (this) {
    OccurrenceState.DONE -> MaterialTheme.colorScheme.primary
    OccurrenceState.MISSED -> MaterialTheme.colorScheme.error
    OccurrenceState.TODAY, OccurrenceState.DUE -> MaterialTheme.colorScheme.tertiary
    OccurrenceState.SKIPPED, OccurrenceState.UPCOMING, null -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** The plan event an activity was tracked for. */
data class ActivityPlanInfo(
    val planId: Long,
    val planName: String,
    val week: Int,
    val weeks: Int,
    val title: String,
    val schedule: String,
    val plannedDate: java.time.LocalDate?,
    val interval: com.madeso.guru.domain.IntervalPlan?,
    val notes: String,
)

/** On an activity's page: the plan, week and event it was for, with the planned interval. */
@Composable
fun ActivityPlanCard(info: ActivityPlanInfo, onOpenPlan: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.EventNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
                Text("Training plan", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = onOpenPlan) { Text("Open plan") }
            }
            Text(info.title, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    info.planName,
                    "Week ${info.week} of ${info.weeks}",
                    info.schedule,
                    info.plannedDate?.let { "planned " + java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).format(it) },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            info.interval?.let { interval ->
                Text("Planned: ${interval.name}", style = MaterialTheme.typography.bodySmall)
                com.madeso.guru.ui.intervals.IntervalBar(interval.sections.map { it.color to it.goal }, height = 8.dp)
            }
            if (info.notes.isNotBlank()) Text(info.notes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

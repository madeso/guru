package com.madeso.guru.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.settings.MapStyle
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.map.RouteMap
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun clockTime(epochMs: Long): String = clock.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))

/**
 * Cuts time off the start and end of an activity. The map shows the kept track on top of the whole one,
 * and the totals update as the range changes; nothing is deleted until the activity is saved.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrimSection(
    preview: TrimPreview,
    units: UnitSystem,
    mapStyle: MapStyle,
    onChange: (from: Long, to: Long) -> Unit,
    onReset: () -> Unit,
) {
    val start = preview.activityStart
    val length = (preview.activityEnd - start).coerceAtLeast(1)
    val result = preview.result
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                "Trim",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            if (preview.isTrimmed) TextButton(onClick = onReset) { Text("Reset") }
        }
        RangeSlider(
            value = ((result.start - start).toFloat() / length)..((result.end - start).toFloat() / length),
            onValueChange = { range ->
                onChange(start + (range.start * length).toLong(), start + (range.endInclusive * length).toLong())
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row {
            Column(Modifier.weight(1f)) {
                Text("Start ${clockTime(result.start)}", style = MaterialTheme.typography.bodyMedium)
                if (result.start > start) {
                    Text(
                        "−${Formatters.duration(result.start - start)} cut",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                Text("End ${clockTime(result.end)}", style = MaterialTheme.typography.bodyMedium)
                if (result.end < preview.activityEnd) {
                    Text(
                        "−${Formatters.duration(preview.activityEnd - result.end)} cut",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        if (preview.full.size >= 2) {
            RouteMap(
                points = preview.kept,
                style = mapStyle,
                followLatest = false,
                modifier = Modifier.fillMaxWidth().height(220.dp),
                // The whole track is drawn underneath, so the cut parts show where the kept line doesn't cover it.
                plannedRoute = preview.full,
                interactive = false,
            )
            Text(
                "The wide see-through line is the whole track; the line on top of it is what is kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            buildString {
                append("Distance ")
                append(Formatters.distance(preview.originalDistanceMeters, units))
                if (preview.isTrimmed) append(" → ").append(Formatters.distance(result.distanceMeters, units))
                append("  •  Time ")
                append(Formatters.duration(preview.originalDurationMs))
                if (preview.isTrimmed) append(" → ").append(Formatters.duration(result.durationMs))
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (preview.isTrimmed) FontWeight.SemiBold else FontWeight.Normal,
        )
        if (preview.isTrimmed) {
            Text(
                "Saving deletes the GPS points and heart rate samples that are cut, and can't be undone. Heart rate " +
                    "and calories are worked out again, and steps are scaled to the time that is kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

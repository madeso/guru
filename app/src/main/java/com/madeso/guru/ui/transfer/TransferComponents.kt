package com.madeso.guru.ui.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.ActivityPackage
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.TransferActivity
import com.madeso.guru.domain.TransferPart
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.common.icon
import com.madeso.guru.ui.theme.GuruTheme
import java.util.Locale

/** Type, start time and the main totals of a transferred activity. */
@Composable
fun TransferSummaryCard(pkg: ActivityPackage, units: UnitSystem, modifier: Modifier = Modifier) {
    val a = pkg.activity
    OutlinedCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(a.type.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(a.type.label, style = MaterialTheme.typography.titleMedium)
                Text(formatDateTime(a.startTime), style = MaterialTheme.typography.bodyMedium)
                Text(
                    buildList {
                        add(Formatters.duration(a.durationMs))
                        if (a.distanceMeters > 0) add(Formatters.distance(a.distanceMeters, units))
                        a.avgHeartRate?.let { add("$it bpm avg") }
                        a.calories?.let { add(Formatters.calories(it)) }
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** A checkbox row for one [TransferPart]; parts the activity doesn't have are shown disabled. */
@Composable
fun TransferPartRow(
    part: TransferPart,
    pkg: ActivityPackage,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    detail: String? = null,
) {
    val available = pkg.has(part)
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked && available, enabled = available, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked && available, onCheckedChange = null, enabled = available, modifier = Modifier.padding(end = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(part.label, color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                detail ?: partSummary(part, pkg),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

fun partSummary(part: TransferPart, pkg: ActivityPackage): String {
    if (!pkg.has(part)) return "None"
    val count = pkg.count(part)
    return when (part) {
        TransferPart.GPS_POINTS -> "${String.format(Locale.getDefault(), "%,d", count)} points"
        TransferPart.HEART_RATE -> "${String.format(Locale.getDefault(), "%,d", count)} samples"
        TransferPart.INTERVALS -> "$count sections"
        TransferPart.WEATHER -> pkg.weather?.temperatureC?.let { "%.0f °C".format(Locale.getDefault(), it) } ?: "Included"
        TransferPart.GEAR -> pkg.gear.joinToString { it.name }
        TransferPart.ROUTE -> pkg.route?.name.orEmpty().ifEmpty { "Unnamed route" }
    }
}

fun formatSize(bytes: Int): String = when {
    bytes < 1_000 -> "$bytes B"
    bytes < 1_000_000 -> String.format(Locale.getDefault(), "%.1f kB", bytes / 1_000.0)
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_000_000.0)
}

internal val SamplePackage = ActivityPackage(
    activity = TransferActivity(
        type = ActivityType.RUN,
        startTime = 1_700_000_000_000,
        endTime = 1_700_001_800_000,
        durationMs = 1_800_000,
        distanceMeters = 5_230.0,
        avgHeartRate = 152,
        calories = 410.0,
    ),
)

@Preview(showBackground = true)
@Composable
private fun TransferSummaryCardPreview() {
    GuruTheme {
        Column(Modifier.padding(16.dp)) {
            TransferSummaryCard(SamplePackage, UnitSystem.METRIC)
            TransferPartRow(TransferPart.GPS_POINTS, SamplePackage, checked = true, onCheckedChange = {})
        }
    }
}

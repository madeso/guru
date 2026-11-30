package com.madeso.guru.ui.duplicates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.ui.common.formatDateTime
import com.madeso.guru.ui.detail.DuplicateLink
import com.madeso.guru.ui.theme.GuruTheme

/** Marks an activity row that may duplicate another activity; opens the compare screen. */
@Composable
fun PotentialDuplicateChip(onClick: () -> Unit, modifier: Modifier = Modifier) {
    AssistChip(
        onClick = onClick,
        label = { Text("Potential duplicate") },
        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
        colors = AssistChipDefaults.assistChipColors(
            labelColor = MaterialTheme.colorScheme.tertiary,
            leadingIconContentColor = MaterialTheme.colorScheme.tertiary,
        ),
        modifier = modifier,
    )
}

/** Detail screen card for one potential duplicate pair. */
@Composable
fun DuplicateCard(link: DuplicateLink, onCompare: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                Text("Potential duplicate", style = MaterialTheme.typography.titleMedium)
            }
            val other = link.other
            Text(
                if (other == null) {
                    "Overlaps another activity by ${link.pair.overlapPercent}%."
                } else {
                    "Overlaps the ${other.type.label.lowercase()} ${formatDateTime(other.startTime)} by ${link.pair.overlapPercent}%."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Nothing changes until you choose: compare them, then merge them or keep both.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onCompare) { Text("Compare") }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PotentialDuplicateChipPreview() {
    GuruTheme { PotentialDuplicateChip(onClick = {}) }
}

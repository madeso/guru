package com.madeso.guru.ui.gear

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.GearEntity
import com.madeso.guru.data.db.GearUsage
import com.madeso.guru.domain.Formatters
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.GearKind
import com.madeso.guru.ui.icons.vector
import com.madeso.guru.domain.UnitSystem

val GearKind.icon: ImageVector
    get() = when (this) {
        GearKind.SHOES -> Icons.Filled.Hiking
        GearKind.BIKE -> Icons.Filled.PedalBike
        GearKind.OTHER -> Icons.Filled.Backpack
    }

val GearUsage.kind: GearKind get() = GearKind.fromName(gear.kind)

/** The icon chosen for this gear, or its kind's icon. */
val GearEntity.image: ImageVector get() = DisplayIcon.fromStored(icon)?.vector ?: GearKind.fromName(kind).icon

val GearUsage.icon: ImageVector get() = gear.image

/** Card on the start screen showing the selected gear; tapping it opens [GearSelectionDialog]. */
@Composable
fun GearPicker(
    gear: List<GearUsage>,
    selected: Set<Long>,
    units: UnitSystem,
    onSelect: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf(false) }
    val chosen = gear.filter { it.gear.id in selected }
    OutlinedCard(onClick = { editing = true }, enabled = gear.isNotEmpty(), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                chosen.singleOrNull()?.icon ?: Icons.Filled.Backpack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Gear", style = MaterialTheme.typography.labelMedium)
                Text(
                    when {
                        gear.isEmpty() -> "No gear added yet (Settings → Gear)"
                        chosen.isEmpty() -> "None"
                        else -> chosen.joinToString { it.gear.name }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (gear.isNotEmpty()) Icon(Icons.Filled.Edit, contentDescription = "Choose gear")
        }
    }
    if (editing) {
        GearSelectionDialog(
            gear = gear,
            selected = selected,
            units = units,
            onDismiss = { editing = false },
            onConfirm = {
                onSelect(it)
                editing = false
            },
        )
    }
}

/** Multi-select dialog of [gear], showing the current total distance of each item. */
@Composable
fun GearSelectionDialog(
    gear: List<GearUsage>,
    selected: Set<Long>,
    units: UnitSystem,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    var current by remember(selected) { mutableStateOf(selected) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gear used") },
        text = {
            if (gear.isEmpty()) {
                Text("Add shoes, bikes and other gear under Settings → Gear.")
            } else {
                LazyColumn {
                    items(gear, key = { it.gear.id }) { item ->
                        val id = item.gear.id
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { current = if (id in current) current - id else current + id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = id in current, onCheckedChange = null)
                            Spacer(Modifier.size(12.dp))
                            Icon(item.icon, contentDescription = null, Modifier.size(20.dp))
                            Spacer(Modifier.size(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.gear.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    Formatters.distance(item.totalDistanceMeters, units) +
                                        if (item.gear.retired) " • Retired" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(current) }, enabled = gear.isNotEmpty()) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

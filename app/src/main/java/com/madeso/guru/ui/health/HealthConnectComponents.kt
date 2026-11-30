package com.madeso.guru.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthDeleteBehavior
import com.madeso.guru.domain.HealthSync
import com.madeso.guru.ui.common.formatDateTime

/** Whether deleting should also remove the Health Connect copy, given the user's choice when asked. */
fun HealthDeleteBehavior.removesFromHealthConnect(askedChoice: Boolean): Boolean = when (this) {
    HealthDeleteBehavior.ASK -> askedChoice
    HealthDeleteBehavior.DELETE -> true
    HealthDeleteBehavior.KEEP -> false
}

/** Delete dialog content explaining, or asking, what happens to data already in Health Connect. */
@Composable
fun HealthConnectDeleteChoice(behavior: HealthDeleteBehavior, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    when (behavior) {
        HealthDeleteBehavior.ASK -> Row(
            Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Text("Also delete from Health Connect", Modifier.padding(start = 12.dp))
        }
        HealthDeleteBehavior.DELETE -> Text("The copy in Health Connect is deleted too.")
        HealthDeleteBehavior.KEEP -> Text("The copy in Health Connect is kept.")
    }
}

private fun typeLabels(types: String): String =
    types.split(',').mapNotNull { name -> HealthDataType.entries.firstOrNull { it.name == name }?.label }
        .joinToString()

@Composable
/** [onGetRoute], when not null, asks Health Connect for the route of an imported workout that came without one. */
fun HealthConnectCard(
    sync: HealthSyncEntity?,
    canSync: Boolean,
    onSync: () -> Unit,
    onRemove: () -> Unit,
    onGetRoute: (() -> Unit)? = null,
    /** For imported workouts: pick another app's version of the same workout. */
    onChooseSource: (() -> Unit)? = null,
    /** For imported workouts: read the workout from Health Connect again, to get data added since. */
    onReimport: (() -> Unit)? = null,
    /** The activity's current type; the fallback-to-Other warning goes away once the user picks another. */
    activityType: ActivityType? = null,
) {
    val imported = sync?.direction == HealthSyncEntity.IMPORTED
    val synced = sync?.direction == HealthSyncEntity.EXPORTED && sync.status == HealthSyncEntity.SYNCED
    val failed = sync?.status == HealthSyncEntity.FAILED
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Health Connect", style = MaterialTheme.typography.titleSmall)
            val (status, isError) = when {
                sync == null -> "Not shared" to false
                imported -> "Imported from ${sync.sourceApp ?: "another app"}" to false
                failed -> "Sync failed: ${sync.error ?: "unknown error"}" to true
                else -> "Shared ${formatDateTime(sync.syncedAt)}" to false
            }
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            if (imported) {
                // What the source app recorded, so a mismatched type is easy to spot.
                val sourceType = sync.sourceExerciseType
                val details = listOfNotNull(
                    sourceType?.let { "Recorded as ${HealthSync.exerciseTypeName(it)}" },
                    sync.sourceTitle?.let { "\u201c$it\u201d" },
                )
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                }
                sync.sourceDevice?.let { Text("Device: $it", style = MaterialTheme.typography.bodySmall) }
                HealthSync.decodeParts(sync.sourceParts).takeIf { it.isNotEmpty() }?.let { parts ->
                    Text("Combined: ${HealthSync.describeParts(parts)}", style = MaterialTheme.typography.bodySmall)
                }
                sourceType?.takeIf { activityType == ActivityType.fallback }?.let { HealthSync.importWarning(it) }?.let { warning ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = "Warning",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp).padding(top = 2.dp),
                        )
                        Text(
                            "$warning. Pick the right type with Edit activity.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                }
            }
            if (sync != null && sync.types.isNotEmpty() && !failed) {
                Text(
                    typeLabels(sync.types),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onGetRoute != null) {
                val requested = sync?.routeRequestedAt
                Text(
                    if (requested != null) {
                        "You asked for the route ${formatDateTime(requested)}, but Health Connect didn't share one. " +
                            "The workout may have no route, or you can try again."
                    } else {
                        "Health Connect shares routes from other apps only after you agree, so this workout was " +
                            "imported without its route."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!imported && !canSync) {
                Text(
                    "Turn on sharing of exercise sessions in Settings → Health Connect to sync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
            if (onReimport != null) TextButton(onClick = onReimport) { Text("Import again") }
            if (onChooseSource != null) TextButton(onClick = onChooseSource) { Text("Choose source") }
            if (onGetRoute != null) TextButton(onClick = onGetRoute) { Text("Get route") }
            if (synced) TextButton(onClick = onRemove) { Text("Remove") }
            if (!imported) {
                TextButton(onClick = onSync, enabled = canSync) { Text(if (synced) "Sync again" else "Sync now") }
            }
        }
    }
}

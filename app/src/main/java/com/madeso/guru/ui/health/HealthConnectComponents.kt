package com.madeso.guru.ui.health

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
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
import com.madeso.guru.domain.HealthDataType
import com.madeso.guru.domain.HealthDeleteBehavior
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
            if (onGetRoute != null) TextButton(onClick = onGetRoute) { Text("Get route") }
            if (synced) TextButton(onClick = onRemove) { Text("Remove") }
            if (!imported) {
                TextButton(onClick = onSync, enabled = canSync) { Text(if (synced) "Sync again" else "Sync now") }
            }
        }
    }
}

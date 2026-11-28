package com.madeso.guru.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.data.db.HealthSyncEntity
import com.madeso.guru.domain.ActivityDeletion
import com.madeso.guru.domain.DeleteChoice
import com.madeso.guru.domain.HealthDeleteBehavior
import com.madeso.guru.domain.HealthLink
import com.madeso.guru.ui.theme.GuruTheme

/** How the stored sync state links an activity to Health Connect. */
fun HealthSyncEntity?.toHealthLink(): HealthLink = when {
    this == null -> HealthLink.None
    direction == HealthSyncEntity.IMPORTED -> HealthLink.Imported(sourceApp ?: "another app")
    else -> HealthLink.Exported(hasCopy = recordIds.isNotEmpty())
}

/**
 * Lets the user choose exactly what to delete: the activity in Guru, Guru's copy in Health Connect, or
 * only the link between them. Options that don't apply are disabled with the reason, and a summary says
 * what happens now and on the next export and import.
 */
@Composable
fun DeleteActivityDialog(
    link: HealthLink,
    behavior: HealthDeleteBehavior,
    onDismiss: () -> Unit,
    onConfirm: (DeleteChoice) -> Unit,
) {
    val canDeleteThere = ActivityDeletion.canDeleteFromHealthConnect(link)
    var fromGuru by rememberSaveable { mutableStateOf(true) }
    var fromHealthConnect by rememberSaveable { mutableStateOf(canDeleteThere && behavior == HealthDeleteBehavior.DELETE) }
    var unlink by rememberSaveable { mutableStateOf(false) }
    val choice = DeleteChoice(fromGuru, fromHealthConnect, unlink)
    val effective = ActivityDeletion.effective(link, choice)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete activity") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Choose what to delete.", style = MaterialTheme.typography.bodyMedium)
                OptionRow(
                    title = "Delete from Guru",
                    description = "Removes the activity, its track, heart rate and gear links from this phone.",
                    checked = fromGuru,
                    enabled = true,
                    onCheckedChange = { fromGuru = it },
                )
                OptionRow(
                    title = "Delete from Health Connect",
                    description = ActivityDeletion.healthConnectUnavailableReason(link)
                        ?: "Deletes the workout and the other records Guru shared with Health Connect.",
                    checked = effective.fromHealthConnect,
                    enabled = canDeleteThere,
                    onCheckedChange = { fromHealthConnect = it },
                )
                OptionRow(
                    title = "Only forget the Health Connect link",
                    description = when {
                        link == HealthLink.None -> "Not linked to Health Connect."
                        !ActivityDeletion.canUnlink(link, choice) -> "Included when deleting from Guru or Health Connect."
                        else -> "Keeps the activity in Guru and in Health Connect, but Guru no longer treats them as the same."
                    },
                    checked = effective.unlink,
                    enabled = ActivityDeletion.canUnlink(link, choice),
                    onCheckedChange = { unlink = it },
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("What happens", style = MaterialTheme.typography.titleSmall)
                for (outcome in ActivityDeletion.outcomes(link, choice)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(
                            outcome.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(96.dp),
                        )
                        Text(
                            outcome.text,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (outcome.important) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (outcome.important) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    "Export means Export to Health Connect in the Health Connect settings, and import means Import " +
                        "from Health Connect. Automatic sync only exports activities as they finish, so it never " +
                        "changes this one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = {
            val enabled = !ActivityDeletion.isEmpty(link, choice)
            TextButton(onClick = { onConfirm(effective) }, enabled = enabled) {
                Text(
                    if (effective.fromGuru || effective.fromHealthConnect) "Delete" else "Forget link",
                    // Disabled buttons keep their own greyed-out color.
                    color = if (enabled) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun OptionRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val alpha = if (enabled) 1f else 0.5f
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            )
        }
    }
}

@Preview
@Composable
private fun DeleteActivityDialogPreview() {
    GuruTheme {
        DeleteActivityDialog(HealthLink.Exported(hasCopy = true), HealthDeleteBehavior.ASK, onDismiss = {}, onConfirm = {})
    }
}

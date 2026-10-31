package com.madeso.guru.ui.common

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.export.GpxDocument

/** Result of reading or importing a GPX file, shown once as a toast; [openId] is opened afterwards. */
data class ImportEvent(val message: String, val openId: Long? = null)

/** Top bar button that lets the user pick a GPX file. */
@Composable
fun ImportGpxButton(onPicked: (Uri) -> Unit) {
    // GPX has no MIME type every file manager agrees on (often application/octet-stream).
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(uri)
    }
    IconButton(onClick = { launcher.launch(arrayOf("*/*")) }) {
        Icon(Icons.Filled.FileOpen, contentDescription = "Import GPX")
    }
}

/** Shows [event] as a toast, opens its item if any and marks it handled. */
@Composable
fun ImportEventEffect(event: ImportEvent?, onOpen: (Long) -> Unit, onHandled: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(event) {
        if (event != null) {
            Toast.makeText(context, event.message, Toast.LENGTH_LONG).show()
            event.openId?.let(onOpen)
            onHandled()
        }
    }
}

/** Confirms importing [document] as activities; offers routes instead when there are no timestamps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportActivitiesDialog(
    document: GpxDocument,
    onDismiss: () -> Unit,
    onImport: (fallbackType: ActivityType) -> Unit,
    onImportAsRoutes: () -> Unit,
) {
    val timed = document.timedTracks.size
    val untimed = document.tracks.size - timed
    var type by rememberSaveable { mutableStateOf(document.detectedType ?: ActivityType.RUN) }
    var expanded by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import ${document.fileName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (timed == 0) {
                    Text(
                        "This file has no timestamps, so it can't be imported as an activity. " +
                            "You can import it as a planned route instead.",
                    )
                } else {
                    Text(
                        if (timed == 1) {
                            "1 track will be imported as an activity."
                        } else {
                            "$timed tracks will be imported as activities."
                        },
                    )
                    if (untimed > 0) {
                        Text(
                            plural(untimed, "track has", "tracks have") + " no timestamps and will be skipped.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (document.needsType) {
                        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                            OutlinedTextField(
                                value = type.label,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Activity type") },
                                supportingText = { Text("Used for tracks that don't name a type") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                                modifier = Modifier
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth(),
                            )
                            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                                for (entry in ActivityType.entries) {
                                    DropdownMenuItem(
                                        text = { Text(entry.label) },
                                        leadingIcon = { Icon(entry.icon, contentDescription = null) },
                                        onClick = {
                                            type = entry
                                            expanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        "Activities already in Guru (same start time) are skipped. " +
                            "Calories are estimated from your profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            if (timed == 0) {
                TextButton(onClick = onImportAsRoutes) { Text("Import as route") }
            } else {
                TextButton(onClick = { onImport(type) }) { Text("Import") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

fun plural(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

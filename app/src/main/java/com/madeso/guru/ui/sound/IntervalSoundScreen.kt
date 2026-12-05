package com.madeso.guru.ui.sound

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.IntervalSoundKind
import com.madeso.guru.domain.Song
import com.madeso.guru.domain.Songs
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.SectionTitle
import com.madeso.guru.ui.settings.SettingsViewModel
import com.madeso.guru.ui.settings.SwitchSetting

/**
 * The sound at each new interval section: on or off, and either a notification sound picked with Android's sound
 * picker or a melody, built in or the user's own (made in the melody editor).
 */
@Composable
fun IntervalSoundScreen(
    onBack: () -> Unit,
    /** Opens the melody editor; null for a new melody. A built-in melody is edited as a copy. */
    onEditMelody: (String?) -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    DisposableEffect(Unit) { onDispose { Sounds.stop() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // "Default" comes back as the default URI; keep following the phone's default then.
        viewModel.setIntervalNotificationSound(uri?.takeIf { it != Sounds.defaultNotificationUri() }?.toString())
    }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val songs = Songs.all(settings.intervalSongs)

    Scaffold(topBar = { BackTopBar("Interval sound", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SwitchSetting("Play a sound at each new section", settings.intervalSound, onCheckedChange = viewModel::setIntervalSound, test = TestKind.SOUND to { Sounds.playIntervalSound(context, settings) },
            )
            Description("Played when an interval section starts and when the interval is done.")
            Column(Modifier.selectableGroup()) {
                for (kind in IntervalSoundKind.entries) {
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = settings.intervalSoundKind == kind,
                            onClick = { viewModel.setIntervalSoundKind(kind) },
                            role = Role.RadioButton,
                        ).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = settings.intervalSoundKind == kind, onClick = null)
                        Text(kind.label, Modifier.padding(start = 12.dp))
                    }
                }
            }
            HorizontalDivider()
            when (settings.intervalSoundKind) {
                IntervalSoundKind.NOTIFICATION -> {
                    SectionTitle("Notification sound")
                    ListItem(
                        headlineContent = { Text(Sounds.notificationSoundTitle(context, settings.intervalNotificationSound)) },
                        supportingContent = { Text("Tap to choose another sound") },
                        trailingContent = {
                            IconButton(onClick = { Sounds.playNotificationSound(context, settings.intervalNotificationSound) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Test the sound")
                            }
                        },
                        modifier = Modifier.clickable {
                            picker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Interval sound")
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        settings.intervalNotificationSound?.let(Uri::parse) ?: Sounds.defaultNotificationUri(),
                                    ),
                            )
                        },
                    )
                    Description("Any of the phone's notification sounds, chosen in Android's sound picker.")
                }
                IntervalSoundKind.MELODY -> {
                    SectionTitle("Melody")
                    Column(Modifier.selectableGroup()) {
                        for (song in songs) {
                            MelodyRow(
                                song = song,
                                selected = song.id == settings.intervalMelody,
                                onSelect = { viewModel.setIntervalMelody(song.id) },
                                onPlay = { Sounds.playSong(song) },
                                onEdit = { onEditMelody(song.id) },
                                onDelete = { deleting = song.id },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onEditMelody(null) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("New", Modifier.padding(start = 8.dp))
                        }
                        OutlinedButton(onClick = {
                            val id = viewModel.addRandomSong()
                            viewModel.setIntervalMelody(id)
                        }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Shuffle, contentDescription = null)
                            Text("Random", Modifier.padding(start = 8.dp))
                        }
                    }
                    Description(
                        "Random makes a new melody of 3 to 5 tones and chooses it; play it, and edit it if you like. " +
                            "Built-in melodies are edited as a copy.",
                    )
                }
            }
        }
    }

    deleting?.let { id ->
        val song = songs.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete melody?") },
            text = { Text("\"${song?.name ?: "Melody"}\" is deleted. If intervals use it, they play ${Songs.BUILT_IN.first().name} instead.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSong(id)
                    deleting = null
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MelodyRow(song: Song, selected: Boolean, onSelect: () -> Unit, onPlay: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(song.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                describe(song),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${song.name}") }
        IconButton(onClick = onEdit) {
            Icon(if (song.isBuiltIn) Icons.Filled.ContentCopy else Icons.Filled.Edit, contentDescription = if (song.isBuiltIn) "Copy and edit" else "Edit")
        }
        if (!song.isBuiltIn) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
    }
}

private fun describe(song: Song): String {
    val notes = song.tracks.sumOf { it.notes.size }
    return listOfNotNull(
        "Built in".takeIf { song.isBuiltIn },
        if (notes == 1) "1 note" else "$notes notes",
        if (song.tracks.size == 1) "1 track" else "${song.tracks.size} tracks",
        "${song.bpm} bpm",
    ).joinToString(" · ")
}

/** For the Voice and Intervals screens: what the interval sound is, e.g. "Melody: Chime". */
fun intervalSoundSummary(context: android.content.Context, settings: com.madeso.guru.data.settings.AppSettings): String = when {
    !settings.intervalSound -> "Off"
    settings.intervalSoundKind == IntervalSoundKind.MELODY ->
        "Melody: " + (Songs.find(settings.intervalMelody, settings.intervalSongs) ?: Songs.BUILT_IN.first()).name
    else -> "Notification sound: " + Sounds.notificationSoundTitle(context, settings.intervalNotificationSound)
}

/** An icon for the interval sound entry. */
val IntervalSoundIcon = Icons.Filled.MusicNote

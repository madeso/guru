package com.madeso.guru.ui.sound

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.Song
import com.madeso.guru.domain.Songs
import com.madeso.guru.domain.SoundKind
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.SettingsViewModel

/**
 * Every melody, built in and the user's own, shared by all [SoundUse]s: play, edit (built-in ones as a copy),
 * delete, and make new or random ones. Each row says where the melody is chosen.
 */
@Composable
fun MelodiesScreen(
    onBack: () -> Unit,
    /** Opens the melody editor; null for a new melody. */
    onEditMelody: (String?) -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val songs = Songs.all(settings.songs)
    DisposableEffect(Unit) { onDispose { Sounds.stop() } }

    Scaffold(topBar = { BackTopBar("Melodies", onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Description(
                "Melodies can be played at each new interval section, when a goal is reached, at each " +
                    "encouragement and at Home again reminders; choose which under each one's sound. Built-in melodies are edited as a copy.",
            )
            for ((index, song) in songs.withIndex()) {
                if (index > 0) HorizontalDivider()
                MelodyRow(
                    song = song,
                    usedFor = usedFor(settings, song),
                    onPlay = { Sounds.playSong(song) },
                    onEdit = { onEditMelody(song.id) },
                    onDelete = { deleting = song.id },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { onEditMelody(null) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text("New", Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = { viewModel.addRandomSong() }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Shuffle, contentDescription = null)
                    Text("Random", Modifier.padding(start = 8.dp))
                }
            }
            Description("Random adds a new melody of 3 to 5 tones; play it, and edit it if you like.")
        }
    }

    deleting?.let { id ->
        val song = songs.firstOrNull { it.id == id }
        val used = song?.let { usedFor(settings, it) }.orEmpty()
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete melody?") },
            text = {
                Text(
                    "\"${song?.name ?: "Melody"}\" is deleted." +
                        if (used.isEmpty()) "" else " ${used.joinToString(", ")} will play ${Songs.BUILT_IN.first().name} instead.",
                )
            },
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

/** The sounds that have [song] as their melody, e.g. "Interval sound". */
private fun usedFor(settings: AppSettings, song: Song): List<String> = SoundUse.entries.filter { use ->
    val sound = settings.alertSound(use)
    sound.kind == SoundKind.MELODY && sound.melody == song.id
}.map { it.title }

@Composable
private fun MelodyRow(song: Song, usedFor: List<String>, onPlay: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(song.name, style = MaterialTheme.typography.bodyLarge)
            Text(describeSong(song), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (usedFor.isNotEmpty()) {
                Text(
                    "Used as " + usedFor.joinToString(", ") { it.lowercase() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${song.name}") }
        IconButton(onClick = onEdit) {
            Icon(
                if (song.isBuiltIn) Icons.Filled.ContentCopy else Icons.Filled.Edit,
                contentDescription = if (song.isBuiltIn) "Copy and edit ${song.name}" else "Edit ${song.name}",
            )
        }
        if (!song.isBuiltIn) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete ${song.name}") }
    }
}

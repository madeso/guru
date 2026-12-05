package com.madeso.guru.ui.sound

import android.app.Activity
import android.content.Context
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import com.madeso.guru.ui.common.TestKind
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.SectionTitle
import com.madeso.guru.ui.settings.SettingsViewModel
import com.madeso.guru.ui.settings.SwitchSetting

/**
 * The sound one [SoundUse] plays: on or off, and a short beep, a notification sound picked with Android's sound
 * picker, or a melody, built in or the user's own (managed on [MelodiesScreen]).
 */
@Composable
fun AlertSoundScreen(
    use: SoundUse,
    onBack: () -> Unit,
    /** Opens the melody editor; null id for a new melody. A built-in melody is edited as a copy. */
    onEditMelody: (id: String?) -> Unit,
    onOpenMelodies: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sound = settings.alertSound(use)
    DisposableEffect(Unit) { onDispose { Sounds.stop() } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        // "Default" comes back as the default URI; keep following the phone's default then.
        viewModel.setNotificationSound(use, uri?.takeIf { it != Sounds.defaultNotificationUri() }?.toString())
    }

    Scaffold(topBar = { BackTopBar(use.title, onBack) }) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SwitchSetting(
                use.switchLabel,
                settings.soundOn(use),
                onCheckedChange = { viewModel.setSoundOn(use, it) },
                test = TestKind.SOUND to { Sounds.play(context, settings, use) },
            )
            Description(use.description)
            Column(Modifier.selectableGroup()) {
                for (kind in SoundKind.CHOICES) {
                    Row(
                        Modifier.fillMaxWidth().selectable(
                            selected = sound.kind == kind,
                            onClick = { viewModel.setSoundKind(use, kind) },
                            role = Role.RadioButton,
                        ).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = sound.kind == kind, onClick = null)
                        Text(kind.label, Modifier.padding(start = 12.dp))
                    }
                }
            }
            HorizontalDivider()
            when (sound.kind) {
                SoundKind.BEEP -> Description("A short beep, the same on every phone.")
                SoundKind.NOTIFICATION -> {
                    SectionTitle("Notification sound")
                    ListItem(
                        headlineContent = { Text(Sounds.notificationSoundTitle(context, sound.notificationSound)) },
                        supportingContent = { Text("Tap to choose another sound") },
                        trailingContent = {
                            IconButton(onClick = { Sounds.playNotificationSound(context, sound.notificationSound) }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Test the sound")
                            }
                        },
                        modifier = Modifier.clickable {
                            picker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, use.title)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                    .putExtra(
                                        RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                        sound.notificationSound?.let(Uri::parse) ?: Sounds.defaultNotificationUri(),
                                    ),
                            )
                        },
                    )
                    Description("Any of the phone's notification sounds, chosen in Android's sound picker.")
                }
                SoundKind.MELODY -> {
                    SectionTitle("Melody")
                    Column(Modifier.selectableGroup()) {
                        for (song in Songs.all(settings.songs)) {
                            MelodyChoiceRow(
                                song = song,
                                selected = song.id == sound.melody,
                                onSelect = { viewModel.setMelody(use, song.id) },
                                onPlay = { Sounds.playSong(song) },
                                onEdit = { onEditMelody(song.id) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { onEditMelody(null) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("New", Modifier.padding(start = 8.dp))
                        }
                        OutlinedButton(onClick = { viewModel.setMelody(use, viewModel.addRandomSong()) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Shuffle, contentDescription = null)
                            Text("Random", Modifier.padding(start = 8.dp))
                        }
                    }
                    Description(
                        "New and Random make a melody and choose it here. Built-in melodies are edited as a copy. " +
                            "The melodies are shared by intervals, goals, encouragement and Home again reminders.",
                    )
                    ListItem(
                        headlineContent = { Text("Melodies") },
                        supportingContent = { Text("Rename, delete and see where each melody is used") },
                        leadingContent = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                        modifier = Modifier.clickable(onClick = onOpenMelodies),
                    )
                }
            }
        }
    }
}

@Composable
private fun MelodyChoiceRow(song: Song, selected: Boolean, onSelect: () -> Unit, onPlay: () -> Unit, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onSelect, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(song.name, style = MaterialTheme.typography.bodyLarge)
            Text(describeSong(song), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onPlay) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${song.name}") }
        IconButton(onClick = onEdit) {
            Icon(
                if (song.isBuiltIn) Icons.Filled.ContentCopy else Icons.Filled.Edit,
                contentDescription = if (song.isBuiltIn) "Copy and edit ${song.name}" else "Edit ${song.name}",
            )
        }
    }
}

/** E.g. "Built in · 4 notes · 1 track · 120 bpm". */
internal fun describeSong(song: Song): String {
    val notes = song.tracks.sumOf { it.notes.size }
    return listOfNotNull(
        "Built in".takeIf { song.isBuiltIn },
        if (notes == 1) "1 note" else "$notes notes",
        if (song.tracks.size == 1) "1 track" else "${song.tracks.size} tracks",
        "${song.bpm} bpm",
    ).joinToString(" · ")
}

/** What [use] plays, e.g. "Melody: Chime", or "Off". */
fun soundSummary(context: Context, settings: AppSettings, use: SoundUse): String =
    if (!settings.soundOn(use)) "Off" else soundChoice(context, settings, use)

/** What [use] plays when on, whether or not it is. */
fun soundChoice(context: Context, settings: AppSettings, use: SoundUse): String {
    val sound = settings.alertSound(use)
    return when (sound.kind) {
        SoundKind.BEEP -> "Short beep"
        SoundKind.MELODY -> "Melody: " + (Songs.find(sound.melody, settings.songs) ?: Songs.BUILT_IN.first()).name
        SoundKind.NOTIFICATION -> "Notification sound: " + Sounds.notificationSoundTitle(context, sound.notificationSound)
    }
}

/** A settings row opening [use]'s sound screen. */
@Composable
fun SoundChoiceItem(settings: AppSettings, use: SoundUse, onOpen: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        headlineContent = { Text(use.title) },
        supportingContent = { Text(soundChoice(context, settings, use)) },
        leadingContent = { Icon(Icons.Filled.MusicNote, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onOpen),
    )
}

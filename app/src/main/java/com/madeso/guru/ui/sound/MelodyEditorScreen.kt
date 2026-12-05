package com.madeso.guru.ui.sound

import androidx.compose.ui.text.style.TextOverflow
import com.madeso.guru.domain.ScaleType
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import com.madeso.guru.ui.common.MenuAction
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.OutlinedCard
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.madeso.guru.domain.Envelope
import com.madeso.guru.domain.Song
import com.madeso.guru.domain.Songs
import com.madeso.guru.domain.Synth
import com.madeso.guru.domain.SynthTrack
import com.madeso.guru.domain.Waveform
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.BackTopBar
import com.madeso.guru.ui.settings.Description
import com.madeso.guru.ui.settings.SectionTitle
import kotlin.math.roundToInt

/** Note lengths to place, in steps (sixteenths), with their names. */
private val NOTE_LENGTHS = listOf(1 to "1/16", 2 to "1/8", 3 to "3/16", 4 to "1/4", 8 to "1/2", 16 to "1")

private val CELL_WIDTH = 26.dp
private val CELL_HEIGHT = 20.dp
private val KEY_WIDTH = 44.dp

/**
 * Edits a melody: play it, the song and track settings (each on its own screen, summed up here), and the notes on a
 * piano roll. The song and track screens edit this screen's draft through the same [MelodyEditorViewModel].
 */
@Composable
fun MelodyEditorScreen(
    onDone: () -> Unit,
    onOpenSong: () -> Unit,
    onOpenTrack: (index: Int) -> Unit,
    viewModel: MelodyEditorViewModel = viewModel(factory = MelodyEditorViewModel.Factory),
) {
    val song by viewModel.song.collectAsStateWithLifecycle()
    val dirty by viewModel.dirty.collectAsStateWithLifecycle()
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = dirty) { confirmLeave = true }
    Scaffold(
        topBar = {
            BackTopBar(
                if (viewModel.isNew) "New melody" else "Edit melody",
                onBack = { if (dirty) confirmLeave = true else onDone() },
                menu = listOf(
                    MenuAction("Random melody", Icons.Filled.Shuffle, onClick = viewModel::randomize),
                    MenuAction("Stop playing", Icons.Filled.Stop, onClick = Sounds::stop),
                ),
                actions = {
                    IconButton(onClick = viewModel::play, enabled = song != null) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play") }
                    TextButton(onClick = { viewModel.save(onDone) }, enabled = song != null) { Text("Save") }
                },
            )
        },
    ) { padding ->
        val current = song
        if (current == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        MelodyEditor(current, viewModel, onOpenSong, onOpenTrack, Modifier.padding(padding))
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Discard changes?") },
            text = { Text("The changes to this melody aren't saved.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onDone()
                }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun MelodyEditor(
    song: Song,
    viewModel: MelodyEditorViewModel,
    onOpenSong: () -> Unit,
    onOpenTrack: (Int) -> Unit,
    modifier: Modifier,
) {
    var trackIndex by rememberSaveable { mutableIntStateOf(0) }
    val selected = trackIndex.coerceIn(0, song.tracks.lastIndex)
    var noteLength by rememberSaveable { mutableIntStateOf(2) }
    // No page scrolling: the piano roll takes the rest of the screen and scrolls itself.
    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SettingsSummary(title = song.name.ifBlank { "Melody" }, summary = songSummary(song), editLabel = "Edit song settings", onEdit = onOpenSong)
        PrimaryScrollableTabRow(selectedTabIndex = selected, edgePadding = 0.dp) {
            song.tracks.forEachIndexed { index, track ->
                Tab(selected = index == selected, onClick = { trackIndex = index }, text = { Text(trackTitle(track, index)) })
            }
            Tab(selected = false, onClick = { trackIndex = viewModel.addTrack() }, icon = { Icon(Icons.Filled.Add, contentDescription = "Add track") })
        }
        val track = song.tracks[selected]
        SettingsSummary(
            title = trackTitle(track, selected),
            summary = trackSummary(track),
            editLabel = "Edit track settings",
            onEdit = { onOpenTrack(selected) },
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Note", style = MaterialTheme.typography.labelLarge)
            for ((steps, label) in NOTE_LENGTHS) {
                FilterChip(selected = noteLength == steps, onClick = { noteLength = steps }, label = { Text(label) })
            }
        }
        PianoRoll(song, selected, Modifier.weight(1f)) { pitch, step ->
            viewModel.toggleNote(selected, pitch, step, noteLength)?.let { viewModel.preview(selected, it) }
        }
        Text(
            "Tap to add a note, tap a note to remove it. Other tracks are faded.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A group of settings shown as a label describing them, opening their own screen. */
@Composable
private fun SettingsSummary(title: String, summary: String, editLabel: String, onEdit: () -> Unit) {
    OutlinedCard(onClick = onEdit, modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$editLabel: $title. $summary" }) {
        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.padding(8.dp).size(20.dp))
        }
    }
}

private fun trackTitle(track: SynthTrack, index: Int) = track.name.ifBlank { "Track ${index + 1}" }

/** E.g. "140 bpm · 3 beats · 1.4 seconds · D minor · 2 tracks"; the scale only when one is set. */
internal fun songSummary(song: Song): String {
    val beats = song.steps / Synth.STEPS_PER_BEAT
    return listOfNotNull(
        "${song.bpm} bpm",
        if (beats == 1) "1 beat" else "$beats beats",
        "%.1f seconds".format(Synth.durationSeconds(song)),
        song.scale.label.takeIf { song.scale.isLimited },
        if (song.tracks.size == 1) "1 track" else "${song.tracks.size} tracks",
    ).joinToString(" · ")
}

/** E.g. "Triangle at 90 % · attack 5 ms, decay 250 ms, sustain 30 %, release 300 ms · 3 notes". */
internal fun trackSummary(track: SynthTrack): String {
    val e = track.envelope
    val notes = track.notes.size
    return listOf(
        "${track.waveform.label} at ${(track.volume * 100).roundToInt()} %",
        "attack ${e.attackMs} ms, decay ${e.decayMs} ms, sustain ${(e.sustain * 100).roundToInt()} %, release ${e.releaseMs} ms",
        if (notes == 1) "1 note" else "$notes notes",
    ).joinToString(" · ")
}

/** The song's own settings: name, tempo, length and scale, one line each. Edits the melody editor's draft. */
@Composable
fun MelodySongScreen(onBack: () -> Unit, viewModel: MelodyEditorViewModel) {
    val song by viewModel.song.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar("Song settings", onBack, actions = { PlayButton(viewModel) }) }) { padding ->
        val current = song ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            OutlinedTextField(
                value = current.name,
                onValueChange = viewModel::rename,
                label = { Text("Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
            Stepper(
                label = "Tempo",
                value = "${current.bpm} bpm",
                onLess = { viewModel.setBpm(current.bpm - BPM_STEP) },
                onMore = { viewModel.setBpm(current.bpm + BPM_STEP) },
                canLess = current.bpm > Synth.MIN_BPM,
                canMore = current.bpm < Synth.MAX_BPM,
            )
            val beats = current.steps / Synth.STEPS_PER_BEAT
            Stepper(
                label = "Length",
                value = if (beats == 1) "1 beat" else "$beats beats",
                onLess = { viewModel.setSteps(current.steps - Synth.STEPS_PER_BEAT) },
                onMore = { viewModel.setSteps(current.steps + Synth.STEPS_PER_BEAT) },
                canLess = current.steps > Songs.MIN_STEPS,
                canMore = current.steps < Songs.MAX_STEPS,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Scale", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                if (current.scale.isLimited) {
                    Dropdown((0..11).toList(), current.scale.root, Synth::pitchClassName) { viewModel.setScale(current.scale.copy(root = it)) }
                }
                Dropdown(ScaleType.entries, current.scale.type, { it.label }) { viewModel.setScale(current.scale.copy(type = it)) }
            }
            val outside = viewModel.outOfScale(current)
            if (outside > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (outside == 1) "1 note is outside the scale" else "$outside notes are outside the scale",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::fitToScale) { Text("Fit to scale") }
                }
            }
            Description(
                "%.1f seconds. A beat is four columns of the roll. Shortening cuts off notes past the end; ".format(Synth.durationSeconds(current)) +
                    "a scale limits the roll's rows and Random to its notes.",
            )
        }
    }
}

private const val BPM_STEP = 5

/** One setting on one line: its label, then − value +. */
@Composable
private fun Stepper(label: String, value: String, onLess: () -> Unit, onMore: () -> Unit, canLess: Boolean, canMore: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onLess, enabled = canLess) { Icon(Icons.Filled.Remove, contentDescription = "Less $label".lowercase()) }
        Text(value, modifier = Modifier.width(80.dp), textAlign = TextAlign.Center)
        IconButton(onClick = onMore, enabled = canMore) { Icon(Icons.Filled.Add, contentDescription = "More $label".lowercase()) }
    }
}

@Composable
private fun <T> Dropdown(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.padding(start = 8.dp)) {
        OutlinedButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text(label(selected), maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            for (option in options) {
                DropdownMenuItem(text = { Text(label(option)) }, onClick = {
                    expanded = false
                    onSelect(option)
                })
            }
        }
    }
}

/** One track's sound: name, waveform, volume and envelope, or removing it. Edits the melody editor's draft. */
@Composable
fun MelodyTrackScreen(index: Int, onBack: () -> Unit, viewModel: MelodyEditorViewModel) {
    val song by viewModel.song.collectAsStateWithLifecycle()
    val track = song?.tracks?.getOrNull(index)
    // Gone, e.g. removed: back to the editor.
    LaunchedEffect(song != null && track == null) { if (song != null && track == null) onBack() }
    var confirmRemove by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            BackTopBar(
                track?.let { trackTitle(it, index) } ?: "Track",
                onBack,
                menu = if ((song?.tracks?.size ?: 0) > 1) {
                    listOf(MenuAction("Remove track", Icons.Filled.Delete, destructive = true) { confirmRemove = true })
                } else {
                    emptyList()
                },
                actions = { PlayButton(viewModel) },
            )
        },
    ) { padding ->
        track ?: return@Scaffold
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Description(trackSummary(track))
            TrackSettings(track) { change -> viewModel.updateTrack(index, change) }
        }
    }
    if (confirmRemove && track != null) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("Remove track?") },
            text = { Text("\u201c${trackTitle(track, index)}\u201d and its ${track.notes.size} notes are removed from the melody.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    viewModel.removeTrack(index)
                    onBack()
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PlayButton(viewModel: MelodyEditorViewModel) {
    IconButton(onClick = viewModel::play) { Icon(Icons.Filled.PlayArrow, contentDescription = "Play the melody") }
}

@Composable
private fun TrackSettings(track: SynthTrack, onChange: ((SynthTrack) -> SynthTrack) -> Unit) {
    OutlinedTextField(
        value = track.name,
        onValueChange = { name -> onChange { it.copy(name = name) } },
        label = { Text("Track name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    SectionTitle("Sound")
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Waveform.entries.forEachIndexed { index, waveform ->
            SegmentedButton(
                selected = track.waveform == waveform,
                onClick = { onChange { it.copy(waveform = waveform) } },
                shape = SegmentedButtonDefaults.itemShape(index, Waveform.entries.size),
                icon = {},
            ) { Text(waveform.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
        }
    }
    Description("Sine is soft, triangle a little brighter, square and saw buzzy; noise has no clear pitch, like a drum.")
    LabeledSlider("Volume", "${(track.volume * 100).roundToInt()} %", track.volume, 0f..1f) { v -> onChange { it.copy(volume = v) } }
    SectionTitle("Envelope")
    val envelope = track.envelope
    fun setEnvelope(change: (Envelope) -> Envelope) = onChange { it.copy(envelope = change(it.envelope)) }
    val maxMs = Envelope.MAX_MS.toFloat()
    LabeledSlider("Attack", "${envelope.attackMs} ms", envelope.attackMs.toFloat(), 0f..maxMs) { v -> setEnvelope { it.copy(attackMs = v.roundToInt()) } }
    LabeledSlider("Decay", "${envelope.decayMs} ms", envelope.decayMs.toFloat(), 0f..maxMs) { v -> setEnvelope { it.copy(decayMs = v.roundToInt()) } }
    LabeledSlider("Sustain", "${(envelope.sustain * 100).roundToInt()} %", envelope.sustain, 0f..1f) { v -> setEnvelope { it.copy(sustain = v) } }
    LabeledSlider("Release", "${envelope.releaseMs} ms", envelope.releaseMs.toFloat(), 0f..maxMs) { v -> setEnvelope { it.copy(releaseMs = v.roundToInt()) } }
    Description("Attack is how fast a note rises, decay how fast it falls to the sustain level, which it keeps while held; release is its fade after.")
}

@Composable
private fun LabeledSlider(label: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = current.coerceIn(range), onValueChange = onChange, valueRange = range)
    }
}

/**
 * Pitches as rows (highest on top, piano keys on the left) and sixteenths as columns, with beat and bar lines.
 * [onTap] gets the pitch and step tapped.
 */
@Composable
private fun PianoRoll(song: Song, selectedTrack: Int, modifier: Modifier = Modifier, onTap: (pitch: Int, step: Int) -> Unit) {
    // With a scale only its notes get rows, plus any note already outside it, marked so it can be fixed.
    val notePitches = song.tracks.flatMap { t -> t.notes.map { it.pitch } }.toSet()
    val pitches = remember(song.scale, notePitches) {
        (Synth.MAX_PITCH downTo Synth.MIN_PITCH).filter { !song.scale.isLimited || song.scale.contains(it) || it in notePitches }
    }
    val rowOf = remember(pitches) { pitches.withIndex().associate { (row, pitch) -> pitch to row } }
    val rows = pitches.size
    val vertical = rememberScrollState()
    val density = LocalDensity.current
    val tap by rememberUpdatedState(onTap)
    // Start scrolled to the notes, or around middle C.
    LaunchedEffect(song.scale) {
        val top = notePitches.maxOrNull() ?: 72
        val row = ((pitches.indexOfFirst { it <= top }.takeIf { it >= 0 } ?: 0) - 2).coerceAtLeast(0)
        vertical.scrollTo(with(density) { (CELL_HEIGHT * row).roundToPx() })
    }
    val primary = MaterialTheme.colorScheme.primary
    val other = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    val blackRow = MaterialTheme.colorScheme.surfaceVariant
    val whiteRow = MaterialTheme.colorScheme.surface
    val outsideRow = MaterialTheme.colorScheme.errorContainer
    val line = MaterialTheme.colorScheme.outlineVariant
    val beatLine = MaterialTheme.colorScheme.outline
    fun outside(pitch: Int) = song.scale.isLimited && !song.scale.contains(pitch)
    Box(
        modifier
            .fillMaxWidth()
            .border(1.dp, line)
            .semantics { contentDescription = "Piano roll" },
    ) {
        Row(Modifier.verticalScroll(vertical)) {
            Column(Modifier.width(KEY_WIDTH)) {
                for (pitch in pitches) {
                    val black = Synth.isBlackKey(pitch)
                    Box(
                        Modifier
                            .size(KEY_WIDTH, CELL_HEIGHT)
                            .background(
                                when {
                                    outside(pitch) -> MaterialTheme.colorScheme.error
                                    black -> MaterialTheme.colorScheme.inverseSurface
                                    else -> MaterialTheme.colorScheme.surface
                                },
                            )
                            .border(0.5.dp, line),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        // Every row is named with a scale (there are few); otherwise the white keys and each C.
                        if (song.scale.isLimited || pitch % 12 == 0 || !black) {
                            Text(
                                Synth.noteName(pitch),
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    outside(pitch) -> MaterialTheme.colorScheme.onError
                                    black -> MaterialTheme.colorScheme.inverseOnSurface
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                    }
                }
            }
            val width: Dp = CELL_WIDTH * song.steps
            Box(Modifier.horizontalScroll(rememberScrollState())) {
                Canvas(
                    Modifier
                        .size(width, CELL_HEIGHT * rows)
                        .pointerInput(song.steps, pitches) {
                            detectTapGestures { offset ->
                                val step = (offset.x / CELL_WIDTH.toPx()).toInt()
                                val row = (offset.y / CELL_HEIGHT.toPx()).toInt()
                                if (step in 0 until song.steps && row in 0 until rows) tap(pitches[row], step)
                            }
                        },
                ) {
                    val cw = CELL_WIDTH.toPx()
                    val ch = CELL_HEIGHT.toPx()
                    pitches.forEachIndexed { row, pitch ->
                        val color = when {
                            outside(pitch) -> outsideRow
                            Synth.isBlackKey(pitch) -> blackRow
                            else -> whiteRow
                        }
                        drawRect(color, Offset(0f, row * ch), Size(size.width, ch))
                        drawLine(line, Offset(0f, row * ch), Offset(size.width, row * ch), 1f)
                    }
                    for (step in 0..song.steps) {
                        val bar = step % (Synth.STEPS_PER_BEAT * 4) == 0
                        val beat = step % Synth.STEPS_PER_BEAT == 0
                        drawLine(
                            if (beat) beatLine else line,
                            Offset(step * cw, 0f),
                            Offset(step * cw, size.height),
                            if (bar) 3f else if (beat) 1.5f else 0.5f,
                        )
                    }
                    song.tracks.forEachIndexed { index, track ->
                        if (index == selectedTrack) return@forEachIndexed
                        for (note in track.notes) rowOf[note.pitch]?.let { drawNote(it, note.start, note.length, cw, ch, other) }
                    }
                    for (note in song.tracks.getOrNull(selectedTrack)?.notes.orEmpty()) {
                        rowOf[note.pitch]?.let { drawNote(it, note.start, note.length, cw, ch, primary) }
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNote(
    row: Int,
    start: Int,
    length: Int,
    cw: Float,
    ch: Float,
    color: androidx.compose.ui.graphics.Color,
) {
    drawRoundRect(color, Offset(start * cw + 1f, row * ch + 2f), Size(length * cw - 2f, ch - 4f), CornerRadius(4f, 4f))
}

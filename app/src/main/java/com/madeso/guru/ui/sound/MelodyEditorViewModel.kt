package com.madeso.guru.ui.sound

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.madeso.guru.GuruApplication
import com.madeso.guru.domain.Song
import com.madeso.guru.domain.Scale
import com.madeso.guru.domain.Songs
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.domain.SynthNote
import com.madeso.guru.domain.SynthTrack
import com.madeso.guru.domain.Synth
import com.madeso.guru.sound.Sounds
import com.madeso.guru.ui.common.guruViewModelFactory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Edits one of the user's melodies as a draft; a built-in one becomes a copy and a missing id a new melody. The
 * draft is kept in saved state, so it survives the process being stopped.
 */
class MelodyEditorViewModel(private val app: GuruApplication, private val handle: SavedStateHandle) : ViewModel() {
    private val settings = app.container.settingsRepository
    private val sourceId: String? = handle.get<String>(ARG_ID)?.takeIf { it.isNotEmpty() }

    private val _song = MutableStateFlow(handle.get<String>(KEY_DRAFT)?.let { Songs.decode(it).firstOrNull() })

    /** Null while loading. */
    val song: StateFlow<Song?> = _song.asStateFlow()

    private val _dirty = MutableStateFlow(handle.get<Boolean>(KEY_DIRTY) ?: false)
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    /** Whether saving adds a melody rather than changing one. */
    var isNew: Boolean = handle.get<Boolean>(KEY_NEW) ?: true
        private set

    init {
        if (_song.value == null) {
            viewModelScope.launch {
                val current = settings.current()
                val source = Songs.find(sourceId, current.songs)
                val newId = Songs.newId(current.songs)
                val song = when {
                    source == null -> Song(newId, "My melody", tracks = listOf(SynthTrack("Lead")))
                    source.isBuiltIn -> source.copy(id = newId, name = "${source.name} copy")
                    else -> source
                }
                isNew = source == null || source.isBuiltIn
                handle[KEY_NEW] = isNew
                set(song, dirty = false)
            }
        }
    }

    private fun set(song: Song, dirty: Boolean = true) {
        _song.value = song
        handle[KEY_DRAFT] = Songs.encode(listOf(song))
        if (dirty) {
            _dirty.value = true
            handle[KEY_DIRTY] = true
        }
    }

    private fun update(change: (Song) -> Song) {
        _song.value?.let { set(change(it)) }
    }

    fun rename(name: String) = update { it.copy(name = name) }

    fun setBpm(bpm: Int) = update { it.copy(bpm = bpm.coerceIn(Synth.MIN_BPM, Synth.MAX_BPM)) }

    /** Changes the length; notes past the end are cut short or removed. */
    fun setSteps(steps: Int) = update { song ->
        val length = steps.coerceIn(Songs.MIN_STEPS, Songs.MAX_STEPS)
        song.copy(
            steps = length,
            tracks = song.tracks.map { track ->
                track.copy(notes = track.notes.filter { it.start < length }.map { it.copy(length = minOf(it.length, length - it.start)) })
            },
        )
    }

    fun updateTrack(index: Int, change: (SynthTrack) -> SynthTrack) = update { song ->
        song.copy(tracks = song.tracks.mapIndexed { i, track -> if (i == index) change(track) else track })
    }

    fun addTrack(): Int {
        var index = 0
        update { song ->
            index = song.tracks.size
            song.copy(tracks = song.tracks + SynthTrack("Track ${song.tracks.size + 1}"))
        }
        return index
    }

    fun removeTrack(index: Int) = update { song ->
        if (song.tracks.size <= 1) song else song.copy(tracks = song.tracks.filterIndexed { i, _ -> i != index })
    }

    /**
     * Tapping the roll: removes [track]'s note covering [pitch] at [step], or adds one [length] steps long there,
     * lengthening the melody when it doesn't fit. Returns the added note, to preview it.
     */
    fun toggleNote(track: Int, pitch: Int, step: Int, length: Int): SynthNote? {
        val song = _song.value ?: return null
        val notes = song.tracks.getOrNull(track)?.notes ?: return null
        val hit = notes.firstOrNull { it.pitch == pitch && step >= it.start && step < it.end }
        if (hit != null) {
            updateTrack(track) { it.copy(notes = it.notes - hit) }
            return null
        }
        val note = SynthNote(pitch, step, length)
        val steps = maxOf(song.steps, (note.end + Synth.STEPS_PER_BEAT - 1) / Synth.STEPS_PER_BEAT * Synth.STEPS_PER_BEAT)
            .coerceAtMost(Songs.MAX_STEPS)
        if (note.end > steps) return null
        set(
            song.copy(
                steps = steps,
                tracks = song.tracks.mapIndexed { i, t -> if (i == track) t.copy(notes = (t.notes + note).sortedBy { it.start }) else t },
            ),
        )
        return note
    }

    /** Replaces the melody with a random one in its scale, keeping its id and name. */
    fun randomize() = update { song -> Songs.random(Random.Default, song.id, song.name, song.scale) }

    fun setScale(scale: Scale) = update { it.copy(scale = scale) }

    /** Notes outside the scale, which the roll marks. */
    fun outOfScale(song: Song): Int =
        if (!song.scale.isLimited) 0 else song.tracks.sumOf { t -> t.notes.count { !song.scale.contains(it.pitch) } }

    /** Moves every note outside the scale to the closest note in it. */
    fun fitToScale() = update { song ->
        song.copy(tracks = song.tracks.map { t -> t.copy(notes = t.notes.map { it.copy(pitch = song.scale.nearest(it.pitch)) }.distinct()) })
    }

    fun play() {
        _song.value?.let(Sounds::playSong)
    }

    /** Plays one note with [track]'s sound. */
    fun preview(track: Int, note: SynthNote) {
        val song = _song.value ?: return
        val sound = song.tracks.getOrNull(track) ?: return
        Sounds.playSong(Song("preview", "", song.bpm, note.length, listOf(sound.copy(notes = listOf(note.copy(start = 0))))))
    }

    /** Saves the melody; a new one also becomes the melody of the sound it was made for ([ARG_FOR]), if any. */
    fun save(onSaved: () -> Unit) {
        val song = _song.value ?: return
        viewModelScope.launch {
            settings.saveSong(song.copy(name = song.name.trim().ifEmpty { "Melody" }))
            if (isNew) SoundUse.fromId(handle.get<String>(ARG_FOR))?.let { settings.setMelody(it, song.id) }
            onSaved()
        }
    }

    override fun onCleared() {
        Sounds.stop()
    }

    companion object {
        const val ARG_ID = "id"

        /** The [SoundUse.id] a new melody is chosen for when saved; empty for none. */
        const val ARG_FOR = "for"
        private const val KEY_DRAFT = "draft"
        private const val KEY_DIRTY = "dirty"
        private const val KEY_NEW = "new"

        val Factory = guruViewModelFactory { app, handle -> MelodyEditorViewModel(app, handle) }
    }
}

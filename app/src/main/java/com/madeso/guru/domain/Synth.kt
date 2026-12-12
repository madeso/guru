package com.madeso.guru.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** A track's oscillator. Stored by [name], so never rename or remove constants. */
enum class Waveform(val label: String) {
    SINE("Sine"),
    SAW("Saw"),
    TRIANGLE("Triangle"),
    SQUARE("Square"),
    NOISE("Noise"),
}

/**
 * How loud a note is over time: it rises to full in [attackMs], decays to [sustain] (0 to 1) in [decayMs], stays
 * there while the note lasts, then fades out in [releaseMs].
 */
data class Envelope(
    val attackMs: Int = 10,
    val decayMs: Int = 150,
    val sustain: Float = 0.6f,
    val releaseMs: Int = 150,
) {
    /** The level [t] seconds after the note started, for a note held [gate] seconds. */
    fun level(t: Double, gate: Double): Double {
        if (t < 0) return 0.0
        if (t < gate) return held(t)
        val release = releaseMs / 1000.0
        if (release <= 0) return 0.0
        val x = (t - gate) / release
        return if (x >= 1) 0.0 else held(gate) * (1 - x)
    }

    private fun held(t: Double): Double {
        val attack = attackMs / 1000.0
        val decay = decayMs / 1000.0
        val sustain = this.sustain.toDouble().coerceIn(0.0, 1.0)
        return when {
            t < attack -> t / attack
            t < attack + decay -> 1 - (1 - sustain) * (t - attack) / decay
            else -> sustain
        }
    }

    companion object {
        const val MAX_MS = 2_000
    }
}

/** A note: MIDI [pitch] (60 = middle C), starting at step [start] and lasting [length] steps (a step is a sixteenth). */
data class SynthNote(val pitch: Int, val start: Int, val length: Int) {
    val end: Int get() = start + length
}

/** One voice of a song: its oscillator, envelope, volume (0 to 1) and notes. */
data class SynthTrack(
    val name: String = "Track",
    val waveform: Waveform = Waveform.SINE,
    val envelope: Envelope = Envelope(),
    val volume: Float = 0.8f,
    val notes: List<SynthNote> = emptyList(),
)

/** A short tune of several tracks played together, [steps] sixteenths long at [bpm] beats (quarters) a minute. */
data class Song(
    val id: String,
    val name: String,
    val bpm: Int = 120,
    val steps: Int = 16,
    val tracks: List<SynthTrack> = listOf(SynthTrack()),
    /** Notes are placed in this scale; [Scale.isLimited] false allows any note. */
    val scale: Scale = Scale(),
) {
    val isBuiltIn: Boolean get() = id.startsWith(Songs.BUILT_IN_PREFIX)
}

/** Which notes a scale has, as semitones above its root. Stored by [name], so never rename or remove constants. */
enum class ScaleType(val label: String, val intervals: List<Int>) {
    CHROMATIC("Any note", (0..11).toList()),
    MAJOR("Major", listOf(0, 2, 4, 5, 7, 9, 11)),
    MINOR("Minor", listOf(0, 2, 3, 5, 7, 8, 10)),
    MAJOR_PENTATONIC("Major pentatonic", listOf(0, 2, 4, 7, 9)),
    MINOR_PENTATONIC("Minor pentatonic", listOf(0, 3, 5, 7, 10)),
    BLUES("Blues", listOf(0, 3, 5, 6, 7, 10)),
    HARMONIC_MINOR("Harmonic minor", listOf(0, 2, 3, 5, 7, 8, 11)),
    DORIAN("Dorian", listOf(0, 2, 3, 5, 7, 9, 10)),
    MIXOLYDIAN("Mixolydian", listOf(0, 2, 4, 5, 7, 9, 10)),
}

/** A scale: [type] starting on [root], a pitch class (0 = C to 11 = B). */
data class Scale(val root: Int = 0, val type: ScaleType = ScaleType.CHROMATIC) {
    val isLimited: Boolean get() = type != ScaleType.CHROMATIC

    fun contains(pitch: Int): Boolean = Math.floorMod(pitch - root, 12) in type.intervals

    /** The scale's pitch closest to [pitch], the lower one on a tie. */
    fun nearest(pitch: Int): Int = (0..6).flatMap { listOf(pitch - it, pitch + it) }.first(::contains)

    /** The scale's pitches from [from] to [to]. */
    fun pitches(from: Int, to: Int): List<Int> = (from..to).filter(::contains)

    /** E.g. "D minor"; "Any note" when not limited. */
    val label: String get() = if (isLimited) "${Synth.pitchClassName(root)} ${type.label.replaceFirstChar { it.lowercase() }}" else type.label
}

/** Renders a [Song] to sound with simple oscillators; pure Kotlin so it can be tested. */
object Synth {
    const val STEPS_PER_BEAT = 4
    const val MIN_BPM = 40
    const val MAX_BPM = 300
    const val MIN_PITCH = 36
    const val MAX_PITCH = 96
    const val SAMPLE_RATE = 22_050

    /** Headroom per note so a few voices together rarely need scaling down. */
    private const val NOTE_GAIN = 0.35

    private val NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun stepSeconds(bpm: Int): Double = 60.0 / bpm.coerceIn(MIN_BPM, MAX_BPM) / STEPS_PER_BEAT

    fun frequency(pitch: Int): Double = 440.0 * 2.0.pow((pitch - 69) / 12.0)

    /** E.g. "C4" for 60. */
    fun noteName(pitch: Int): String = NAMES[Math.floorMod(pitch, 12)] + (Math.floorDiv(pitch, 12) - 1)

    /** E.g. "C#" for 1. */
    fun pitchClassName(pitchClass: Int): String = NAMES[Math.floorMod(pitchClass, 12)]

    fun isBlackKey(pitch: Int): Boolean = Math.floorMod(pitch, 12) in setOf(1, 3, 6, 8, 10)

    /** How long the song sounds, including the last notes' release. */
    fun durationSeconds(song: Song): Double {
        val step = stepSeconds(song.bpm)
        val noteEnd = song.tracks.maxOfOrNull { track ->
            track.notes.maxOfOrNull { it.end * step + track.envelope.releaseMs / 1000.0 } ?: 0.0
        } ?: 0.0
        return maxOf(song.steps * step, noteEnd)
    }

    /** The oscillator's value at [phase] (in cycles, 0 to 1), from -1 to 1. Noise uses [random]. */
    fun oscillator(waveform: Waveform, phase: Double, random: Random): Double {
        val p = phase - floor(phase)
        return when (waveform) {
            Waveform.SINE -> sin(2 * PI * p)
            Waveform.SAW -> 2 * p - 1
            Waveform.SQUARE -> if (p < 0.5) 1.0 else -1.0
            Waveform.TRIANGLE -> 1 - 4 * abs(p - 0.5)
            Waveform.NOISE -> random.nextDouble() * 2 - 1
        }
    }

    /** The mixed song as samples from -1 to 1 at [sampleRate], scaled down if it would clip. */
    fun render(song: Song, sampleRate: Int = SAMPLE_RATE, seed: Int = 1): FloatArray {
        val total = ceil(durationSeconds(song) * sampleRate).toInt().coerceAtLeast(0)
        val mix = DoubleArray(total)
        val step = stepSeconds(song.bpm)
        val random = Random(seed)
        for (track in song.tracks) {
            val gain = track.volume.toDouble().coerceIn(0.0, 1.0) * NOTE_GAIN
            for (note in track.notes) {
                val gate = note.length * step
                val first = (note.start * step * sampleRate).toInt()
                val last = minOf(total, ceil((note.end * step + track.envelope.releaseMs / 1000.0) * sampleRate).toInt())
                val frequency = frequency(note.pitch)
                // Noise is held for a few samples per cycle, so higher notes sound brighter.
                val holdSamples = maxOf(1, (sampleRate / (frequency * 8)).toInt())
                var noise = 0.0
                for (i in first until last) {
                    val t = (i - first).toDouble() / sampleRate
                    val value = if (track.waveform == Waveform.NOISE) {
                        if ((i - first) % holdSamples == 0) noise = random.nextDouble() * 2 - 1
                        noise
                    } else {
                        oscillator(track.waveform, t * frequency, random)
                    }
                    mix[i] += value * track.envelope.level(t, gate) * gain
                }
            }
        }
        val peak = mix.maxOfOrNull { abs(it) } ?: 0.0
        val scale = if (peak > 0.99) 0.99 / peak else 1.0
        return FloatArray(total) { (mix[it] * scale).toFloat() }
    }

    fun toPcm16(samples: FloatArray): ShortArray =
        ShortArray(samples.size) { (samples[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
}

/** Built-in tunes, random ones, and storing the user's. */
object Songs {
    const val BUILT_IN_PREFIX = "builtin-"
    const val CUSTOM_PREFIX = "custom-"
    const val DEFAULT_ID = "builtin-chime"
    const val MIN_STEPS = 4
    const val MAX_STEPS = 128

    private fun notes(vararg pitchAndLength: Int): List<SynthNote> {
        var start = 0
        return pitchAndLength.toList().chunked(2).map { (pitch, length) ->
            SynthNote(pitch, start, length).also { start += length }
        }
    }

    /** Short cues of 3 to 5 tones. */
    val BUILT_IN: List<Song> = listOf(
        Song(
            "${BUILT_IN_PREFIX}chime", "Chime", bpm = 140, steps = 12,
            tracks = listOf(SynthTrack("Bell", Waveform.TRIANGLE, Envelope(5, 250, 0.3f, 300), 0.9f, notes(72, 2, 76, 2, 79, 6))),
        ),
        Song(
            "${BUILT_IN_PREFIX}rise", "Rise", bpm = 160, steps = 16,
            tracks = listOf(SynthTrack("Lead", Waveform.SINE, Envelope(10, 120, 0.7f, 200), 0.9f, notes(67, 2, 69, 2, 71, 2, 74, 2, 79, 8))),
        ),
        Song(
            "${BUILT_IN_PREFIX}fanfare", "Fanfare", bpm = 132, steps = 16,
            tracks = listOf(
                SynthTrack("Brass", Waveform.SQUARE, Envelope(15, 100, 0.6f, 150), 0.6f, notes(67, 2, 72, 2, 76, 2, 79, 10)),
                SynthTrack("Bass", Waveform.SAW, Envelope(10, 200, 0.5f, 200), 0.5f, listOf(SynthNote(48, 0, 6), SynthNote(43, 6, 10))),
                SynthTrack("Drum", Waveform.NOISE, Envelope(1, 80, 0f, 40), 0.5f, listOf(SynthNote(84, 0, 1), SynthNote(84, 6, 1))),
            ),
        ),
        Song(
            "${BUILT_IN_PREFIX}fall", "Fall", bpm = 120, steps = 12,
            tracks = listOf(SynthTrack("Soft", Waveform.SINE, Envelope(20, 200, 0.5f, 300), 0.9f, notes(79, 2, 76, 2, 72, 8))),
        ),
        Song(
            "${BUILT_IN_PREFIX}left", "Left", bpm = 150, steps = 10,
            tracks = listOf(SynthTrack("Cue", Waveform.TRIANGLE, Envelope(5, 150, 0.5f, 200), 0.9f, notes(76, 2, 76, 2, 69, 6))),
        ),
        Song(
            "${BUILT_IN_PREFIX}right", "Right", bpm = 150, steps = 10,
            tracks = listOf(SynthTrack("Cue", Waveform.TRIANGLE, Envelope(5, 150, 0.5f, 200), 0.9f, notes(69, 2, 69, 2, 76, 6))),
        ),
        Song(
            "${BUILT_IN_PREFIX}blip", "Blip", bpm = 180, steps = 8,
            tracks = listOf(SynthTrack("Blip", Waveform.SQUARE, Envelope(2, 60, 0.4f, 60), 0.5f, notes(88, 1, 88, 1, 95, 4))),
        ),
    )

    private val PENTATONIC = listOf(0, 2, 4, 7, 9, 12)

    /**
     * A random cue of 3 to 5 tones, ending on a longer note, sometimes over a held bass note: from [scale] when it is
     * limited, otherwise from a major pentatonic scale on a random root.
     */
    fun random(random: Random, id: String, name: String = "Random melody", scale: Scale = Scale()): Song {
        // The scale's root in the octave from middle C; intervals reach one octave up.
        val root = if (scale.isLimited) 60 + scale.root else random.nextInt(60, 68)
        val steps = if (scale.isLimited) scale.type.intervals + 12 else PENTATONIC
        val count = random.nextInt(3, 6)
        var start = 0
        val melody = (0 until count).map { index ->
            val last = index == count - 1
            val pitch = root + if (last) steps.random(random).let { if (random.nextBoolean()) 12 else it } else steps.random(random)
            val length = if (last) listOf(4, 6, 8).random(random) else listOf(1, 2, 2, 3).random(random)
            SynthNote(pitch, start, length).also { start += length }
        }
        val length = ((start + 3) / 4 * 4).coerceIn(MIN_STEPS, MAX_STEPS)
        val lead = SynthTrack(
            name = "Lead",
            waveform = listOf(Waveform.SINE, Waveform.TRIANGLE, Waveform.SQUARE, Waveform.SAW).random(random),
            envelope = Envelope(
                attackMs = random.nextInt(2, 40),
                decayMs = random.nextInt(60, 300),
                sustain = random.nextInt(3, 8) / 10f,
                releaseMs = random.nextInt(80, 400),
            ),
            volume = 0.7f,
            notes = melody,
        )
        val tracks = if (random.nextBoolean()) {
            listOf(lead, SynthTrack("Bass", Waveform.SINE, Envelope(20, 200, 0.6f, 300), 0.6f, listOf(SynthNote(root - 12, 0, start))))
        } else {
            listOf(lead)
        }
        return Song(id, name, bpm = random.nextInt(100, 181), steps = length, tracks = tracks, scale = scale)
    }

    /** A new id for a user song, not used by any of [existing]. */
    fun newId(existing: Collection<Song>): String {
        val used = existing.mapNotNull { it.id.removePrefix(CUSTOM_PREFIX).toIntOrNull() }.toSet()
        return CUSTOM_PREFIX + generateSequence(1) { it + 1 }.first { it !in used }
    }

    /** Built-ins first, then the user's. */
    fun all(custom: List<Song>): List<Song> = BUILT_IN + custom

    fun find(id: String?, custom: List<Song>): Song? = all(custom).firstOrNull { it.id == id }

    /** The user's songs as JSON. */
    fun encode(songs: List<Song>): String = Json.write(
        songs.map { song ->
            mapOf(
                "id" to song.id,
                "name" to song.name,
                "bpm" to song.bpm,
                "steps" to song.steps,
                "scale" to song.scale.type.name,
                "scaleRoot" to song.scale.root,
                "tracks" to song.tracks.map { track ->
                    mapOf(
                        "name" to track.name,
                        "waveform" to track.waveform.name,
                        "attack" to track.envelope.attackMs,
                        "decay" to track.envelope.decayMs,
                        "sustain" to track.envelope.sustain,
                        "release" to track.envelope.releaseMs,
                        "volume" to track.volume,
                        "notes" to track.notes.map { listOf(it.pitch, it.start, it.length) },
                    )
                },
            )
        },
    )

    /** Unreadable text gives no songs; unreadable parts are left out. */
    fun decode(text: String?): List<Song> {
        if (text.isNullOrBlank()) return emptyList()
        val list = try {
            Json.parse(text) as? List<*>
        } catch (e: Json.ParseException) {
            null
        } ?: return emptyList()
        return list.mapNotNull { entry ->
            val song = entry as? Map<*, *> ?: return@mapNotNull null
            val id = song["id"] as? String ?: return@mapNotNull null
            Song(
                id = id,
                name = song["name"] as? String ?: "Melody",
                bpm = (song["bpm"] as? Number)?.toInt()?.coerceIn(Synth.MIN_BPM, Synth.MAX_BPM) ?: 120,
                steps = (song["steps"] as? Number)?.toInt()?.coerceIn(MIN_STEPS, MAX_STEPS) ?: 16,
                scale = Scale(
                    root = Math.floorMod((song["scaleRoot"] as? Number)?.toInt() ?: 0, 12),
                    type = ScaleType.entries.firstOrNull { it.name == song["scale"] } ?: ScaleType.CHROMATIC,
                ),
                tracks = (song["tracks"] as? List<*>).orEmpty().mapNotNull { decodeTrack(it as? Map<*, *>) },
            )
        }
    }

    private fun decodeTrack(track: Map<*, *>?): SynthTrack? {
        track ?: return null
        val defaults = Envelope()
        fun int(key: String, default: Int) = (track[key] as? Number)?.toInt() ?: default
        return SynthTrack(
            name = track["name"] as? String ?: "Track",
            waveform = Waveform.entries.firstOrNull { it.name == track["waveform"] } ?: Waveform.SINE,
            envelope = Envelope(
                attackMs = int("attack", defaults.attackMs),
                decayMs = int("decay", defaults.decayMs),
                sustain = (track["sustain"] as? Number)?.toFloat() ?: defaults.sustain,
                releaseMs = int("release", defaults.releaseMs),
            ),
            volume = (track["volume"] as? Number)?.toFloat() ?: 0.8f,
            notes = (track["notes"] as? List<*>).orEmpty().mapNotNull { note ->
                val values = (note as? List<*>)?.map { (it as? Number)?.toInt() } ?: return@mapNotNull null
                val (pitch, start, length) = Triple(values.getOrNull(0), values.getOrNull(1), values.getOrNull(2))
                if (pitch == null || start == null || length == null || length <= 0) null else SynthNote(pitch, start, length)
            },
        )
    }
}

/** What an alert sound is. Stored by [name], so never rename constants. */
enum class SoundKind(val label: String) {
    NOTIFICATION("Notification sound"),
    MELODY("Melody"),
    BEEP("Short beep"),
    ;

    companion object {
        /** The order the choices are offered in. */
        val CHOICES = listOf(BEEP, NOTIFICATION, MELODY)
    }
}

/** Where Guru plays an alert sound; each has its own [AlertSound]. [id] is used in routes, so never change it. */
enum class SoundUse(val id: String, val title: String, val description: String, val switchLabel: String) {
    INTERVAL("interval", "Interval sound", "Played when an interval section starts and when the interval is done.", "Play a sound at each new section"),
    GOAL("goal", "Goal sound", "Played when the goal is reached.", "Play a sound when the goal is reached"),
    ENCOURAGEMENT("encouragement", "Encouragement sound", "Played at each encouragement, before anything is said.", "Play a sound at each encouragement"),
    HOME_AGAIN(
        "home_again",
        "Home again reminder sound",
        "Played at each repeated Home again reminder. The first notification on getting home plays the notification's own sound.",
        "Play a sound at each reminder",
    ),
    GPS_LOST("gps_lost", "GPS lost sound", "Played when the GPS signal is lost while tracking.", "Play a sound"),
    GPS_REGAINED("gps_regained", "GPS back sound", "Played when the GPS signal comes back.", "Play a sound"),
    ROUTE_OFF("route_off", "Left the route sound", "Played when you leave the route you follow.", "Play a sound"),
    ROUTE_BACK("route_back", "Back on route sound", "Played when you are back on the route you follow.", "Play a sound"),
    ROUTE_LEFT("route_left", "Left turn sound", "Played before the route turns left.", "Play a sound"),
    ROUTE_RIGHT("route_right", "Right turn sound", "Played before the route turns right.", "Play a sound"),
    ;

    companion object {
        fun fromId(id: String?): SoundUse? = entries.firstOrNull { it.id == id }
    }
}

/** One use's sound: a short beep, a notification sound ([notificationSound], null = the phone's default) or a melody. */
data class AlertSound(
    val kind: SoundKind,
    val notificationSound: String? = null,
    /** A [Song] id, built in or the user's own. */
    val melody: String = Songs.DEFAULT_ID,
)

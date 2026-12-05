package com.madeso.guru.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class SynthTest {
    @Test
    fun envelopeRisesDecaysHoldsAndReleases() {
        val envelope = Envelope(attackMs = 100, decayMs = 100, sustain = 0.5f, releaseMs = 100)
        assertEquals(0.5, envelope.level(0.05, 1.0), 1e-9)
        assertEquals(1.0, envelope.level(0.1, 1.0), 1e-9)
        assertEquals(0.75, envelope.level(0.15, 1.0), 1e-9)
        assertEquals(0.5, envelope.level(0.5, 1.0), 1e-9)
        assertEquals(0.25, envelope.level(1.05, 1.0), 1e-9)
        assertEquals(0.0, envelope.level(1.2, 1.0), 1e-9)
    }

    @Test
    fun oscillatorsStayInRange() {
        val random = Random(1)
        for (waveform in Waveform.entries) {
            for (i in 0..100) {
                val value = Synth.oscillator(waveform, i / 37.0, random)
                assertTrue("$waveform $value", value in -1.0..1.0)
            }
        }
        assertEquals(-1.0, Synth.oscillator(Waveform.SAW, 0.0, random), 1e-9)
        assertEquals(1.0, Synth.oscillator(Waveform.SQUARE, 0.25, random), 1e-9)
        assertEquals(1.0, Synth.oscillator(Waveform.TRIANGLE, 0.5, random), 1e-9)
    }

    @Test
    fun pitchesAndNames() {
        assertEquals(440.0, Synth.frequency(69), 1e-9)
        assertEquals(261.63, Synth.frequency(60), 0.01)
        assertEquals("C4", Synth.noteName(60))
        assertEquals("A#3", Synth.noteName(58))
        assertTrue(Synth.isBlackKey(61))
    }

    @Test
    fun renderLastsTheSongPlusReleaseAndNeverClips() {
        val song = Song(
            "x", "x", bpm = 120, steps = 4,
            tracks = List(6) { SynthTrack(waveform = Waveform.SQUARE, envelope = Envelope(0, 0, 1f, 100), volume = 1f, notes = listOf(SynthNote(60, 0, 4))) },
        )
        // 4 sixteenths at 120 bpm is half a second, plus 0.1 s release.
        assertEquals(0.6, Synth.durationSeconds(song), 1e-9)
        val samples = Synth.render(song, sampleRate = 1000)
        assertEquals(600, samples.size)
        assertTrue(samples.all { abs(it) <= 1f })
        assertTrue(samples.any { abs(it) > 0.5f })
    }

    @Test
    fun builtInsAreShortCues() {
        for (song in Songs.BUILT_IN) {
            val tones = song.tracks.first().notes.size
            assertTrue("${song.name} has $tones tones", tones in 3..5)
            assertTrue(song.isBuiltIn)
        }
        assertTrue(Songs.BUILT_IN.any { it.id == Songs.DEFAULT_ID })
    }

    @Test
    fun randomMelodiesHave3To5TonesThatFit() {
        repeat(50) { seed ->
            val song = Songs.random(Random(seed), "custom-1")
            val lead = song.tracks.first().notes
            assertTrue(lead.size in 3..5)
            assertTrue(song.tracks.all { t -> t.notes.all { it.end <= song.steps } })
            assertTrue(song.bpm in Synth.MIN_BPM..Synth.MAX_BPM)
        }
    }

    @Test
    fun songsRoundTrip() {
        val songs = listOf(Songs.BUILT_IN[2].copy(id = "custom-1", name = "Mine"), Songs.random(Random(3), "custom-2"))
        assertEquals(songs, Songs.decode(Songs.encode(songs)))
        assertEquals(emptyList<Song>(), Songs.decode("not json"))
        assertEquals(emptyList<Song>(), Songs.decode(null))
    }

    @Test
    fun newIdsAreUnused() {
        assertEquals("custom-1", Songs.newId(emptyList()))
        assertEquals("custom-3", Songs.newId(listOf(Song("custom-1", "a"), Song("custom-2", "b"))))
    }

    @Test
    fun scalesLimitTheNotes() {
        val dMinor = Scale(root = 2, type = ScaleType.MINOR)
        assertTrue(dMinor.contains(62))
        assertTrue(dMinor.contains(65))
        assertTrue(!dMinor.contains(66))
        assertEquals(65, dMinor.nearest(66))
        assertEquals(listOf(60, 62, 64, 65), dMinor.pitches(60, 65))
        assertEquals("D minor", dMinor.label)
        assertTrue(Scale().contains(61))
        assertTrue(!Scale().isLimited)
    }

    @Test
    fun randomMelodiesStayInTheirScale() {
        val scale = Scale(root = 9, type = ScaleType.MINOR_PENTATONIC)
        repeat(50) { seed ->
            val song = Songs.random(Random(seed), "custom-1", scale = scale)
            assertEquals(scale, song.scale)
            assertTrue(song.tracks.all { t -> t.notes.all { scale.contains(it.pitch) } })
        }
    }

    @Test
    fun theScaleIsStored() {
        val song = Songs.random(Random(1), "custom-1", scale = Scale(4, ScaleType.BLUES))
        assertEquals(song, Songs.decode(Songs.encode(listOf(song))).single())
    }
}

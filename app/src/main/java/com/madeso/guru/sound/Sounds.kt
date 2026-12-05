package com.madeso.guru.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.madeso.guru.data.settings.AppSettings
import com.madeso.guru.domain.AlertSound
import com.madeso.guru.domain.SoundKind
import com.madeso.guru.domain.SoundUse
import com.madeso.guru.domain.Song
import com.madeso.guru.domain.Songs
import com.madeso.guru.domain.Synth
import kotlin.concurrent.thread

/**
 * The sounds Guru plays while tracking, also used by the settings' test buttons so they sound the same: a short
 * beep, a notification sound and synthesized melodies. Starting a notification sound or melody stops the previous one.
 */
object Sounds {
    private const val TAG = "Sounds"
    private const val BEEP_VOLUME = 80
    private const val BEEP_MS = 300

    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()
    private var track: AudioTrack? = null
    private var ringtone: Ringtone? = null

    /** Bumped by every start and stop, so a melody still rendering doesn't start after a newer request. */
    private var generation = 0

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** A short beep, [SoundKind.BEEP]. */
    fun beep() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, BEEP_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP2, BEEP_MS)
            handler.postDelayed({ tone.release() }, BEEP_MS + 200L)
        }.onFailure { Log.w(TAG, "Beep failed", it) }
    }

    /** [use]'s sound, as its sound settings say (whether it is on is up to the caller). */
    fun play(context: Context, settings: AppSettings, use: SoundUse) = play(context, settings.alertSound(use), settings.songs)

    fun play(context: Context, sound: AlertSound, songs: List<Song>) = when (sound.kind) {
        SoundKind.BEEP -> {
            stop()
            beep()
        }
        SoundKind.NOTIFICATION -> playNotificationSound(context, sound.notificationSound)
        SoundKind.MELODY -> playSong(Songs.find(sound.melody, songs) ?: Songs.BUILT_IN.first())
    }

    /** Plays a notification sound; null [uri] is the phone's default one. */
    fun playNotificationSound(context: Context, uri: String?) {
        stop()
        runCatching {
            val sound = RingtoneManager.getRingtone(context, uri?.let(Uri::parse) ?: defaultNotificationUri()) ?: return
            sound.audioAttributes = attributes
            sound.play()
            synchronized(lock) { ringtone = sound }
        }.onFailure { Log.w(TAG, "Notification sound failed", it) }
    }

    fun defaultNotificationUri(): Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    /** The sound's name as Android shows it, e.g. "Default (Chime)". */
    fun notificationSoundTitle(context: Context, uri: String?): String = runCatching {
        if (uri == null) {
            "Phone's default"
        } else {
            RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
        }
    }.getOrNull() ?: "Unknown sound"

    /** Renders [song] off the main thread and plays it once. */
    fun playSong(song: Song) {
        val request = synchronized(lock) {
            stopLocked()
            generation
        }
        thread(name = "melody") {
            runCatching {
                val pcm = Synth.toPcm16(Synth.render(song, Synth.SAMPLE_RATE))
                if (pcm.isEmpty()) return@thread
                val audio = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(Synth.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                audio.write(pcm, 0, pcm.size)
                synchronized(lock) {
                    if (request != generation) {
                        audio.release()
                        return@thread
                    }
                    track = audio
                    audio.play()
                }
                val ms = pcm.size * 1000L / Synth.SAMPLE_RATE + 200
                handler.postDelayed({
                    synchronized(lock) {
                        if (track === audio) track = null
                    }
                    audio.release()
                }, ms)
            }.onFailure { Log.w(TAG, "Melody failed", it) }
        }
    }

    /** Stops a notification sound or melody that is playing. */
    fun stop() = synchronized(lock) { stopLocked() }

    private fun stopLocked() {
        generation++
        ringtone?.let { runCatching { it.stop() } }
        ringtone = null
        track?.let { runCatching { it.stop() } }
        track = null
    }
}

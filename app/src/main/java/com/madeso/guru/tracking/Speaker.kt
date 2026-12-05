package com.madeso.guru.tracking

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpeakerState { STARTING, READY, UNAVAILABLE }

/**
 * Android text-to-speech with Guru's rate and pitch. Text spoken before the engine is ready is kept (only the
 * latest) and said once it is, so the first announcement isn't lost. Call [shutdown] when done.
 */
class Speaker(context: Context) {
    private val _state = MutableStateFlow(SpeakerState.STARTING)
    val state: StateFlow<SpeakerState> = _state.asStateFlow()

    private var pending: Triple<String, Float, Float>? = null

    private val tts = TextToSpeech(context.applicationContext) { status ->
        _state.value = if (status == TextToSpeech.SUCCESS) SpeakerState.READY else SpeakerState.UNAVAILABLE
        pending?.let { (text, rate, pitch) -> speak(text, rate, pitch) }
        pending = null
    }

    /** With [queue] the text is said after what is being said, instead of interrupting it. */
    fun speak(text: String, rate: Float = 1f, pitch: Float = 1f, queue: Boolean = false) {
        if (text.isBlank()) return
        when (_state.value) {
            SpeakerState.STARTING -> pending = Triple(text, rate, pitch)
            SpeakerState.READY -> {
                tts.setSpeechRate(rate)
                tts.setPitch(pitch)
                tts.speak(text, if (queue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH, null, "guru")
            }
            SpeakerState.UNAVAILABLE -> Unit
        }
    }

    fun shutdown() {
        pending = null
        tts.shutdown()
    }
}

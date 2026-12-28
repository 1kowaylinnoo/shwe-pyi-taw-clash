package com.shwepyitaw.clash

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Android Native Burmese Voice / Narration Engine (TextToSpeech).
 * Supports both dramatic story narration (slower, deeper cadence) and punchy battle cries.
 * Gracefully keeps subtitle text available even when my-MM voice data is not installed.
 */
class BurmeseVoice(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    var enabled: Boolean = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            tts = null
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val myLocale = Locale("my", "MM")
            val res = tts?.setLanguage(myLocale)
            ready = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(0.95f)
            tts?.setPitch(0.94f)
        } else {
            ready = false
        }
    }

    fun isBurmeseReady(): Boolean = ready

    fun speak(line: String, forceFlush: Boolean = false) {
        if (!enabled || !ready || SoundSynth.muted) return
        try {
            tts?.setSpeechRate(1.04f)
            tts?.setPitch(0.98f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_cry_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun speakNarrator(line: String, forceFlush: Boolean = true) {
        if (!enabled || !ready || SoundSynth.muted) return
        try {
            tts?.setSpeechRate(0.92f)
            tts?.setPitch(0.90f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_story_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ready = false
    }
}

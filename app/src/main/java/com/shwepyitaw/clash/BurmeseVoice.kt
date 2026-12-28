package com.shwepyitaw.clash

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Android Native Burmese Voice / Battle Cry Engine (TextToSpeech).
 * Speaks Myanmar voice lines if the device has a Burmese TTS voice pack installed.
 * Gracefully stays silent without crashing if unavailable.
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
            tts?.setSpeechRate(1.02f)
            tts?.setPitch(0.96f)
        } else {
            ready = false
        }
    }

    fun speak(line: String, forceFlush: Boolean = false) {
        if (!enabled || !ready || SoundSynth.muted) return
        try {
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_voice_${System.currentTimeMillis()}")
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

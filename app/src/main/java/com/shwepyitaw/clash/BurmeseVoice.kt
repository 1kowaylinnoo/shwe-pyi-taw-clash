package com.shwepyitaw.clash

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Dual-mode Burmese Voice Engine:
 * 1) Bundled 100% OFFLINE studio-narrated Burmese MP3 clips (res/raw/vo_*.mp3) via MediaPlayer.
 *    Always works offline with ZERO dependency on phone TTS voice packs!
 * 2) Optional Android TTS fallback for extra dynamic lines when my-MM voice data is installed.
 */
class BurmeseVoice(private val context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var player: MediaPlayer? = null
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
            val res = tts?.setLanguage(Locale("my", "MM"))
            ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(0.95f)
            tts?.setPitch(0.94f)
        } else {
            ttsReady = false
        }
    }

    fun isBurmeseReady(): Boolean = true // Offline MP3 voice packs are bundled in res/raw!

    fun playClip(resId: Int) {
        if (!enabled || SoundSynth.muted) return
        stopClip()
        try {
            val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
            player = mp
            mp.setOnCompletionListener {
                try { it.release() } catch (_: Exception) {}
                if (player === it) player = null
            }
            mp.setOnErrorListener { p, _, _ ->
                try { p.release() } catch (_: Exception) {}
                if (player === p) player = null
                true
            }
            mp.start()
        } catch (_: Exception) {
        }
    }

    fun stopClip() {
        try {
            player?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        player = null
    }

    fun speak(line: String, forceFlush: Boolean = false) {
        if (!enabled || !ttsReady || SoundSynth.muted) return
        try {
            tts?.setSpeechRate(1.04f)
            tts?.setPitch(0.98f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_cry_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun speakNarrator(line: String, forceFlush: Boolean = true) {
        if (!enabled || !ttsReady || SoundSynth.muted) return
        try {
            tts?.setSpeechRate(0.92f)
            tts?.setPitch(0.90f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_story_${System.currentTimeMillis()}")
        } catch (_: Exception) {
        }
    }

    fun stop() {
        stopClip()
        try { tts?.stop() } catch (_: Exception) {}
    }

    fun release() {
        stopClip()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }
}

package com.shwepyitaw.clash

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.util.Locale

class BurmeseVoice(private val context: Context) : TextToSpeech.OnInitListener {
    private val mediaLock = Any()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var voicePlayer: MediaPlayer? = null
    private var bgmPlayer: MediaPlayer? = null
    private var currentBgmRes: Int = 0
    var enabled: Boolean = true
    private var bgmEnabled: Boolean = true
    private var voiceEnabled: Boolean = true

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (_: Exception) {
            tts = null
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            try {
                val res = tts?.setLanguage(Locale("my", "MM"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
            } catch (_: Exception) {
                ttsReady = false
            }
        }
    }

    fun isBurmeseReady(): Boolean = true

    fun playBgm(resId: Int) {
        synchronized(mediaLock) {
            playBgmLocked(resId)
            Unit
        }
    }

    private fun playBgmLocked(resId: Int) {
        currentBgmRes = resId
        if (!bgmEnabled || !enabled) {
            stopBgmLocked()
            currentBgmRes = resId
            return
        }
        if (bgmPlayer != null) {
            try {
                if (bgmPlayer?.isPlaying == false) bgmPlayer?.start()
            } catch (_: Exception) {}
            return
        }
        try {
            val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
            mp.isLooping = true
            mp.setVolume(0.36f, 0.36f)
            mp.start()
            bgmPlayer = mp
        } catch (_: Exception) {
        }
    }

    fun setBgmEnabled(on: Boolean) {
        synchronized(mediaLock) {
            bgmEnabled = on
            if (!on) {
                stopBgmLocked()
            } else if (currentBgmRes != 0) {
                playBgmLocked(currentBgmRes)
            } else {
                // no-op
            }
            Unit
        }
    }

    fun setVoiceEnabled(on: Boolean) {
        synchronized(mediaLock) {
            voiceEnabled = on
            if (!on) {
                stopClipLocked()
            } else {
                // no-op
            }
            Unit
        }
    }

    fun setMuted(muted: Boolean) {
        synchronized(mediaLock) {
            enabled = !muted
            if (muted) {
                stopClipLocked()
                try { bgmPlayer?.pause() } catch (_: Exception) {}
            } else {
                if (bgmEnabled && currentBgmRes != 0) {
                    playBgmLocked(currentBgmRes)
                }
            }
            Unit
        }
    }

    private fun duckBgmLocked(ducked: Boolean) {
        val v = if (ducked) 0.14f else 0.36f
        try { bgmPlayer?.setVolume(v, v) } catch (_: Exception) {}
    }

    fun stopBgm() {
        synchronized(mediaLock) {
            stopBgmLocked()
            Unit
        }
    }

    private fun stopBgmLocked() {
        try {
            bgmPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {}
        bgmPlayer = null
    }

    fun playClip(resId: Int) {
        synchronized(mediaLock) {
            if (!enabled || !voiceEnabled) return
            stopClipLocked()
            try {
                val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
                voicePlayer = mp
                duckBgmLocked(true)
                mp.setOnCompletionListener {
                    synchronized(mediaLock) {
                        duckBgmLocked(false)
                        try { it.release() } catch (_: Exception) {}
                        if (voicePlayer === it) voicePlayer = null
                        Unit
                    }
                }
                mp.setOnErrorListener { p, _, _ ->
                    synchronized(mediaLock) {
                        duckBgmLocked(false)
                        try { p.release() } catch (_: Exception) {}
                        if (voicePlayer === p) voicePlayer = null
                        Unit
                    }
                    true
                }
                mp.start()
            } catch (_: Exception) {
                duckBgmLocked(false)
            }
            Unit
        }
    }

    fun stopClip() {
        synchronized(mediaLock) {
            stopClipLocked()
            Unit
        }
    }

    private fun stopClipLocked() {
        try {
            voicePlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {}
        voicePlayer = null
        duckBgmLocked(false)
    }

    fun speak(line: String, forceFlush: Boolean = false) {
        if (!enabled || !voiceEnabled || !ttsReady) return
        try {
            tts?.setSpeechRate(1.04f)
            tts?.setPitch(0.98f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_cry_${System.currentTimeMillis()}")
        } catch (_: Exception) {}
    }

    fun speakNarrator(line: String, forceFlush: Boolean = true) {
        if (!enabled || !voiceEnabled || !ttsReady) return
        try {
            tts?.setSpeechRate(0.92f)
            tts?.setPitch(0.90f)
            val mode = if (forceFlush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(line, mode, null, "shwe_story_${System.currentTimeMillis()}")
        } catch (_: Exception) {}
    }

    fun stop() {
        synchronized(mediaLock) {
            stopClipLocked()
            try { tts?.stop() } catch (_: Exception) {}
            Unit
        }
    }

    fun release() {
        synchronized(mediaLock) {
            stopClipLocked()
            stopBgmLocked()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {}
            tts = null
            ttsReady = false
            Unit
        }
    }
}

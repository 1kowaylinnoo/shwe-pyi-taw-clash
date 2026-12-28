package com.shwepyitaw.clash

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object SoundSynth {
    var muted: Boolean = false
    private const val SAMPLE_RATE = 22050

    private fun playTone(freq: Double, endFreq: Double, durSec: Double, volume: Float = 0.22f) {
        if (muted) return
        Thread {
            try {
                val count = (SAMPLE_RATE * durSec).toInt().coerceAtLeast(1)
                val samples = ShortArray(count)
                var phase = 0.0
                for (i in 0 until count) {
                    val p = i.toDouble() / count
                    val curFreq = freq + (endFreq - freq) * p
                    phase += 2.0 * PI * curFreq / SAMPLE_RATE
                    val env = exp(-p * 4.2)
                    val s = sin(phase) * env * volume
                    samples[i] = (s * Short.MAX_VALUE).toInt().coerceIn(-32768, 32767).toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep((durSec * 1000).toLong() + 35L)
                track.release()
            } catch (_: Exception) {
            }
        }.start()
    }

    fun tap() = playTone(540.0, 420.0, 0.06, 0.14f)
    fun coin() {
        playTone(880.0, 1220.0, 0.09, 0.18f)
        playTone(1320.0, 1600.0, 0.14, 0.12f)
    }
    fun build() = playTone(180.0, 90.0, 0.15, 0.2f)
    fun sword() = playTone(480.0, 170.0, 0.07, 0.14f)
    fun arrow() = playTone(760.0, 320.0, 0.07, 0.12f)
    fun rocket() = playTone(320.0, 740.0, 0.18, 0.16f)
    fun cannon() = playTone(135.0, 38.0, 0.25, 0.28f)
    fun elephant() = playTone(215.0, 95.0, 0.24, 0.25f)
    fun gong() {
        playTone(165.0, 160.0, 0.95, 0.24f)
        playTone(247.0, 242.0, 0.85, 0.14f)
    }
}

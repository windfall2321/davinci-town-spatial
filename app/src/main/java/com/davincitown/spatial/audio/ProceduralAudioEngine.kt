package com.davincitown.spatial.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class ProceduralAudioEngine {
    private val sampleRate = 22050
    private val executor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor()
    @Volatile
    private var masterVolume: Float = 0.8f
    @Volatile
    private var released: Boolean = false

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    fun playTone(freqHz: Double, delayMs: Long = 0L, durationSec: Double = 0.45, gain: Double = 0.12) {
        if (released || masterVolume <= 0.001f) return
        executor.schedule({
            if (released) return@schedule
            playPcmBuffer(synthesizeSineDecay(freqHz, durationSec, gain * masterVolume))
        }, delayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
    }

    fun playBellChime() {
        val partials = listOf(196.0, 392.0, 589.0, 785.0, 1180.0)
        if (released || masterVolume <= 0.001f) return
        executor.execute {
            if (released) return@execute
            val durationSec = 2.8
            val count = (sampleRate * durationSec).toInt()
            val pcm = ShortArray(count)
            val vol = masterVolume.toDouble()
            for (i in 0 until count) {
                val t = i.toDouble() / sampleRate
                var sample = 0.0
                for (pIdx in partials.indices) {
                    val decay = exp(-t * (1.2 + pIdx * 0.45))
                    sample += sin(2.0 * PI * partials[pIdx] * t) * (0.22 / (pIdx + 1)) * decay
                }
                val scaled = (sample * vol * Short.MAX_VALUE).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i] = scaled.toShort()
            }
            playPcmBuffer(pcm)
        }
    }

    fun playPumpChord() {
        listOf(330.0, 392.0, 494.0).forEachIndexed { idx, freq ->
            playTone(freq, delayMs = idx * 120L, durationSec = 0.5, gain = 0.14)
        }
    }

    fun playFinaleChime() {
        listOf(262.0, 330.0, 392.0, 523.0).forEachIndexed { idx, freq ->
            playTone(freq, delayMs = idx * 320L, durationSec = 1.2, gain = 0.15)
        }
    }

    private fun synthesizeSineDecay(freqHz: Double, durationSec: Double, amplitude: Double): ShortArray {
        val count = (sampleRate * durationSec).toInt().coerceAtLeast(1)
        val pcm = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-t * (4.0 / durationSec.coerceAtLeast(0.1)))
            val v = sin(2.0 * PI * freqHz * t) * amplitude * env
            pcm[i] = (v * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return pcm
    }

    private fun playPcmBuffer(pcm: ShortArray) {
        if (released || pcm.isEmpty()) return
        try {
            val bytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            val sleepMs = (pcm.size * 1000L / sampleRate) + 40L
            Thread.sleep(sleepMs)
            track.stop()
            track.release()
        } catch (_: Throwable) {
            // Audio device unavailable in headless/restricted audio environments
        }
    }

    fun release() {
        released = true
        executor.shutdownNow()
    }
}

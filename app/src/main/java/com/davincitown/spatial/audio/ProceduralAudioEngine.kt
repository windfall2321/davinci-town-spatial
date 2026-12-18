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
    @Volatile
    private var bgmRunning: Boolean = false
    private var bgmThread: Thread? = null

    fun setMasterVolume(volume: Float) {
        masterVolume = volume.coerceIn(0f, 1f)
    }

    /**
     * Starts a continuous, gentle Tuscan Renaissance lute & warm strings BGM loop.
     * Dynamically tracks [masterVolume] and stops cleanly on [release].
     */
    @Synchronized
    fun startBgm() {
        if (released || bgmRunning) return
        bgmRunning = true
        bgmThread = Thread({ runBgmLoop() }, "DavinciBgmThread").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
            start()
        }
    }

    @Synchronized
    fun stopBgm() {
        bgmRunning = false
        bgmThread?.interrupt()
        bgmThread = null
    }

    private fun runBgmLoop() {
        val minBuf = runCatching {
            AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        }.getOrDefault(-1)
        if (minBuf <= 0) {
            bgmRunning = false
            return
        }
        val chunkSamples = sampleRate / 4 // 0.25s per chunk
        val bufferBytes = maxOf(minBuf, chunkSamples * 4)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
        if (track == null) {
            bgmRunning = false
            return
        }

        // 8-bar Tuscan Renaissance D-Dorian / D-Minor progression:
        // Each bar = 4 beats (8 eighth-notes) at ~70 BPM (3.428s per bar)
        val bassRoots = doubleArrayOf(146.83, 130.81, 116.54, 110.00, 146.83, 174.61, 130.81, 110.00)
        val padFifths = doubleArrayOf(220.00, 196.00, 174.61, 164.81, 220.00, 261.63, 196.00, 164.81)
        val padThirds = doubleArrayOf(261.63, 246.94, 220.00, 220.00, 293.66, 329.63, 261.63, 246.94)
        val arpeggios = arrayOf(
            doubleArrayOf(293.66, 349.23, 440.00, 523.25, 440.00, 349.23, 392.00, 349.23), // Dm7
            doubleArrayOf(261.63, 329.63, 392.00, 493.88, 392.00, 329.63, 349.23, 329.63), // Cmaj7
            doubleArrayOf(233.08, 293.66, 349.23, 440.00, 349.23, 293.66, 329.63, 293.66), // Bbmaj7
            doubleArrayOf(220.00, 293.66, 329.63, 440.00, 392.00, 329.63, 277.18, 329.63), // Asus4->A
            doubleArrayOf(293.66, 440.00, 523.25, 587.33, 523.25, 440.00, 349.23, 440.00), // Dm high
            doubleArrayOf(349.23, 440.00, 523.25, 659.25, 523.25, 440.00, 392.00, 440.00), // Fmaj7
            doubleArrayOf(261.63, 392.00, 440.00, 523.25, 440.00, 392.00, 329.63, 392.00), // C6
            doubleArrayOf(220.00, 329.63, 392.00, 440.00, 392.00, 329.63, 293.66, 329.63), // A7sus4
        )
        val eighthSec = 0.4285714 // ~70 BPM eighth note
        val barSec = eighthSec * 8.0
        val loopSec = barSec * bassRoots.size

        val pcm = ShortArray(chunkSamples)
        var sampleIndex = 0L

        try {
            track.play()
            while (bgmRunning && !released) {
                val vol = masterVolume.toDouble()
                for (i in 0 until chunkSamples) {
                    val tAbs = sampleIndex.toDouble() / sampleRate
                    val tLoop = tAbs % loopSec
                    val barIdx = (tLoop / barSec).toInt().coerceIn(0, bassRoots.lastIndex)
                    val tBar = tLoop - barIdx * barSec
                    val noteIdx = (tBar / eighthSec).toInt().coerceIn(0, 7)
                    val tNote = tBar - noteIdx * eighthSec

                    // Smooth bar fade envelope to prevent clicks at chord changes
                    val barEnv = (tBar / 0.14).coerceAtMost(1.0) * ((barSec - tBar) / 0.14).coerceAtMost(1.0)
                    val breath = 0.85 + 0.15 * sin(2.0 * PI * 0.12 * tAbs)

                    // 1. Warm cello bass + Renaissance strings pad
                    val bass = sin(2.0 * PI * bassRoots[barIdx] * tAbs) * 0.052 * barEnv
                    val pad = (
                        sin(2.0 * PI * padFifths[barIdx] * tAbs) * 0.032 +
                            sin(2.0 * PI * padThirds[barIdx] * tAbs) * 0.026
                        ) * barEnv * breath

                    // 2. Plucked Renaissance lute arpeggio (warm fundamental + gentle 2nd & 3rd harmonics)
                    val noteFreq = arpeggios[barIdx][noteIdx]
                    val pluckAttack = (tNote / 0.012).coerceAtMost(1.0)
                    val pluckDecay = exp(-tNote * 5.2)
                    val lute = (
                        sin(2.0 * PI * noteFreq * tNote) * 0.72 +
                            sin(2.0 * PI * noteFreq * 2.0 * tNote) * 0.20 +
                            sin(2.0 * PI * noteFreq * 3.0 * tNote) * 0.08
                        ) * 0.072 * pluckAttack * pluckDecay

                    val mixed = (bass + pad + lute) * vol
                    pcm[i] = (mixed * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    sampleIndex++
                }
                val written = track.write(pcm, 0, pcm.size)
                if (written < 0) break
            }
        } catch (_: Throwable) {
            // Audio stream interrupted or unavailable
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            bgmRunning = false
        }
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
        stopBgm()
        executor.shutdownNow()
    }
}

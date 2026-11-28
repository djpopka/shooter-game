package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.WeaponType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight procedural synthesizer using AudioTrack so weapon fire, hit markers,
 * pickups, and eliminations have crisp arcade sci-fi audio with zero external media files.
 */
class SoundEffects {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sampleRate = 22050
    @Volatile var enabled: Boolean = true

    private val pulseSamples by lazy { synthPulseShot() }
    private val scatterSamples by lazy { synthScatterShot() }
    private val railSamples by lazy { synthRailShot() }
    private val hitSamples by lazy { synthHitMarker(false) }
    private val headshotSamples by lazy { synthHitMarker(true) }
    private val elimSamples by lazy { synthElimination() }
    private val pickupSamples by lazy { synthPickup() }

    fun playShot(weapon: WeaponType) {
        if (!enabled) return
        val data = when (weapon) {
            WeaponType.PULSE_RIFLE -> pulseSamples
            WeaponType.SCATTERGUN -> scatterSamples
            WeaponType.RAIL_LANCE -> railSamples
        }
        playPcm(data, 0.32f)
    }

    fun playHit(headshot: Boolean) {
        if (!enabled) return
        playPcm(if (headshot) headshotSamples else hitSamples, 0.45f)
    }

    fun playElimination() {
        if (!enabled) return
        playPcm(elimSamples, 0.48f)
    }

    fun playPickup() {
        if (!enabled) return
        playPcm(pickupSamples, 0.35f)
    }

    private fun playPcm(samples: ShortArray, gain: Float) {
        scope.launch {
            runCatching {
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
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.setVolume(gain)
                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L) / sampleRate + 60L
                kotlinx.coroutines.delay(durationMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthPulseShot(): ShortArray {
        val len = (sampleRate * 0.085f).toInt()
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val freq = 920f * exp(-t * 24f) + 140f
            val env = exp(-t * 34f)
            val noise = (Random.nextFloat() * 2f - 1f) * 0.18f * exp(-t * 60f)
            val wave = sin(2.0 * PI * freq * t).toFloat() * env + noise
            (wave.coerceIn(-1f, 1f) * 26000f).toInt().toShort()
        }
    }

    private fun synthScatterShot(): ShortArray {
        val len = (sampleRate * 0.17f).toInt()
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val thump = sin(2.0 * PI * (180f * exp(-t * 14f) + 55f) * t).toFloat() * exp(-t * 18f)
            val blast = (Random.nextFloat() * 2f - 1f) * exp(-t * 20f) * 0.75f
            ((thump + blast).coerceIn(-1f, 1f) * 28000f).toInt().toShort()
        }
    }

    private fun synthRailShot(): ShortArray {
        val len = (sampleRate * 0.22f).toInt()
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val freq = 1850f * exp(-t * 15f) + 210f
            val env = exp(-t * 14f)
            val harmonic = sin(2.0 * PI * freq * 2.0 * t).toFloat() * 0.3f
            val wave = (sin(2.0 * PI * freq * t).toFloat() + harmonic) * env
            (wave.coerceIn(-1f, 1f) * 27000f).toInt().toShort()
        }
    }

    private fun synthHitMarker(headshot: Boolean): ShortArray {
        val len = (sampleRate * 0.06f).toInt()
        val f = if (headshot) 1980f else 1320f
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val env = exp(-t * 52f)
            val wave = sin(2.0 * PI * f * t).toFloat() * env
            (wave.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
    }

    private fun synthElimination(): ShortArray {
        val len = (sampleRate * 0.24f).toInt()
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val f = if (t < 0.09f) 660f else 990f
            val env = exp(-t * 10f)
            val wave = sin(2.0 * PI * f * t).toFloat() * env
            (wave.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
    }

    private fun synthPickup(): ShortArray {
        val len = (sampleRate * 0.16f).toInt()
        return ShortArray(len) { i ->
            val t = i / sampleRate.toFloat()
            val f = 520f + t * 2400f
            val env = exp(-t * 14f)
            val wave = sin(2.0 * PI * f * t).toFloat() * env
            (wave.coerceIn(-1f, 1f) * 22000f).toInt().toShort()
        }
    }
}

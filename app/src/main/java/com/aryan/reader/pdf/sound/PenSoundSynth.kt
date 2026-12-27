/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.pdf.sound

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Overall level at normal volume. The owner asked for 30% of the earlier 0.12, over the whole slider. */
internal const val DESIGN_GAIN = 0.036f

/** The volume setting that plays at [DESIGN_GAIN]; the rest of the slider is room to go louder. */
internal const val DESIGN_VOLUME = 0.5f

/** A stroke this fast (dp per second) is as loud and bright as it gets. */
private const val FULL_SPEED_DP = 1_600f

/** The noise is made, and its speed is defined, at this rate whatever the device plays at. */
private const val NOISE_RATE = 48_000
private const val NOISE_SECONDS = 2

/** Takes the hiss off the pen: everything above this fades away. */
private const val SOFT_HZ = 900f

private const val PITCH_SECONDS = 0.06f
private const val RATE_SECONDS = 0.04f
private const val LEVEL_SECONDS = 0.045f
private const val QUIET_SECONDS = 0.035f
private const val VOLUME_SECONDS = 0.010f

/** Filters are retuned this often; pitch moves far too slowly to need more. */
private const val CONTROL_FRAMES = 16

/** Below this (-100 dB) a fading level becomes exact silence. */
private const val SILENCE = 1e-5f

/** One-shots that may overlap; quick page turns do. */
private const val EFFECT_VOICES = 4
private const val EFFECT_Q = 0.8f

/** Stroke speed in dp per second as 0..1. */
internal fun penSoundSpeed(speedDp: Float): Float =
    if (speedDp > 0f) (speedDp / FULL_SPEED_DP).coerceAtMost(1f) else 0f

/** Two seconds of noise whose level wanders a little, so it sounds like paper without scraping. */
internal fun penSoundNoise(random: () -> Float): FloatArray {
    var level = 0f
    var target = 0f
    return FloatArray(NOISE_RATE * NOISE_SECONDS) { i ->
        if (i % 90 == 0) target = 0.75f + random() * 0.25f
        level += (target - level) * 0.02f
        (random() * 2f - 1f) * level
    }
}

/** Uniform in 0..1. Xorshift32 with a multiply, because neighbouring raw values are related. */
private class NoiseSource(seed: Int) {
    private var state = if (seed != 0) seed else 1

    fun next(): Float {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        state = x
        return ((x * -0x61c88647) ushr 8) * (1f / 16_777_216f)
    }
}

/** The Web Audio band-pass: 0 dB at the centre whatever the Q. */
private class BandPass(private val sampleRate: Float) {
    private var b0 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun tune(hz: Float, q: Float) {
        val w = 2.0 * PI * hz.coerceAtMost(sampleRate * 0.45f) / sampleRate
        val alpha = sin(w) / (2.0 * q)
        val a0 = 1.0 + alpha
        b0 = alpha / a0
        a1 = -2.0 * cos(w) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun clear() {
        x1 = 0.0
        x2 = 0.0
        y1 = 0.0
        y2 = 0.0
    }

    fun next(input: Float): Float {
        val y = b0 * (input - x2) - a1 * y1 - a2 * y2
        x2 = x1
        x1 = input.toDouble()
        y2 = y1
        y1 = y
        return y.toFloat()
    }
}

/**
 * Pen-on-paper sound: looped noise whose pitch, playback speed and level follow
 * the pen. Pure arithmetic: no Android types and no allocation after
 * construction. Not thread safe; the audio thread owns it.
 */
class PenSoundSynth internal constructor(sampleRate: Int, private val noise: FloatArray, seed: Int) {

    constructor(sampleRate: Int, seed: Int = 0x5EED) :
        this(sampleRate, NoiseSource(seed).let { source -> penSoundNoise(source::next) }, seed)

    private val rate = sampleRate.coerceAtLeast(8_000).toFloat()
    private val noiseStep = NOISE_RATE / rate
    private val chance = NoiseSource(seed.inv())

    private val pitchStep = smoothing(PITCH_SECONDS)
    private val rateStep = smoothing(RATE_SECONDS)
    private val levelStep = smoothing(LEVEL_SECONDS)
    private val quietStep = smoothing(QUIET_SECONDS)
    private val volumeStep = smoothing(VOLUME_SECONDS)

    private val filter = BandPass(rate)
    private val effects = Array(EFFECT_VOICES) { EffectVoice() }

    // The starting pitch and speed only shape the first few milliseconds of the first stroke.
    private val softStep = 1f - exp(-2f * PI.toFloat() * SOFT_HZ / rate)
    private var softOnce = 0f
    private var softTwice = 0f
    private var position = 0.0
    private var pitch = 350f
    private var pitchTarget = 350f
    private var playback = 1f
    private var playbackTarget = 1f
    private var q = 1f
    private var level = 0f
    private var volume = 0f
    private var framesToControl = 0

    /** True when the next frames are exactly zero unless the pen moves or an effect starts. */
    var isSilent: Boolean = true
        private set

    private fun smoothing(seconds: Float): Float = 1f - exp(-1f / (seconds * rate))

    /** Starts a one-shot; dropped if too many are already sounding. */
    fun play(effect: PenSoundEffect) {
        val voice = effects.firstOrNull { !it.isPlaying } ?: return
        voice.start(effect, (chance.next() * NOISE_RATE).toInt())
        isSilent = false
    }

    /**
     * Writes [frames] mono samples in [-1, 1] for a pen moving at [speedDp] dp
     * per second over paper of the given [roughness].
     */
    fun render(
        out: FloatArray,
        frames: Int,
        tool: PenSoundTool,
        speedDp: Float,
        volume: Float,
        roughness: Float = 1f
    ) {
        val volumeTarget = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0f
        val speed = if (volumeTarget > 0f) penSoundSpeed(speedDp) else 0f
        val moving = speed > 0f
        if (isSilent) {
            // Nothing is sounding, so nothing can click: take the volume as it is.
            this.volume = volumeTarget
            if (!moving) {
                out.fill(0f, 0, frames)
                return
            }
        }
        if (moving) {
            pitchTarget = tool.centreHz * (0.8f + speed * 0.3f)
            playbackTarget = 0.8f + speed * 0.3f
            q = tool.q
        }
        val rough = if (roughness.isFinite()) roughness.coerceIn(0f, 2f) else 1f
        val levelTarget = if (moving) tool.level * speed.pow(0.65f) * rough else 0f
        val step = if (moving) levelStep else quietStep

        for (i in 0 until frames) {
            if (framesToControl == 0) {
                framesToControl = CONTROL_FRAMES
                filter.tune(pitch, q)
            }
            framesToControl--
            pitch += (pitchTarget - pitch) * pitchStep
            playback += (playbackTarget - playback) * rateStep
            level += (levelTarget - level) * step
            this.volume += (volumeTarget - this.volume) * volumeStep

            softOnce += (filter.next(noiseAt(position)) - softOnce) * softStep
            softTwice += (softOnce - softTwice) * softStep
            var sample = softTwice * level
            position = advance(position, playback)
            for (voice in effects) if (voice.isPlaying) sample += voice.next()
            out[i] = (sample * this.volume * (DESIGN_GAIN / DESIGN_VOLUME)).coerceIn(-1f, 1f)
        }

        if (!moving && level < SILENCE) {
            level = 0f
            // They would have settled during the silence.
            pitch = pitchTarget
            playback = playbackTarget
        }
        if (volumeTarget == 0f && this.volume < SILENCE) {
            level = 0f
            for (voice in effects) voice.stop()
        }
        isSilent = level == 0f && effects.none { it.isPlaying }
    }

    private fun noiseAt(at: Double): Float {
        val index = at.toInt()
        val a = noise[index]
        val b = noise[if (index + 1 == noise.size) 0 else index + 1]
        return a + (b - a) * (at - index).toFloat()
    }

    private fun advance(at: Double, speed: Float): Double {
        val next = at + noiseStep * speed
        return if (next >= noise.size) next - noise.size else next
    }

    private inner class EffectVoice {
        private val sweep = BandPass(rate)
        private var effect = PenSoundEffect.PAGE_TURN
        private var at = 0.0
        private var age = 0
        private var length = 0

        val isPlaying: Boolean get() = age < length

        fun start(effect: PenSoundEffect, from: Int) {
            this.effect = effect
            at = from.toDouble()
            age = 0
            length = (effect.seconds * rate).toInt()
            sweep.clear()
        }

        fun stop() {
            length = 0
        }

        fun next(): Float {
            val progress = age.toFloat() / length
            if (age % CONTROL_FRAMES == 0) {
                sweep.tune(effect.fromHz * (effect.toHz / effect.fromHz).pow(progress), EFFECT_Q)
            }
            // Up over the first three tenths, then away.
            val shape = if (progress < 0.3f) progress / 0.3f else (1f - progress) / 0.7f
            val sample = sweep.next(noiseAt(at)) * effect.level * shape
            at = advance(at, 1f)
            age++
            return sample
        }
    }
}

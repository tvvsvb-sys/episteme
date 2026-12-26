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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tan

/** Filter tuning is refreshed this often; everything audible in between is ramped per sample. */
private const val CONTROL_FRAMES = 32

/** Below this (-100 dB) a decaying level is treated as finished and becomes exact silence. */
private const val SILENCE = 1e-5f

private const val ATTACK_SECONDS = 0.007f
private const val RELEASE_SECONDS = 0.014f
private const val TONE_SECONDS = 0.020f
private const val VOLUME_SECONDS = 0.010f
private const val GRAIN_RISE_SECONDS = 0.00025f
private const val TAP_RISE_SECONDS = 0.0012f

/**
 * How one tool rubs on paper.
 *
 * Two noise bands: a fixed low "body" (the barrel and the page) and a "scratch"
 * band that slides up with speed. Both are multiplied by random grains, one per
 * paper fibre crossed, so their rate also follows speed.
 */
private class PenTimbre(
    val level: Float,
    val bodyHz: Float,
    val bodyMix: Float,
    val scratchLowHz: Float,
    val scratchHighHz: Float,
    val scratchQ: Float,
    /** 0 = smooth hiss, 1 = only separate grains. */
    val grainDepth: Float,
    val grainsPerDp: Float,
    val grainSeconds: Float,
    val tapHz: Float,
    val tapLevel: Float,
    val tapSeconds: Float
)

private fun timbreOf(tool: PenSoundTool): PenTimbre = when (tool) {
    PenSoundTool.PENCIL -> PenTimbre(
        level = 0.150f, bodyHz = 1100f, bodyMix = 0.45f,
        scratchLowHz = 2600f, scratchHighHz = 5200f, scratchQ = 0.8f,
        grainDepth = 0.85f, grainsPerDp = 0.45f, grainSeconds = 0.0018f,
        tapHz = 1500f, tapLevel = 0.040f, tapSeconds = 0.007f
    )
    PenSoundTool.PEN -> PenTimbre(
        level = 0.070f, bodyHz = 750f, bodyMix = 0.55f,
        scratchLowHz = 1700f, scratchHighHz = 3400f, scratchQ = 0.7f,
        grainDepth = 0.20f, grainsPerDp = 0.8f, grainSeconds = 0.0020f,
        tapHz = 1100f, tapLevel = 0.026f, tapSeconds = 0.007f
    )
    PenSoundTool.FOUNTAIN_PEN -> PenTimbre(
        level = 0.085f, bodyHz = 1900f, bodyMix = 0.20f,
        scratchLowHz = 3400f, scratchHighHz = 6000f, scratchQ = 1.8f,
        grainDepth = 0.55f, grainsPerDp = 0.6f, grainSeconds = 0.0012f,
        tapHz = 2300f, tapLevel = 0.025f, tapSeconds = 0.005f
    )
    PenSoundTool.HIGHLIGHTER -> PenTimbre(
        level = 0.100f, bodyHz = 420f, bodyMix = 0.60f,
        scratchLowHz = 900f, scratchHighHz = 1900f, scratchQ = 0.6f,
        grainDepth = 0.15f, grainsPerDp = 0.5f, grainSeconds = 0.0040f,
        tapHz = 650f, tapLevel = 0.032f, tapSeconds = 0.010f
    )
    PenSoundTool.ERASER -> PenTimbre(
        level = 0.130f, bodyHz = 300f, bodyMix = 0.75f,
        scratchLowHz = 600f, scratchHighHz = 1200f, scratchQ = 0.8f,
        grainDepth = 0.70f, grainsPerDp = 0.12f, grainSeconds = 0.0060f,
        tapHz = 450f, tapLevel = 0.042f, tapSeconds = 0.012f
    )
}

/** White noise: xorshift32 with a multiply, because neighbouring raw xorshift values are related. */
private class NoiseSource(seed: Int) {
    private var state = if (seed != 0) seed else 1

    /** Uniform in [-1, 1]. */
    fun next(): Float {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        state = x
        return (x * -0x61c88647) * (1f / 2_147_483_648f)
    }
}

/** Band-pass (trapezoidal state-variable, stable while retuned) with unit output level for white noise. */
private class NoiseBand(private val sampleRate: Float) {
    private var a1 = 0f
    private var a2 = 0f
    private var a3 = 0f
    private var k = 1f
    private var inputGain = 0f
    private var state1 = 0f
    private var state2 = 0f

    fun tune(hz: Float, q: Float) {
        val safeHz = hz.coerceAtMost(sampleRate * 0.4f)
        val g = tan(PI.toFloat() * safeHz / sampleRate)
        k = 1f / q
        a1 = 1f / (1f + g * (g + k))
        a2 = g * a1
        a3 = g * a2
        // Uniform noise has variance 1/3, spread evenly up to Nyquist. Scaling the
        // input keeps the output continuous when the tuning moves.
        inputGain = sqrt(3f * sampleRate * q / (PI.toFloat() * safeHz))
    }

    fun next(noise: Float): Float {
        val v3 = noise * inputGain - state2
        val v1 = a1 * state1 + a2 * v3
        val v2 = state2 + a2 * state1 + a3 * v3
        state1 = 2f * v1 - state1
        state2 = 2f * v2 - state2
        return k * v1
    }
}

/**
 * Pen-on-paper sound from filtered noise. Pure arithmetic: no Android types and
 * no allocation after construction. Not thread safe; the audio thread owns it.
 */
class PenSoundSynth(sampleRate: Int, seed: Int = 0x5EED) {
    private val rate = sampleRate.coerceAtLeast(8_000).toFloat()
    private val timbres = Array(PenSoundTool.entries.size) { timbreOf(PenSoundTool.entries[it]) }

    private val body = NoiseBand(rate)
    private val scratch = NoiseBand(rate)
    private val tapBand = NoiseBand(rate)

    private val attack = smoothing(ATTACK_SECONDS)
    private val release = smoothing(RELEASE_SECONDS)
    private val toneStep = smoothing(TONE_SECONDS)
    private val volumeStep = smoothing(VOLUME_SECONDS)
    private val grainRise = smoothing(GRAIN_RISE_SECONDS)
    private val driftStep = smoothing(0.05f)
    private val driftChance = 10f * CONTROL_FRAMES / rate
    private val tapRiseFrames = (TAP_RISE_SECONDS * rate).toInt().coerceAtLeast(1)

    // Each source repeats only after 2^32 draws, hours of sound: no loop to notice.
    // Grain timing has its own source, or every grain would drag in the same few noise values.
    private val friction = NoiseSource(seed)
    private val chance = NoiseSource(seed.inv() * 31)

    private var timbre = timbres[PenSoundTool.PEN.ordinal]
    private var framesToControl = 0
    private var levelStage = 0f
    private var level = 0f
    private var speed = 0f
    private var volume = 0f

    private var grainImpulse = 0f
    private var grain = 0f
    private var grainDecay = 0f
    private var grainChance = 0f
    private var grainSize = 0f
    private var drift = 1f
    private var driftTarget = 1f

    private var tapLevel = 0f
    private var tapDecay = 0f
    private var tapRise = 0f
    private var tapRiseLeft = 0

    /** True when the next frames are exactly zero unless the pen moves or lands. */
    var isSilent: Boolean = true
        private set

    private fun smoothing(seconds: Float): Float = 1f - exp(-1f / (seconds * rate))

    /** The nib lands. Safe while an earlier tap is still ringing. */
    fun tap(tool: PenSoundTool) {
        val landing = timbres[tool.ordinal]
        tapBand.tune(landing.tapHz, 1f)
        tapDecay = 1f - smoothing(landing.tapSeconds)
        // No two landings are equally hard.
        val peak = landing.tapLevel * (1f + 0.2f * chance.next())
        tapRise = (peak - tapLevel) / tapRiseFrames
        tapRiseLeft = tapRiseFrames
        isSilent = false
    }

    /** Writes [frames] mono samples in [-1, 1] for a pen moving at [speedDp] dp per second. */
    fun render(out: FloatArray, frames: Int, tool: PenSoundTool, speedDp: Float, volume: Float) {
        val volumeTarget = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0f
        val wanted = timbres[tool.ordinal]
        val loudness = penSoundLoudness(speedDp)
        val speedTarget = if (loudness > 0f) speedDp.coerceAtMost(3_000f) else 0f

        if (isSilent || (level == 0f && tapLevel == 0f && tapRiseLeft == 0)) {
            // Nothing is sounding, so nothing can click: take the new values as they are.
            this.volume = volumeTarget
            if (volumeTarget == 0f || (loudness == 0f && tapRiseLeft == 0)) {
                out.fill(0f, 0, frames)
                tapRiseLeft = 0
                isSilent = true
                return
            }
            timbre = wanted
            speed = speedTarget
            framesToControl = 0
            isSilent = false
        }

        for (i in 0 until frames) {
            // Another tool's timbre may only come in once this one has faded out.
            if (timbre !== wanted && level < 0.003f) {
                timbre = wanted
                framesToControl = 0
            }
            if (framesToControl == 0) {
                framesToControl = CONTROL_FRAMES
                control()
            }
            framesToControl--

            this.volume += (volumeTarget - this.volume) * volumeStep
            speed += (speedTarget - speed) * toneStep
            val levelTarget = if (timbre === wanted) loudness * timbre.level else 0f
            val step = if (levelTarget > levelStage) attack else release
            levelStage += (levelTarget - levelStage) * step
            level += (levelStage - level) * step
            if (levelTarget == 0f && level < SILENCE && levelStage < SILENCE) {
                level = 0f
                levelStage = 0f
            }

            var sample = 0f
            if (level > 0f) sample = rubbing() * level
            if (tapRiseLeft > 0 || tapLevel > 0f) sample += landing()

            sample *= this.volume
            out[i] = sample / sqrt(1f + sample * sample)
        }

        if (volumeTarget == 0f && this.volume < SILENCE) {
            level = 0f
            levelStage = 0f
            tapLevel = 0f
            tapRiseLeft = 0
        }
        isSilent = level == 0f && levelStage == 0f && tapLevel == 0f && tapRiseLeft == 0
    }

    private fun control() {
        val brightness = penSoundBrightness(speed)
        body.tune(timbre.bodyHz * (1f + 0.3f * brightness), 0.7f)
        scratch.tune(
            timbre.scratchLowHz + (timbre.scratchHighHz - timbre.scratchLowHz) * brightness,
            timbre.scratchQ
        )
        val grainsPerSecond = (timbre.grainsPerDp * speed).coerceIn(25f, 1_200f)
        grainChance = grainsPerSecond / rate
        grainDecay = 1f - smoothing(timbre.grainSeconds)
        // Keeps the average at one whatever the rate; the cap stops a rare grain from popping.
        grainSize = (1f / (grainsPerSecond * timbre.grainSeconds)).coerceAtMost(5f)
        // A hand never presses evenly: wander by up to a fifth, a few times a second.
        if (abs(chance.next()) < driftChance) driftTarget = 1f + 0.2f * chance.next()
    }

    private fun rubbing(): Float {
        val hit = (chance.next() + 1f) * 0.5f
        grainImpulse *= grainDecay
        // `hit / grainChance` is itself uniform in 0..1 once a grain is struck.
        if (hit < grainChance) grainImpulse += 2f * grainSize * hit / grainChance
        grain += (grainImpulse - grain) * grainRise
        drift += (driftTarget - drift) * driftStep

        val rub = body.next(friction.next()) * timbre.bodyMix + scratch.next(friction.next()) * (1f - timbre.bodyMix)
        // Piled-up grains bend over instead of cracking.
        val texture = 1.6f * grain / (1f + 0.6f * grain)
        return rub * (1f - timbre.grainDepth + timbre.grainDepth * texture) * drift
    }

    private fun landing(): Float {
        if (tapRiseLeft > 0) {
            tapRiseLeft--
            tapLevel += tapRise
        } else {
            tapLevel *= tapDecay
            if (tapLevel < SILENCE) tapLevel = 0f
        }
        return tapBand.next(friction.next()) * tapLevel
    }
}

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
private const val TAP_RISE_SECONDS = 0.0012f

/** White noise: xorshift32 with a multiply, because neighbouring raw xorshift values are related. */
internal class NoiseSource(seed: Int) {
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
    private var band = 0f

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
        step(noise)
        return k * band
    }

    private fun step(noise: Float) {
        val v3 = noise * inputGain - state2
        val v1 = a1 * state1 + a2 * v3
        val v2 = state2 + a2 * state1 + a3 * v3
        state1 = 2f * v1 - state1
        state2 = 2f * v2 - state2
        band = v1
    }
}

/** Gentle 12 dB per octave low-pass that takes the hiss off a soft tip. */
private class SoftEdge(private val sampleRate: Float) {
    private var coefficient = 0f
    private var first = 0f
    private var second = 0f

    fun tune(hz: Float) {
        coefficient = 1f - exp(-2f * PI.toFloat() * hz / sampleRate)
    }

    fun next(input: Float): Float {
        first += (input - first) * coefficient
        second += (first - second) * coefficient
        return second
    }
}

/**
 * Pen-on-paper sound from filtered noise. Pure arithmetic: no Android types and
 * no allocation after construction. Not thread safe; the audio thread owns it.
 */
class PenSoundSynth internal constructor(
    sampleRate: Int,
    seed: Int,
    recordingFor: (PenSoundTool) -> PaperRecording? = { null },
    timbreFor: (PenSoundTool) -> PenTimbre
) {

    /** @param variant plays that version of every tool; null plays the chosen one. */
    constructor(sampleRate: Int, seed: Int = 0x5EED, variant: PenSoundVariant? = null) :
        this(sampleRate, seed, timbreFor = { tool -> penTimbre(tool, variant ?: chosenVariant(tool)) })

    private val rate = sampleRate.coerceAtLeast(8_000).toFloat()
    private val timbres = Array(PenSoundTool.entries.size) { timbreFor(PenSoundTool.entries[it]) }

    private val body = NoiseBand(rate)
    private val scratch = NoiseBand(rate)
    private val air = NoiseBand(rate)
    private val hush = SoftEdge(rate)

    /** Real recordings replace the noise bands for the tools that have one. */
    private val recordings = Array(PenSoundTool.entries.size) { index ->
        recordingFor(PenSoundTool.entries[index])?.let { RecordingGrains(it, rate, NoiseSource(seed + index)) }
    }
    private var recording: RecordingGrains? = null
    private val tapBand = NoiseBand(rate)

    private val attack = smoothing(ATTACK_SECONDS)
    private val release = smoothing(RELEASE_SECONDS)
    private val toneStep = smoothing(TONE_SECONDS)
    private val volumeStep = smoothing(VOLUME_SECONDS)
    private val driftStep = smoothing(0.05f)
    private val tapRiseFrames = (TAP_RISE_SECONDS * rate).toInt().coerceAtLeast(1)

    // Each source repeats only after 2^32 draws, hours of sound: no loop to notice.
    // Grain timing has its own source, or every grain would drag in the same few noise values.
    private val friction = NoiseSource(seed)
    private val chance = NoiseSource(seed.inv() * 31)
    private val breath = NoiseSource(seed * 17 + 5)

    private var timbre = timbres[PenSoundTool.PEN.ordinal]
    private var framesToControl = 0
    private var levelStage = 0f
    private var level = 0f
    private var speed = 0f
    private var direction = 0f
    private var airLevel = 0f
    private var brightness = 0f
    private var volume = 0f

    private var grainImpulse = 0f
    private var grain = 0f
    private var grainRise = 0f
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

    /**
     * Writes [frames] mono samples in [-1, 1] for a pen moving at [speedDp] dp per second.
     * [heading] runs from -1 (up and left) to 1 (down and right); some tips rub differently each way.
     */
    fun render(
        out: FloatArray,
        frames: Int,
        tool: PenSoundTool,
        speedDp: Float,
        volume: Float,
        heading: Float = 0f
    ) {
        val volumeTarget = if (volume.isFinite()) volume.coerceIn(0f, 1f) else 0f
        val wanted = timbres[tool.ordinal]
        val loudness = penSoundLoudness(speedDp)
        val speedTarget = if (loudness > 0f) speedDp.coerceAtMost(3_000f) else 0f
        val headingTarget = if (heading.isFinite()) heading.coerceIn(-1f, 1f) else 0f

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
            recording = recordings[tool.ordinal]
            speed = speedTarget
            direction = headingTarget
            framesToControl = 0
            isSilent = false
        }

        for (i in 0 until frames) {
            // Another tool's timbre may only come in once this one has faded out.
            if (timbre !== wanted && level < 0.003f) {
                timbre = wanted
                recording = recordings[tool.ordinal]
                framesToControl = 0
            }
            if (framesToControl == 0) {
                framesToControl = CONTROL_FRAMES
                control()
            }
            framesToControl--

            this.volume += (volumeTarget - this.volume) * volumeStep
            speed += (speedTarget - speed) * toneStep
            direction += (headingTarget - direction) * toneStep
            val levelTarget = if (timbre === wanted) loudness * timbre.level else 0f
            val step = if (levelTarget > levelStage) attack else release
            levelStage += (levelTarget - levelStage) * step
            level += (levelStage - level) * step
            if (levelTarget == 0f && level < SILENCE && levelStage < SILENCE) {
                level = 0f
                levelStage = 0f
            }

            var sample = 0f
            if (level > 0f) sample = rubbing() * level * (1f + timbre.directionSwing * direction)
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
        brightness = penSoundBrightness(speed)
        val lean = 1f + 0.5f * timbre.directionSwing * direction
        body.tune(timbre.bodyHz * (1f + 0.3f * brightness), 0.7f)
        scratch.tune(
            (timbre.scratchLowHz + (timbre.scratchHighHz - timbre.scratchLowHz) * brightness) * lean,
            timbre.scratchQ
        )
        if (timbre.airMix > 0f) {
            air.tune(timbre.airHz, 0.7f)
            // Slow strokes lose their top first.
            airLevel = timbre.airMix * brightness
        }
        if (timbre.hushHz > 0f) hush.tune(timbre.hushHz)
        val grainsPerSecond = (timbre.grainsPerDp * speed).coerceIn(25f, 1_200f)
        grainChance = grainsPerSecond / rate
        grainRise = smoothing(timbre.grainRiseSeconds)
        grainDecay = 1f - smoothing(timbre.grainSeconds)
        // Keeps the average at one whatever the rate; the cap stops a rare grain from popping.
        grainSize = (1f / (grainsPerSecond * timbre.grainSeconds)).coerceAtMost(5f)
        // A hand never presses evenly: the contact wanders a few times a second.
        val driftChance = timbre.contactChangesPerSecond * CONTROL_FRAMES / rate
        if (abs(chance.next()) < driftChance) driftTarget = 1f + timbre.contactDepth * chance.next()
    }

    private fun rubbing(): Float {
        recording?.let { return it.next(brightness) }
        val hit = (chance.next() + 1f) * 0.5f
        grainImpulse *= grainDecay
        // `hit / grainChance` is itself uniform in 0..1 once a grain is struck.
        if (hit < grainChance) grainImpulse += 2f * grainSize * hit / grainChance
        grain += (grainImpulse - grain) * grainRise
        drift += (driftTarget - drift) * driftStep

        var rub = body.next(friction.next()) * timbre.bodyMix + scratch.next(friction.next()) * (1f - timbre.bodyMix)
        if (timbre.airMix > 0f) rub += air.next(breath.next()) * airLevel
        // Piled-up grains bend over instead of cracking.
        val texture = 1.6f * grain / (1f + 0.6f * grain)
        val sound = rub * (1f - timbre.grainDepth + timbre.grainDepth * texture) * drift
        return if (timbre.hushHz > 0f) hush.next(sound) else sound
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

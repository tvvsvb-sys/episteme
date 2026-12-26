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

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import com.aryan.reader.pdf.InkType
import timber.log.Timber
import java.util.concurrent.locks.LockSupport

private const val PEN_SOUND_TAG = "PenSound"

/** Long enough to bridge the lifts between words, so the track is not reopened for each one. */
private const val IDLE_RELEASE_SECONDS = 4

/** A device that refuses this often will not start working; stop asking. */
private const val MAX_FAILURES = 3

/**
 * Plays writing sounds for the strokes reported to it.
 *
 * Call the stroke functions from the UI thread. They only write a few numbers;
 * opening the [AudioTrack], synthesis and release all happen on a private
 * thread that sleeps while nobody writes. Any audio failure makes the player
 * silent and is never thrown to the caller.
 *
 * Media volume is not silenced by the ringer, so the ringer mode is checked here:
 * at every stroke and one-shot, and about once a second in between.
 *
 * No audio focus is requested, so music and text-to-speech carry on untouched.
 */
class PenSoundPlayer(context: Context, enabled: Boolean, volume: Float) {
    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val tracker = PenStrokeTracker(context.resources.displayMetrics.density)
    private val requests = PenSoundRequests()

    /** On/off setting. May change at any time, including mid-stroke. */
    @Volatile
    var enabled: Boolean = enabled

    /** Volume setting, 0..1. May change at any time, including mid-stroke. */
    @Volatile
    var volume: Float = volume

    /** From [penSoundRoughness]; set it when the page's paper changes. */
    @Volatile
    var roughness: Float = 1f

    @Volatile
    private var paused = false

    @Volatile
    private var released = false

    private val canPlay: Boolean
        get() = enabled && volume > 0f && !paused && !released

    private val thread = Thread(::runAudio, "PenSound").apply {
        isDaemon = true
        start()
    }

    /** The nib landed with [tool]. Tools without a sound are ignored. */
    fun strokeStart(tool: InkType) {
        strokeStart(tool.penSoundTool() ?: return)
    }

    fun strokeStart(tool: PenSoundTool) {
        if (!canPlay) return
        tracker.start(tool, System.nanoTime())
        LockSupport.unpark(thread)
    }

    /** Plays a one-shot, such as a page turn. */
    fun play(effect: PenSoundEffect) {
        if (!canPlay) return
        requests.add(effect)
        LockSupport.unpark(thread)
    }

    /** One pointer sample of the current stroke, in screen pixels; ignored between strokes. */
    fun strokeMove(xPx: Float, yPx: Float, eventTimeMillis: Long) {
        tracker.move(xPx, yPx, eventTimeMillis, System.nanoTime())
    }

    fun strokeEnd() {
        tracker.end(System.nanoTime())
    }

    /** The gesture became something else (a pan, a pinch). Safe to repeat. */
    fun strokeCancel() {
        tracker.cancel(System.nanoTime())
    }

    /** Fades out and gives the audio track back. Call from ON_PAUSE. */
    fun pause() {
        paused = true
        strokeCancel()
    }

    fun resume() {
        paused = false
    }

    /** Ends the player for good. */
    fun release() {
        released = true
        strokeCancel()
        LockSupport.unpark(thread)
    }

    private fun runAudio() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val sampleRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
                .takeIf { it in 8_000..192_000 } ?: 48_000
            val renderer = PenSoundRenderer(tracker, requests, sampleRate)
            val block = FloatArray(burstFrames(sampleRate))
            var failures = 0
            while (!released && failures < MAX_FAILURES) {
                if (!renderer.hasNew) {
                    LockSupport.park(this)
                } else if (!canPlay || !ringerAllowsSound()) {
                    renderer.skipNew()
                } else if (playUntilIdle(renderer, block, sampleRate)) {
                    failures = 0
                } else {
                    failures++
                    renderer.skipNew()
                }
            }
        } catch (e: Exception) {
            Timber.tag(PEN_SOUND_TAG).w(e, "Pen sounds are off")
        }
    }

    /** Owns one [AudioTrack] from first sound to release. Returns false if the device failed. */
    private fun playUntilIdle(renderer: PenSoundRenderer, block: FloatArray, sampleRate: Int): Boolean {
        var track: AudioTrack? = null
        try {
            track = openTrack(sampleRate, block.size)
            track.play()
            var underruns = track.underrunCount
            var quietFrames = 0
            var muted = false
            var framesToRingerCheck = 0
            while (true) {
                framesToRingerCheck -= block.size
                if (renderer.hasNew || framesToRingerCheck <= 0) {
                    muted = !ringerAllowsSound()
                    framesToRingerCheck = sampleRate
                }
                val closing = muted || !canPlay
                renderer.render(block, block.size, System.nanoTime(), if (closing) 0f else volume, roughness)

                val written = track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                if (written < block.size) {
                    Timber.tag(PEN_SOUND_TAG).w("Audio write failed: $written")
                    return false
                }

                quietFrames = if (renderer.isSilent) quietFrames + block.size else 0
                // Everything audible has left the buffer once it has been refilled with silence.
                val quietLimit = if (closing) track.bufferSizeInFrames else IDLE_RELEASE_SECONDS * sampleRate
                if (quietFrames >= quietLimit) return true

                // Start with the shortest queue and lengthen it only if this device cannot keep up.
                val now = track.underrunCount
                if (now > underruns) {
                    underruns = now
                    track.setBufferSizeInFrames(track.bufferSizeInFrames + block.size)
                }
            }
        } catch (e: Exception) {
            Timber.tag(PEN_SOUND_TAG).w(e, "Audio track failed")
            return false
        } finally {
            track?.release()
        }
    }

    private fun openTrack(sampleRate: Int, burst: Int): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                // Follows the media volume, as the approved design did in the browser.
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(maxOf(minBytes, 4 * burst * Float.SIZE_BYTES))
            .build()
        track.setBufferSizeInFrames(2 * burst)
        return track
    }

    private fun burstFrames(sampleRate: Int): Int {
        val reported = audioManager
            ?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)
            ?.toIntOrNull()
        // 2 to 10 ms: smaller wastes wake-ups, larger makes the sound trail the pen.
        return (reported ?: 0).coerceIn(sampleRate / 500, sampleRate / 100)
    }

    /** Silent and vibrate mode silence the pen as well; no audio service means no sound. */
    private fun ringerAllowsSound(): Boolean =
        audioManager?.ringerMode == AudioManager.RINGER_MODE_NORMAL
}

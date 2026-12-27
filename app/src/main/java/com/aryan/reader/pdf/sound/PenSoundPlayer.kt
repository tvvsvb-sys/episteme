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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import androidx.core.content.ContextCompat
import com.aryan.reader.pdf.InkType
import timber.log.Timber
import java.util.concurrent.locks.LockSupport

private const val PEN_SOUND_TAG = "PenSound"
private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"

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
 * The pen keeps its own loudness, like a real one: [steadyPenGain] cancels out the media volume,
 * and only the pen's slider changes it. Vibrate and silent mode are left alone on purpose. With
 * the media volume at zero Android mutes that stream, so the pen moves to the alarm stream, at the
 * same loudness. The alarm volume is only read, never changed.
 *
 * No audio focus is requested, so music and text-to-speech carry on untouched.
 */
class PenSoundPlayer(context: Context, enabled: Boolean, volume: Float) {
    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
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
    private var steadyGain = 1f

    /** True while the media volume is zero, when only the alarm stream can be heard. */
    @Volatile
    private var onAlarmStream = false

    /** Audio thread only: the track closed to move to the other stream, not because the pen rested. */
    private var isMoving = false

    @Volatile
    private var outputType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

    private val volumeChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = readMediaVolume()
    }

    private val routeChanges = AudioRouting.OnRoutingChangedListener { readOutput(it) }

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

    init {
        readMediaVolume()
        runCatching {
            ContextCompat.registerReceiver(
                appContext, volumeChanges, IntentFilter(VOLUME_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun readOutput(routing: AudioRouting) {
        runCatching { routing.routedDevice?.type }.getOrNull()?.let { outputType = it }
        readMediaVolume()
    }

    private fun readMediaVolume() {
        val audio = audioManager ?: return
        val muted = runCatching {
            !audio.isVolumeFixed && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
        }.getOrDefault(false)
        val stream = if (muted) AudioManager.STREAM_ALARM else AudioManager.STREAM_MUSIC
        steadyGain = runCatching {
            val index = audio.getStreamVolume(stream)
            if (index == 0 || audio.isVolumeFixed) return@runCatching 1f
            val known = if (Build.VERSION.SDK_INT >= 28) {
                runCatching { audio.getStreamVolumeDb(stream, index, outputType) }.getOrNull()?.takeIf { it.isFinite() }
            } else {
                null
            }
            steadyPenGain(known ?: usualMediaDb(index.toFloat() / audio.getStreamMaxVolume(stream)))
        }.getOrDefault(1f)
        onAlarmStream = muted
    }

    /** Alarms also play aloud beside headphones; the pen must stay in them. */
    private fun headphones(): AudioDeviceInfo? = runCatching {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
    }.getOrNull()

    /** Ringing, or in a phone or video call: the other side must not hear the pen. */
    private fun isOnCall(): Boolean = runCatching {
        audioManager?.mode.let { it != null && it != AudioManager.MODE_NORMAL }
    }.getOrDefault(false)

    /** The nib landed with [tool]. Tools without a sound are ignored. */
    fun strokeStart(tool: InkType) {
        strokeStart(tool.penSoundTool() ?: return)
    }

    fun strokeStart(tool: PenSoundTool) {
        if (!canPlay || isOnCall()) return
        tracker.start(tool, System.nanoTime())
        LockSupport.unpark(thread)
    }

    /** Plays a one-shot, such as a page turn. */
    fun play(effect: PenSoundEffect) {
        if (!canPlay || isOnCall()) return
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
        if (!released) runCatching { appContext.unregisterReceiver(volumeChanges) }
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
                if (!renderer.hasNew && !isMoving) {
                    LockSupport.park(this)
                    continue
                }
                isMoving = false
                if (!canPlay) {
                    renderer.skipNew()
                } else if (playUntilIdle(renderer, block, sampleRate)) {
                    failures = 0
                } else {
                    failures++
                    renderer.skipNew()
                }
            }
            if (failures >= MAX_FAILURES) Timber.tag(PEN_SOUND_TAG).w("Pen sounds are off after $failures failures")
        } catch (e: Exception) {
            Timber.tag(PEN_SOUND_TAG).w(e, "Pen sounds are off")
        }
    }

    /** Owns one [AudioTrack] from first sound to release. Returns false if the device failed. */
    private fun playUntilIdle(renderer: PenSoundRenderer, block: FloatArray, sampleRate: Int): Boolean {
        var track: AudioTrack? = null
        try {
            val alarm = onAlarmStream
            track = openTrack(sampleRate, block.size, alarm)
            track.addOnRoutingChangedListener(routeChanges, Handler(Looper.getMainLooper()))
            readOutput(track)
            track.play()
            val steady = SteadyGain(sampleRate)
            var underruns = track.underrunCount
            var quietFrames = 0
            while (true) {
                val closing = !canPlay
                renderer.render(block, block.size, System.nanoTime(), if (closing) 0f else volume, roughness)
                steady.apply(block, steadyGain)

                val written = track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING)
                if (written < block.size) {
                    Timber.tag(PEN_SOUND_TAG).w("Audio write failed: $written")
                    return false
                }

                quietFrames = if (renderer.isSilent) quietFrames + block.size else 0
                // Everything audible has left the buffer once it has been refilled with silence.
                val quietLimit = if (closing) track.bufferSizeInFrames else IDLE_RELEASE_SECONDS * sampleRate
                if (quietFrames >= quietLimit) return true
                if (alarm != onAlarmStream) {
                    isMoving = true
                    return true
                }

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

    private fun openTrack(sampleRate: Int, burst: Int, alarm: Boolean): AudioTrack {
        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_MEDIA)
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
        if (alarm) headphones()?.let { track.preferredDevice = it }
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
}

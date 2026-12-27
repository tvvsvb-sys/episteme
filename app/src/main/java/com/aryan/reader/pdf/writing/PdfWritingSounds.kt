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
package com.aryan.reader.pdf.writing

import android.content.Context
import android.media.AudioManager
import android.view.InputDevice
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.PdfDrawingState
import com.aryan.reader.pdf.PdfStrokeListener
import com.aryan.reader.pdf.sound.DESIGN_VOLUME
import com.aryan.reader.pdf.sound.PenSoundEffect
import com.aryan.reader.pdf.sound.PenSoundPlayer
import com.aryan.reader.pdf.sound.loadPenSoundEnabled
import com.aryan.reader.pdf.sound.loadPenSoundVolume
import com.aryan.reader.pdf.sound.penSoundRoughness
import com.aryan.reader.pdf.sound.savePenSoundEnabled
import com.aryan.reader.pdf.sound.savePenSoundVolume
import kotlinx.coroutines.flow.drop

/** The volume of the settings panel, 0..1, where 1 is the loudest the pen gets. */
internal fun shownSoundVolume(stored: Float): Float = (stored / DESIGN_VOLUME).coerceIn(0f, 1f)

internal fun storedSoundVolume(shown: Float): Float = shown.coerceIn(0f, 1f) * DESIGN_VOLUME

/** Writing sounds of one reader, with their settings. */
@Stable
internal class PdfWritingSounds(private val context: Context) : PdfStrokeListener {
    var isOn: Boolean by mutableStateOf(loadPenSoundEnabled(context))
        private set
    var volume: Float by mutableFloatStateOf(shownSoundVolume(loadPenSoundVolume(context)))
        private set
    val player = PenSoundPlayer(context, isOn, storedSoundVolume(volume))

    /** Turning the sounds on always starts at the loudest; the slider lowers it from there. */
    fun change(isOn: Boolean, volume: Float) {
        val volume = if (isOn && !this.isOn) 1f else volume
        if (isOn != this.isOn) {
            this.isOn = isOn
            player.enabled = isOn
            savePenSoundEnabled(context, isOn)
        }
        if (volume != this.volume) {
            this.volume = volume
            player.volume = storedSoundVolume(volume)
            savePenSoundVolume(context, storedSoundVolume(volume))
        }
    }

    override fun onStrokeStart(tool: InkType) = player.strokeStart(tool)
    override fun onStrokeMove(xPx: Float, yPx: Float, eventTimeMillis: Long) = player.strokeMove(xPx, yPx, eventTimeMillis)
    override fun onStrokeEnd() = player.strokeEnd()
    override fun onStrokeCancel() = player.strokeCancel()
}

/** Sounds for the strokes of [drawingState], silent while the reader is not in front. */
@Composable
internal fun rememberPdfWritingSounds(drawingState: PdfDrawingState, textureId: String?): PdfWritingSounds {
    val context = LocalContext.current.applicationContext
    val sounds = remember { PdfWritingSounds(context) }
    SideEffect { sounds.player.roughness = penSoundRoughness(textureId) }
    DisposableEffect(drawingState) {
        drawingState.strokeListener = sounds
        onDispose { drawingState.strokeListener = null }
    }
    DisposableEffect(sounds) { onDispose { sounds.player.release() } }
    // The pen can play on the alarm stream; the volume keys must never change the alarms.
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val before = activity?.volumeControlStream
        activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        onDispose { if (before != null) activity.volumeControlStream = before }
    }
    LifecycleResumeEffect(sounds) {
        sounds.player.resume()
        onPauseOrDispose { sounds.player.pause() }
    }
    return sounds
}

/** Plays the turning page each time another page comes up while [isReading]. */
@Composable
internal fun PageTurnSounds(sounds: PdfWritingSounds, pager: PagerState, isReading: () -> Boolean) {
    val currentIsReading by rememberUpdatedState(isReading)
    LaunchedEffect(sounds, pager) {
        snapshotFlow { pager.currentPage }.drop(1).collect {
            if (currentIsReading()) sounds.player.play(PenSoundEffect.PAGE_TURN)
        }
    }
}

internal fun deviceHasStylus(): Boolean = InputDevice.getDeviceIds().any { id ->
    InputDevice.getDevice(id)?.supportsSource(InputDevice.SOURCE_STYLUS) == true
}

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
import androidx.core.content.edit
import com.aryan.reader.pdf.SETTINGS_PREFS_NAME

internal const val PEN_SOUND_ENABLED_KEY = "pdf_pen_sound_enabled"
internal const val PEN_SOUND_VOLUME_KEY = "pdf_pen_sound_level" // A new name, so that everyone starts at the new maximum.
internal const val PEN_SOUND_DEFAULT_VOLUME = DESIGN_VOLUME

internal fun savePenSoundEnabled(context: Context, isEnabled: Boolean) {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit { putBoolean(PEN_SOUND_ENABLED_KEY, isEnabled) }
}

internal fun loadPenSoundEnabled(context: Context): Boolean {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getBoolean(PEN_SOUND_ENABLED_KEY, true)
}

/** [volume] is 0..1. */
internal fun savePenSoundVolume(context: Context, volume: Float) {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit { putFloat(PEN_SOUND_VOLUME_KEY, volume.coerceIn(0f, 1f)) }
}

internal fun loadPenSoundVolume(context: Context): Float {
    val prefs = context.getSharedPreferences(SETTINGS_PREFS_NAME, Context.MODE_PRIVATE)
    return prefs.getFloat(PEN_SOUND_VOLUME_KEY, PEN_SOUND_DEFAULT_VOLUME).coerceIn(0f, 1f)
}

package com.aryan.reader.shared.pdf

import kotlin.math.pow

/**
 * How hard the user has to press for a full-weight line.
 *
 * The curve is applied once, while drawing, and the result is what gets saved.
 * Changing the setting later never alters ink that is already on the page.
 */
enum class SharedPdfPressureSensitivity(internal val exponent: Float) {
    /** Full weight with a light hand. */
    LIGHT(0.55f),
    NORMAL(0.7f),
    /** Needs a firm hand for full weight. */
    FIRM(1.25f);

    companion object {
        fun fromName(name: String?): SharedPdfPressureSensitivity = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

/** Raw stylus pressure to line weight, both 0..1; unknown pressure stays unknown. */
fun sharedPdfPressureResponse(raw: Float, sensitivity: SharedPdfPressureSensitivity): Float {
    if (!raw.isFinite() || raw < 0f) return PDF_INK_UNKNOWN
    return raw.coerceAtMost(1f).pow(sensitivity.exponent)
}

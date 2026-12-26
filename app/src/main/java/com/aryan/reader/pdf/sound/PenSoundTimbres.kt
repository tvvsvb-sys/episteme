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

/** Versions of a tool's sound to choose between by ear. */
enum class PenSoundVariant { ORIGINAL, A, B, C }

/**
 * The version each tool plays. This table is the only thing to edit once a
 * version has been picked by ear.
 */
internal fun chosenVariant(tool: PenSoundTool): PenSoundVariant = when (tool) {
    PenSoundTool.PEN -> PenSoundVariant.ORIGINAL // Approved by ear.
    PenSoundTool.PENCIL -> PenSoundVariant.ORIGINAL // Rejected by ear; awaiting a pick.
    PenSoundTool.FOUNTAIN_PEN -> PenSoundVariant.ORIGINAL // Rejected by ear; awaiting a pick.
    PenSoundTool.HIGHLIGHTER -> PenSoundVariant.ORIGINAL // Rejected by ear; awaiting a pick.
    PenSoundTool.ERASER -> PenSoundVariant.ORIGINAL // Rejected by ear; awaiting a pick.
}

internal fun penTimbre(tool: PenSoundTool, variant: PenSoundVariant): PenTimbre = when (tool) {
    PenSoundTool.PENCIL -> pencilCandidate(variant)
    PenSoundTool.PEN -> penCandidate(variant)
    PenSoundTool.FOUNTAIN_PEN -> fountainCandidate(variant)
    PenSoundTool.HIGHLIGHTER -> highlighterCandidate(variant)
    PenSoundTool.ERASER -> eraserCandidate(variant)
}

/**
 * How one tool rubs on paper.
 *
 * Two noise bands: a fixed low "body" (the barrel and the page) and a "scratch"
 * band that slides up with speed. Both are multiplied by random grains, one per
 * paper fibre crossed, so their rate also follows speed.
 */
internal class PenTimbre(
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
    val tapSeconds: Float,
    /** Slow rise turns a grain from a tick into a bump. */
    val grainRiseSeconds: Float = 0.00025f,
    /** Third, high band heard only at speed; 0 leaves it out. */
    val airHz: Float = 0f,
    val airMix: Float = 0f,
    /** Low-pass over everything; 0 leaves it out. */
    val hushHz: Float = 0f,
    /** How much, and how often, the pressure of the hand wanders. */
    val contactDepth: Float = 0.2f,
    val contactChangesPerSecond: Float = 10f,
    /** Louder and brighter by this fraction one way, softer the other. */
    val directionSwing: Float = 0f
)

private fun original(tool: PenSoundTool): PenTimbre = when (tool) {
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

// Candidates A, B and C, fitted to measurements of CC0 recordings unless noted. All match the
// loudness of the original pen.

private fun pencilCandidate(variant: PenSoundVariant): PenTimbre = when (variant) {
    PenSoundVariant.ORIGINAL -> original(PenSoundTool.PENCIL)
    // Closest to the pencil recordings.
    PenSoundVariant.A -> PenTimbre(
        level = 0.0471f, bodyHz = 740f, bodyMix = 0.586f,
        scratchLowHz = 707f, scratchHighHz = 1080f, scratchQ = 0.624f,
        grainDepth = 0.94f, grainsPerDp = 0.377f, grainSeconds = 0.00734f,
        tapHz = 1500f, tapLevel = 0.024f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.00099f, airHz = 7810f, airMix = 0.869f, hushHz = 0f,
        contactDepth = 0.9f, contactChangesPerSecond = 16.5f, directionSwing = 0.08f
    )
    // The recordings' tone with the smoothness of the approved pen.
    PenSoundVariant.B -> PenTimbre(
        level = 0.0882f, bodyHz = 535f, bodyMix = 0.343f,
        scratchLowHz = 4490f, scratchHighHz = 7380f, scratchQ = 0.621f,
        grainDepth = 0.329f, grainsPerDp = 1.23f, grainSeconds = 0.00105f,
        tapHz = 1500f, tapLevel = 0.024f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.000522f, airHz = 8470f, airMix = 0.519f, hushHz = 12800f,
        contactDepth = 0.447f, contactChangesPerSecond = 10.6f, directionSwing = 0.08f
    )
    // Softer lead: darker, grain between A and B.
    PenSoundVariant.C -> PenTimbre(
        level = 0.1161f, bodyHz = 637f, bodyMix = 0.405f,
        scratchLowHz = 3940f, scratchHighHz = 8310f, scratchQ = 0.735f,
        grainDepth = 0.378f, grainsPerDp = 0.15f, grainSeconds = 0.00181f,
        tapHz = 1500f, tapLevel = 0.024f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.00066f, airHz = 9020f, airMix = 0.0876f, hushHz = 9370f,
        contactDepth = 0.1f, contactChangesPerSecond = 9.89f, directionSwing = 0.08f
    )
}

private fun penCandidate(variant: PenSoundVariant): PenTimbre = when (variant) {
    PenSoundVariant.ORIGINAL -> original(PenSoundTool.PEN)
    // Closest to the ballpoint recordings: low, with a clear paper grain.
    PenSoundVariant.A -> PenTimbre(
        level = 0.0624f, bodyHz = 253f, bodyMix = 0.781f,
        scratchLowHz = 2430f, scratchHighHz = 5130f, scratchQ = 0.561f,
        grainDepth = 0.662f, grainsPerDp = 0.229f, grainSeconds = 0.00203f,
        tapHz = 1100f, tapLevel = 0.026f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.000342f, airHz = 7090f, airMix = 0.725f, hushHz = 13200f,
        contactDepth = 0.9f, contactChangesPerSecond = 16.4f, directionSwing = 0.04f
    )
    // Tone of the recordings, smooth like the original.
    PenSoundVariant.B -> PenTimbre(
        level = 0.0890f, bodyHz = 372f, bodyMix = 0.477f,
        scratchLowHz = 3870f, scratchHighHz = 7530f, scratchQ = 0.887f,
        grainDepth = 0.166f, grainsPerDp = 1.4f, grainSeconds = 0.0031f,
        tapHz = 1100f, tapLevel = 0.026f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.00105f, airHz = 8820f, airMix = 0.495f, hushHz = 9530f,
        contactDepth = 0.588f, contactChangesPerSecond = 15.1f, directionSwing = 0.04f
    )
    // Warmest: darker, a little grain.
    PenSoundVariant.C -> PenTimbre(
        level = 0.0570f, bodyHz = 297f, bodyMix = 0.836f,
        scratchLowHz = 3250f, scratchHighHz = 4300f, scratchQ = 0.586f,
        grainDepth = 0.415f, grainsPerDp = 0.317f, grainSeconds = 0.00303f,
        tapHz = 1100f, tapLevel = 0.026f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.00047f, airHz = 6780f, airMix = 0.48f, hushHz = 0f,
        contactDepth = 0.874f, contactChangesPerSecond = 16.8f, directionSwing = 0.04f
    )
}

private fun fountainCandidate(variant: PenSoundVariant): PenTimbre = when (variant) {
    PenSoundVariant.ORIGINAL -> original(PenSoundTool.FOUNTAIN_PEN)
    // Smoothest: a wet glide with no nib. Not based on recordings; none were found.
    PenSoundVariant.A -> PenTimbre(
        level = 0.0783f, bodyHz = 650f, bodyMix = 0.6f,
        scratchLowHz = 1400f, scratchHighHz = 2600f, scratchQ = 0.5f,
        grainDepth = 0.06f, grainsPerDp = 1f, grainSeconds = 0.003f,
        tapHz = 1300f, tapLevel = 0.016f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.001f, airHz = 0f, airMix = 0f, hushHz = 5500f,
        contactDepth = 0.25f, contactChangesPerSecond = 6f, directionSwing = 0.06f
    )
    // The glide with a hint of nib that changes with direction.
    PenSoundVariant.B -> PenTimbre(
        level = 0.0831f, bodyHz = 750f, bodyMix = 0.45f,
        scratchLowHz = 2400f, scratchHighHz = 4600f, scratchQ = 0.9f,
        grainDepth = 0.22f, grainsPerDp = 1.6f, grainSeconds = 0.0012f,
        tapHz = 1300f, tapLevel = 0.016f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.0005f, airHz = 0f, airMix = 0f, hushHz = 9000f,
        contactDepth = 0.2f, contactChangesPerSecond = 8f, directionSwing = 0.14f
    )
    // Low and soft, on thick paper.
    PenSoundVariant.C -> PenTimbre(
        level = 0.0891f, bodyHz = 500f, bodyMix = 0.65f,
        scratchLowHz = 1000f, scratchHighHz = 1900f, scratchQ = 0.6f,
        grainDepth = 0.1f, grainsPerDp = 0.8f, grainSeconds = 0.004f,
        tapHz = 1300f, tapLevel = 0.016f, tapSeconds = 0.007f,
        grainRiseSeconds = 0.0015f, airHz = 0f, airMix = 0f, hushHz = 3500f,
        contactDepth = 0.35f, contactChangesPerSecond = 5f, directionSwing = 0.1f
    )
}

private fun highlighterCandidate(variant: PenSoundVariant): PenTimbre = when (variant) {
    PenSoundVariant.ORIGINAL -> original(PenSoundTool.HIGHLIGHTER)
    // Closest to the felt-tip and highlighter recordings.
    PenSoundVariant.A -> PenTimbre(
        level = 0.0668f, bodyHz = 272f, bodyMix = 0.214f,
        scratchLowHz = 1460f, scratchHighHz = 3200f, scratchQ = 0.465f,
        grainDepth = 0.511f, grainsPerDp = 0.255f, grainSeconds = 0.00214f,
        tapHz = 650f, tapLevel = 0.02f, tapSeconds = 0.01f,
        grainRiseSeconds = 0.000461f, airHz = 6690f, airMix = 1f, hushHz = 13100f,
        contactDepth = 0.1f, contactChangesPerSecond = 7.57f, directionSwing = 0.04f
    )
    // Same airy tip, smoother.
    PenSoundVariant.B -> PenTimbre(
        level = 0.1036f, bodyHz = 761f, bodyMix = 0.363f,
        scratchLowHz = 3470f, scratchHighHz = 6580f, scratchQ = 0.753f,
        grainDepth = 0.219f, grainsPerDp = 0.159f, grainSeconds = 0.00178f,
        tapHz = 650f, tapLevel = 0.02f, tapSeconds = 0.01f,
        grainRiseSeconds = 0.000457f, airHz = 7890f, airMix = 0.0769f, hushHz = 10200f,
        contactDepth = 0.165f, contactChangesPerSecond = 8.71f, directionSwing = 0.04f
    )
    // Fitted like B, then dulled by hand for a low, broad slide.
    PenSoundVariant.C -> PenTimbre(
        level = 0.1268f, bodyHz = 696f, bodyMix = 0.342f,
        scratchLowHz = 2200f, scratchHighHz = 4700f, scratchQ = 0.493f,
        grainDepth = 0.387f, grainsPerDp = 0.22f, grainSeconds = 0.0034f,
        tapHz = 650f, tapLevel = 0.02f, tapSeconds = 0.01f,
        grainRiseSeconds = 0.000617f, airHz = 6180f, airMix = 0.148f, hushHz = 4500f,
        contactDepth = 0.191f, contactChangesPerSecond = 8.34f, directionSwing = 0.04f
    )
}

private fun eraserCandidate(variant: PenSoundVariant): PenTimbre = when (variant) {
    PenSoundVariant.ORIGINAL -> original(PenSoundTool.ERASER)
    // Closest to the two eraser recordings: bright and bursty.
    PenSoundVariant.A -> PenTimbre(
        level = 0.0888f, bodyHz = 327f, bodyMix = 0.403f,
        scratchLowHz = 4870f, scratchHighHz = 5360f, scratchQ = 0.4f,
        grainDepth = 0.705f, grainsPerDp = 0.155f, grainSeconds = 0.000938f,
        tapHz = 450f, tapLevel = 0.022f, tapSeconds = 0.012f,
        grainRiseSeconds = 0.000203f, airHz = 6370f, airMix = 0.869f, hushHz = 10100f,
        contactDepth = 0.84f, contactChangesPerSecond = 6.26f, directionSwing = 0.15f
    )
    // The recordings' tone, smooth and even.
    PenSoundVariant.B -> PenTimbre(
        level = 0.0852f, bodyHz = 342f, bodyMix = 0.31f,
        scratchLowHz = 2830f, scratchHighHz = 6230f, scratchQ = 0.721f,
        grainDepth = 0.37f, grainsPerDp = 1.58f, grainSeconds = 0.0008f,
        tapHz = 450f, tapLevel = 0.022f, tapSeconds = 0.012f,
        grainRiseSeconds = 0.0002f, airHz = 11000f, airMix = 0.0398f, hushHz = 9410f,
        contactDepth = 0.241f, contactChangesPerSecond = 9.79f, directionSwing = 0.15f
    )
    // Dull, low rub that swings with direction. By design, not from recordings.
    PenSoundVariant.C -> PenTimbre(
        level = 0.0781f, bodyHz = 320f, bodyMix = 0.65f,
        scratchLowHz = 700f, scratchHighHz = 1300f, scratchQ = 0.6f,
        grainDepth = 0.3f, grainsPerDp = 0.5f, grainSeconds = 0.005f,
        tapHz = 450f, tapLevel = 0.022f, tapSeconds = 0.012f,
        grainRiseSeconds = 0.0015f, airHz = 0f, airMix = 0f, hushHz = 3200f,
        contactDepth = 0.3f, contactChangesPerSecond = 8f, directionSwing = 0.18f
    )
}

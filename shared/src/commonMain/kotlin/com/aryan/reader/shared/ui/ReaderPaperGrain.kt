package com.aryan.reader.shared.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import com.aryan.reader.shared.readerPaperGrainMatrix

/** This tile with the grain strength stored in [textureId]; the same bitmap when it is the default. */
fun ImageBitmap.withReaderPaperGrain(textureId: String?): ImageBitmap {
    val matrix = readerPaperGrainMatrix(textureId) ?: return this
    val boosted = ImageBitmap(width, height)
    val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(matrix)) }
    Canvas(boosted).drawImage(this, Offset.Zero, paint)
    return boosted
}

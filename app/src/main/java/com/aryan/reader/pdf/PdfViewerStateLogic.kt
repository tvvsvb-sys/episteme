package com.aryan.reader.pdf

import androidx.compose.ui.geometry.Offset
import com.aryan.reader.shared.reader.ReaderSettings

internal fun currentPageScaleAfterPdfPageChange(
    displayMode: DisplayMode,
    isScrollLocked: Boolean,
    lockedState: Triple<Float, Float, Float>?,
    currentActiveScale: Float
): Float {
    return sharedCurrentPageScaleAfterPdfPageChange(
        isPaginationMode = displayMode == DisplayMode.PAGINATION,
        isScrollLocked = isScrollLocked,
        lockedState = lockedState,
        currentActiveScale = currentActiveScale,
    )
}

/** Unlocking must not move the page; only going to another page sets its zoom again. */
internal fun keepsZoomOnUnlock(lockedPage: Int?, currentPage: Int, isLocked: Boolean): Boolean =
    !isLocked && lockedPage == currentPage

internal fun pdfPageRangeText(
    pageIndex: Int,
    pageCount: Int,
    displayMode: DisplayMode,
    settings: ReaderSettings
): String {
    return sharedPdfPageRangeText(pageIndex, pageCount, displayMode == DisplayMode.PAGINATION, settings)
}

internal fun pdfPageRangeLabel(
    pageIndex: Int,
    pageCount: Int,
    displayMode: DisplayMode,
    settings: ReaderSettings
): String {
    return sharedPdfPageRangeLabel(pageIndex, pageCount, displayMode == DisplayMode.PAGINATION, settings)
}

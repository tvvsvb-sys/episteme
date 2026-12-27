package com.aryan.reader.library

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The library's own line icons, drawn on a 24 grid with a round 2 unit pen. */
internal object LibraryIcons {
    val Home: ImageVector by lazy { line("Home", "M4 11 12 4l8 7v8a1.5 1.5 0 0 1-1.5 1.500h-13A1.5 1.5 0 0 1 4 19zM9.5 20.500V14h5v6.5") }
    val Shelves: ImageVector by lazy { line("Shelves", "M4 20.500h16M6 17V5h3.500v12zM9.5 17V7.500H13V17zM14.2 8.300l3.3-.9 2.5 9.2-3.3.9z") }
    val Tags: ImageVector by lazy { line("Tags", "M4 4.500h7.500l8.5 8.5-7 7L4.5 11.500zM7.2 8.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0z") }
    val Folders: ImageVector by lazy { line("Folders", "M3.5 18V6.500h6l2 2.500h9v9A1.5 1.5 0 0 1 19 19.500H5A1.5 1.5 0 0 1 3.5 18z") }
    val Listen: ImageVector by lazy { line("Listen", "M4 15v-2a8 8 0 0 1 16 0v2M4 14.500h3v5H5.500A1.5 1.5 0 0 1 4 18zM20 14.500h-3v5h1.500A1.5 1.5 0 0 0 20 18z") }
    val Catalogs: ImageVector by lazy { line("Catalogs", "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM3.5 12h17M12 3.500c5 5 5 12 0 17M12 3.500c-5 5-5 12 0 17") }
    val Settings: ImageVector by lazy { line("Settings", "M4 7.500h9M18 7.500h2M4 16.500h2M11 16.500h9M13 7.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM6 16.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z") }
    val More: ImageVector by lazy { line("More", "M4.3 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0zM10.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0zM17.3 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z", filled = true) }
    val Search: ImageVector by lazy { line("Search", "M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0zM15.5 15.5l5 5") }
    val Close: ImageVector by lazy { line("Close", "M6 6l12 12M18 6 6 18") }
    val Add: ImageVector by lazy { line("Add", "M12 5v14M5 12h14") }
    val Tabs: ImageVector by lazy { line("Tabs", "M6.5 8h7a2.5 2.5 0 0 1 2.5 2.5v7a2.5 2.5 0 0 1 -2.5 2.5h-7a2.5 2.5 0 0 1 -2.5 -2.5v-7a2.5 2.5 0 0 1 2.5 -2.5zM8 4.500h9.500a2.5 2.5 0 0 1 2.5 2.500V16") }
    val Account: ImageVector by lazy { line("Account", "M8 8.5a4 4 0 1 0 8 0a4 4 0 1 0 -8 0zM4.5 20.500c0-9 15-9 15 0") }
    val Down: ImageVector by lazy { line("Down", "M7 10l5 5 5-5") }
    val Forward: ImageVector by lazy { line("Forward", "M9.5 6l6 6-6 6", mirror = true) }
    val Back: ImageVector by lazy { line("Back", "m14.5 6-6 6 6 6", mirror = true) }
    val Filter: ImageVector by lazy { line("Filter", "M4 6.500h16M7 12h10M10 17.500h4") }
    val Grid: ImageVector by lazy { line("Grid", "M6 4.5h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1 -1.5 1.5h-3a1.5 1.5 0 0 1 -1.5 -1.5v-3a1.5 1.5 0 0 1 1.5 -1.5zM15 4.5h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1 -1.5 1.5h-3a1.5 1.5 0 0 1 -1.5 -1.5v-3a1.5 1.5 0 0 1 1.5 -1.5zM6 13.5h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1 -1.5 1.5h-3a1.5 1.5 0 0 1 -1.5 -1.5v-3a1.5 1.5 0 0 1 1.5 -1.5zM15 13.5h3a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1 -1.5 1.5h-3a1.5 1.5 0 0 1 -1.5 -1.5v-3a1.5 1.5 0 0 1 1.5 -1.5z") }
    val List: ImageVector by lazy { line("List", "M9 6.500h11M9 12h11M9 17.500h11M4.5 6.500h.01M4.5 12h.01M4.5 17.500h.01") }
    val Check: ImageVector by lazy { line("Check", "M5.5 12.5l4.5 4.5 9-10") }
    val Select: ImageVector by lazy { line("Select", "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM8 12.3l2.8 2.7 5.2-5.5") }
    val Pin: ImageVector by lazy { line("Pin", "M9 4h6l-.8 6 3.3 3.500h-11L9.8 10zM12 13.500V20") }
    val Info: ImageVector by lazy { line("Info", "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0zM12 11v5M12 8h.01") }
    val Save: ImageVector by lazy { line("Save", "M12 4v11M7.5 10.5 12 15l4.5-4.500M5 19.500h14") }
    val Share: ImageVector by lazy { line("Share", "M12 15V4M7.5 8 12 3.5 16.5 8M5 12v7.500h14V12") }
    val Export: ImageVector by lazy { line("Export", "M13 4H6.500A1.5 1.5 0 0 0 5 5.500v13A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.500V13M10 14l1-3.500L17.5 4 20 6.5 13.5 13z") }
    val Note: ImageVector by lazy { line("Note", "M13 4H6.500A1.5 1.5 0 0 0 5 5.500v13A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.500V13M10 14l1-3.500L17.5 4 20 6.5 13.5 13z") }
    val Delete: ImageVector by lazy { line("Delete", "M4.5 7h15M9.5 7V4.500h5V7M6.5 7l1 13h9l1-13M10 11v5.500M14 11v5.5") }
    val File: ImageVector by lazy { line("File", "M13.5 3.500H7A1.5 1.5 0 0 0 5.5 5v14A1.5 1.5 0 0 0 7 20.500h10a1.5 1.5 0 0 0 1.5-1.500V8.500zM13.5 3.500v5h5") }

    private fun line(name: String, path: String, filled: Boolean = false, mirror: Boolean = false): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).addPath(
            pathData = addPathNodes(path),
            fill = if (filled) ink else null,
            stroke = ink,
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}

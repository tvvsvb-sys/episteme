package com.aryan.reader.library

import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aryan.reader.FileType
import com.aryan.reader.UnifiedLibraryFilter
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.shared.SortOrder
import com.aryan.reader.ui.theme.AppTheme
import com.aryan.reader.ui.theme.EpistemeDesign
import java.util.concurrent.TimeUnit
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class OnePdfCrashTest {
    private val book = RecentFileItem(bookId = "a", uriString = "file:///x/a.pdf", type = FileType.PDF, displayName = "a.pdf", timestamp = 5, title = "a", author = null, progressPercentage = null, lastPage = null, coverImagePath = null)
    private val acts = BookActions({}, {}, {}, {}, {}, {}, {}, {}, {})
    private val homeActs = LibraryHomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, acts)
    private fun frames(n: Int = 25) = repeat(n) { ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS); Thread.sleep(8) }
    private fun page(i: Int) = OpenPage(i, android.graphics.Bitmap.createBitmap(500, 700, android.graphics.Bitmap.Config.ARGB_8888), emptyList())

    private fun run(q: String) {
        RuntimeEnvironment.setQualifiers(q)
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        c.get().setTheme(android.R.style.Theme_Material_Light_NoActionBar); c.setup()
        var books by mutableStateOf(emptyList<RecentFileItem>())
        var pages by mutableStateOf(OpenPagesState())
        var opening: BookOpening? = null
        c.get().setContent { AppTheme(darkTheme = false, dynamicColor = false) { EpistemeDesign {
            val o = rememberBookOpening().also { opening = it }
            Box(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.BoxWithConstraints { val l = if (maxWidth.value > 700) LibraryLayout.WIDE else LibraryLayout.COMPACT
                    LibraryHome(LibraryHomeState(books, books.isEmpty(), false, books.firstOrNull(), pages, recentBooks(books, books.firstOrNull(), emptySet()), UnifiedLibraryFilter.ALL, SortOrder.RECENT, 0, false, "", true, emptyList(), emptySet(), emptySet(), emptySet(), false, false), homeActs, l, androidx.compose.foundation.layout.PaddingValues(), o) }
                BookOpeningLayer(o, books, pages.pages, false)
            }
        } } }
        frames(); println("STEP empty ok"); books = listOf(book); frames(); println("STEP added ok")
        pages = OpenPagesState(loading = true); frames(); println("STEP loading ok")
        pages = OpenPagesState(OpenPages(null, page(0), 4, 0)); frames(); println("STEP pages ok")
        opening!!.start("a"); frames(); println("STEP open ok"); opening!!.giveUp(); frames(); println("STEP back ok")
        opening!!.start("a", continued = true); frames(); println("STEP open pages ok"); opening!!.giveUp(); frames(); println("STEP back pages ok")
        c.pause().stop().destroy()
    }
    @Test fun phone() = run("w390dp-h844dp-port-xhdpi")
    @Test fun tablet() = run("w1280dp-h800dp-land-hdpi")
}

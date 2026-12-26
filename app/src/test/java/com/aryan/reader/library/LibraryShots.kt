package com.aryan.reader.library

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.aryan.reader.FileType
import com.aryan.reader.Shelf
import com.aryan.reader.ShelfType
import com.aryan.reader.UnifiedLibraryFilter
import com.aryan.reader.data.RecentFileItem
import com.aryan.reader.pdf.InkType
import com.aryan.reader.pdf.PdfPoint
import com.aryan.reader.pdf.AnnotationType
import com.aryan.reader.pdf.data.PdfAnnotation
import com.aryan.reader.shared.SharedSettingsHubInput
import com.aryan.reader.shared.SharedSettingsPlatform
import com.aryan.reader.shared.SharedSettingsDestination
import com.aryan.reader.shared.sharedSettingsHubModel
import com.aryan.reader.shared.ReaderTtsReplacementPreferences
import com.aryan.reader.shared.SortOrder
import com.aryan.reader.shared.search.SharedGlobalSearchBookResult
import com.aryan.reader.shared.search.SharedGlobalSearchHit
import com.aryan.reader.shared.reader.ReaderSettings

import com.aryan.reader.shared.ui.*
import com.aryan.reader.ui.theme.AppTheme
import com.aryan.reader.ui.theme.EpistemeDesign
import java.io.File
import java.util.concurrent.TimeUnit
import org.json.JSONArray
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
class LibraryShots {
    private val root = File("/tmp/claude-0/s/487214623574/scratchpad/home-mock")
    private val out = File("/tmp/claude-0/s/487214623574/scratchpad/app-shots").apply { mkdirs() }
    private fun b(id: String, t: String, a: String, k: FileType, p: Float, n: Long, page: Int? = null) = RecentFileItem(
        bookId = id, uriString = "file:///x/$id", type = k, displayName = "$t.pdf", timestamp = 1000 - n, title = t, author = a,
        progressPercentage = p, lastPage = page, coverImagePath = File(root, "assets/$id.png").path)
    private val books = listOf(
        b("it", "Italiano, passo dopo passo", "Marta Bellini", FileType.PDF, 25f, 0, 24),
        b("al", "Algebra in Small Steps", "Ruth Okafor", FileType.PDF, 41f, 1), b("bo", "Drawing Leaves and Flowers", "Ines Marchetti", FileType.PDF, 41f, 2),
        b("li", "The Lighthouse Almanac", "Nora Quill", FileType.EPUB, 38f, 3), b("pi", "Piano Harmony Workbook", "Yuki Arden", FileType.PDF, 7f, 4),
        b("nt", "Night Trains", "Jo Mercer", FileType.CBZ, 44f, 5), b("bi", "Birds of the North Shore", "Elin Sund", FileType.EPUB, 72f, 6),
        b("cu", "Cursive, Book Two", "Tom Ashdown", FileType.PDF, 100f, 7), b("sa", "The Salt Road", "Amara Dell", FileType.EPUB, 12f, 8),
        b("br", "Slow Bread", "Paul Ferrand", FileType.EPUB, 100f, 9), b("ma", "A Short History of Maps", "Callum Reyes", FileType.EPUB, 0f, 10),
        b("ch", "Chemistry Problem Book", "Lena Hoffmann", FileType.PDF, 0f, 11).copy(coverImagePath = null))
    private fun ink(page: Int): List<PdfAnnotation> {
        val a = JSONArray(File(root, "ink.json").readText()).getJSONArray(page)
        return (0 until a.length()).map { i ->
            val s = a.getJSONObject(i); val pts = s.getJSONArray("pts")
            PdfAnnotation(AnnotationType.INK, if (s.getString("tool") == "high") InkType.HIGHLIGHTER else InkType.PEN, page,
                (0 until pts.length()).map { val q = pts.getJSONArray(it); PdfPoint(q.getDouble(0).toFloat() / 600f, q.getDouble(1).toFloat() / 780f, it * 8L) },
                Color(android.graphics.Color.parseColor(s.getString("c"))).copy(alpha = if (s.getString("tool") == "high") 0.6f else 1f), if (s.getString("tool") == "high") 20f / 600f else 2.2f / 600f)
        }
    }
    private val pages by lazy { OpenPagesState(OpenPages(
        OpenPage(0, BitmapFactory.decodeFile(File(root, "assets/p24.png").path), ink(0)), OpenPage(1, BitmapFactory.decodeFile(File(root, "assets/p25.png").path), ink(1)), 96, 23)) }
    private fun home(f: LibraryHomeState.() -> LibraryHomeState = { this }) = LibraryHomeState(
        books, false, false, books[0], pages, recentBooks(books, books[0], setOf("it", "al", "bo", "pi")), UnifiedLibraryFilter.ALL, SortOrder.RECENT, 0, false, "", true,
        emptyList(), setOf("bi"), emptySet(), emptySet(), false, false).f()
    private fun hit(id: String, t: String, n: Int = 1) = SharedGlobalSearchBookResult(id, 1.0, n, listOf(SharedGlobalSearchHit(id, 0, com.aryan.reader.shared.ReaderLocator(), t, t.indexOf("space").let { listOf(it..it + 4) }, 1.0, pageIndex = 20)))
    private val hits = listOf(hit("al", "Work down the page, one change per line. When a line looks crowded, leave space around it and try again.", 3), hit("bo", "Draw the space around the petals as well as the petals. It is often easier to see."),
        hit("li", "On clear nights the light reached the fishing boats, and beyond them the empty space where the sea met the sky."), hit("bi", "Leave it plenty of space in spring."), hit("cu", "Leave a small space between words."), hit("ma", "Early mapmakers filled an empty space with sea monsters."))
    private val acts = BookActions({}, {}, {}, {}, {}, {}, {}, {}, {})
    private val homeActs = LibraryHomeActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, acts)

    @Composable private fun Shell(section: MobileUnifiedLibrarySection = MobileUnifiedLibrarySection.HOME, title: String? = null, query: String = "", choosing: List<RecentFileItem>? = null, content: @Composable (MobileUnifiedLibrarySection, LibraryLayout, androidx.compose.foundation.layout.PaddingValues) -> Unit) =
        LibraryShell(section, {}, {}, { _, _ -> }, topBar = { l ->
            if (choosing != null) ChoosingBar(choosing.size, {}, {}, Modifier) else
            LibraryTopBar(l, title, null, if (title == null) LibrarySearch(query, {}, true, {}) else null) {
                if (title == null && l != LibraryLayout.COMPACT) LibraryPill("Add books", {}, icon = LibraryIcons.Add, primary = true)
                if (title != null) LibraryPill("New shelf", {}, icon = LibraryIcons.Add)
            }
        }, player = null, selectionTray = choosing?.let { c -> { l -> ChoosingTray(c, false, l, acts) } }, canRefresh = false, isRefreshing = false, onRefresh = {}, content = content)

    private fun shot(name: String, w: Int, h: Int, dark: Boolean, seed: Color? = null, content: @Composable () -> Unit) {
        val d = if (w > 700) 1.5f else 2f
        RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-${if (w > h) "land" else "port"}-${if (d == 2f) "xhdpi" else "hdpi"}")
        System.setProperty("robolectric.pixelCopyRenderMode", "hardware")
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        val c = Robolectric.buildActivity(ComponentActivity::class.java)
        c.get().setTheme(android.R.style.Theme_Material_Light_NoActionBar)
        c.setup()
        val font = File(root, "Figtree.ttf").takeIf { it.isFile }?.let { FontFamily(Font(it)) }
        c.get().setContent { AppTheme(darkTheme = dark, dynamicColor = false, seedColor = seed, appFontFamily = font) { EpistemeDesign { content() } } }
        repeat(30) { ShadowLooper.idleMainLooper(40, TimeUnit.MILLISECONDS); Thread.sleep(25) }
        val win = c.get().window
        val bmp = Bitmap.createBitmap(win.decorView.width, win.decorView.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(win, bmp, {}, Handler(Looper.getMainLooper())); ShadowLooper.idleMainLooper()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        c.pause().stop().destroy()
    }
    private fun sizes(block: (String, Int, Int, Boolean) -> Unit) {
        for (dark in listOf(false, true)) { val m = if (dark) "dark" else "light"; block("tablet-$m", 1280, 800, dark); block("phone-$m", 390, 844, dark) }
    }
    private val shelves = listOf("Exercise books" to listOf(0, 1, 7, 4, 11), "Evening reading" to listOf(3, 8, 5), "Outdoors" to listOf(6, 10, 2), "For the summer" to emptyList()).mapIndexed { i, (n, l) ->
        val bs = l.map { books[it] }; Shelf(id = "s$i", name = n, type = ShelfType.MANUAL, books = bs, directBooks = bs) }

    @Test fun homeShots() { sizes { n, w, h, d -> shot("$n-1-home", w, h, d) { Shell { _, l, f -> LibraryHome(home(), homeActs, l, f, null) } } } }
    @Test fun listShots() { shot("tablet-light-2-list", 1280, 800, false) { Shell { _, l, f -> LibraryHome(home { copy(asList = true) }, homeActs, l, f, null) } } }
    @Test fun choosingShots() { sizes { n, w, h, d -> val c = listOf(books[1], books[3], books[4]); shot("$n-3-choose", w, h, d) { Shell(choosing = c) { _, l, f -> LibraryHome(home { copy(choosing = true, chosen = c.map { it.bookId }.toSet(), filter = UnifiedLibraryFilter.ALL) }, homeActs, l, f, null) } } } }
    @Test fun searchShots() { sizes { n, w, h, d -> shot("$n-4-search", w, h, d) { Shell(query = "space") { _, l, f -> LibraryHome(home { copy(query = "space", found = hits, visible = listOf(books[1], books[2], books[3], books[6], books[7], books[10])) }, homeActs, l, f, null) } } } }
    @Test fun shelvesShots() { sizes { n, w, h, d -> shot("$n-5-shelves", w, h, d) { Shell(MobileUnifiedLibrarySection.SHELVES, "Shelves") { _, l, f -> ShelfGrid(shelves, { "${it.books.size} books" }, l, f, remember { CardGrowth() }, {}) } } } }
    @Test fun emptyShots() { sizes { n, w, h, d -> shot("$n-6-empty", w, h, d) { Shell { _, l, f -> LibraryHome(home { copy(visible = emptyList(), libraryIsEmpty = true) }, homeActs, l, f, null) } } } }
    @Test fun portraitShots() { shot("tablet-portrait-light-1-home", 800, 1280, false) { Shell { _, l, f -> LibraryHome(home(), homeActs, l, f, null) } } }
    @Test fun seededShots() { shot("tablet-light-8-custom-theme", 1280, 800, false, Color(0xFF9C4146)) { Shell { _, l, f -> LibraryHome(home(), homeActs, l, f, null) } } }
    @Test fun settingsShots() = sizes { n, w, h, d ->
        val model = sharedSettingsHubModel(SharedSettingsHubInput(platform = SharedSettingsPlatform.ANDROID, includePdfFileNameDisplayName = true, includeScreenCaptureProtection = true))
        for (dest in listOf(SharedSettingsDestination.ROOT, SharedSettingsDestination.APP_LIBRARY)) if (w < 500 || dest == SharedSettingsDestination.ROOT)
        shot("$n-7-settings${if (dest == SharedSettingsDestination.ROOT) "" else "-page"}", w, h, d) {
            Scaffold(topBar = { SharedMobileTopAppBar(title = { Text("Settings") }) }) { pad ->
                SharedSettingsHub(model, "", {}, ReaderSettings(), {}, ttsReplacementPreferences = ReaderTtsReplacementPreferences(), onTtsReplacementPreferencesChange = {}, onAction = {}, destination = dest, contentPadding = pad)
            }
        }
    }
}

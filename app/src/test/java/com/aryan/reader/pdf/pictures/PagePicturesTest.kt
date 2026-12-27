package com.aryan.reader.pdf.pictures

import com.aryan.reader.pdf.data.VirtualPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class PagePicturesTest {
    private val picture = newPicture("a", "pdf:0", aspect = 1.5f, pageAspect = 0.707f)

    @Test
    fun `a new picture is in the middle and fits the page`() {
        for (aspect in listOf(0.2f, 0.7f, 1f, 3f)) {
            val it = newPicture("a", "pdf:0", aspect, pageAspect = 0.707f)
            val height = it.width * 0.707f / it.aspect
            assertTrue(it.width <= 0.61f && height <= 0.61f)
            assertEquals(1f, 2 * it.x + it.width, 0.001f)
            assertEquals(1f, 2 * it.y + height, 0.001f)
        }
    }

    @Test
    fun `a picture stays within reach and keeps a usable size`() {
        val far = picture.movedBy(9f, 9f)
        assertTrue(far.x < 1f && far.y < 1f)
        val back = picture.movedBy(-9f, -9f)
        assertTrue(back.x + back.width > 0f)
        assertEquals(MIN_PICTURE_WIDTH, picture.resizedBy(-9f).width)
        assertEquals(1f, picture.resizedBy(9f).width)
    }

    @Test
    fun `pictures survive saving`() {
        val pictures = listOf(picture, picture.copy(id = "b", page = "blank:x").movedBy(0.1f, 0.2f))
        assertEquals(pictures, picturesFromJson(picturesToJson(pictures)))
        assertEquals(emptyList<PagePicture>(), picturesFromJson("[{}, {\"id\":\"\"}]"))
    }

    @Test
    fun `a page keeps its key wherever it moves`() {
        assertEquals("pdf:3", pageKey(VirtualPage.PdfPage(3), 7))
        assertEquals("blank:n", pageKey(VirtualPage.BlankPage("n", 1, 1), 2))
        assertEquals("pdf:2", pageKey(null, 2))
        assertNotEquals(pageKey(VirtualPage.BlankPage("n", 1, 1), 2), pageKey(VirtualPage.BlankPage("m", 1, 1), 2))
    }
}

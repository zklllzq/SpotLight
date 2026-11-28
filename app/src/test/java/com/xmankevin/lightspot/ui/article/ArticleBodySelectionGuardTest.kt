package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ArticleBodySelectionGuardTest {

    @Test
    fun overlappingHugeChildDoesNotScroll() {
        val viewport = 2000f
        assertEquals(
            0f,
            ArticleBodyBringIntoViewSpec.calculateScrollDistance(-4000f, 12000f, viewport),
            0.01f,
        )
        assertEquals(
            0f,
            ArticleBodyBringIntoViewSpec.calculateScrollDistance(-50f, 400f, viewport),
            0.01f,
        )
    }

    @Test
    fun fullyHiddenChildScrollsMinimallyIntoView() {
        val viewport = 1000f
        val below = ArticleBodyBringIntoViewSpec.calculateScrollDistance(1200f, 80f, viewport)
        assertTrue("完全在视口下方应滚入", below > 0f)
        val above = ArticleBodyBringIntoViewSpec.calculateScrollDistance(-200f, 80f, viewport)
        assertTrue("完全在视口上方应滚入", above < 0f)
    }

    @Test
    fun toolbarRectIsClampedToVisibleMaxHeight() {
        val clamped = clampArticleTextToolbarRect(
            rect = Rect(-100f, -2000f, 1500f, 8000f),
            viewportLeft = 0f,
            viewportTop = 0f,
            viewportRight = 1440f,
            viewportBottom = 3168f,
            maxHeight = 384f,
        )
        assertEquals(0f, clamped.left, 0.01f)
        assertEquals(0f, clamped.top, 0.01f)
        assertEquals(1440f, clamped.right, 0.01f)
        assertEquals(384f, clamped.height, 0.01f)
    }

    @Test
    fun articleBlockListWiresSelectionStabilizers() {
        val source = readMain("ui/article/ArticleBlockList.kt")
        assertTrue(source.hasCode("LocalBringIntoViewSpec provides ArticleBodyBringIntoViewSpec"))
        assertTrue(source.hasCode("rememberClampedArticleTextToolbar"))
        assertTrue(source.hasCode("articleDismissSelectionOnTap"))
        assertTrue(source.hasCode("ArticleBodyDocumentItemKey"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}

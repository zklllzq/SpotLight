package com.xmankevin.lightspot.ui.article

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleImageBlockCachedPhaseTest {

    @Test
    fun resolveArticleImageBlockDataModel_alwaysUsesUrlForPreviewDisplay() {
        val model = resolveArticleImageBlockDataModel(
            url = "https://example.com/body.png",
            cachedBase64 = "iVBORw0KGgo=",
        )
        assertEquals("https://example.com/body.png", model)
    }

    @Test
    fun resolveArticleImageBlockDataModel_fallsBackToUrlWhenMissing() {
        assertEquals(
            "https://example.com/body.png",
            resolveArticleImageBlockDataModel(
                url = "https://example.com/body.png",
                cachedBase64 = null,
            ),
        )
    }

    @Test
    fun resolveArticleImageDecodeWidthPx_freezesWhileDragging() {
        assertEquals(800, resolveArticleImageDecodeWidthPx(1200, dragging = true, frozenWidthPx = 800))
    }

    @Test
    fun resolveArticleImageDecodeWidthPx_followsLiveWhenIdle() {
        assertEquals(1200, resolveArticleImageDecodeWidthPx(1200, dragging = false, frozenWidthPx = 800))
    }

    @Test
    fun resolveArticleImageDecodeWidthPx_usesLiveBeforeFirstLayoutEvenIfDragging() {
        assertEquals(900, resolveArticleImageDecodeWidthPx(900, dragging = true, frozenWidthPx = 1))
    }

    @Test
    fun articleImageStableHoldKey_isUrlNotPreviewWidth() {
        assertEquals(
            "https://cdn.example.com/a.jpg",
            articleImageStableHoldKey("https://cdn.example.com/a.jpg"),
        )
    }
}

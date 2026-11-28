package com.xmankevin.lightspot.ui.unified

import com.kyant.backdrop.backdrops.LayerBackdrop
import io.mockk.mockk
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.GlassSampleMarks
import com.xmankevin.lightspot.ui.unified.glass.GlassSampleRole
import com.xmankevin.lightspot.ui.unified.glass.GlassSampleSession
/**
 * GlassSampleSession 角色 ↔ Backdrop 句柄等价性（仅方案 C）。
 */
class GlassSampleSessionEquivalenceTest {

    private val page = mockk<LayerBackdrop>()
    private val topBar = mockk<LayerBackdrop>()
    private val overlay = mockk<LayerBackdrop>()

    @Test
    fun pageConsumer_returnsPage_whenNotInsideSource() {
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.Page,
            marks = GlassSampleMarks(insidePageSource = false, overlayChromeHost = false),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
        )
        assertSame(page, session.backdrop)
    }

    @Test
    fun topBarConsumer_returnsTopBar() {
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.TopBarList,
            marks = GlassSampleMarks(insidePageSource = false, overlayChromeHost = false),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
        )
        assertSame(topBar, session.backdrop)
    }

    @Test
    fun pageConsumer_returnsNull_whenInsidePageSource() {
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.Page,
            marks = GlassSampleMarks(insidePageSource = true, overlayChromeHost = false),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
        )
        assertNull(session.backdrop)
    }

    @Test
    fun overlayConsumer_returnsOverlay_whenOverlayChromeHost() {
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.OverlayExport,
            marks = GlassSampleMarks(insidePageSource = false, overlayChromeHost = true),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
        )
        assertSame(overlay, session.backdrop)
    }

    @Test
    fun galleryConsumer_returnsGallery_overridingTopBar() {
        val gallery = mockk<LayerBackdrop>()
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.Gallery,
            marks = GlassSampleMarks(insidePageSource = false, overlayChromeHost = false),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
            galleryBackdrop = gallery,
        )
        assertSame(gallery, session.backdrop)
    }

    @Test
    fun menuSample_returnsPage_notTopBar() {
        val session = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.MenuSample,
            marks = GlassSampleMarks(insidePageSource = false, overlayChromeHost = true),
            pageBackdrop = page,
            topBarBackdrop = topBar,
            overlayBackdrop = overlay,
        )
        assertSame(page, session.backdrop)
    }
}

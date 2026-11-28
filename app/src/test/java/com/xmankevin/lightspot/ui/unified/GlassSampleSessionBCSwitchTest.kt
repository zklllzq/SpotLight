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
 * GlassSampleSession 仅 Backdrop 句柄；Haze 方案 B 已移除。
 */
class GlassSampleSessionBCSwitchTest {

    private val pageBackdrop = mockk<LayerBackdrop>()
    private val topBarBackdrop = mockk<LayerBackdrop>()
    private val overlayBackdrop = mockk<LayerBackdrop>()

    @Test
    fun pageRole_returnsPageBackdrop() {
        val handles = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.Page,
            marks = GlassSampleMarks(),
            pageBackdrop = pageBackdrop,
            topBarBackdrop = topBarBackdrop,
            overlayBackdrop = overlayBackdrop,
        )
        assertSame(pageBackdrop, handles.backdrop)
    }

    @Test
    fun insidePageSource_pageRole_returnsNullBackdrop() {
        val handles = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.Page,
            marks = GlassSampleMarks(insidePageSource = true),
            pageBackdrop = pageBackdrop,
            topBarBackdrop = topBarBackdrop,
            overlayBackdrop = overlayBackdrop,
        )
        assertNull(handles.backdrop)
    }

    @Test
    fun menuSample_usesPageBackdrop_notTopBar() {
        val handles = GlassSampleSession.resolveHandles(
            role = GlassSampleRole.MenuSample,
            marks = GlassSampleMarks(overlayChromeHost = true),
            pageBackdrop = pageBackdrop,
            topBarBackdrop = topBarBackdrop,
            overlayBackdrop = overlayBackdrop,
        )
        assertSame(pageBackdrop, handles.backdrop)
    }
}

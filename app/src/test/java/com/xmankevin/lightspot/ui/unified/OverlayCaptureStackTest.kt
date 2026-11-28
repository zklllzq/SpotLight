package com.xmankevin.lightspot.ui.unified

import com.kyant.backdrop.backdrops.LayerBackdrop
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Task 1.4 RED — 嵌套浮层 OverlayCapture 栈。
 *
 * S2：Dialog 内 Dialog / Panel 内 Dialog。
 * 栈式捕获：内层浮层打开时捕获外层背板作为「页 Backdrop」注入。
 * 深度 ≤2 → glass-on-glass-on-glass；深度 3 → TintOnly + warning。
 *
 * RED：[OverlayCaptureStack] 未实现。
 */
class OverlayCaptureStackTest {

    private val pageBackdrop = mockk<LayerBackdrop>()
    private val outerOverlayBackdrop = mockk<LayerBackdrop>()
    private val innerOverlayBackdrop = mockk<LayerBackdrop>()

    @Test
    fun depth1_capturesPageBackdrop() {
        val stack = OverlayCaptureStack()
        stack.push(pageBackdrop)
        assertEquals(1, stack.depth())
        assertSame(pageBackdrop, stack.currentPageBackdrop())
    }

    @Test
    fun depth2_innerDialog_capturesOuterOverlayBackdrop() {
        val stack = OverlayCaptureStack()
        stack.push(pageBackdrop)       // 外层 Dialog 捕获页
        stack.push(outerOverlayBackdrop) // 内层 Dialog 捕获外层 Dialog 背板
        assertEquals(2, stack.depth())
        assertSame(outerOverlayBackdrop, stack.currentPageBackdrop())
    }

    @Test
    fun depth2_resolvesInnermostBackdropForGlassOnGlassOnGlass() {
        val stack = OverlayCaptureStack()
        stack.push(pageBackdrop)
        stack.push(outerOverlayBackdrop)
        // 内层 chrome 采最内层背板
        assertSame(innerOverlayBackdrop, stack.resolveChromeBackdrop(innerOverlayBackdrop))
    }

    @Test
    fun depth3_exceedsLimit_returnsTintOnlyFallback() {
        val stack = OverlayCaptureStack()
        stack.push(pageBackdrop)
        stack.push(outerOverlayBackdrop)
        stack.push(innerOverlayBackdrop)
        assertEquals(3, stack.depth())
        // 深度 3 → chrome backdrop 为 null（TintOnly）
        assertNull(stack.resolveChromeBackdrop(null))
        assertTrue(stack.depthWarningLogged())
    }

    @Test
    fun pop_restoresPreviousDepth() {
        val stack = OverlayCaptureStack()
        stack.push(pageBackdrop)
        stack.push(outerOverlayBackdrop)
        stack.pop()
        assertEquals(1, stack.depth())
        assertSame(pageBackdrop, stack.currentPageBackdrop())
    }
}

package com.xmankevin.lightspot.ui.unified

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassDispatch
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassRenderMode
class LiquidGlassDispatchTest {
    @Test
    fun resolveMode_alwaysSolutionC() {
        assertEquals(LiquidGlassRenderMode.SolutionC, LiquidGlassDispatch.resolveMode())
    }
}

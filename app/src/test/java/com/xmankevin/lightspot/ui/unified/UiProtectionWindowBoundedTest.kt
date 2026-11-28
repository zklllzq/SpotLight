package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.core.ui.preVecYieldStrategy
import com.xmankevin.lightspot.core.ui.protectionWindowDurationMs
import com.xmankevin.lightspot.core.ui.shouldPauseMainLlm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Task 4.1 RED — UI 保护窗有界性 + PreVec 退让策略。
 *
 * S4 / D6：保护窗须有界（visible + fling + 280ms tail）；
 * PreVec 缩批/gap 让路，不暂停主 LLM 推理。
 *
 * 断言纯函数 [protectionWindowDurationMs] 与 [shouldPauseMainLlm]。
 *
 * RED：函数未实现。
 */
class UiProtectionWindowBoundedTest {

    @Test
    fun protectionWindow_includesOverlayVisible() {
        // 浮层可见期 = 任意时长，但 tail 固定 280ms
        val dur = protectionWindowDurationMs(overlayVisibleMs = 5000L, flingActiveMs = 0L)
        assertTrue("须含 overlay 可见期 + 280ms tail", dur >= 5280L)
    }

    @Test
    fun protectionWindow_includesFling() {
        val dur = protectionWindowDurationMs(overlayVisibleMs = 0L, flingActiveMs = 300L)
        assertTrue(dur >= 580L)
    }

    @Test
    fun protectionWindow_tailIs280ms() {
        val dur = protectionWindowDurationMs(overlayVisibleMs = 1000L, flingActiveMs = 0L)
        assertEquals(1280L, dur)
    }

    @Test
    fun protectionWindow_neverPauseMainLlm() {
        assertFalse(shouldPauseMainLlm(protectionWindowActive = true))
        assertFalse(shouldPauseMainLlm(protectionWindowActive = false))
    }

    @Test
    fun protectionWindow_preVecYields_notPauses() {
        // 保护窗激活时 PreVec 让路（缩批/gap），不暂停
        val preVecBehavior = preVecYieldStrategy(protectionWindowActive = true)
        assertEquals("shrink_batch_gap", preVecBehavior)
        assertEquals("continue", preVecYieldStrategy(protectionWindowActive = false))
    }
}

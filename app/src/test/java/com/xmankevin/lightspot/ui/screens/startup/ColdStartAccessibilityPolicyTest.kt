package com.xmankevin.lightspot.ui.screens.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ColdStartAccessibilityPolicyTest {

    @Test
    fun liveAnnounceOnlyOnPhaseChange() {
        assertTrue(ColdStartAccessibilityPolicy.shouldLiveAnnouncePhase(null, "正在检查 1/3"))
        assertFalse(ColdStartAccessibilityPolicy.shouldLiveAnnouncePhase("正在检查 1/3", "正在检查 1/3"))
        assertTrue(ColdStartAccessibilityPolicy.shouldLiveAnnouncePhase("正在检查 1/3", "正在整理译文"))
    }

    @Test
    fun progressDescriptionIsFocusOnlyContract() {
        assertEquals("升级进度 42%", ColdStartAccessibilityPolicy.progressBarDescription(42))
        assertEquals(48, ColdStartAccessibilityPolicy.MIN_ACTION_SIZE_DP)
        assertEquals("已处理 3 / 总量 10", ColdStartAccessibilityPolicy.quantityLabel(3, 10))
        assertTrue(ColdStartAccessibilityPolicy.isReduceMotion(0f))
        assertFalse(ColdStartAccessibilityPolicy.isReduceMotion(1f))
        assertFalse(ColdStartAccessibilityPolicy.shouldShowProgressChrome("Planning", failed = false))
        assertFalse(ColdStartAccessibilityPolicy.shouldShowProgressChrome("Idle", failed = false))
        assertTrue(ColdStartAccessibilityPolicy.shouldShowProgressChrome("Running", failed = false))
        assertTrue(ColdStartAccessibilityPolicy.shouldShowProgressChrome("Failed", failed = true))
    }
}

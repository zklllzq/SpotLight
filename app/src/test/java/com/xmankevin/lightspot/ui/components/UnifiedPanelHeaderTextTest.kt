package com.xmankevin.lightspot.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class UnifiedPanelHeaderTextTest {

    @Test
    fun buildAiInsightScopeTitle_formatsCountIntoTitle() {
        assertEquals("本次 3 条 AI 速览", buildAiInsightScopeTitle(3))
    }

    @Test
    fun buildAiInsightScopeTitle_allowsZeroCount() {
        assertEquals("本次 0 条 AI 速览", buildAiInsightScopeTitle(0))
    }
}

package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceExecutionLogChromeTest {

    @Test
    fun collapseInsetMatchesExpandAndDarkButtonIsRaised() {
        val file = SourceGuard.readExact("ui/screens/InferenceTaskDetailExecutionLog.kt")
        val box = KotlinAst.functionTail(file, "InferenceExecutionLogContentBox")
        assertFalse(file.hasCode("expandButtonOffset"))
        assertTrue(box.hasCode("expandButtonInset"))
        val root = KotlinAst.functionTail(file, "InferenceExecutionLogExpandable")
        assertTrue(root.hasCode("ExpandableContentMotion.expandButtonContainerColor()"))
        assertTrue(root.hasCode("ExpandableContentMotion.expandButtonBorderColor()"))
        assertFalse("颜色只在令牌层定义", root.hasCode("surfaceContainerHighest"))
        val tokens = SourceGuard.readExact("ui/unified/ExpandableContentMotion.kt")
        val container = KotlinAst.functionTail(tokens, "expandButtonContainerColor")
        assertTrue(container.hasCode("isSystemInDarkTheme()"))
        assertTrue(container.hasCode("surfaceContainerHighest"))
    }

    @Test
    fun summaryCardCollapseInsetMatchesExpandAndKeepsGradientGlass() {
        val file = SourceGuard.readExact("ui/business/SummaryCardBodyBlocks.kt")
        val box = KotlinAst.functionTail(file, "SummaryContentCardBox")
        assertFalse(box.hasCode("offset"))
        assertTrue(box.hasCode("padding(end = ExpandableContentMotion.expandButtonInset, bottom = ExpandableContentMotion.expandButtonInset)"))
        assertTrue(box.hasCode("padding(top = ExpandableContentMotion.expandButtonInset, end = ExpandableContentMotion.expandButtonInset)"))
        assertTrue("摘要卡圆钮仍走渐变卡自己的玻璃", box.hasCode("gradientBtn.containerColor"))
        assertFalse(box.hasCode("expandButtonContainerColor"))
    }
}

package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedHorizontalChipScrollRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeElevateHost
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.fade.LazyRowWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.TopicTagRowWithFadeAndBlur
import com.xmankevin.lightspot.ui.unified.fade.pressOverflowHorizontalScroll
/**
 * 可交互 UnifiedTag：内联 OuterTransform；横滑必须 LazyRow。
 * 禁止默认 Popup；禁止顶栏 Tag 行 pressOverflow。
 */
class UnifiedTagPressTransformRegressionTest {

    @Test
    fun sourceLock_interactiveTag_inlineOuterTransform_noDefaultPopup() {
        val tag = locateSource("UnifiedTag.kt").readCode()
        assertTrue(
            "可交互必须 OuterTransform",
            tag.hasCode("unifiedInteractiveChromeOuterTransform("),
        )
        assertTrue(
            "遗留 chipPressPopup 参数已删除，禁止回归任何 Popup 开关",
            !tag.hasCode("chipPressPopup"),
        )
        assertTrue(
            "禁止 UnifiedTag 再挂 InteractiveChipPressPopup 双体系",
            !tag.hasCode("InteractiveChipPressPopup("),
        )
    }

    @Test
    fun sourceLock_topBarFilterTagRow_mustStayLazyRowNotPressOverflow() {
        val row = locateSource("UnifiedTopBarFilterTagRow.kt").readCode()
        assertTrue("须 TopicTagRowWithFadeAndBlur", row.hasCode("TopicTagRowWithFadeAndBlur"))
        assertTrue("须 LazyRow", row.hasCode("LazyRow("))
        assertTrue("须 ElevateHost", row.hasCode("UnifiedInteractiveChromeElevateHost"))
        assertTrue(
            "整行须 ClipEscape，按压形变才能穿出 LazyRow 行高",
            row.hasCode("UnifiedInteractiveChromeClipEscapeHost"),
        )
        assertTrue(
            "按压时须抬行 zIndex，才能盖过标题栏和内容区",
            row.hasCode("UnifiedInteractiveChromeElevatedZIndex"),
        )
        assertTrue(
            "禁止 pressOverflow 顶栏 Tag 行",
            !row.hasCode("pressOverflowHorizontalScroll"),
        )
    }

    @Test
    fun sourceLock_chipScrollRow_mustStayLazyRow() {
        val row = locateSource("InteractiveChipOverflow.kt").readCode()
        val scrollRow = row.let { KotlinAst.functionTail(it, "UnifiedHorizontalChipScrollRow") }
            .ifEmpty {
                row.substringAfter("fun UnifiedHorizontalChipScrollRow")
                    .take(1200)
            }
        assertTrue("须 LazyRow", scrollRow.contains("LazyRow(") || row.hasCode("LazyRowWithFadeEdge"))
        assertTrue(
            "UnifiedHorizontalChipScrollRow 禁止 pressOverflow",
            !scrollRow.contains("pressOverflowHorizontalScroll"),
        )
    }

    @Test
    fun sourceLock_deformAndReleaseSpring_mustRemainWired() {
        val physics = locateSource("UnifiedInteractiveChromePhysics.kt").readCode()
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(physics.hasCode("fun UnifiedInteractiveChromeState.AnimateInteractiveChromeDeform"))
        assertTrue(
            physics.hasCode("UnifiedInteractiveChromeDeformReleaseSpring") &&
                physics.hasCode("UnifiedInteractiveChromeDragOffsetReleaseSpring"),
        )
        assertTrue(
            chrome.hasCode("scaleX = scale * deform.scaleX") &&
                chrome.hasCode("translationX = deform.translationX"),
        )
    }

    @Test
    fun sourceLock_chipPressArchitecture_inlineLazyRowNoPopupNoPressOverflow() {
        val rule = locateRule("chip-press-architecture.mdc")
        assertTrue(rule.isFile)
        val text = rule.readCode()
        assertTrue(text.contains("LazyRow"))
        assertTrue(text.contains("OuterTransform") || text.contains("unifiedInteractiveChromeOuterTransform"))
        assertTrue(text.contains("禁止") && text.contains("InteractiveChipPressPopup"))
        assertTrue(text.contains("pressOverflow") && text.contains("禁止"))
        assertTrue(text.contains("UnifiedInteractiveChromeElevateHost"))
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

    private fun locateRule(fileName: String): File {
        val candidates = listOf(
            java.io.File(".cursor/rules/$fileName"),
            java.io.File("../.cursor/rules/$fileName"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到规则 $fileName")
    }
}

package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeDeformMinFrameIntervalMs
import com.xmankevin.lightspot.ui.unified.glass.SolutionCMaterialBackdrop
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.sanitizeBackdropAgainstSelfSample
import com.xmankevin.lightspot.ui.unified.glass.unifiedLiquidGlassPipelineActive
/**
 * **铁律死断言**：禁止再引入「按压/形变期降级为 tint-only / 关掉 live Haze·Backdrop」。
 *
 * 用户已明确：这么干不允许；测试不过 = 不得交付。
 */
class InteractiveChromePressBlurNoTintOnlyRegressionTest {

    @Test
    fun sourceLock_forbidLiveBlurSuppressedLocalAndHelpers() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val glass = locateSource("UnifiedGlassSurface.kt").readCode()
        val tag = locateSource("UnifiedTag.kt").readCode()
        val button = locateSource("UnifiedButton.kt").readCode()
        val all = listOf(chrome, glass, tag, button).joinToString("\n")

        assertFalse(
            "禁止 LocalInteractiveChromeLiveBlurSuppressed（按压期关 live blur）",
            all.hasCode("LocalInteractiveChromeLiveBlurSuppressed"),
        )
        assertFalse(
            "禁止 shouldSuppressInteractiveChromeLiveBlur",
            all.hasCode("shouldSuppressInteractiveChromeLiveBlur"),
        )
        assertFalse(
            "禁止 suppressLiveBlur 变量/分支",
            all.hasCode("suppressLiveBlur"),
        )
        assertFalse(
            "禁止「按压/形变期…降为 tint」类注释作为合法方案",
            all.hasText("仅 elevate 窗口内降为 tint") ||
                all.hasText("按压/形变期：禁止 live Haze/Backdrop"),
        )
    }

    @Test
    fun sourceLock_chromeGlassBackground_mustStillPassHazeAndBackdrop() {
        val glass = locateSource("UnifiedGlassSurface.kt").readCode()
        val fn = glass
            .let { KotlinAst.functionTail(it, "UnifiedChromeGlassBackground") }
        assertTrue(
            "UnifiedChromeGlassBackground 必须仍把 backdrop 传给 FrostedBarBackgroundLayer",
            fn.hasCode("backdrop = nestedMaterial") ||
                fn.hasCode("backdrop = sanitizeBackdropAgainstSelfSample"),
        )
        assertTrue(
            "UnifiedChromeGlassBackground 必须仍解析 backdrop（禁止按压期强制 null 整段删掉）",
            fn.hasCode("sanitizeBackdropAgainstSelfSample") ||
                fn.hasCode("SolutionCMaterialBackdrop"),
        )
        assertTrue(
            "圆钮/胶囊玻璃须 graphicsLayer clip 到 shape，禁止 Kyant AABB 方底露在圆外",
            fn.hasCode("this.shape = shape") && fn.hasCode("clip = true"),
        )
        assertFalse(
            "UnifiedChromeGlassBackground 禁止再传 hazeState",
            fn.hasCode("hazeState"),
        )
        assertFalse(
            "UnifiedChromeGlassBackground 禁止 if (suppress…) null else resolvedHaze",
            fn.hasCode("if (suppressLiveBlur) null else resolvedHaze") ||
                fn.hasCode("if (suppressLiveBlur) null"),
        )
    }

    @Test
    fun sourceLock_legitimateFixes_notTintOnly() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val tag = locateSource("UnifiedTag.kt").readCode()
        assertTrue(
            "hideVisual 占位必须跳过 overlays（!hideVisual 守卫），可见层仍开 blur/overlays",
            tag.hasCode("showChromeOverlays = isInteractive && !hideVisual && applyScale"),
        )
        assertTrue(
            "形变写入须按帧合并且 ≤16ms（禁止加大间隔变成可见掉帧）",
            chrome.hasCode("InteractiveChromeDeformMinFrameIntervalMs"),
        )
        assertTrue(
            InteractiveChromeDeformMinFrameIntervalMs in 1L..16L,
        )
    }

    @Test
    fun sourceLock_ruleFile_mustExist() {
        val rule = locateRule("interactive-chrome-press-no-tint-only.mdc")
        assertTrue(rule.isFile)
        val text = rule.readCode()
        assertTrue(text.contains("禁止按压/形变期"))
        assertTrue(text.contains("tint-only"))
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")


    private fun locateRule(fileName: String): File {
        val candidates = listOf(
            File(".cursor/rules/$fileName"),
            File("../.cursor/rules/$fileName"),
        )
        return candidates.firstOrNull { it.isFile }
            ?: error("找不到规则 $fileName")
    }
}

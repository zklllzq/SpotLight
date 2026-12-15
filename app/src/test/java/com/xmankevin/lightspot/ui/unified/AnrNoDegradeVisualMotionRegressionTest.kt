package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeDeformMinFrameIntervalMs
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePressedScaleMax
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromePressedScaleMin
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedSelectableTagLargeChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedSelectableTagNormalChromeTuning
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromeDeform
import com.xmankevin.lightspot.ui.unified.chrome.AnimateInteractiveChromePressScale
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeOuterTransform
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCParams
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.params
/**
 * **总铁律死断言**：禁止再用「降视觉 / 降动效」取巧顶 ANR。
 *
 * 用户已明确：必须系统性架构修复；测试不过 = 不得交付。
 * 分册另见 LiquidGlassBlurBackendAnr / PressBlurNoTintOnly / TagPressTransform。
 */
class AnrNoDegradeVisualMotionRegressionTest {

    @Test
    fun sourceLock_masterRuleFile_mustExistAndForbidDegrade() {
        val rule = locateRule("anr-no-degrade-visual-motion.mdc")
        assertTrue(rule.isFile)
        val text = rule.readCode()
        assertTrue(text.contains("禁止用降视觉") || text.contains("降动效"))
        assertTrue(text.contains("系统性架构"))
        assertTrue(text.contains("tint-only"))
        assertTrue(text.contains("OuterTransform") || text.contains("形变"))
        assertTrue(text.contains("AnrNoDegradeVisualMotionRegressionTest"))
    }

    @Test
    fun sourceLock_forbidAnrExcuseCommentPatternsInUnifiedUi() {
        val forbidden = listOf(
            "为解决ANR降低",
            "为解决 ANR 降低",
            "为 ANR 降低画质",
            "为ANR降低画质",
            "降画质顶 ANR",
            "降画质顶ANR",
            "降低动效顶 ANR",
            "降低动效顶ANR",
            "关掉形变顶 ANR",
            "关形变顶ANR",
            "去掉 Haze 顶 ANR 先上线",
            "静止态 glass、按压态 tint",
            "先砍效果以后再加",
            "先降视觉顶住卡顿",
        )
        val hits = mutableListOf<String>()
        for (file in unifiedUiKotlinSources()) {
            val text = file.readCode()
            for (phrase in forbidden) {
                if (text.contains(phrase)) {
                    hits += "${file.name}: $phrase"
                }
            }
        }
        assertTrue(
            "禁止在 unified UI 源码写「降视觉/降动效顶 ANR」类借口注释：\n" +
                hits.joinToString("\n"),
            hits.isEmpty(),
        )
    }

    @Test
    fun sourceLock_deformThrottle_mustNotExceedOneFrame() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val match = Regex(
            """InteractiveChromeDeformMinFrameIntervalMs\s*=\s*(\d+)L""",
        ).find(chrome) ?: fail("找不到 InteractiveChromeDeformMinFrameIntervalMs 常量")
        val ms = (match as MatchResult).groupValues[1].toLong()
        assertTrue(
            "形变写入节流不得超过 1 帧（16ms）；更大即可见跟手掉帧，属于降动效顶 ANR。当前=${ms}ms",
            ms in 1L..16L,
        )
    }

    @Test
    fun sourceLock_pressScaleFloors_mustNotBeGutted() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val physics = locateSource("UnifiedInteractiveChromePhysics.kt").readCode()

        assertTrue(
            "默认按压缩放地板不得被改成 ≈1f",
            physics.hasCode("UnifiedInteractiveChromePressedScaleMin = 1.058f") &&
                physics.hasCode("UnifiedInteractiveChromePressedScaleMax = 1.138f"),
        )
        assertTrue(
            "SelectableTag 缩放地板须与按钮同源 PressedScaleMin/Max",
            chrome.hasCode("UnifiedSelectableTagLargeChromeTuning") &&
                chrome.hasCode("pressedScaleMin = UnifiedInteractiveChromePressedScaleMin") &&
                chrome.hasCode("pressedScaleMax = UnifiedInteractiveChromePressedScaleMax") &&
                chrome.hasCode("UnifiedSelectableTagNormalChromeTuning"),
        )
        assertFalse(
            "禁止 Tag tuning 出现 pressedScaleMax = 1f / 1.0f",
            Regex("""UnifiedSelectableTag\w+ChromeTuning[\s\S]{0,200}pressedScaleMax\s*=\s*1(?:\.0)?f""")
                .containsMatchIn(chrome),
        )
    }

    @Test
    fun sourceLock_releaseSprings_mustRemain() {
        val physics = locateSource("UnifiedInteractiveChromePhysics.kt").readCode()
        assertTrue(physics.hasCode("UnifiedInteractiveChromePressSpring"))
        assertTrue(physics.hasCode("UnifiedInteractiveChromeReleaseSpring"))
        assertTrue(physics.hasCode("UnifiedInteractiveChromeDeformReleaseSpring"))
        assertTrue(physics.hasCode("UnifiedInteractiveChromeDragOffsetReleaseSpring"))
        assertTrue(
            "松手形变必须 spring，禁止整段改成 snap()/tween(0) 顶 ANR",
            physics.hasCode("if (pressing) snap() else UnifiedInteractiveChromeDeformReleaseSpring"),
        )
    }

    @Test
    fun sourceLock_outerTransform_mustKeepScaleDeformTranslation() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val fn = chrome
            .substringAfter("fun Modifier.unifiedInteractiveChromeOuterTransform(")
            .substringBefore("\n/** 顶/底缘打光")
        assertTrue(fn.hasCode("AnimateInteractiveChromePressScale"))
        assertTrue(fn.hasCode("AnimateInteractiveChromeDeform"))
        assertTrue(fn.hasCode("scaleX = scale * deform.scaleX"))
        assertTrue(fn.hasCode("scaleY = scale * deform.scaleY"))
        assertTrue(fn.hasCode("translationX = deform.translationX"))
        assertTrue(fn.hasCode("translationY = deform.translationY"))
        assertFalse(
            "OuterTransform 禁止写死 scaleX = 1f 顶 ANR",
            fn.hasCode("scaleX = 1f") && !fn.hasCode("scaleX = scale * deform.scaleX"),
        )
    }

    /**
     * 掉帧根因（1.4.9.08 真机）：缩放 / 形变 / 卡片阴影在组合阶段读动画值，按压期整块组件逐帧重组，
     * 面积越大内容越多越卡。动画值只许在图层阶段读；形变与回弹参数不得因此削弱。
     */
    @Test
    fun sourceLock_pressMotion_readsInLayerPhase_noPerFrameRecomposition() {
        val physics = locateSource("chrome/UnifiedInteractiveChromePhysics.kt").readCode()
        assertFalse(
            "缩放 / 形变禁止 by animateFloatAsState（组合阶段读值）",
            Regex("""by\s+animateFloatAsState""").containsMatchIn(physics),
        )
        assertTrue(physics.hasCode("val currentAnimatedPressScale: Float get() = pressScaleAnim.value"))
        assertTrue(physics.hasCode("val shouldElevate: Boolean get() = elevatedDerived.value"))
        assertTrue(physics.hasCode("snapshotFlow"))

        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val fn = chrome
            .substringAfter("fun Modifier.unifiedInteractiveChromeOuterTransform(")
            .substringBefore("\n/** 顶/底缘打光")
        val beforeLayer = fn.substringBefore(".graphicsLayer {")
        val inLayer = fn.substringAfter(".graphicsLayer {")
        assertFalse("OuterTransform 组合阶段禁止读缩放", beforeLayer.hasCode("currentAnimatedPressScale"))
        assertFalse("OuterTransform 组合阶段禁止读形变", beforeLayer.hasCode("currentAnimatedDeform"))
        assertTrue(inLayer.hasCode("val scale = state.currentAnimatedPressScale"))
        assertTrue(inLayer.hasCode("val deform = state.currentAnimatedDeform"))

        val button = locateSource("UnifiedButton.kt").readCode()
        assertFalse(
            "按钮外壳禁止再起第二套缩放动画（Host 已驱动）",
            Regex("""val\s+scale\s*=\s*pressState\.AnimateInteractiveChromePressScale""").containsMatchIn(button),
        )

        val card = locateSource("UnifiedCard.kt").readCode()
        val cardBody = card.let { KotlinAst.functionTail(it, "UnifiedCard") }
        assertFalse("卡片阴影高度禁止 by 组合读", cardBody.hasCode("val shadowElevation by animateDpAsState"))
        assertTrue(cardBody.hasCode("this.shadowElevation = shadowElevation.value.toPx()"))
        assertTrue("卡片阴影须带圆角 shape", cardBody.hasCode("this.shape = shape"))

        // 菜单 / 弹窗进出场：宿主透明度下发函数，不下发逐帧数值；面板缩放、遮罩只在图层 / 绘制读。
        val hostAlpha = locateSource("chrome/LocalUnifiedInteractiveChromeHostAlpha.kt").readCode()
        assertTrue(hostAlpha.hasCode("compositionLocalOf<() -> Float>"))
        val menu = locateSource("UnifiedMenu.kt").readCode()
        assertFalse("菜单透明度禁止 by 组合读", menu.hasCode("val hostAlpha by animateFloatAsState"))
        assertFalse("菜单缩放禁止 by 组合读", menu.hasCode("val panelScale by animateFloatAsState"))
        assertTrue("菜单弹出缩放与透明度保持", menu.hasCode("scaleX = panelScale.value") && menu.hasCode("val fade = hostAlpha.value") && menu.hasCode("alpha = fade"))
        val dialog = locateSource("UnifiedDialogOverlay.kt").readCode()
        assertFalse("弹窗遮罩禁止组合读", dialog.hasCode(".background(Color.Black.copy(alpha = scrim.value))"))
        assertTrue(dialog.hasCode("drawRect(Color.Black.copy(alpha = scrim.value))"))
        val dialogCardLayer = dialog.substringAfter(".unifiedDialogCardWidth(").substringAfter(".graphicsLayer {")
        assertTrue("弹窗卡片进场进度只在图层读", dialogCardLayer.hasCode("val motion = cardMotion.value"))
        assertTrue(dialogCardLayer.hasCode("alpha = progress"))
        val frosted = locateSource("chrome/FrostedChrome.kt").readCode()
        assertTrue("按钮 / 浮动阴影在图层里现算", frosted.hasCode("private fun Modifier.hostAlphaShadowLayer("))
    }

    @Test
    fun sourceLock_solutionC_menuDialogPanel_mustKeepLensFloors() {
        val backdrop = locateSource("LiquidGlassBackdrop.kt").readCode()
        val menu = styleParamsBlock(backdrop, "Menu")
        val dialog = styleParamsBlock(backdrop, "Dialog")
        val panel = styleParamsBlock(backdrop, "Panel")
        // 地板：blur≥12、折射≥36、色散开——禁止为 ANR 砍立体感
        assertTrue("Menu blur≥12dp", menu.hasCode("blurRadius = 12.dp") || menu.hasCode("blurRadius = 14.dp"))
        assertTrue("Menu refraction≥36dp", menu.hasCode("refractionHeight = 36.dp"))
        assertTrue("Menu chromatic on", menu.hasCode("chromaticAberration = true"))
        assertTrue("Dialog blur≥12dp", dialog.hasCode("blurRadius = 12.dp") || dialog.hasCode("blurRadius = 14.dp"))
        assertTrue("Dialog refraction≥36dp", dialog.hasCode("refractionHeight = 36.dp"))
        assertTrue("Dialog chromatic on", dialog.hasCode("chromaticAberration = true"))
        assertTrue("Panel blur≥14dp", panel.hasCode("blurRadius = 14.dp") || panel.hasCode("blurRadius = 12.dp"))
        assertTrue("Panel refraction≥36dp", panel.hasCode("refractionHeight = 36.dp"))
        assertTrue("Panel chromatic on", panel.hasCode("chromaticAberration = true"))
    }

    @Test
    fun sourceLock_visiblePressLayer_mustNotTintOnlyForAnr() {
        val tag = locateSource("UnifiedTag.kt").readCode()
        assertTrue(
            "可交互须内联 OuterTransform（禁止拆形变顶 ANR）",
            tag.hasCode("unifiedInteractiveChromeOuterTransform("),
        )
        assertTrue(
            "可交互 frosted 须能跑页内 Backdrop（与按钮同源，禁止按压期 tint-only）",
            tag.hasCode("enableTagFrostedBlur") &&
                tag.hasCode("useBackdropHazeChain = enableTagFrostedBlur"),
        )
        assertTrue(
            "默认可交互须内联 OuterTransform（禁止默认 Popup）",
            !tag.hasCode("InteractiveChipPressPopup(") &&
                tag.hasCode("unifiedInteractiveChromeOuterTransform("),
        )
        assertFalse(
            "禁止 isFingerDown 时关 blur 的可见层分支",
            tag.hasCode("!pressState.isFingerDown") && tag.hasCode("enableTagFrostedBlur"),
        )
    }

    @Test
    fun sourceLock_siblingRuleFiles_mustExist() {
        for (name in listOf(
            "liquid-glass-anr-no-strip-haze.mdc",
            "interactive-chrome-press-no-tint-only.mdc",
            "unified-tag-press-transform-no-strip.mdc",
            "anr-no-degrade-visual-motion.mdc",
        )) {
            assertTrue("缺少规则 $name", locateRule(name).isFile)
        }
    }

    @Test
    fun runtime_deformMinInterval_constantMatchesSourceLock() {
        assertTrue(
            "运行时常量必须 ≤16ms",
            InteractiveChromeDeformMinFrameIntervalMs in 1L..16L,
        )
    }

    private fun styleParamsBlock(source: String, styleName: String): String {
        val marker = "LiquidGlassSolutionCStyle.$styleName -> LiquidGlassSolutionCParams("
        val start = source.indexOf(marker)
        assertTrue("找不到 $styleName params 块", start >= 0)
        val end = source.indexOf(")", start + marker.length)
        assertTrue("$styleName params 块未闭合", end > start)
        return source.substring(start, end + 1)
    }

    private fun unifiedUiKotlinSources(): List<File> = SourceGuard.listUnder("ui/unified")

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

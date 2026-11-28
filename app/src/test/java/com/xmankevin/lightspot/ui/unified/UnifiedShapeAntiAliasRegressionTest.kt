package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.hdr.GlowShapeMaskAaPx
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.ui.unified.chrome.GradientCardButtonChrome
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCapsuleButtonShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedCircleButtonShadowElevation
import com.xmankevin.lightspot.ui.unified.chrome.unifiedButtonShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedCircleSoftShadow
import com.xmankevin.lightspot.ui.unified.chrome.unifiedTopBarSelectableChromeShadow
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.UnifiedGlassSurface
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeBackgroundLayer
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarSelectableChromeForeground
/**
 * 统一组件圆角 / 弧边 / 圆边抗锯齿守卫。
 *
 * 百分号 [RoundedCornerShape] / [CircleShape] 会走 Generic 路径被 tessellate 成八边形；
 * 硬 [Modifier.clip] 在按压缩放与光晕照亮时出台阶。系统入口须走 [unifiedAntiAliasedClip]。
 */
class UnifiedShapeAntiAliasRegressionTest {

    private fun source(relative: String): String {
        if (relative.endsWith("UnifiedInteractiveChrome.kt")) {
            return SourceGuard.readUnifiedInteractiveChromeFamily()
        }
        val rel = relative.removePrefix("java/com/xmankevin/lightspot/")
        return SourceGuard.read(rel)
    }

    @Test
    fun antiAliasClipIsTheSharedEntry() {
        val text = source("java/com/xmankevin/lightspot/ui/unified/UnifiedShapeAntiAlias.kt")
        assertTrue("缺少 unifiedAntiAliasedClip", text.hasCode("fun Modifier.unifiedAntiAliasedClip"))
        assertTrue("API 33+ 须走 SDF RuntimeShader，不能只靠 clipToOutline", text.hasCode("RuntimeShader"))
        assertTrue("须 ShaderBrush + DstIn 做覆盖率，禁止只内缩硬圆", text.hasCode("ShaderBrush") && text.hasCode("drawUnifiedSdfCoverageDstIn"))
        assertTrue("SDF 只向内羽化", text.hasText("smoothstep(-(uAa + keepout), -keepout, sdf)"))
        assertFalse("禁止用额外弧线盖毛刺", text.hasCode("arcW"))
        assertTrue("Kyant clip 须改 AABB，可见边交给 SDF", text.hasCode("class SdfVisibleRoundedShape"))
        assertTrue("SDF 路径须矩形盒 clip，禁止 clipToOutline(圆角)", text.hasCode("this.shape = RectangleShape"))
        assertTrue("graphicsLayer.shape 不得盖住圆角参数", text.hasCode("roundedShape.createOutline"))
        assertFalse("禁止 OutsetShape：会在组件外多一圈圆角", text.hasCode("class OutsetShape"))
        assertFalse("禁止 BlurMaskFilter：外向模糊会画出额外圆角边", text.hasCode("BlurMaskFilter("))
        assertTrue("低版本回落须仍有内侧 DstIn", text.hasCode("drawInwardAaDstInMask"))
        assertTrue("须有抗锯齿描边入口", text.hasCode("fun Modifier.unifiedAntiAliasedBorder"))
        val clipAndBorder = text.substringAfter("fun Modifier.unifiedAntiAliasedClipAndBorder")
            .substringBefore("\n@RequiresApi")
        assertTrue(
            "描边须在 SDF 外侧：先 Border 再 Clip",
            clipAndBorder.indexOf("unifiedAntiAliasedBorder") in 0 until
                clipAndBorder.indexOf("unifiedAntiAliasedClip(shape)"),
        )
        assertTrue("须有抗锯齿描边几何", text.hasCode("fun DrawScope.drawUnifiedShapeStroke"))
        assertTrue(
            "非对称圆角（大屏面板底直角）须按 Path 描边，禁止四角共用 topLeft 半径",
            text.hasCode("insetRoundRect") &&
                text.hasCode("addRoundRect(insetRoundRect"),
        )
    }

    @Test
    fun glowCoverageAaStaysNearBackplate() {
        assertTrue(
            "光晕覆盖率 AA 须贴近背板：加宽 alpha 会把圆边抹糊",
            GlowShapeMaskAaPx <= UnifiedShapeAaFeatherPx + 1.5f,
        )
        val layer = source("java/com/xmankevin/lightspot/ui/unified/LiquidGlassBackgroundLayer.kt")
        assertFalse(
            "Haze 层已产品移除，禁止再出现 HazeEnhancedFrostedLayer",
            layer.hasCode("HazeEnhancedFrostedLayer") || layer.hasCode("hazeEffect"),
        )
        val backdrop = source("java/com/xmankevin/lightspot/ui/unified/LiquidGlassBackdrop.kt")
        assertTrue(
            "方案 C Backdrop 须 AABB clip + onDrawFront SDF：禁止再让 Kyant 按圆角 tessellate",
            backdrop.hasCode("asSdfVisibleClipShape") &&
                backdrop.hasCode("onDrawFront") &&
                backdrop.hasCode("drawUnifiedSdfCoverageDstIn"),
        )
        val density = Density(1f)
        val capsule = SdfVisibleRoundedShape(RoundedCornerShape(32.dp))
        val outline = capsule.createOutline(Size(400f, 192f), LayoutDirection.Ltr, density)
        assertTrue("Kyant clip Outline 必须是 AABB", outline is Outline.Rectangle)
        assertEquals(32f, capsule.topStart.toPx(Size(400f, 192f), density), 0.01f)
        val host = source("java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChrome.kt")
        assertFalse(
            "Host 视觉盒禁止再套一层 AA：会与背板叠出额外圆角边",
            host.hasCode("visualModifier.unifiedAntiAliasedClip(shape)"),
        )
        val bottom = source("java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt")
        assertTrue(
            "底栏须半高胶囊，禁止 CircleShape / 百分号圆角",
            bottom.hasCode("RoundedCornerShape(BottomToolbarCapsuleContentHeight / 2)") &&
                !bottom.hasCode("CircleShape"),
        )
        assertTrue(
            "底栏背板须走统一 AA，不能只靠 clip(shape)",
            bottom.hasCode("unifiedAntiAliasedClip(BottomToolbarCapsuleShape)"),
        )
        val frosted = source("java/com/xmankevin/lightspot/ui/unified/FrostedChrome.kt")
        assertTrue(
            "圆钮阴影 token 须与胶囊同一值，禁止再写独立 2dp",
            frosted.hasCode("val UnifiedCircleButtonShadowElevation = UnifiedCapsuleButtonShadowElevation"),
        )
        val circle = source("java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt")
            .let { KotlinAst.functionTail(it, "UnifiedCircleButton") }
        assertTrue(
            "顶栏圆钮仍用平台阴影 clip，液态玻璃底不透",
            circle.hasCode("unifiedTopBarSelectableChromeShadow(circleShape, clip = true)") &&
                circle.hasCode("UnifiedCapsuleButtonShadowElevation") &&
                circle.hasCode("clip = true"),
        )
        val afterTint = circle.substringAfter("useTintOnlyChrome ->")
        val tintBranch = afterTint.substringBefore("else ->")
        val opaqueBranch = afterTint.substringAfter("else ->")
        assertTrue(
            "半透明 tint 圆钮（播客传输）须自绘软阴影，禁止平台 shadow 把八边形填进圆内",
            tintBranch.hasCode("unifiedCircleSoftShadow") &&
                !tintBranch.hasCode("unifiedButtonShadow"),
        )
        assertTrue(
            "不透明圆钮仍走 unifiedButtonShadow clip=true",
            opaqueBranch.hasCode("unifiedButtonShadow") &&
                opaqueBranch.hasCode("clip = true"),
        )
        assertTrue(
            "圆钮玻璃与胶囊同源 BackgroundLayer + Foreground",
            circle.hasCode("UnifiedTopBarSelectableChromeBackgroundLayer") &&
                circle.hasCode("UnifiedTopBarSelectableChromeForeground") &&
                circle.hasCode("unifiedAntiAliasedClip(circleShape)"),
        )
    }

    @Test
    fun interactiveChromeDoesNotUsePercentOrCircleShape() {
        val files = listOf(
            "java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedBottomToolbar.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChrome.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedPagerIndicator.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedAdaptiveTabBar.kt",
        )
        files.forEach { path ->
            val text = source(path)
            assertFalse(
                "$path 仍用百分号 RoundedCornerShape（会 tessellate 成多边形）",
                text.hasCode("RoundedCornerShape(50)") ||
                    text.hasCode("RoundedCornerShape(percent"),
            )
            assertFalse(
                "$path 仍用 CircleShape 作可见轮廓（会切成八边形）",
                Regex("""(?<![/\w])CircleShape(?![\w])""").containsMatchIn(text) &&
                    text.hasCode("shape = CircleShape"),
            )
        }
    }

    @Test
    fun glassAndPressSurfacesUseAntiAliasedClip() {
        val files = listOf(
            "java/com/xmankevin/lightspot/ui/unified/UnifiedGlassSurface.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedButtonEdgeLightingOverlay.kt",
            "java/com/xmankevin/lightspot/ui/unified/GradientCardButtonChrome.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChrome.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedMenu.kt",
        )
        files.forEach { path ->
            val text = source(path)
            assertTrue(
                "$path 须走 unifiedAntiAliasedClip",
                text.hasCode("unifiedAntiAliasedClip"),
            )
        }
    }

    @Test
    fun chromeDoesNotUseFoundationBorderOnRoundedShapes() {
        val files = listOf(
            "java/com/xmankevin/lightspot/ui/unified/UnifiedGlassSurface.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedButton.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedTag.kt",
            "java/com/xmankevin/lightspot/ui/unified/GradientCardButtonChrome.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedInteractiveChrome.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedTextField.kt",
            "java/com/xmankevin/lightspot/ui/unified/UnifiedCard.kt",
        )
        files.forEach { path ->
            val text = source(path)
            assertFalse(
                "$path 仍用 Modifier.border：会按 shape 硬切描边",
                text.hasCode(".border("),
            )
        }
        val glass = source("java/com/xmankevin/lightspot/ui/unified/UnifiedGlassSurface.kt")
        assertTrue(
            "玻璃背板须走 clipAndBorder（描边在 SDF 外）",
            glass.hasCode("unifiedAntiAliasedClipAndBorder"),
        )
    }
}

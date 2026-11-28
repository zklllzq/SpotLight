package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeDeformKind
import com.xmankevin.lightspot.ui.unified.chrome.computeLiquidGlassDeform
class LiquidGlassDeformTest {

    private val content = IntSize(200, 80)
    private val screen = IntSize(1080, 2400)
    private val origin = Offset(100f, 40f)

    @Test
    fun insideMoveFromPressOrigin_deformsTowardFinger() {
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(160f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        assertTrue(deform.scaleX > 1f)
        assertTrue(deform.translationPx.x > 0f)
        assertEquals(0f, deform.translationPx.y, 0.01f)
    }

    @Test
    fun outsideOverflow_continuesMonotonicallyFromInside() {
        val atEdge = computeLiquidGlassDeform(
            fingerLocalPx = Offset(200f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        val pastEdge = computeLiquidGlassDeform(
            fingerLocalPx = Offset(280f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        assertTrue(pastEdge.translationPx.x >= atEdge.translationPx.x)
        assertTrue(pastEdge.scaleX >= atEdge.scaleX - 0.0001f)
    }

    @Test
    fun crossingBoundary_noTranslationJump() {
        val justInside = computeLiquidGlassDeform(
            fingerLocalPx = Offset(199f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        val justOutside = computeLiquidGlassDeform(
            fingerLocalPx = Offset(201f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        // 单段曲线：边界两侧 2px 行程差对应的位移差应很小（无第二段叠加突变）
        assertTrue(abs(justOutside.translationPx.x - justInside.translationPx.x) < 1.5f)
        assertTrue(abs(justOutside.scaleX - justInside.scaleX) < 0.005f)
    }

    @Test
    fun atComponentEdge_notNearSaturation() {
        val atEdge = computeLiquidGlassDeform(
            fingerLocalPx = Offset(200f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        val maxTx = minOf(content.width, content.height) * 0.26f
        // 单段短边向 reach：到缘有明显应变，但仍低于上限（不顶满）
        assertTrue(atEdge.translationPx.x > maxTx * 0.20f)
        assertTrue(atEdge.translationPx.x < maxTx * 0.85f)
        assertTrue(atEdge.scaleX < 1f + 0.085f * 0.90f)
    }

    @Test
    fun smallWidget_insideTravel_hasNoticeableStrain() {
        val small = IntSize(40, 40)
        val press = Offset(20f, 20f)
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(36f, 20f),
            contentSize = small,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Circle,
            pressOriginLocalPx = press,
        )
        // 圆钮内挪 ~16px 应有可感知位移（纯屏幕 reach 时几乎为 0）
        assertTrue(deform.translationPx.x > 1.5f)
        assertTrue(deform.scaleX > 1.01f)
    }

    @Test
    fun noMove_returnsIdentity() {
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = origin,
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Circle,
            pressOriginLocalPx = origin,
        )
        assertEquals(1f, deform.scaleX, 0.0001f)
        assertEquals(1f, deform.scaleY, 0.0001f)
        assertEquals(0f, deform.translationPx.x, 0.0001f)
        assertEquals(0f, deform.translationPx.y, 0.0001f)
    }

    @Test
    fun verticalInsideMove_stretchesY() {
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(100f, 70f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
        )
        assertTrue(deform.scaleY > 1f)
        assertTrue(deform.translationPx.y > 0f)
        assertTrue(abs(deform.translationPx.x) < 0.01f)
    }

    @Test
    fun suppressHorizontal_zerosHorizontalTranslationAndScaleX() {
        val diagonal = computeLiquidGlassDeform(
            fingerLocalPx = Offset(180f, 70f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
            suppressHorizontalDeform = true,
        )
        assertEquals(0f, diagonal.translationPx.x, 0.0001f)
        assertEquals(1f, diagonal.scaleX, 0.0001f)
        assertTrue(diagonal.translationPx.y > 0f)
        assertTrue(diagonal.scaleY > 1f)
        assertEquals(0.5f, diagonal.glowCenterNormalized.x, 0.0001f)
    }

    @Test
    fun suppressHorizontal_pureHorizontalMove_isIdentity() {
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(180f, 40f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
            suppressHorizontalDeform = true,
        )
        assertEquals(1f, deform.scaleX, 0.0001f)
        assertEquals(1f, deform.scaleY, 0.0001f)
        assertEquals(0f, deform.translationPx.x, 0.0001f)
        assertEquals(0f, deform.translationPx.y, 0.0001f)
    }

    @Test
    fun suppressVerticalTranslation_zerosTranslationY_keepsScaleY() {
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(100f, 70f),
            contentSize = content,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = origin,
            suppressVerticalTranslation = true,
        )
        assertEquals(0f, deform.translationPx.y, 0.0001f)
        assertTrue(deform.scaleY > 1f)
        assertTrue(abs(deform.translationPx.x) < 0.01f)
    }

    @Test
    fun railPanelFlags_suppressHorizontalAndVerticalTranslation() {
        val rail = IntSize(96, 800)
        val press = Offset(48f, 400f)
        val deform = computeLiquidGlassDeform(
            fingerLocalPx = Offset(80f, 520f),
            contentSize = rail,
            screenSizePx = screen,
            kind = UnifiedInteractiveChromeDeformKind.Capsule,
            pressOriginLocalPx = press,
            suppressHorizontalDeform = true,
            suppressVerticalTranslation = true,
        )
        assertEquals(0f, deform.translationPx.x, 0.0001f)
        assertEquals(0f, deform.translationPx.y, 0.0001f)
        assertEquals(1f, deform.scaleX, 0.0001f)
        assertTrue(deform.scaleY > 1f)
    }
}

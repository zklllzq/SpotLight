package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HdrSurfaceSafeOverscrollTest {

    @Test
    fun relax_oppositeSignConsumesUntilZero() {
        val (next, consumed) = hdrSurfaceOverscrollRelax(current = 40f, delta = -10f)
        assertEquals(30f, next, 0.01f)
        assertEquals(-10f, consumed, 0.01f)
        val (cleared, clearedConsumed) = hdrSurfaceOverscrollRelax(current = 10f, delta = -25f)
        assertEquals(0f, cleared, 0.01f)
        assertEquals(-10f, clearedConsumed, 0.01f)
    }

    @Test
    fun relax_sameSignOrZeroDoesNotConsume() {
        val (same, consumed) = hdrSurfaceOverscrollRelax(current = 40f, delta = 10f)
        assertEquals(40f, same, 0.01f)
        assertEquals(0f, consumed, 0.01f)
        val (idle, idleConsumed) = hdrSurfaceOverscrollRelax(current = 0f, delta = -12f)
        assertEquals(0f, idle, 0.01f)
        assertEquals(0f, idleConsumed, 0.01f)
    }

    @Test
    fun absorb_appliesResistanceAndClamps() {
        assertEquals(0f, hdrSurfaceOverscrollAbsorb(0f, 0f), 0.01f)
        assertEquals(
            10f * HdrSurfaceOverscrollResistance,
            hdrSurfaceOverscrollAbsorb(0f, 10f),
            0.01f,
        )
        assertEquals(
            HdrSurfaceOverscrollMaxPx,
            hdrSurfaceOverscrollAbsorb(0f, 10_000f),
            0.01f,
        )
        assertEquals(
            -HdrSurfaceOverscrollMaxPx,
            hdrSurfaceOverscrollAbsorb(0f, -10_000f),
            0.01f,
        )
    }

    @Test
    fun mainActivity_providesFactoryUnconditionallyWithoutRemountingApp() {
        val main = readMain("MainActivity.kt")
        val shell = readMain("ui/shell/LightSpotShellRoot.kt")
        assertTrue(
            "须无条件提供 HDR 安全 overscroll factory，禁止关 stretch 为 null",
            shell.hasCode("LocalOverscrollFactory provides overscrollFactory"),
        )
        assertTrue(main.hasCode("remember { HdrSurfaceSafeOverscrollFactory() }"))
        assertTrue(main.hasCode("overscrollFactory = hdrSurfaceOverscrollFactory"))
        assertFalse(
            "禁止按 HDR 有无 if/else 换 LightSpotApp 子树（会整 App 重挂回资讯 TAB）",
            (main + shell).hasCode("ProvideHdrCompatibleOverscroll") ||
                main.hasCode("hdrInlineActive") ||
                (main + shell).hasCode("LocalOverscrollFactory provides null"),
        )
        assertTrue(main.hasCode("LightSpotApp("))
        assertTrue(main.hasCode("showDatabaseUpgrade ->"))
        assertTrue(main.hasCode("showHome ->"))
        assertFalse(
            "LightSpotApp 不得包在 HDR if/else 里（关 stretch 那笔会整树重挂回资讯 TAB）",
            main.hasCode("ProvideHdrCompatibleOverscroll") ||
                main.hasCode("hdrInlineActive"),
        )
    }

    @Test
    fun effect_doesNotStretchOrPlaceOrHideHdrSurface() {
        val overscroll = readMain("ui/unified/hdr/HdrSurfaceSafeOverscroll.kt")
        assertTrue(overscroll.hasCode("HdrSurfaceOverscrollNode"))
        assertTrue(overscroll.hasCode("DrawModifierNode"))
        assertTrue(overscroll.hasCode("drawContent()"))
        assertFalse(
            "禁止 layout place：横屏会把子级 HDR Surface 窗口坐标打到父级回顶上",
            overscroll.hasCode("LayoutModifierNode") ||
                overscroll.hasCode("placeable.place") ||
                overscroll.hasCode("invalidateMeasurement"),
        )
        assertFalse(overscroll.hasCode("graphicsLayer"))
        assertFalse(overscroll.hasCode("StretchOverscroll"))
        val image = readMain("ui/unified/hdr/HdrImageSurfaceView.kt")
        assertTrue(image.hasCode("UltraHdrGLSurfaceView"))
        assertFalse(image.hasCode("ReportHdrInlineSurface"))
        assertFalse(image.hasCode("View.INVISIBLE"))
        assertFalse(image.hasCode("visibility ="))
        val button = readMain("ui/unified/UnifiedButton.kt")
        assertTrue(
            "横屏父级回顶仍须 portal 多实例，不得因 HDR 子级拆掉",
            button.hasCode("LayerBackdropFloatingChromePortal"),
        )
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}

package com.xmankevin.lightspot.ui.unified

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.ui.unified.chrome.interactiveChromeThemeHdrGlowColor
import com.xmankevin.lightspot.ui.unified.chrome.interactiveChromeThemeHdrPreservesChromaticity
/**
 * 按压光晕：亮/暗色统一超白 HDR；主题色 HDR 辅助函数仍须等比例抬升（防回归偏色）。
 */
class InteractiveChromeLightHdrGlowTest {

    @Test
    fun themeHdr_scalesChannelsEqually_inExtendedSrgb() {
        val tint = Color(0.25f, 0.45f, 0.80f, 1f)
        val peak = 2.4f
        val out = interactiveChromeThemeHdrGlowColor(tint, peak, alpha = 1f)
        val base = tint.convert(ColorSpaces.ExtendedSrgb)
        assertEquals(ColorSpaces.ExtendedSrgb, out.colorSpace)
        assertEquals(base.red * peak, out.red, 0.02f)
        assertEquals(base.green * peak, out.green, 0.02f)
        assertEquals(base.blue * peak, out.blue, 0.02f)
        assertTrue(interactiveChromeThemeHdrPreservesChromaticity(tint, peak))
        assertTrue(interactiveChromeThemeHdrPreservesChromaticity(Color(0.92f, 0.40f, 0.18f), 2.6f))
    }

    @Test
    fun themeHdr_peakOne_keepsTintAlphaOnly() {
        val tint = Color(0.2f, 0.5f, 0.9f, 1f)
        val out = interactiveChromeThemeHdrGlowColor(tint, peak = 1f, alpha = 0.5f)
        assertEquals(tint.red, out.red, 0.02f)
        assertEquals(tint.green, out.green, 0.02f)
        assertEquals(tint.blue, out.blue, 0.02f)
        assertEquals(0.5f, out.alpha, 0.02f)
    }

    @Test
    fun sourceLock_hdrPressGlow_matchesCanvasTouchNorm_noDeformTransHack() {
        val src = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(
            "HDR 光晕中心须与 Canvas 同源 touchNorm * size",
            src.hasCode("touchNorm.x * widthPx") && src.hasCode("touchNorm.y * heightPx"),
        )
        assertFalse(
            "禁止再靠 deformTrans 减法/双栏分支蒙坐标",
            src.hasCode("deformTrans") && src.hasCode("inDoublePane"),
        )
        assertFalse(
            "禁止再引入 drawPressGlowOutsideTransform 拆 Host/Tag 布局",
            src.hasCode("drawPressGlowOutsideTransform"),
        )
        val frag = SourceGuard.repoFile("app/src/main/assets/shaders/fs_hdr_glow.frag").let {
            if (it.isFile) it else java.io.File("../app/src/main/assets/shaders/fs_hdr_glow.frag")
        }.readCode()
        assertTrue(
            "shader 须用 vTextureCoord（抗 buffer 预旋转）算光晕中心",
            frag.contains("vTextureCoord * uResolution"),
        )
        assertFalse(
            "禁止再用 gl_FragCoord.xy 算光晕距离（buffer 预旋转会弄反轴）",
            frag.contains("gl_FragCoord.xy") || frag.contains("gl_FragCoord.x"),
        )
    }

    @Test
    fun sourceLock_pressGlow_lightUsesTertiaryBlue_darkStaysWhite() {
        val src = SourceGuard.readUnifiedInteractiveChromeFamily()
        assertTrue(
            "亮色按压光为浅蓝 #4080FF，暗色仍白",
            src.hasCode("if (dark) Color.White else Color(0xFF4080FF)"),
        )
        assertTrue(
            "暗色才走超白 HDR",
            src.hasCode("hdrUsesWhite = dark"),
        )
        assertTrue(
            "非超白时用 palette.tint",
            src.hasCode("if (hdrUsesWhite) Color.White else tint") &&
                src.hasCode("val glowColor = palette.glowLayerBaseColor()"),
        )
        assertTrue(
            "分割线光缝与 HDR 光晕层同一套上色：同底色同峰值、普通叠加，不得走加色混合",
            src.hasCode("val glow = interactiveChromeGlowLayerMatchedColor(palette, a)") &&
                src.hasCode("val base = palette.glowLayerBaseColor().convert(ColorSpaces.ExtendedSrgb)") &&
                src.hasCode("val p = InteractiveChromeHdrGlowLayerPeak"),
        )
        assertEquals(640, com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowReleaseMs)
        assertEquals(140, com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeGlowPressInMs)
        assertTrue(
            "HDR peak 须与暗色一致（3.4 / 3.6）",
            src.hasCode("hdrCapable && onGradientChrome -> 3.6f") &&
                src.hasCode("hdrCapable -> 3.4f"),
        )
        assertFalse(
            "禁止亮色再走主题色 tint（adaptiveTabSelectedColor）",
            src.hasCode("adaptiveTabSelectedColor()"),
        )
        assertFalse(
            "禁止亮色单独降 peak（!isDark）",
            src.hasCode("hdrCapable && !isDark"),
        )
        assertTrue(
            "超白 HDR 须用 ExtendedSrgb",
            src.hasCode("ColorSpaces.ExtendedSrgb"),
        )
        assertFalse(
            "禁止 B 通道偏置 peak*1.02",
            src.hasCode("palette.peak * 1.02f") || src.hasCode("peak * 1.02f"),
        )
    }

    private fun locateSource(fileName: String): File =
        SourceGuard.locate("ui/unified/$fileName")

}

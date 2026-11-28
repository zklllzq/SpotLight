package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * HDR 图片全屏（FullscreenImageOverlay）窗口 colorMode 切换门控（D5 + D2）。
 *
 * 全屏画廊打开时按「开关开 && 设备 capable」切 COLOR_MODE_HDR，退出恢复原 colorMode。
 * per-image 翻页切换（D13）留增强；当前为整体 HDR（HDR 图正确，SDR 图全屏黑背景可接受）。
 */
class HdrImageFullscreenTest {

    @Test
    fun fullscreenOverlay_gatesWindowHdrBySwitchAndCapability() {
        val src = locate("ArticleScreen.kt", "ui/screens/")
        assertTrue(
            "FullscreenImageOverlay 须查 HDR 显示开关（LocalHdrDisplayEnabled）",
            src.hasCode("LocalHdrDisplayEnabled.current"),
        )
        assertTrue(
            "FullscreenImageOverlay 须查设备能力（LocalHdrCapabilities）",
            src.hasCode("LocalHdrCapabilities.current"),
        )
        assertTrue(
            "FullscreenImageOverlay 须 per-image 切窗口 HDR（COLOR_MODE_HDR）",
            src.hasCode("android.content.pm.ActivityInfo.COLOR_MODE_HDR"),
        )
        assertTrue(
            "per-image 须检测当前页 hasGainmap（HdrImageDetector.hasGainmap）",
            src.hasCode("HdrImageDetector.hasGainmap"),
        )
        assertTrue(
            "退出须恢复原 colorMode（prevColorMode）",
            src.hasCode("w.colorMode = prev"),
        )
        assertTrue(
            "退场动画期间禁止恢复 colorMode",
            src.hasCode("!heroSettled") || src.hasCode("!currentPageImageReady || !heroSettled"),
        )
        assertFalse(
            "禁止 appliedFullscreenHdr 中途切窗",
            src.hasCode("appliedFullscreenHdr"),
        )
    }

    @Test
    fun isLikelyOpaqueImageFormat_disablesRgb565ForHdrSources() {
        val src = locate("UnifiedImage.kt", "ui/business/")
        assertTrue(
            "isLikelyOpaqueImageFormat 须显式禁 heic/avif/jpeg_r（HDR 源禁 RGB_565）",
            src.hasText(".heic") && src.hasText(".avif") && src.hasText(".jpeg_r"),
        )
    }

    @Test
    fun imageCacheMime_extendsHdrMimeSniffing() {
        val src = locate("ImageCacheMime.kt", "data/image/")
        assertTrue(
            "ImageCacheMime 须扩展 HEIC/AVIF 嗅探",
            src.hasText("image/heic") && src.hasText("image/avif"),
        )
    }

    @Test
    fun moreSettingsScreen_hdrSwitch_greyedOutWhenIncapable() {
        val src = locate("MoreSettingsScreen.kt", "ui/screens/")
        assertTrue(
            "MoreSettingsScreen 须查设备能力（isHdrCapable）",
            src.hasCode("isHdrCapable"),
        )
        assertTrue(
            "HDR 开关须按 capable 启用/禁用（enabled = isHdrCapable）",
            src.hasCode("enabled = isHdrCapable"),
        )
        assertTrue(
            "非 capable 须有副标题说明（本设备不支持 HDR 显示）",
            src.hasText("本设备不支持 HDR 显示"),
        )
    }

    private fun locate(name: String, subpkg: String): String =
        SourceGuard.readFamily("$subpkg$name")
}

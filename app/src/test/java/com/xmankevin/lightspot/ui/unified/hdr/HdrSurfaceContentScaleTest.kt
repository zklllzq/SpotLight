package com.xmankevin.lightspot.ui.unified.hdr

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.fullscreenNeverMountsUltraHdrUnderlay
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HdrSurfaceContentScaleTest {

    @Test
    fun fitLetterboxesLandscapeIntoPortraitFrame() {
        val (w, h) = computeHdrSurfaceScaledSize(
            srcWidth = 4000,
            srcHeight = 3000,
            dstWidth = 750,
            dstHeight = 1000,
            mode = HdrSurfaceScaleMode.Fit,
        )
        assertEquals(750, w)
        assertEquals(563, h)
    }

    @Test
    fun cropCoversPortraitFrame() {
        val (w, h) = computeHdrSurfaceScaledSize(
            srcWidth = 4000,
            srcHeight = 3000,
            dstWidth = 750,
            dstHeight = 1000,
            mode = HdrSurfaceScaleMode.Crop,
        )
        assertEquals(1333, w)
        assertEquals(1000, h)
    }

    @Test
    fun glassSlotFit_letterboxesLandscapeWithoutStretch() {
        val draw = computeHdrGlassSlotDrawRect(
            srcWidth = 4000,
            srcHeight = 3000,
            slotWidth = 750,
            slotHeight = 1000,
            mode = HdrSurfaceScaleMode.Fit,
        )
        assertEquals(750, draw.dstWidth)
        assertEquals(563, draw.dstHeight)
        assertEquals(0, draw.dstOffsetX)
        assertEquals(218, draw.dstOffsetY)
    }

    @Test
    fun sourceLock_hdrSurfaceAppliesContentScaleLayout() {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        val src = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun HdrImageSurfaceView")
        }.readCode()
        assertTrue(src.hasCode("hdrSurfaceContentScaleLayout"))
        assertTrue(src.hasCode("clipToBounds"))
        val host = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LivePhotoStillHost")
        }.readCode()
        assertTrue(host.hasCode("HdrImageSurfaceView"))
        assertTrue("禁止旧 useHdrSurface 永久拆层标志", !host.hasCode("useHdrSurface"))
        assertFalse(
            "禁止滑动期 mountHdrStillSurface 拆挂（会 HDR↔SDR 闪）",
            host.hasCode("mountHdrStillSurface"),
        )
        val bridge = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun ReportHdrGlassSampleSlot")
        }.readCode()
        assertTrue(bridge.hasCode("computeHdrGlassSlotDrawRect"))
        assertTrue(bridge.hasCode("contentScale"))
        val article = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
        assertTrue(
            "全屏禁止 UltraHdr underlay 与正文 Surface 双开闪屏",
            fullscreenNeverMountsUltraHdrUnderlay(article),
        )
        assertTrue(
            "正文/组件内 HDR Surface 仍须 ContentScale Fit",
            src.hasCode("HdrSurfaceScaleMode") || src.hasCode("hdrSurfaceContentScaleLayout"),
        )
    }
}

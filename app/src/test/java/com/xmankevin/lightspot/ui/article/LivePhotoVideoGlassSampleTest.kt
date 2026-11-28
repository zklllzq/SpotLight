package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoVideoGlassSampleTest {

    @Test
    fun glassFrameSize_downscalesLongEdgeToCap() {
        assertEquals(720 to 540, livePhotoGlassFrameSize(1920, 1440, 720))
        assertEquals(540 to 720, livePhotoGlassFrameSize(1080, 1440, 720))
        assertEquals(400 to 300, livePhotoGlassFrameSize(400, 300, 720))
    }

    @Test
    fun sourceLock_liveHostSamplesVideoFramesIntoGlassWithoutStretchOverlay() {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        val host = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LivePhotoStillHost")
        }.readCode()
        val video = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LivePhotoVideoLayer")
        }.readCode()
        assertTrue("实况视频层必须仍由 LivePhotoStillHost 挂载", host.hasCode("LivePhotoVideoLayer("))
        assertTrue(
            "未选中 TAB 须卸实况视频 SurfaceView，避免打孔穿层",
            video.hasCode("LocalPaneActive") && video.hasCode("!paneActive"),
        )
        assertFalse(
            "实况封面不得再挂独立 coverBackdrop 采样源",
            host.hasCode("rememberLayerBackdrop()") && host.hasCode("coverBackdrop"),
        )
        assertFalse(
            "角标不得再采封面 LayerBackdrop",
            host.hasCode("LocalUnifiedCardBackdrop provides") && host.hasCode("coverBackdrop"),
        )
        assertTrue("角标须采全页源（清掉 SkipNested / OnUnifiedCard）", host.hasCode("LocalSkipNestedGlassSampling provides false"))
        assertTrue(host.hasCode("onGlassFrame"))
        assertTrue(host.hasCode("ReportHdrGlassSampleSlot"))
        assertTrue(host.hasCode("videoGlassFrame"))
        assertTrue(host.hasCode("contentScale = contentScale"))
        assertFalse(
            "禁止用拉满 Image 叠视频帧，角标会采到黑边外的画面",
            host.hasCode("remember(videoGlassGen, glassSample)"),
        )
        assertTrue(video.hasCode("copyLivePhotoVideoFrameForGlass"))
        assertTrue(video.hasCode("PixelCopy.request"))
        assertTrue(video.hasCode("getBitmap("))
        assertTrue(video.hasCode("TextureView"))
        assertTrue(video.hasCode("LocalListScrollInProgress"))
        val bridge = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun ReportHdrGlassSampleSlot")
        }.readCode()
        assertTrue(
            "视频帧更新后必须重新 upsert slot，不能只靠 onGloballyPositioned",
            bridge.hasCode("SideEffect"),
        )
        assertTrue(
            "滑动中禁止每帧 upsert 玻璃采样槽",
            bridge.hasCode("LocalListScrollInProgress"),
        )
        assertTrue(bridge.hasCode("computeHdrGlassSlotDrawRect"))
        val article = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("LivePhotoStillHost(") &&
                it.readCode().hasCode("maxDecodeWidthPx = paneWidthPx")
        }.readCode()
        assertTrue(article.hasCode("LivePhotoStillHost"))
        assertTrue(
            "资讯正文必须按 url 作 sourceId，划走再划回才能命中封面缓存",
            article.hasCode("sourceId = url"),
        )
        val fullscreen = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("maxDecodeWidthPx = overlayViewportWidthPx")
        }.readCode()
        assertTrue(fullscreen.hasCode("LivePhotoStillHost"))
        val verification = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LiveVerificationScreen")
        }.readCode()
        assertTrue(verification.hasCode("LivePhotoStillHost"))
    }
}

package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 6.5 / mem-002：Live 叠在 Cached 静图之上，松手卸层回封面；
 * 封面解码必须异步且有宽度封顶，禁止验证页/正文主线程全图 ImageDecoder。
 */
class LivePhotoCrossfadeRegressionTest {

    @Test
    fun sourceLock_liveOverlayDoesNotRemountCachedStillCrossfade() {
        val body = src("ui/article/ArticleBodyImage.kt")
        assertTrue(body.hasCode("UnifiedImage"))
        assertTrue(body.hasCode("LivePhotoStillHost"))
        assertTrue(body.hasCode("showLongPressHint = false"))
        assertTrue(
            "正文实况封面须按栏宽封顶，禁止默认全图",
            body.hasCode("maxDecodeWidthPx = paneWidthPx"),
        )
        val cachedBlock = body.substringAfter("ArticleImageLoadPhase.Cached")
            .substringBefore("ArticleImageLoadPhase.FirstLoad")
        assertFalse(
            "Cached 静图路径禁止 crossfadeDurationMs",
            cachedBlock.hasCode("crossfadeDurationMs"),
        )

        val host = src("ui/article/LivePhotoStillHost.kt")
        assertTrue(host.hasCode("LaunchedEffect"))
        assertTrue(host.hasCode("Dispatchers.Default"))
        assertTrue(host.hasCode("liveCoverDecodeCapPx"))
        assertTrue(host.hasCode("LivePhotoCoverCache"))
        assertTrue(host.hasCode("HdrImageSurfaceView"))
        assertTrue(host.hasCode("renderHdrStill -> HdrImageSurfaceView"))
        assertFalse(
            "禁止滑动期拆挂 HDR Surface（HDR↔SDR 亮度闪烁）",
            host.hasCode("mountHdrStillSurface"),
        )
        assertFalse(
            "HDR 实况禁止永久拆 SurfaceView 的 useHdrSurface 标志",
            host.hasCode("useHdrSurface"),
        )
        assertFalse(
            "封面禁止在 remember/composition 里同步 decodeLiveCover",
            host.hasCode("remember(bytes, detection.embeddedMp4Offset, maxDecodeWidthPx)"),
        )
        val hdrSurface = src("ui/unified/hdr/HdrImageSurfaceView.kt")
        assertTrue(hdrSurface.hasCode("hdrSurfaceContentScaleLayout"))
        assertTrue(hdrSurface.hasCode("computeHdrSurfaceScaledSize"))

        val det = src("data/media/LivePhotoDetector.kt")
        assertTrue(det.hasCode("256 * 1024"))
        assertTrue(det.hasCode("hdrVideoNeedleHit"))

        val vs = src("ui/screens/debug/LiveVerificationScreen.kt")
        assertFalse("验证页禁止 maxDecodeWidthPx = 0 全图解码", vs.hasCode("maxDecodeWidthPx = 0"))
        assertTrue(vs.hasCode("coverDecodeWidthPx"))
        assertTrue(vs.hasCode("withContext(Dispatchers.IO)"))

        val fs = src("ui/screens/ArticleScreen.kt")
        assertTrue(
            "全屏实况封面须按视口封顶",
            fs.hasCode("maxDecodeWidthPx = overlayViewportWidthPx"),
        )
    }

    private fun src(relFromLightspot: String): String = SourceGuard.readFamily(relFromLightspot)
}

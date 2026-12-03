package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.fullscreenNeverMountsUltraHdrUnderlay
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoCoverCache
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LivePhotoCoverCacheTest {

    @Test
    fun key_stableForSamePayload() {
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        assertEquals(
            LivePhotoCoverCache.key(bytes, 10, 1440),
            LivePhotoCoverCache.key(bytes.copyOf(), 10, 1440),
        )
        assertFalse(
            LivePhotoCoverCache.key(bytes, 10, 1440) ==
                LivePhotoCoverCache.key(bytes, 11, 1440),
        )
    }

    @Test
    fun gainmapUpgradeExhaustion_livesInCacheLayerNotComposableRemember() {
        val key = "src:file:///android_asset/livephoto-samples/samsung_s20fe.jpg#1440"
        assertFalse(LivePhotoCoverCache.isGainmapExhausted(key))
        LivePhotoCoverCache.markGainmapExhausted(key)
        assertTrue(LivePhotoCoverCache.isGainmapExhausted(key))

        val cache = SourceGuard.read("data/article/livephoto/LivePhotoCoverCache.kt")
        assertFalse(
            "remove 只清像素（强制重解）；升级结论必须留着，否则 Lazy 划回又全量重解",
            cache.substringAfter("fun remove(key: String)").substringBefore("}")
                .hasCode("gainmapExhausted"),
        )
        assertTrue(
            "升级结论禁止走 android.util.LruCache（JVM 单测不可 mock，语义无法验证）",
            cache.hasCode("LinkedHashMap<String, Boolean>"),
        )

        val host = SourceGuard.read("ui/article/LivePhotoStillHost.kt")
        assertTrue(
            "升级短路须读缓存层结论，禁止只靠 Composable remember 的 gainmapUpgradeDone",
            host.hasCode("LivePhotoCoverCache.isGainmapExhausted(coverKey)"),
        )
        assertTrue(
            "升级解出仍无 gainmap 须记入缓存层",
            host.hasCode("LivePhotoCoverCache.markGainmapExhausted(coverKey)"),
        )
        val sourceCache = SourceGuard.read("data/article/livephoto/LivePhotoSourceCache.kt")
        assertTrue(
            "loadStill 的 SDR 封面强制重解分支须先查升级结论",
            sourceCache.hasCode("LivePhotoCoverCache.isGainmapExhausted(coverKey)"),
        )
        assertTrue(
            "首解无 gainmap 即记住，避免宿主用同参数再解一遍",
            sourceCache.hasCode("LivePhotoCoverCache.markGainmapExhausted"),
        )
    }

    @Test
    fun sourceLock_hostSeedsCoverFromProcessCache() {
        val root = SourceGuard.repoFile("app/src/main/java").takeIf { it.isDirectory } ?: SourceGuard.repoFile("app/src/main/java")
        val host = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LivePhotoStillHost")
        }.readCode()
        assertTrue(host.hasCode("LivePhotoCoverCache"))
        assertTrue(host.hasCode("LivePhotoCoverCache.get(coverKey)"))
        assertTrue(host.hasCode("sourceId"))
        assertTrue(host.hasCode("ContentScale.Fit"))
        assertTrue(host.hasCode("decodeLiveCover"))
        // 解码纯逻辑已下沉 data/article/livephoto/LivePhotoCoverDecode.kt；宿主只调用不再自持解码
        assertFalse(host.hasCode("fun decodeLiveCover"))
        val decode = SourceGuard.read("data/article/livephoto/LivePhotoCoverDecode.kt")
            .substringAfter("fun decodeLiveCover")
        assertTrue(decode.hasCode("LivePhotoCoverCache.put"))
        assertTrue(
            "仅 HDR 解码成功才写入 CoverCache；SDR 回退禁止污染",
            decode.hasCode("HdrStillBitmapDecoder.decodePreservingGainmap") &&
                decode.hasCode("LivePhotoCoverCache.remove") &&
                decode.hasCode("HdrImageDetector.hasGainmap(hdrDecoded)"),
        )
        assertTrue(
            "HDR 升级禁止先 cover=null（滚动空白）",
            host.hasText("keep SDR pixels") &&
                !host.substringAfter("LaunchedEffect(coverKey").substringBefore("val hasGainmap")
                    .hasCode("cover = null"),
        )
        assertTrue(
            "仅 gainmap 封面写入 HD 缓存",
            host.hasCode("if (readyGainmap)") && host.hasCode("putArticleImageHdBitmap"),
        )
        assertFalse(
            "播放期禁止再叠一层视频帧 Image 造成闪白",
            host.hasCode("remember(videoGlassGen, glassSample)"),
        )
        val vs = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LiveVerificationScreen")
        }.readCode()
        assertTrue(vs.hasCode("ContentScale.Fit"))
        assertFalse(vs.hasCode("aspectRatio(3f / 4f)"))
        assertTrue(vs.hasCode("LivePhotoSourceCache"))
        assertFalse(
            "实况页回到顶部禁止实色 surface，必须走玻璃采样",
            vs.hasCode("backToTopContainerColor = MaterialTheme.colorScheme.surface"),
        )
        assertTrue(
            "静图 SDR、仅视频 HDR：停播后 HDR 角标必须收起",
            host.hasCode("playing && videoHdrEnabled"),
        )
        assertTrue(host.hasCode("enableGlassFrameSample"))
        assertTrue(host.hasCode("showStillLayer"))
        assertTrue(
            "视频 HDR：针探测或静图 gainmap 均可开 Surface（对齐可见 HDR 视频）",
            host.hasCode("videoLooksHdr || hasGainmap"),
        )
        assertFalse(
            "播放期禁止再叠一层封面 Image 造成闪一下照片",
            host.hasCode("!videoHasFirstFrame && coverBitmap"),
        )
        val overlay = SourceGuard.readFamily("ui/screens/ArticleScreen.kt")
            .substringAfter("fun FullscreenImageOverlay")
        assertFalse(
            "全屏看图禁止显示 HDR/LIVE 角标",
            overlay.hasCode("MediaCapabilityBadgeRow"),
        )
        assertTrue(
            "全屏播放时禁止叠静图封面挡住 PhotoView 捏合",
            overlay.hasCode("showStillLayer = false"),
        )
        assertTrue(
            "全屏 HDR 静图须挂 PhotoView 下层以便捏合",
            overlay.hasCode("syncFullscreenHdrStillUnderlay"),
        )
        assertTrue(
            "全屏长按按住播放须经 livePlayHoldActive + window UP 停播",
            overlay.hasCode("livePlayHoldActive") && overlay.hasCode("dispatchTouchEvent"),
        )
        assertTrue(
            "全屏禁止 UltraHdr underlay（靠窗口 COLOR_MODE_HDR），避免进出闪屏",
            fullscreenNeverMountsUltraHdrUnderlay(SourceGuard.readFamily("ui/screens/ArticleScreen.kt")),
        )
        assertTrue(
            "全屏实况须 saveLivePhotoToGallery，禁止只存静图 Bitmap",
            overlay.hasCode("saveLivePhotoToGallery"),
        )
        assertTrue(
            "全屏播放须等视频首帧再收静图",
            overlay.hasCode("liveVideoHasFirstFrame") && overlay.hasCode("onVideoFirstFrame"),
        )
        assertTrue(
            "进出全屏 colorMode 须用 heroSettled，禁止每帧 heroProgress",
            overlay.hasCode("heroSettled"),
        )
        assertTrue(
            "退场动画期间禁止恢复 colorMode，仅 overlay onDispose 还原",
            overlay.hasCode("!heroSettled") && overlay.hasCode("onDispose"),
        )
        assertFalse(
            "禁止退场中途 appliedFullscreenHdr 恢复 colorMode",
            overlay.hasCode("appliedFullscreenHdr"),
        )
        val hdrSurface = root.walkTopDown().first { it.name == "HdrImageSurfaceView.kt" }.readCode()
        assertFalse(
            "禁止全屏进出场 INVISIBLE 挂起正文 HDR",
            hdrSurface.hasCode("INVISIBLE") || hdrSurface.hasCode("LocalHdrStillSurfaceSuspended"),
        )
        assertTrue(
            "hero 圆角 morph 与 Main 一致：对 heroProgress 再套 FastOutSlowIn",
            root.walkTopDown().first { it.name == "ArticleFullscreenGalleryHero.kt" }.readCode()
                .hasCode("FastOutSlowInEasing.transform"),
        )
        assertTrue(
            "hero 容器用 graphicsLayer clip（对齐 Main）",
            overlay.hasCode("graphicsLayer") &&
                overlay.hasCode("shape = RoundedCornerShape(heroCornerRadiusPx)") &&
                overlay.hasCode("clip = true"),
        )
        val hostGallery = root.walkTopDown().first { it.name == "ArticleFullscreenGallery.kt" }.readCode()
        assertFalse(
            "禁止 suspendBodyHdrSurfaces 全局挂起",
            hostGallery.hasCode("suspendBodyHdrSurfaces"),
        )
        val body = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun ArticleImageBlockContent")
        }.readCode()
        assertTrue(body.hasCode("LivePhotoOriginalBytes.load"))
        assertFalse(
            "原件到手后禁止再空等重试",
            body.hasCode("repeat(8)") || body.hasCode("delay(150)"),
        )
        val video = root.walkTopDown().first {
            it.name.endsWith(".kt") && it.readCode().hasCode("fun LivePhotoVideoLayer")
        }.readCode()
        assertTrue(video.hasCode("LivePhotoVideoHdrHeadroom"))
        assertTrue(
            "实况视频须走 SurfaceView.setDesiredHdrHeadroom（对齐内联视频/静图）",
            video.hasCode("setDesiredHdrHeadroom") && video.hasCode("applyLivePhotoVideoHdr"),
        )
        assertTrue(
            "静图 gainmap 须能打开视频 HDR 层（针探测失败时的兜底）",
            host.hasCode("videoLooksHdr || hasGainmap"),
        )
        assertTrue(video.hasCode("enableGlassFrameSample"))
        assertTrue(video.hasCode("LocalListScrollInProgress"))
        assertTrue(video.hasCode("onRenderedFirstFrame"))
        assertTrue(video.hasCode("setResizeMode"))
        assertTrue(
            "首帧前须隐藏视频层，禁止 Surface 黑底盖静图",
            video.hasCode("applyLiveVideoReveal") || video.hasCode("surfaceRevealed"),
        )
    }
}

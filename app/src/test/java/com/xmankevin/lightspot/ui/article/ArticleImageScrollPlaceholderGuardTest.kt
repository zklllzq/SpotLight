package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：正文滑动不得把已挂 SDR 图拆成灰占位（弹簧/回顶动画会被 Coil remount + Live/HDR GC 打断）。
 */
class ArticleImageScrollPlaceholderGuardTest {

    @Test
    fun articleBlockListDoesNotGateMediaDecodeOnListScroll() {
        val source = readMain("ui/article/ArticleBlockList.kt")
        val list = KotlinAst.functionTail(source, "ArticleBlockList")
        assertTrue(
            "正文文档项与拆行正文须共用同一个正文块渲染入口",
            list.hasCode("bodyBlockContent(index, blockModifier)") &&
                list.hasCode("blockContent = bodyBlockContent"),
        )
        val render = KotlinAst.localProperty(source, "ArticleBlockList", "bodyBlockContent")
        assertTrue(
            "正文块渲染入口本身须把解码许可原样传给图块",
            render.hasCode("mediaDecodeAllowed = allowMediaDecode"),
        )
        assertFalse(
            list.hasCode("allowMediaDecode && !listScrollInProgress"),
        )
    }

    @Test
    fun imageBlockViewKeepsChromeOnceMounted() {
        val source = readMain("ui/article/NativeArticleRenderer.kt")
        val fn = source.let { KotlinAst.functionTail(it, "ImageBlockView") }
        assertTrue(
            "须记住已挂图 chrome，禁止滑动 mediaDecodeAllowed=false 时整块占位",
            fn.hasCode("imageChromeMounted"),
        )
        assertTrue(fn.hasCode("SideEffect { imageChromeMounted = true }"))
        assertTrue(
            fn.hasCode("loadPhase == ArticleImageLoadPhase.Cached") &&
                fn.hasCode("imageChromeMounted"),
        )
    }

    @Test
    fun placeholderUsesShimmerNotPlainSurfaceVariantBox() {
        val source = readMain("ui/article/ArticleImageBlockChrome.kt")
        val placeholder = source.let { KotlinAst.functionTail(it, "ArticleImageBlockPlaceholder") }
        assertTrue(
            "进页占位须 shimmer，禁止纯色 surfaceVariant 灰块",
            placeholder.hasCode("ImageLoadingPlaceholder") && placeholder.hasCode("useShimmer = true"),
        )
        assertFalse(
            placeholder.hasCode("background(MaterialTheme.colorScheme.surfaceVariant)"),
        )
    }

    @Test
    fun liveAndHdrHeavyWorkDeferDuringScroll() {
        val source = readMain("ui/article/ArticleBodyImage.kt")
        assertTrue(source.hasCode("ArticleImageHeavyWorkQuietMs"))
        assertTrue(source.hasCode("listScrollBusy"))
        assertTrue(
            "Live 探测须跟滑动/回顶空闲错峰",
            source.hasCode("if (listScrollBusy) return@LaunchedEffect"),
        )
        assertTrue(
            "HDR Surface 滑动期不得叠（底下 SDR 保留）",
            source.hasCode("!listScrollBusy"),
        )
        assertTrue(source.hasCode("ArticleImageHdrSoftDecodeSlots"))
        assertTrue(source.hasCode("ArticleImageLiveDetectSlots"))
        assertTrue(
            "已确认无增益图的正文图不得再 soft-decode",
            source.hasCode("if (ArticleImageNoGainmapStore.contains(url)) return@LaunchedEffect"),
        )
        assertTrue(
            "正文 UnifiedImage 禁止 enableDataUriCache=true",
            !source.hasCode("enableDataUriCache = true"),
        )
        assertTrue(source.hasCode("enableDataUriCache = false"))
        assertTrue(
            "实况封面未就绪时禁止藏 Coil（否则 Host 空窗 + alpha0 = 滚动空白）",
            source.hasCode("hideSdrCoil") && source.hasCode("liveCoverReady"),
        )
        assertFalse(
            "禁止 liveHostActive 一挂就 alpha=0",
            source.hasCode("alpha = if (liveHostActive) 0f else 1f"),
        )
    }

    @Test
    fun plainAvifHeaderFeedsDisplayCacheOnlyWhereItIsRead() {
        val flow = readMain("ui/article/ArticleInlineImageFlow.kt")
        val slot = KotlinAst.functionTail(flow, "ArticleInlinePipelineSlot")
        val prefetch = KotlinAst.functionTail(flow, "prefetchInlineStill")
        assertTrue(
            "正文图槽和预取读文件头时须顺带记下能否证明无增益图，不得只等原图尺寸的 HDR 探测",
            slot.hasCode("ArticleImageNoGainmapStore.sniffInlineHeader(context, url)") &&
                prefetch.hasCode("ArticleImageNoGainmapStore.sniffInlineHeader(context, url)"),
        )
        assertTrue(
            "只有会读回小图的正文图槽才落盘，且按读取用的同一宽度键",
            slot.hasCode("rememberPlainStillIfKnown(context, url, decodeCapPx, storeDisplay = true)") &&
                slot.hasCode("storedDisplayFile(context, url, decodePx)"),
        )
        for (path in listOf(
            "ui/article/ArticleBodyImage.kt",
            "ui/article/NativeArticleImageBlock.kt",
            "ui/article/NativeArticleRenderer.kt",
        )) {
            assertFalse("$path 不读小图，不得落盘", readMain(path).hasCode("storeDisplay = true"))
        }
        val body = readMain("ui/article/ArticleBodyImage.kt")
        assertTrue(
            "已证明普通静图的不得再读原件做实况检测",
            body.hasCode("ArticleImageNoGainmapStore.isPlainStill(url)) return@LaunchedEffect"),
        )
        val store = readMain("data/image/ArticleImageNoGainmapStore.kt")
        val remember = KotlinAst.functionTail(store, "rememberPlainStill")
        assertTrue(
            "落小图须受调用方开关约束",
            remember.hasCode("if (storeDisplay && ArticleDisplayBitmapCache.storeFromCoilMemory("),
        )
    }

    @Test
    fun knownDisplayFileMountsDirectlyAndDiskCheckOverridesIt() {
        val flow = readMain("ui/article/ArticleInlineImageFlow.kt")
        val slot = KotlinAst.functionTail(flow, "ArticleInlinePipelineSlot")
        assertTrue(
            "本进程见过的小图须在挂图前就用上，不得先挂原图再切",
            slot.hasCode("mutableStateOf(ArticleImageNoGainmapStore.knownDisplayFile(url, savedCap))"),
        )
        assertTrue(
            "读盘核对结果须覆盖内存记录，文件被清掉时回原图",
            slot.hasCode("displayFile = stored if (stored != null) {"),
        )
        val store = readMain("data/image/ArticleImageNoGainmapStore.kt")
        val stored = KotlinAst.functionTail(store, "storedDisplayFile")
        assertTrue(
            "核对不到的小图须撤掉进程内记录",
            stored.hasCode("rememberDisplay(url, decodePx, file)"),
        )
        val rememberDisplay = KotlinAst.functionTail(store, "rememberDisplay")
        assertTrue(rememberDisplay.hasCode("else displayFiles.remove(key)"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}

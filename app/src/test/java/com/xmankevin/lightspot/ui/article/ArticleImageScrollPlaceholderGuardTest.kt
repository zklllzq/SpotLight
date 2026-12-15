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
    fun blockImagesStayInOneDocumentAndMountOnlyNearViewport() {
        val block = readMain("ui/article/NativeArticleImageBlock.kt")
        val list = readMain("ui/article/ArticleBlockList.kt")
        assertTrue(block.hasCode("articleBlockViewportBand"))
        assertTrue(block.hasCode("!nearViewport"))
        assertTrue(
            "没有行内图的正文仍是一整项选区，不得拆成每张图一个懒列表项",
            list.hasCode("if (displayBlocks.isNotEmpty() && !splitBody)"),
        )
        assertTrue(
            "正文整项须有固定绘制层：滑动时 animateItem 不建层，否则每帧重录整篇正文",
            list.hasCode(".articleBodyAnchorBody(listState, currentArticle?.link)\n                                    .graphicsLayer()"),
        )
    }

    /** 正文整项每补一批块都会重跑；块修饰符每次判不等，已加载的每一块都会从头重组。 */
    @Test
    fun bodyAnchorModifiersCompareByValue() {
        val source = readMain("ui/article/ArticleBodyBlockAnchorStore.kt")
        for (name in listOf("articleBodyAnchorBody", "articleBodyAnchorBlock")) {
            val fn = KotlinAst.functionTail(source, name)
            assertFalse(name, fn.hasCode("onPlaced {"))
            assertTrue(name, fn.hasCode("ArticleBodyAnchorElement("))
        }
        assertTrue(source.hasCode("private data class ArticleBodyAnchorElement("))
    }

    /** 正文整项内文字按组各占一层；媒体块直接放在整项里，不套层。 */
    @Test
    fun bodyTextGroupsOwnLayersAndMediaStaysBare() {
        val list = KotlinAst.functionTail(readMain("ui/article/ArticleBlockList.kt"), "ArticleBlockList")
        assertTrue(list.hasCode("ArticleBodyTextLayerPolicy.segments(displayBlocks)"))
        assertTrue(list.hasCode("Column(Modifier.fillMaxWidth().graphicsLayer())"))
        assertTrue(list.hasCode("bodyBlock(segment.start)"))
    }

    /** 会话正文与页面正文内容相同时沿用页面对象；换成等值新对象后每次重组都要逐块比整篇。 */
    @Test
    fun sessionBodyEqualToLocalKeepsLocalInstance() {
        val fn = KotlinAst.functionTail(readMain("ui/screens/ArticleScreenState.kt"), "rememberArticleBlocksState")
        assertTrue(fn.hasCode("sessionPreloaded !== local && sessionPreloaded == local"))
        assertTrue(fn.hasCode("val chosenBlocks = if (usePreloaded) preloaded else articleBlocks.value"))
        assertTrue(fn.hasCode("sessionBlocks = preloaded"))
        val screen = readMain("ui/screens/ArticleScreen.kt")
        assertTrue(screen.hasCode("blocksHolder.sessionBlocks ?: displayBlocks"))
        assertFalse(screen.hasCode("state.article.preloadedBlocks ?: displayBlocks"))
    }

    @Test
    fun viewportBand_keepsVisibleAndOneScreen_dropsTheRest() {
        val (nearTop, inTop) = articleImageViewportBand(
            blockTop = -10f,
            blockBottom = 40f,
            viewTop = 0f,
            viewBottom = 1000f,
        )
        assertTrue(nearTop)
        assertTrue(inTop)
        val (nearPrefetch, inPrefetch) = articleImageViewportBand(
            blockTop = 1400f,
            blockBottom = 1800f,
            viewTop = 0f,
            viewBottom = 1000f,
        )
        assertTrue(nearPrefetch)
        assertFalse(inPrefetch)
        val (nearFar, inFar) = articleImageViewportBand(
            blockTop = 2500f,
            blockBottom = 2900f,
            viewTop = 0f,
            viewBottom = 1000f,
        )
        assertFalse(nearFar)
        assertFalse(inFar)
        val (nearEmpty, inEmpty) = articleImageViewportBand(0f, 0f, 0f, 1000f)
        assertFalse(nearEmpty)
        assertFalse(inEmpty)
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
        val shimmerSource = readMain("ui/business/ImageLoadingPlaceholder.kt")
        val shimmer = KotlinAst.functionTail(shimmerSource, "ShimmerPlaceholder")
        assertTrue(
            "闪光透明度只许在自己的层里读，组合期读会让长正文每帧整篇重画",
            shimmer.hasCode("graphicsLayer { this.alpha = alpha.value }"),
        )
        assertFalse(shimmer.hasCode("Color.White.copy(alpha = alpha)"))
        val loading = KotlinAst.functionTail(shimmerSource, "ImageLoadingPlaceholder")
        assertTrue(
            "转圈须有自己的层，不得把外层正文一起标脏",
            loading.hasCode("Modifier.size(32.dp).graphicsLayer()"),
        )
    }

    @Test
    fun liveAndHdrHeavyWorkDeferDuringScroll() {
        val source = readMain("ui/article/ArticleBodyImage.kt")
        assertTrue(source.hasCode("listScrollBusy"))
        assertTrue(source.hasCode("ArticleImageOriginalPassSlots"))
        assertTrue(
            "视口内原件解码最多两张同时进行",
            source.hasCode("Semaphore(permits = 2)"),
        )
        assertFalse(
            "已经开始的视口内解码不得因滑动被拆掉",
            source.hasCode("if (listScrollBusy) return@LaunchedEffect"),
        )
        assertFalse(
            "屏上的 HDR 表面不得按滑动卸掉",
            source.hasCode("!listScrollBusy"),
        )
        assertTrue(
            "只有停在视口里才读原件，滑动中途和屏幕外的图都不开始",
            source.hasCode("visible && !busy"),
        )
        assertFalse(source.hasCode("visible || !busy"))
        assertTrue(
            "已确认普通静图不得再读原件",
            source.hasCode("if (!pairedVideoListed && ArticleImageNoGainmapStore.isPlainStill(url)) return@LaunchedEffect"),
        )
        assertTrue(
            "成对视频只登记在 sidecar 里：有成对视频的不能凭普通静图记录跳过原件检测",
            source.hasCode("ArticleImagePipeline.sidecarPairedVideoUrl(media, preferredReferer, url) != null"),
        )
        assertTrue(source.hasCode("ArticleImageNoGainmapStore.contains(url)"))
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

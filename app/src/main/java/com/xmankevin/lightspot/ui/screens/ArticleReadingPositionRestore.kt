package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.article.ArticleBodyBlockAnchorStore
import com.xmankevin.lightspot.ui.article.ArticleBodyDocumentItemKey
import com.xmankevin.lightspot.ui.article.ArticleImageViewportBandStore

private class ArticleReadingAnchorStore(
    val link: String?,
    orientation: Int,
) {
    val bodyIndex = intArrayOf(-1)
    val fraction = floatArrayOf(0f)
    /** 视口顶边落在正文第几块、块内比例；没有块坐标时为 -1，退回整项比例。 */
    val block = intArrayOf(-1)
    val blockFraction = floatArrayOf(0f)
    val orientation = intArrayOf(orientation)
}

private data class ArticleReadingSample(val bodyIndex: Int, val fraction: Float, val block: Int, val blockFraction: Float)

// 只在主线程读写。键是横竖屏共用的那份列表状态，进程内有效，杀进程后回到默认位置。
private val articleReadingAnchors = java.util.WeakHashMap<LazyListState, ArticleReadingAnchorStore>()

private fun articleReadingAnchorFor(
    listState: LazyListState,
    link: String?,
    orientation: Int,
): ArticleReadingAnchorStore {
    val existing = articleReadingAnchors[listState]
    if (existing != null && existing.link == link) return existing
    return ArticleReadingAnchorStore(link, orientation).also { articleReadingAnchors[listState] = it }
}

/** 只覆盖新宽度重排的头几帧；之后视口外图片陆续定高不得再按比例拉动阅读位置。 */
private const val ArticleReadingRestoreMaxFrames = 12
private const val ArticleReadingRestoreStableFrames = 3
private const val ArticleReadingRestoreVeilMaxFrames = 6
private val ArticleReadingNoSample = ArticleReadingSample(-2, 0f, -1, 0f)

/**
 * 正文阅读位置跨横竖屏记忆与恢复。返回值为 true 时正文尚未纠正到记忆位置，调用方这一帧不画正文。
 */
@Composable
internal fun rememberArticleReadingRestore(
    nativeListState: LazyListState,
    articleLinkKey: String?,
    articleOrientation: Int,
): () -> Boolean {
    // 标题/分割线都是矮项。必须盯正文这一项的阅读比例，不能盯 firstVisible（经常是标题）。
    // 转屏时正文在另一棵子树重挂，记录必须挂在跨方向共用的列表状态上，不能放在本组件里。
    val readingAnchor = remember(nativeListState, articleLinkKey) {
        articleReadingAnchorFor(nativeListState, articleLinkKey, articleOrientation)
    }
    val readingBodyIndex = readingAnchor.bodyIndex
    val readingBodyFraction = readingAnchor.fraction
    val fractionOrientation = readingAnchor.orientation
    val orientationNow = rememberUpdatedState(articleOrientation)
    val anchorContext = LocalContext.current
    val bandHoldOwner = remember { Any() }
    DisposableEffect(nativeListState, articleLinkKey) {
        onDispose {
            ArticleImageViewportBandStore.hold(bandHoldOwner, articleLinkKey, false)
            // 转屏卸下时系统已是新方向，记录要留给另一侧；方向没变就是关页或换篇，下次进来回到默认位置。
            if (anchorContext.resources.configuration.orientation == fractionOrientation[0]) {
                articleReadingAnchors.remove(nativeListState)
                ArticleImageViewportBandStore.forget(articleLinkKey)
            }
        }
    }
    LaunchedEffect(nativeListState, articleLinkKey) {
        snapshotFlow {
            val info = nativeListState.layoutInfo
            val body = info.visibleItemsInfo.firstOrNull { it.key == ArticleBodyDocumentItemKey }
            when {
                body == null || body.size <= 1 -> ArticleReadingNoSample
                // 还停在标题区：不记正文比例，转屏时交给列表自己按下标保留，不得强拉进正文。
                body.offset >= info.viewportStartOffset -> ArticleReadingSample(-1, 0f, -1, 0f)
                else -> {
                    val y = info.viewportStartOffset - body.offset
                    val anchor = ArticleBodyBlockAnchorStore.anchorAt(nativeListState, articleLinkKey, y)
                    ArticleReadingSample(body.index, y.toFloat() / body.size, anchor?.first ?: -1, anchor?.second ?: 0f)
                }
            }
        }.collect { sample ->
            if (sample.bodyIndex == ArticleReadingNoSample.bodyIndex) return@collect
            if (fractionOrientation[0] == orientationNow.value) {
                readingBodyIndex[0] = sample.bodyIndex
                readingBodyFraction[0] = sample.fraction.coerceIn(0f, 1f)
                readingAnchor.block[0] = sample.block
                readingAnchor.blockFraction[0] = sample.blockFraction
            }
        }
    }
    // 新方向首帧之前，列表还按旧方向的像素偏移排版，画出来是另一段内容；纠正落地前不画这一帧。
    var restoreVeilReleasedFor by remember(nativeListState, articleLinkKey) { mutableIntStateOf(-1) }
    val restoreVeiled = restoreVeilReleasedFor != articleOrientation &&
        readingBodyIndex[0] >= 0 &&
        fractionOrientation[0] != articleOrientation
    val restoreVeiledRef = rememberUpdatedState(restoreVeiled)
    SideEffect { ArticleImageViewportBandStore.hold(bandHoldOwner, articleLinkKey, restoreVeiled) }
    LaunchedEffect(articleOrientation, articleLinkKey) {
        val bodyIndex = readingBodyIndex[0]
        val fraction = readingBodyFraction[0]
        val block = readingAnchor.block[0]
        val blockFraction = readingAnchor.blockFraction[0]
        if (fractionOrientation[0] == articleOrientation) return@LaunchedEffect
        if (bodyIndex < 0) {
            android.util.Log.i(
                ARTICLE_DEBUG_TAG,
                "rotationRestore link=${articleLinkKey?.hashCode()?.toUInt()?.toString(16)} end=header seededImages=${ArticleImageViewportBandStore.takeSeededCount()} " +
                    "landedIndex=${nativeListState.firstVisibleItemIndex} landedOffset=${nativeListState.firstVisibleItemScrollOffset}",
            )
            fractionOrientation[0] = articleOrientation
            return@LaunchedEffect
        }
        var firstSize = -1
        var appliedSize = -1
        var appliedY = Int.MIN_VALUE
        var byBlock = false
        var corrections = 0
        var framesUsed = 0
        var endReason = "timeout"
        try {
            var stable = 0
            for (frame in 0 until ArticleReadingRestoreMaxFrames) {
                withFrameNanos { }
                framesUsed = frame + 1
                if (frame >= ArticleReadingRestoreVeilMaxFrames) restoreVeilReleasedFor = articleOrientation
                // 用户已经开始拖：以手指为准，不再按旧比例拉回。
                if (nativeListState.isScrollInProgress) {
                    endReason = "drag"
                    break
                }
                val info = nativeListState.layoutInfo
                val body = info.visibleItemsInfo.firstOrNull { it.key == ArticleBodyDocumentItemKey }
                    ?: info.visibleItemsInfo.firstOrNull { it.index == bodyIndex }
                if (body == null) {
                    nativeListState.scrollToItem(bodyIndex, 0)
                    continue
                }
                val size = body.size
                if (firstSize < 0) firstSize = size
                val blockY = if (block >= 0) {
                    ArticleBodyBlockAnchorStore.offsetOf(nativeListState, articleLinkKey, block, blockFraction)
                } else {
                    null
                }
                byBlock = blockY != null
                val targetY = blockY ?: (fraction * size).toInt()
                if (targetY != appliedY) {
                    // 新宽度重排期间目标块位置还在变：重新对一次。
                    // 位置按视口顶边量；scrollToItem 的偏移从顶部内边距起算，要把内边距补回去，否则每次转屏退一个顶栏高。
                    nativeListState.scrollToItem(body.index, (targetY - info.viewportStartOffset).coerceAtLeast(0))
                    appliedY = targetY
                    appliedSize = size
                    corrections += 1
                    stable = 0
                    restoreVeilReleasedFor = articleOrientation
                } else if (++stable >= ArticleReadingRestoreStableFrames) {
                    endReason = "stable"
                    break
                }
            }
        } finally {
            val landedInfo = nativeListState.layoutInfo
            val landed = landedInfo.visibleItemsInfo.firstOrNull { it.key == ArticleBodyDocumentItemKey }
            val landedBlock = landed?.let {
                ArticleBodyBlockAnchorStore.anchorAt(nativeListState, articleLinkKey, landedInfo.viewportStartOffset - it.offset)
            }
            android.util.Log.i(
                ARTICLE_DEBUG_TAG,
                "rotationRestore link=${articleLinkKey?.hashCode()?.toUInt()?.toString(16)} " +
                    "to=${if (articleOrientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait"} " +
                    "bodyIndex=$bodyIndex fraction=${"%.4f".format(fraction)} " +
                    "block=$block@${"%.3f".format(blockFraction)} byBlock=$byBlock " +
                    "landedBlock=${landedBlock?.let { "${it.first}@${"%.3f".format(it.second)}" } ?: "none"} " +
                    "bodySize=$firstSize->$appliedSize corrections=$corrections frames=$framesUsed end=$endReason " +
                    "seededImages=${ArticleImageViewportBandStore.takeSeededCount()} " +
                    "landedIndex=${nativeListState.firstVisibleItemIndex} landedOffset=${nativeListState.firstVisibleItemScrollOffset} " +
                    "landedFraction=${landed?.let { "%.4f".format((nativeListState.layoutInfo.viewportStartOffset - it.offset).toFloat() / it.size.coerceAtLeast(1)) } ?: "none"}",
            )
            restoreVeilReleasedFor = articleOrientation
            // 落没落地都要交回给跟踪，否则记录冻在旧比例上，之后每次转屏都回到同一个位置。
            // 中途又转回去时由新的那次接手，这里不得把记录方向写成过时的。
            if (orientationNow.value == articleOrientation) fractionOrientation[0] = articleOrientation
        }
    }
    return remember(restoreVeiledRef) { { restoreVeiledRef.value } }
}

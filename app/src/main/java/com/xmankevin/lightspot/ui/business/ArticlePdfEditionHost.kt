package com.xmankevin.lightspot.ui.business

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.PdfPageExpansion
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.UnifiedReadingFadeSpec

/** 原版末页可能不足一屏，映射后会被钳到较早的阅读线。没移动就切回时还原原来的精确位置。 */
internal data class ArticlePdfEditionBookmark(
    val origin: ArticlePdfScrollAnchor,
    val landed: ArticlePdfScrollAnchor,
) {
    fun returnAnchor(current: ArticlePdfScrollAnchor): ArticlePdfScrollAnchor? =
        origin.takeIf { landed.page == current.page && kotlin.math.abs(landed.contentY - current.contentY) < .001f }
}

/** 扩展段内保持相对进度，段间图文只平移。反向定位时先把段起点换到译页坐标。 */
private fun List<PdfPageExpansion>.mapBodyY(y: Double, toTranslation: Boolean): Double {
    var shift = 0.0
    for ((top, bottom, extra) in this) {
        val start = if (toTranslation) top.toDouble() else top + shift
        if (y <= start) break
        val originalSpan = bottom.toDouble() - top
        val translatedSpan = originalSpan + extra
        val span = if (toTranslation) originalSpan else translatedSpan
        if (y < start + span) {
            val progress = (y - start) / span
            return if (toTranslation) top + shift + progress * translatedSpan else top + progress * originalSpan
        }
        shift += extra
    }
    return if (toTranslation) y + shift else y - shift
}

/** 续页回原页；原页回译文时，优先保留用户刚才正在读的那一张续页。 */
internal fun pdfEditionAnchor(
    from: ArticlePdfScrollAnchor,
    previous: ArticlePdfScrollAnchor,
    toTranslation: Boolean,
    sourcePages: List<Int>,
    sourceHeights: List<Int> = emptyList(),
    pageHeights: List<Int> = emptyList(),
    pageExpansions: List<List<PdfPageExpansion>> = emptyList(),
): ArticlePdfScrollAnchor {
    if (sourcePages.isEmpty()) return from
    val page = if (toTranslation) sourcePages.indexOf(from.page) else from.page.coerceIn(sourcePages.indices)
    if (page < 0) return ArticlePdfScrollAnchor(0, 0f)
    val original = sourcePages[page]
    val target = if (toTranslation) page else original
    // 续页只有补译，原页上没有对应行，落到原页末尾；停在末尾切回译文时回到那张续页。
    if (!toTranslation && sourcePages.getOrNull(page - 1) == original) return ArticlePdfScrollAnchor(original, 1f)
    if (toTranslation && previous.page > page && sourcePages.getOrNull(previous.page) == original &&
        from.contentY >= .999f
    ) return previous
    val height = sourceHeights.getOrNull(original) ?: return from.copy(page = target)
    val rendered = pageHeights.getOrNull(page) ?: return from.copy(page = target)
    val expansions = pageExpansions.getOrNull(original).orEmpty()
    // 扩展后的正文尾部仍有原文对应物，只有它之后的页脚与补译区才需要保留上次位置。
    if (toTranslation && previous.page == page && from.contentY >= .999f) {
        val bodyEnd = height + expansions.sumOf { it.extra.toDouble() }
        if (previous.contentY * rendered >= bodyEnd) return previous
    }
    val y = from.contentY.toDouble() * (if (toTranslation) height else rendered)
    val ratio = expansions.mapBodyY(y, toTranslation) / (if (toTranslation) rendered else height)
    return ArticlePdfScrollAnchor(target, ratio.toFloat().coerceIn(0f, 1f))
}

/**
 * 新版面在旧版面下面正常绘制。首屏和阅读线都就绪之后才淡出旧版面。
 * 两份 PDF 不能共用 PdfViewerState；转屏沿用同一版的状态，切版才映射页码。
 */
@Composable
internal fun ArticlePdfEditionHost(
    body: ArticleFileBody.PdfReady,
    scrollStore: ArticlePdfScrollStore,
    contentPadding: PaddingValues,
    onFailure: (translated: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val target = body.showTranslation && body.translation != null
    val current = if (scrollStore.activeEdition.firstContentDrawn && body.translation != null) {
        scrollStore.showingTranslation
    } else target
    val switching = current != target
    val fade = remember(body.uri, target) { Animatable(1f) }
    val layers = if (switching) listOf(target, current) else listOf(target)
    if (!switching) SideEffect { scrollStore.showingTranslation = target }
    for (translated in layers) key(body.uri, translated) {
        val outgoing = translated != target
        val store = scrollStore.edition(translated)
        val uri = if (translated) checkNotNull(body.translation).uri else body.uri
        var ready by remember(uri) { mutableStateOf(false) }
        val origin = remember(uri) { if (switching && !outgoing) scrollStore.activeEdition.anchor else null }
        val anchor = remember(uri) {
            if (origin != null) {
                scrollStore.activeEdition.editionBookmark?.returnAnchor(origin) ?: pdfEditionAnchor(
                    origin, store.anchor, translated,
                    body.translation?.sourcePageIndices.orEmpty(),
                    body.translation?.sourceHeights.orEmpty(),
                    body.translation?.pageHeights.orEmpty(),
                    body.translation?.pageExpansions.orEmpty(),
                )
            } else store.anchor
        }
        if (!outgoing && switching && ready) {
            LaunchedEffect(fade) {
                fade.animateTo(0f, UnifiedReadingFadeSpec)
                scrollStore.showingTranslation = target
            }
        }
        Box(
            Modifier.fillMaxSize()
                .then(if (outgoing) Modifier.graphicsLayer { alpha = fade.value } else Modifier)
                .background(contentAreaBackground()),
        ) {
            ArticlePdfViewerHost(
                pdfUri = Uri.parse(uri),
                scrollStore = store,
                contentPadding = contentPadding,
                modifier = if (translated == current) modifier else Modifier.fillMaxSize(),
                initialAnchor = anchor,
                pageHeights = if (translated) body.translation?.pageHeights.orEmpty()
                    else body.translation?.sourceHeights.orEmpty(),
                awaitingEdition = switching && !outgoing && !ready,
                onPositionReady = {
                    if (origin != null && !ready) {
                        val landed = store.geometry()?.anchor ?: ArticlePdfScrollAnchor(0, 0f)
                        store.anchor = landed
                        store.editionBookmark = ArticlePdfEditionBookmark(origin, landed)
                    }
                    ready = true
                },
                onFailure = { if (!outgoing) onFailure(translated) },
            )
        }
    }
}

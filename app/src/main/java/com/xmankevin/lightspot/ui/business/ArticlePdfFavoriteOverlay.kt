package com.xmankevin.lightspot.ui.business

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.compose.PdfViewerState
import com.xmankevin.lightspot.data.insight.article.resolveFavoriteInsightCardLines
import com.xmankevin.lightspot.data.llm.favoritesummary.stripFavoriteWordCountTail
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.ui.article.FavoriteInsightTagsFooter
import com.xmankevin.lightspot.ui.unified.ContentAreaHorizontalPadding
import com.xmankevin.lightspot.ui.unified.UnifiedAnimatedVisibility
import com.xmankevin.lightspot.ui.unified.UnifiedExpandableGlassCard
import com.xmankevin.lightspot.ui.unified.field.unclippedBoundsInWindowByCoordinateChain
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

internal data class PdfFavoriteOverlayContent(val summary: String, val tags: List<String>) {
    val preview = summary.ifBlank { tags.joinToString(" · ") }
}

internal fun pdfFavoriteOverlayContent(entry: FavoriteAutoSummaryEntry?): PdfFavoriteOverlayContent? {
    if (entry == null) return null
    val (lines, _) = resolveFavoriteInsightCardLines(entry, articleInsight = null)
    val summary = stripFavoriteWordCountTail(lines.orEmpty().joinToString("\n").trim())
    val tags = entry.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    if (summary.isEmpty() && tags.isEmpty()) return null
    return PdfFavoriteOverlayContent(summary, tags)
}

/** 用首个可见页和页顶坐标判方向。scrolledPx 在翻过第一页后封顶，不能判后续上滑。 */
internal data class PdfFavoriteScrollSample(
    val page: Int,
    val pageTopPx: Float,
    val zoom: Float,
    val interacting: Boolean,
)

internal class PdfFavoriteFoldPolicy(private val touchSlop: Float) {
    private var origin: PdfFavoriteScrollSample? = null
    private var zooming = false

    fun shouldFold(sample: PdfFavoriteScrollSample): Boolean {
        val start = origin
        if (start == null || !sample.interacting) {
            // 首次出现、恢复位置、回顶和惯性只校准起点；点开时不能用旧位移再次收起。
            origin = sample
            zooming = false
            return false
        }
        if (sample.zoom != start.zoom) zooming = true
        if (zooming) return false
        if (sample.page != start.page) {
            if (sample.page > start.page) return true
            origin = sample
        } else if (sample.pageTopPx > start.pageTopPx) {
            origin = sample
        }
        return start.page == sample.page && start.pageTopPx - sample.pageTopPx > touchSlop
    }
}

/** 放在阅读面采样源外，与 PDF 快速定位同层。仅观察阅读器，不接管其触摸和阅读锚点。 */
@OptIn(ExperimentalPdfApi::class)
@Composable
internal fun ArticlePdfFavoriteOverlay(
    entry: FavoriteAutoSummaryEntry?,
    scrollStore: ArticlePdfScrollStore,
    chrome: ArticlePdfChromeStore,
    modifier: Modifier = Modifier,
) {
    key(scrollStore) {
        val content = remember(entry) { pdfFavoriteOverlayContent(entry) }
        var lastContent by remember { mutableStateOf(content) }
        if (content != null) SideEffect { lastContent = content }
        // 与正文内容区同一水平边距，上下也留同样的距离，避开顶栏与底栏。
        UnifiedAnimatedVisibility(visible = content != null, modifier = modifier.padding(ContentAreaHorizontalPadding)) {
            val shown = content ?: lastContent ?: return@UnifiedAnimatedVisibility
            var expanded by remember { mutableStateOf(true) }
            val slop = LocalViewConfiguration.current.touchSlop
            if (expanded && content != null) {
                val edition = scrollStore.activeEdition
                LaunchedEffect(edition, slop) {
                    val gesture = PdfFavoriteFoldPolicy(slop)
                    val viewer = edition.viewer
                    snapshotFlow {
                        PdfFavoriteScrollSample(
                            page = viewer.firstVisiblePage,
                            pageTopPx = viewer.firstVisiblePageOffset.y,
                            zoom = viewer.zoom,
                            interacting = edition.dragging ||
                                viewer.gestureState == PdfViewerState.GESTURE_STATE_INTERACTING,
                        )
                    }.first { gesture.shouldFold(it) }
                    expanded = false
                }
            }
            DisposableEffect(chrome) {
                onDispose { chrome.favoriteBottomInWindow = 0 }
            }
            val foreground by chrome.foreground
            UnifiedExpandableGlassCard(
                modifier = Modifier.onGloballyPositioned {
                    chrome.favoriteBottomInWindow = it.unclippedBoundsInWindowByCoordinateChain().bottom.roundToInt()
                },
                contentColor = foreground,
                title = AiCapability.FAVORITE_SUMMARY.displayName,
                icon = Icons.Default.Star,
                preview = shown.preview,
                body = shown.summary,
                expanded = expanded,
                onToggle = { expanded = !expanded },
                cliId = "article.pdf.favorite.toggle",
                toggleDescription = if (expanded) "收起 AI 收藏" else "展开 AI 收藏",
            ) {
                FavoriteInsightTagsFooter(tags = shown.tags, animateTagAppearances = false, contentColor = foreground)
            }
        }
    }
}

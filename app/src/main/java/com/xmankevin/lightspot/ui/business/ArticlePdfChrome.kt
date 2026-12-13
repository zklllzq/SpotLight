package com.xmankevin.lightspot.ui.business

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.pdf.ExperimentalPdfApi
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.rememberScrollChromeColor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.transformLatest

/** 只持有本次挂载的浮层信息，不把窗口或取色结果写入阅读位置会话。 */
@Stable
internal class ArticlePdfChromeStore(val foreground: State<Color>) {
    var favoriteBottomInWindow by mutableIntStateOf(0)
    private var measuredWidth by mutableIntStateOf(0)
    val indicatorWidth get() = measuredWidth
    fun setIndicatorWidth(width: Int) { measuredWidth = width }
    val visible get() = favoriteBottomInWindow > 0 || indicatorWidth > 0
}

private data class PdfChromeSampleKey(
    val page: Int,
    val leftBucket: Int,
    val topBucket: Int,
    val zoom: Float,
    val viewportHeight: Int,
    val favoriteBottomBucket: Int,
    val indicatorWidth: Int,
)

/** 原译文交接时只切换观察对象，旧版的迟到回调不能改写新版颜色。 */
@OptIn(ExperimentalPdfApi::class, ExperimentalCoroutinesApi::class)
@Composable
internal fun rememberArticlePdfChrome(session: ArticlePdfScrollStore): ArticlePdfChromeStore = key(session) {
    val luminance = remember { mutableFloatStateOf(Float.NaN) }
    val foreground = rememberScrollChromeColor(luminance)
    val chrome = remember { ArticlePdfChromeStore(foreground) }
    val edition = session.activeEdition
    val window = LocalActivity.current?.window
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    if (window != null && LocalPaneActive.current && edition.firstContentDrawn) {
        LaunchedEffect(edition, window, lifecycle, rtl) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow {
                    if (!chrome.visible) return@snapshotFlow null
                    val viewer = edition.viewer
                    val page = viewer.firstVisiblePage
                    if (page < 0) return@snapshotFlow null
                    val offset = viewer.firstVisiblePageOffset
                    // 收藏卡开合时底边每帧都在动，和页内偏移一样按 48px 分桶，只在越过一档时重取色。
                    PdfChromeSampleKey(
                        page, (offset.x / 48f).toInt(), (offset.y / 48f).toInt(),
                        viewer.zoom, edition.viewportHeightPx, chrome.favoriteBottomInWindow / 48, chrome.indicatorWidth,
                    )
                }.transformLatest { position ->
                    if (position == null) return@transformLatest
                    emit(Unit)
                    // 首帧可能仍盖着空页，快速翻页也可能只绘出占位；静止后补读一次，不常驻轮询。
                    delay(UnifiedContentFadeDurationMs.toLong())
                    emit(Unit)
                }.conflate().collect {
                    withFrameNanos { }
                    if (!chrome.visible) return@collect
                    edition.samplePdfViewLuminance(window, chrome, rtl)?.let { luminance.floatValue = it }
                    delay(80)
                }
            }
        }
    }
    chrome
}

/** 在阅读器坐标内选取露出的 PDF，避开顶栏、收藏卡、页码整列与底部安全区。 */
internal fun pdfChromeSampleArea(
    width: Int,
    height: Int,
    top: Int,
    bottomInset: Int,
    indicatorWidth: Int,
    rtl: Boolean,
): IntRect? {
    val availableWidth = width - indicatorWidth
    val availableHeight = height - bottomInset - top
    if (availableWidth < 8 || availableHeight < 8) return null
    val strip = minOf(96, availableWidth / 2)
    val sampleHeight = minOf(72, availableHeight)
    // 固定在起侧四分之一处；仅当窗口太窄、会碰到胶囊时才往外挪。
    val start = minOf(width / 4 - strip / 2, (availableWidth - strip) / 2)
    val left = if (rtl) width - start - strip else start
    val y = ((height - sampleHeight) / 2).coerceIn(top, height - bottomInset - sampleHeight)
    return IntRect(left, y, left + strip, y + sampleHeight)
}

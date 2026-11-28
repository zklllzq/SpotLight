package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防回归：横屏分割线拖动不得在 [LightSpotHomeTabPagerLayers] composition 读
 * `widthDp + dragOffsetDp`，否则每帧重启整棵双栏树（列表 + 文章 + 玻璃）。
 *
 * 栏宽与滑块位置须走 layout/placement 期 Modifier。
 */
class AdaptivePaneDividerDragCompositionGuardTest {

    @Test
    fun homeTabPagerDoesNotReadDragOffsetForOverlayPosition() {
        val source = homeTabPagerLayersSource()
        assertFalse(
            "资讯栏禁止 composition 读 widthDp+dragOffsetDp 喂滑块",
            source.hasCode("val leftPaneWidth = paneWidthHolder.widthDp + paneWidthHolder.dragOffsetDp"),
        )
        assertFalse(
            "播客栏禁止 composition 读 widthDp+dragOffsetDp 喂滑块",
            source.hasCode("val podcastLeftPaneWidth = paneWidthHolder.widthDp + paneWidthHolder.dragOffsetDp"),
        )
        assertFalse(
            "设置栏禁止 composition 读 widthDp+dragOffsetDp 喂滑块",
            source.hasCode("val settingsLeftPaneWidth = paneWidthHolder.widthDp + paneWidthHolder.dragOffsetDp"),
        )
        assertFalse(
            "ResizablePaneDividerOverlay 不得再接收 leftPaneWidth 组合期参数",
            source.hasCode("leftPaneWidth ="),
        )
        assertTrue(
            "滑块须走 layout 期 adaptivePaneDividerOverlayOffset",
            source.hasCode("adaptivePaneDividerOverlayOffset(widthHolder, touchWidth)"),
        )
        assertTrue(
            "触控区坐标须走非 Snapshot PaneDividerTouchZoneCoordinatesHolder",
            source.hasCode("PaneDividerTouchZoneCoordinatesHolder()"),
        )
        assertFalse(
            "禁止把触控区 LayoutCoordinates 写进 mutableStateOf",
            source.hasCode("mutableStateOf<LayoutCoordinates"),
        )
        assertTrue(
            "拖动会话须从 LocalAdaptivePaneDrag 取实例（Activity 级，非进程 object）",
            source.hasCode("val paneDrag = LocalAdaptivePaneDrag.current"),
        )
        assertTrue(
            "拖动开始须写入 AdaptivePaneDragSession 实例（正文图/HDR 读不到 overlay 内 Local）",
            source.hasCode("paneDrag.setInProgress(true)"),
        )
        assertTrue(
            "拖动结束须清除 AdaptivePaneDragSession 实例",
            source.hasCode("paneDrag.setInProgress(false)"),
        )
        assertFalse(
            "禁止退回进程级 AdaptivePaneDragSession.setInProgress",
            source.hasCode("AdaptivePaneDragSession.setInProgress("),
        )
        assertFalse(
            "禁止 16ms/60Hz 栏宽地板（高刷屏会当成掉帧）",
            source.hasCode("prepareDragWidthSession") || source.hasCode("PaneDragWidthMinCommitIntervalNs"),
        )
    }

    @Test
    fun overlayOffsetModifierReadsHolderInPlacement() {
        val source = dividerLayoutSource()
        assertTrue(
            "须提供 placement 期 offset Modifier",
            source.hasCode("fun Modifier.adaptivePaneDividerOverlayOffset"),
        )
        val fn = source.substringAfter("fun Modifier.adaptivePaneDividerOverlayOffset")
            .substringBefore("internal class PaneDividerTouchZoneCoordinatesHolder")
        assertTrue(
            "overlay offset 须在 offset { } placement lambda 内读与栏相同的视觉宽",
            fn.hasCode("offset {") && fn.hasCode("visualWidthDp()"),
        )
        assertTrue(
            "栏宽 layout Modifier 须在 layout 阶段读同一视觉宽",
            source.hasCode("visualWidthDp()"),
        )
        assertFalse(
            "禁止滑块未阻尼跟手到屏边",
            source.hasCode("overlayFollowWidthDp"),
        )
        assertFalse(
            "禁止冻结子树测量再 scaleX 冒充跟手",
            source.hasCode("resolvePaneMeasureWidthPx") || source.hasCode("frozenLeftWidthPx"),
        )
    }

    @Test
    fun paneDragWidthWriteCoalescesOnlyAfterFirstCommitInSession() {
        assertFalse(shouldCoalescePaneDragWidthWrite(sessionInProgress = false, frameAlreadyScheduled = false))
        assertFalse(shouldCoalescePaneDragWidthWrite(sessionInProgress = true, frameAlreadyScheduled = false))
        assertTrue(shouldCoalescePaneDragWidthWrite(sessionInProgress = true, frameAlreadyScheduled = true))
    }

    @Test
    fun paneDragSkipsCardSizeSnapshotUnlessSwipeExpanded() {
        assertTrue(shouldSkipPaneDragSizeSnapshot(sessionInProgress = true, swipeExpanded = false))
        assertFalse(shouldSkipPaneDragSizeSnapshot(sessionInProgress = true, swipeExpanded = true))
        assertFalse(shouldSkipPaneDragSizeSnapshot(sessionInProgress = false, swipeExpanded = false))
        val feed = sourceFile("src/main/java/com/xmankevin/lightspot/ui/business/feed/SwipeActionCard.kt")
        assertTrue(
            "资讯卡拖动中须跳过宽高 Snapshot",
            feed.hasCode("shouldSkipPaneDragSizeSnapshot") && feed.hasCode("liveCardWidthPx"),
        )
        // 左滑删除卡已拆到 PodcastScreenSwipeDeleteCard.kt；列表宿主 PodcastScreen.kt 同样禁止 BoxWithConstraints
        val podcast = sourceFile("src/main/java/com/xmankevin/lightspot/ui/screens/PodcastScreenSwipeDeleteCard.kt")
        assertTrue(
            "播客卡拖动中须跳过宽高 Snapshot",
            podcast.hasCode("shouldSkipPaneDragSizeSnapshot") && podcast.hasCode("liveCardWidthPx"),
        )
        assertFalse(
            "播客滑动卡禁止 BoxWithConstraints 每帧跟栏宽重组",
            podcast.hasCode("BoxWithConstraints"),
        )
        val podcastScreen = sourceFile("src/main/java/com/xmankevin/lightspot/ui/screens/PodcastScreen.kt")
        assertFalse(
            "播客列表宿主禁止 BoxWithConstraints 每帧跟栏宽重组",
            podcastScreen.hasCode("BoxWithConstraints"),
        )
        val summary = sourceFile("src/main/java/com/xmankevin/lightspot/ui/business/SummaryCard.kt")
        assertFalse(
            "摘要关键词栏禁止 BoxWithConstraints 跟栏宽重组",
            summary.hasCode("BoxWithConstraints"),
        )
        val widthStore = sourceFile("src/main/java/com/xmankevin/lightspot/ui/adaptive/AdaptivePaneWidthStore.kt")
        assertFalse(
            "栏宽提交禁止 16ms/60Hz 地板",
            widthStore.hasCode("PaneDragWidthMinCommitIntervalNs") ||
                widthStore.hasCode("16_000_000"),
        )
        assertTrue(
            "同 vsync 内多次 pointer 仍须合并",
            widthStore.hasCode("shouldCoalescePaneDragWidthWrite"),
        )
    }

    @Test
    fun paneDividerGlowStaysInsideHandle() {
        val chrome = SourceGuard.readUnifiedInteractiveChromeFamily()
        val fn = chrome.substringAfter("fun updatePaneDividerHandleChromeFinger(")
            .substringBefore("\nfun ")
        assertTrue(
            "光晕须裁进手柄，禁止画到滑块外",
            fn.hasCode("localPosition.x.coerceIn"),
        )
        assertFalse(
            "禁止允许光晕中心超出 0..1",
            fn.hasCode("allowGlowCenterOverflow = true"),
        )
        assertFalse(
            "触点归一化须裁进 0..1（默认 clamp）",
            fn.hasCode("clampToUnit = false"),
        )
        val layout = dividerLayoutSource()
        assertTrue(
            "滑块 overlay 须与内容栏同一视觉宽（橡胶限位）",
            layout.hasCode("visualWidthDp()"),
        )
        assertFalse(
            "禁止 overlay 未阻尼跟手到屏边",
            layout.hasCode("overlayFollowWidthDp"),
        )
        assertTrue(
            "分割线把手须走现有 HDR 窗口光晕，禁止再关 overlay",
            chrome.hasCode("PaneDividerHandle -> UnifiedInteractiveChromeSpec(") &&
                chrome.substringAfter("PaneDividerHandle -> UnifiedInteractiveChromeSpec(")
                    .substringBefore("UnifiedInteractiveChromeMenuPanelShape")
                    .hasCode("confineGlowToHostShape = false"),
        )
        val frag = SourceGuard.repoFile("app/src/main/assets/shaders/fs_hdr_glow.frag").readCode()
        assertTrue(
            "HDR 仍是原来那条窗口光晕；把手形状沿用 shader 已有的组件矩形裁切",
            chrome.hasCode("shouldUseHdrWindowPressGlow(") &&
                frag.hasCode("uComponentRect") &&
                frag.hasCode("shapeMask"),
        )
    }

    private fun sourceFile(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.readFamily(rel)
    }

    private fun homeTabPagerLayersSource(): String =
        SourceGuard.readFamily("ui/LightSpotHomeTabPagerLayers.kt")

    private fun dividerLayoutSource(): String =
        SourceGuard.readFamily("ui/adaptive/AdaptivePaneDividerLayout.kt")
}

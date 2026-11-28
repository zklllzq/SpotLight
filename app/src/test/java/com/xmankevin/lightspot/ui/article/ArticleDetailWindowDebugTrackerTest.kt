package com.xmankevin.lightspot.ui.article

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleDetailWindowDebugTrackerTest {

    @Test
    fun `tracker应累计tooltip与dialog次数并支持清空`() {
        val link = "https://example.com/window-debug"

        ArticleDetailWindowDebugTracker.markTooltipOverlayShown(link)
        ArticleDetailWindowDebugTracker.markTooltipOverlayShown(link)
        ArticleDetailWindowDebugTracker.markImageDialogShown(link)
        ArticleDetailWindowDebugTracker.markVideoDialogShown(link)
        ArticleDetailWindowDebugTracker.markFirstMediaReady(link, uptimeMs = 200L, mediaType = "image")

        val snapshot = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals(2, snapshot.tooltipOverlayShowCount)
        assertEquals(2, snapshot.dialogShowCount)
        assertEquals(1, snapshot.imageDialogShowCount)
        assertEquals(1, snapshot.videoDialogShowCount)
        assertEquals(0, snapshot.popupWindowShowCount)
        assertEquals("image", snapshot.firstMediaType)

        val consumed = ArticleDetailWindowDebugTracker.consumeSnapshot(link)
        assertEquals(2, consumed.tooltipOverlayShowCount)
        assertEquals(2, consumed.dialogShowCount)

        val afterClear = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals(0, afterClear.tooltipOverlayShowCount)
        assertEquals(0, afterClear.dialogShowCount)
    }

    @Test
    fun `tracker应输出详情页进入分段耗时`() {
        val link = "https://example.com/window-timeline"
        ArticleDetailWindowDebugTracker.markArticleOpened(link, uptimeMs = 100L)
        ArticleDetailWindowDebugTracker.markFirstBodyReady(link, uptimeMs = 320L)
        ArticleDetailWindowDebugTracker.markAnimationReady(link, uptimeMs = 460L)
        ArticleDetailWindowDebugTracker.markFirstMediaReady(link, uptimeMs = 980L, mediaType = "video_frame")
        ArticleDetailWindowDebugTracker.markFirstFrameSource(link, "translated")
        ArticleDetailWindowDebugTracker.markCloseStarted(link, uptimeMs = 5000L)
        ArticleDetailWindowDebugTracker.markExitAnimationReady(link, uptimeMs = 5300L)

        val snapshot = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals(360L, snapshot.enterAnimationMs)
        assertEquals(300L, snapshot.exitAnimationMs)
        assertEquals(220L, snapshot.firstBodyReadyMs)
        assertEquals(880L, snapshot.firstMediaReadyMs)
        assertEquals("translated", snapshot.firstFrameSource)
        assertEquals("video_frame", snapshot.firstMediaType)
    }

    @Test
    fun `tracker分段耗时只记录首次时刻`() {
        val link = "https://example.com/window-timeline-once"
        ArticleDetailWindowDebugTracker.markArticleOpened(link, uptimeMs = 100L)
        ArticleDetailWindowDebugTracker.markFirstBodyReady(link, uptimeMs = 240L)
        ArticleDetailWindowDebugTracker.markFirstBodyReady(link, uptimeMs = 540L)
        ArticleDetailWindowDebugTracker.markAnimationReady(link, uptimeMs = 460L)
        ArticleDetailWindowDebugTracker.markAnimationReady(link, uptimeMs = 900L)

        val snapshot = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals(140L, snapshot.firstBodyReadyMs)
        assertEquals(360L, snapshot.enterAnimationMs)
    }

    @Test
    fun `tracker首帧来源只记录第一次`() {
        val link = "https://example.com/frame-source"
        ArticleDetailWindowDebugTracker.markFirstFrameSource(link, "fallback")
        ArticleDetailWindowDebugTracker.markFirstFrameSource(link, "translated")

        val snapshot = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals("fallback", snapshot.firstFrameSource)
    }

    @Test
    fun `tracker首媒体类型只记录第一次`() {
        val link = "https://example.com/first-media-type"
        ArticleDetailWindowDebugTracker.markArticleOpened(link, uptimeMs = 100L)
        ArticleDetailWindowDebugTracker.markFirstMediaReady(link, uptimeMs = 200L, mediaType = "video_cover")
        ArticleDetailWindowDebugTracker.markFirstMediaReady(link, uptimeMs = 350L, mediaType = "video_frame")

        val snapshot = ArticleDetailWindowDebugTracker.snapshot(link)
        assertEquals(100L, snapshot.firstMediaReadyMs)
        assertEquals("video_cover", snapshot.firstMediaType)
    }
}


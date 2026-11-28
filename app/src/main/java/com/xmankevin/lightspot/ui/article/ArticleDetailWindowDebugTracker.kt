package com.xmankevin.lightspot.ui.article

import java.util.concurrent.ConcurrentHashMap

/*
 * 文章详情窗口调试埋点：按 link 累计 tooltip / 图片 / 视频弹层次数，
 * 记录打开 → 进场就绪 → 首段正文 / 首媒体就绪 → 关闭 → 退场就绪各时间戳，供 CLI 观察四栏与 QA 采样。
 */

private const val ARTICLE_WINDOW_DEBUG_TAG = "ArticleWindowDebug"
internal data class ArticleWindowDebugSnapshot(
    val tooltipOverlayShowCount: Int,
    val dialogShowCount: Int,
    val imageDialogShowCount: Int,
    val videoDialogShowCount: Int,
    val popupWindowShowCount: Int = 0,
    val enterAnimationMs: Long? = null,
    val exitAnimationMs: Long? = null,
    val firstBodyReadyMs: Long? = null,
    val firstMediaReadyMs: Long? = null,
    val firstFrameSource: String? = null,
    val firstMediaType: String? = null,
)

internal object ArticleDetailWindowDebugTracker {
    private data class Counter(
        var tooltipOverlayShowCount: Int = 0,
        var imageDialogShowCount: Int = 0,
        var videoDialogShowCount: Int = 0,
        var openUptimeMs: Long? = null,
        var animationReadyUptimeMs: Long? = null,
        var closeStartedUptimeMs: Long? = null,
        var exitAnimationReadyUptimeMs: Long? = null,
        var firstBodyReadyUptimeMs: Long? = null,
        var firstMediaReadyUptimeMs: Long? = null,
        var firstFrameSource: String? = null,
        var firstMediaType: String? = null,
    )

    private val counters = ConcurrentHashMap<String, Counter>()

    private fun counterFor(link: String): Counter = counters.getOrPut(link) { Counter() }

    fun markTooltipOverlayShown(link: String?) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            counter.tooltipOverlayShowCount += 1
        }
    }

    fun markArticleOpened(link: String?, uptimeMs: Long) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.openUptimeMs == null) {
                counter.openUptimeMs = uptimeMs
            }
        }
    }

    fun markAnimationReady(link: String?, uptimeMs: Long) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.animationReadyUptimeMs == null) {
                counter.animationReadyUptimeMs = uptimeMs
            }
        }
    }

    fun markCloseStarted(link: String?, uptimeMs: Long) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.closeStartedUptimeMs == null) {
                counter.closeStartedUptimeMs = uptimeMs
            }
        }
    }

    fun markExitAnimationReady(link: String?, uptimeMs: Long) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.exitAnimationReadyUptimeMs == null) {
                counter.exitAnimationReadyUptimeMs = uptimeMs
            }
        }
    }

    fun markFirstBodyReady(link: String?, uptimeMs: Long) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.firstBodyReadyUptimeMs == null) {
                counter.firstBodyReadyUptimeMs = uptimeMs
            }
        }
    }

    fun markFirstMediaReady(link: String?, uptimeMs: Long, mediaType: String) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val normalizedType = mediaType.trim().takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.firstMediaReadyUptimeMs == null) {
                counter.firstMediaReadyUptimeMs = uptimeMs
                counter.firstMediaType = normalizedType
            }
        }
    }

    fun markFirstFrameSource(link: String?, source: String) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val normalized = source.trim().takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            if (counter.firstFrameSource == null) {
                counter.firstFrameSource = normalized
            }
        }
    }

    fun markImageDialogShown(link: String?) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            counter.imageDialogShowCount += 1
        }
    }

    fun markVideoDialogShown(link: String?) {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return
        val counter = counterFor(articleLink)
        synchronized(counter) {
            counter.videoDialogShowCount += 1
        }
    }

    fun snapshot(link: String?): ArticleWindowDebugSnapshot {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return ArticleWindowDebugSnapshot(
            tooltipOverlayShowCount = 0,
            dialogShowCount = 0,
            imageDialogShowCount = 0,
            videoDialogShowCount = 0,
        )
        val counter = counters[articleLink] ?: return ArticleWindowDebugSnapshot(
            tooltipOverlayShowCount = 0,
            dialogShowCount = 0,
            imageDialogShowCount = 0,
            videoDialogShowCount = 0,
        )
        synchronized(counter) {
            val dialogCount = counter.imageDialogShowCount + counter.videoDialogShowCount
            val open = counter.openUptimeMs
            val animationReady = counter.animationReadyUptimeMs
            val closeStarted = counter.closeStartedUptimeMs
            val exitAnimationReady = counter.exitAnimationReadyUptimeMs
            val firstBodyReady = counter.firstBodyReadyUptimeMs
            val firstMediaReady = counter.firstMediaReadyUptimeMs
            fun durationSinceOpen(ts: Long?): Long? {
                if (open == null || ts == null) return null
                return (ts - open).coerceAtLeast(0L)
            }
            fun durationSinceCloseStart(ts: Long?): Long? {
                if (closeStarted == null || ts == null) return null
                return (ts - closeStarted).coerceAtLeast(0L)
            }
            return ArticleWindowDebugSnapshot(
                tooltipOverlayShowCount = counter.tooltipOverlayShowCount,
                dialogShowCount = dialogCount,
                imageDialogShowCount = counter.imageDialogShowCount,
                videoDialogShowCount = counter.videoDialogShowCount,
                enterAnimationMs = durationSinceOpen(animationReady),
                exitAnimationMs = durationSinceCloseStart(exitAnimationReady),
                firstBodyReadyMs = durationSinceOpen(firstBodyReady),
                firstMediaReadyMs = durationSinceOpen(firstMediaReady),
                firstFrameSource = counter.firstFrameSource,
                firstMediaType = counter.firstMediaType,
            )
        }
    }

    fun consumeSnapshot(link: String?): ArticleWindowDebugSnapshot {
        val articleLink = link?.takeIf { it.isNotBlank() } ?: return snapshot(null)
        val snapshot = snapshot(articleLink)
        counters.remove(articleLink)
        return snapshot
    }
}

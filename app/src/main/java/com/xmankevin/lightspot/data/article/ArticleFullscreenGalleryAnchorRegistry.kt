package com.xmankevin.lightspot.data.article

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 正文内可全屏媒体的锚点键（统一框架，各 ArticleScreen 宿主共用）。 */
object ArticleFullscreenGalleryAnchorKeys {
    fun remoteImage(url: String): String = "img:${url.trim()}"

    fun inlineSvg(link: String, blockIndex: Int): String = "svg:${link.trim()}#$blockIndex"
}

data class ArticleFullscreenGalleryAnchorState(
    val boundsInWindow: RectPx,
    val aspectRatio: Float,
)

/**
 * 正文图片/SVG 在窗口中的最新布局锚点。
 * 全屏 hero 退场时读取实时 bounds，避免点击快照过期导致宽度错位。
 */
object ArticleFullscreenGalleryAnchorRegistry {
    private val anchors = ConcurrentHashMap<String, ArticleFullscreenGalleryAnchorState>()
    /** 资讯正文可见区顶边（窗口坐标，顶栏底）；用于 hero 与部分露出图对齐。 */
    private val contentViewportTopInWindowPx = AtomicInteger(0)

    fun updateContentViewportTopInWindow(px: Int) {
        contentViewportTopInWindowPx.set(px.coerceAtLeast(0))
    }

    /**
     * Hero 起止帧使用**完整卡片布局边界**（含圆角裁剪框、不含 shadow 外扩）。
     * 顶栏遮挡时不得按可见高度收窄，否则 FIT_CENTER 会误缩宽度。
     */
    fun resolveHeroLayoutBounds(boundsInWindow: RectPx): RectPx = boundsInWindow

    fun contentViewportTopInWindowPx(): Int = contentViewportTopInWindowPx.get()

    fun update(
        key: String,
        boundsInWindow: RectPx,
        aspectRatio: Float,
    ) {
        if (boundsInWindow.width <= 0 || boundsInWindow.height <= 0) return
        val aspect = aspectRatio.takeIf { it.isFinite() && it > 0f }
            ?: boundsInWindow.width.toFloat() / boundsInWindow.height.coerceAtLeast(1)
        anchors[key] = ArticleFullscreenGalleryAnchorState(boundsInWindow, aspect)
    }

    fun peek(key: String): ArticleFullscreenGalleryAnchorState? = anchors[key]

    fun remove(key: String) {
        anchors.remove(key)
    }

    fun clear() {
        anchors.clear()
    }
}

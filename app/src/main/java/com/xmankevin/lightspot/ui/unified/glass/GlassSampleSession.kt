package com.xmankevin.lightspot.ui.unified.glass
import com.kyant.backdrop.backdrops.LayerBackdrop

/**
 * L1 GlassSampleSession — 采样角色枚举。
 *
 * - [Page]：AdaptiveScaffold 内容区源（底栏/页 chrome 采此）
 * - [TopBarList]：TopBarFrostedBackdropHost 列表区源（顶栏条采此）
 * - [MenuSample]：当前全页源（Scaffold / 前台 Host；含顶栏与筛选；Menu overlay 采此）
 * - [Card]：UnifiedCard / GradientCard 内源（卡内 chrome 采此）
 * - [OverlayExport]：Dialog/Panel 背板源（浮层内 chrome glass-on-glass 采此）
 * - [Gallery]：Article 全屏画廊独立源（画廊内 chrome 采此，覆盖 TopBar）
 */
enum class GlassSampleRole {
    Page,
    TopBarList,
    MenuSample,
    Card,
    OverlayExport,
    Gallery,
}

/**
 * 采样标记（对应现有 CompositionLocal 树位置语义）。
 *
 * - [insidePageSource]：当前在页 layerBackdrop 子树内 → 禁同源 Page
 * - [insideTopBarSource]：当前在顶栏列表源子树内 → 禁同源 TopBarList
 * - [overlayChromeHost]：当前在 Dialog/Panel overlay 内 → 禁回落页内源（跨 VRI 死锁）
 */
data class GlassSampleMarks(
    val insidePageSource: Boolean = false,
    val insideTopBarSource: Boolean = false,
    val overlayChromeHost: Boolean = false,
)

/**
 * 液态玻璃采样句柄（仅 Kyant Backdrop；Haze 方案 B 已移除）。
 */
data class GlassSampleHandles(
    val backdrop: LayerBackdrop?,
)

/**
 * L1 GlassSampleSession — 采样会话纯函数入口。
 */
object GlassSampleSession {

    /**
     * 解析当前消费者角色应采的 [LayerBackdrop]。
     */
    fun resolveHandles(
        role: GlassSampleRole,
        marks: GlassSampleMarks,
        pageBackdrop: LayerBackdrop?,
        topBarBackdrop: LayerBackdrop?,
        overlayBackdrop: LayerBackdrop?,
        galleryBackdrop: LayerBackdrop? = null,
    ): GlassSampleHandles = GlassSampleHandles(
        backdrop = resolveBackdrop(
            role = role,
            marks = marks,
            pageBackdrop = pageBackdrop,
            topBarBackdrop = topBarBackdrop,
            overlayBackdrop = overlayBackdrop,
            galleryBackdrop = galleryBackdrop,
        ),
    )

    private fun resolveBackdrop(
        role: GlassSampleRole,
        marks: GlassSampleMarks,
        pageBackdrop: LayerBackdrop?,
        topBarBackdrop: LayerBackdrop?,
        overlayBackdrop: LayerBackdrop?,
        galleryBackdrop: LayerBackdrop?,
    ): LayerBackdrop? = when (role) {
        GlassSampleRole.Gallery -> galleryBackdrop ?: topBarBackdrop ?: pageBackdrop
        GlassSampleRole.TopBarList -> topBarBackdrop
        GlassSampleRole.MenuSample -> pageBackdrop
        GlassSampleRole.OverlayExport -> overlayBackdrop
        GlassSampleRole.Card -> pageBackdrop
        GlassSampleRole.Page -> if (marks.insidePageSource) null else pageBackdrop
    }
}

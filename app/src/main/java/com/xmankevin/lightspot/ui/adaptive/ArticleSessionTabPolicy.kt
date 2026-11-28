package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab

/**
 * 竖屏切 TAB 时是否立刻收掉文章会话（禁止退场动画跨 TAB 继放）。
 * 横屏父子级保留子级，本策略恒为 false。
 */
fun shouldSnapFinalizeArticleOnPortraitTabLeave(
    useNavigationRail: Boolean,
    previousTab: Int,
    targetTab: Int,
    presentationTab: Int?,
    hasArticleSession: Boolean,
): Boolean {
    if (useNavigationRail) return false
    if (!hasArticleSession) return false
    if (previousTab == targetTab) return false
    val owner = presentationTab ?: ArticlePresentationTab.HOME
    return owner == previousTab
}

/**
 * 竖屏 [com.xmankevin.lightspot.ArticleDetailOverlay] 仅在归属 TAB 上组合。
 * 切走先透明一帧再卸树（见 [shouldRetainPortraitArticleOverlayHost]），
 * 避免 Activity 级退场叠在设置/播客 TAB 上闪文章。
 *
 * 必须在无文章时仍组合：宿主常驻，[AnimatedVisibility] 才能走 false→true 进场。
 * 按「有会话才进树」会在打开当帧带着 visible=true 挂上，进场被吞掉。
 * 设置/播客 TAB 默认 [articlePresentationTab] 仍是首页，无会话时也要预挂宿主，
 * 否则从推理任务列表首开资讯会当帧 visible=true 进树，进场被吞。
 */
fun shouldComposePortraitArticleDetailOverlay(
    useNavigationRail: Boolean,
    selectedTab: Int,
    articlePresentationTab: Int,
    hasArticleSession: Boolean = true,
): Boolean {
    if (useNavigationRail) return false
    if (selectedTab == articlePresentationTab) return true
    return !hasArticleSession &&
        (selectedTab == ArticlePresentationTab.SETTINGS ||
            selectedTab == ArticlePresentationTab.PODCAST)
}

/** 切走归属 TAB 后仍留一帧宿主，先把 overlay 收成透明再卸树，避免 GPU 层残留闪文章。 */
fun shouldRetainPortraitArticleOverlayHost(
    composeOnOwningTab: Boolean,
    snapHideArmed: Boolean,
): Boolean = composeOnOwningTab || snapHideArmed

fun shouldSnapHidePortraitArticleOverlay(
    composeOnOwningTab: Boolean,
    snapHideArmed: Boolean,
): Boolean = snapHideArmed && !composeOnOwningTab

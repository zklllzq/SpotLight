package com.xmankevin.lightspot.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.xmankevin.lightspot.core.motion.ArticleTransitionTiming
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.ui.unified.fluxDetailEnter
import com.xmankevin.lightspot.ui.unified.fluxDetailExit

/**
 * 资讯文章覆盖层转场（仅 MainActivity 文章分支使用）。
 * - 进入/退出：从点中的那一行长出来、收回去（缩放，不淡入淡出，避免整页 alpha 离屏合成）。
 *   打开 [DETAIL_TRANSITION_DURATION_MS]，收回 [ArticleTransitionTiming.DETAIL_CLOSE_DURATION_MS]。
 * - 重正文（[ArticleBlockList]）仍在转场结束后再挂载（MainActivity `articleHeavyContentReady`）；
 *   若恰在 [DETAIL_TRANSITION_DURATION_MS] 到点同一帧挂载 LazyColumn，易与 slide+fade **末尾帧** GPU 合成叠载导致「末尾一顿」，故另加 [DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS] 与多帧对齐。
 * - **大数据量**：底层 Home 在文章盖住窗口期间应 **只 blit 已有 GraphicsLayer 快照、勿每帧 record 整树**（见 MainActivity），否则列表/导入数据变多后相当于每帧双倍全屏离屏渲染，Android 14–16 上易拖垮 slide+fade 与 BLAST 多 Surface 合成。
 * - **正文挂载**：详情页在 `enableHeavyArticleContent` 为 false 时应对所有 `blocks_*` 正文使用 `overlay_enter_hold` 占位（见 [com.xmankevin.lightspot.ui.screens.ArticleScreen]），不再按块数阈值放行轻量正文提前挂载，以免少块重媒体仍与转场叠帧。
 * - **系统能力**：应用已配合 [com.xmankevin.lightspot.util.perf.NavigationPerfBooster]（Android 12+ PerformanceHintSession、Android 15+ `setPreferPowerEfficiency`、OEM 滑动场景 hint）拉长关键转场窗口内 CPU/GPU 调度优先级。
 */
object NavTransitions {

    /** 与 detailEnter/detailPopExit 动画时长一致；主线程错峰挂载重内容时引用此值。 */
    /** 略长于设置子页 300ms，避免 Main 队列 + 首帧合成叠载时横向位移体感「一闪而过」。 */
    const val DETAIL_TRANSITION_DURATION_MS = ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS

    /** 大屏横竖屏、折叠开合的过渡时长。 */
    const val ORIENTATION_TRANSITION_DURATION_MS = FluxFrameMotionPolicy.ORIENTATION_MS

    /**
     * 横向进场动画时长耗尽后，再延后若干毫秒才允许挂载正文 LazyColumn（MainActivity `articleHeavyContentReady`）。
     * 避免与 fade/slide **最后一帧**同帧触发大块 measure/layout，减轻「动画末尾卡顿」体感。
     */
    const val DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS = ArticleTransitionTiming.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS

    /** 页面收回播完后先卸 VM 大块（preloadedBlocks 等），隔这么久再清会话，两步不挤在同一帧。 */
    const val DETAIL_CLOSE_UNLOAD_LEAD_MS = ArticleTransitionTiming.DETAIL_CLOSE_UNLOAD_LEAD_MS

    /** 关闭卡住时宿主强制收尾的时刻，排在等待收回的上限之后。 */
    const val DETAIL_CLOSE_FALLBACK_MS = ArticleTransitionTiming.DETAIL_CLOSE_FALLBACK_MS

    /**
     * 磁盘快照/块缓存已就绪时的重正文挂载延迟：约为转场 55% + 8ms，
     * 在 slide 后段挂载 LazyColumn，缩短空窗同时避开开场叠帧峰值。
     */
    const val DETAIL_FAST_HEAVY_CONTENT_DELAY_MS = ArticleTransitionTiming.DETAIL_FAST_HEAVY_CONTENT_DELAY_MS

    /**
     * 文章进场后仅在此窗口内对底层 Home 做「快照 blit」冻结（见 MainActivity）。
     * 与 MainActivity 中「重正文就绪」标志解耦，避免整段 300ms+ 持续 writePixels 加重掉帧。
     */
    /** 0：与设置子页一致（无底层快照冻结窗），减轻进场阶段 writePixels 与 slide+fade 叠帧导致的顿挫。 */
    const val HOME_SNAPSHOT_FREEZE_ENTER_MS = 0

    /**
     * 文章关闭后仅在此窗口内对底层 Home 做快照 blit（见 MainActivity）。
     * 需覆盖整段横向退出动画（[DETAIL_TRANSITION_DURATION_MS]）；若仅用 ~100ms 短窗，
     * 剩余时段底层会恢复「整树 record」，与上层 Article 退出 slide 叠在同一帧预算内，易顿挫。
     */
    const val HOME_SNAPSHOT_FREEZE_EXIT_MS = ArticleTransitionTiming.HOME_SNAPSHOT_FREEZE_EXIT_MS

    /**
     * 与 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator] 打开逻辑一致：
     * 正文块数 ≥ 此值（或全文且块数较多）时，合并 `preloadedBlocks` 等状态前在协程侧额外 `delay`，与进场动画错峰。
     * 详情页 LazyColumn 是否在转场内挂载由 ArticleScreen 的 `overlay_enter_hold` + MainActivity 的 `enableHeavyArticleContent` 统一控制，不再依赖本阈值放行少块正文。
     */
    const val HEAVY_ARTICLE_BLOCK_ENTER_THRESHOLD = ArticleTransitionTiming.HEAVY_ARTICLE_BLOCK_ENTER_THRESHOLD

    private fun openScale() = fluxDetailEnter()
    private fun closeScale() = fluxDetailExit()

    /** 从记下的那一行长成这一页。不带透明度。 */
    fun detailEnter(): EnterTransition = openScale()

    /** 收回那一行。弹簧略过一点再落稳。不带透明度。 */
    fun detailPopExit(): ExitTransition = closeScale()

    /** 兼容旧名：与 [detailEnter] 相同（文章页已与设置子页对齐）。 */
    fun articleOverlayEnter(): EnterTransition = detailEnter()

    /** 兼容旧名：与 [detailPopExit] 相同。 */
    fun articleOverlayExit(): ExitTransition = detailPopExit()
}

package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.core.motion.ArticleTransitionTiming


/**
 * 统一资讯详情重正文挂载时序：转场 idle + 尾部错峰；快照/磁盘预热可走快路径。
 */
object TransitionGate {

    /** 标准路径：转场完全结束 + 尾部错峰（无 Transition 监听时的回退 delay）。 */
    val heavyContentDelayMs: Long
        get() = ArticleTransitionTiming.DETAIL_TRANSITION_DURATION_MS.toLong() +
            ArticleTransitionTiming.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS.toLong()

    /**
     * 快路径回退 delay：磁盘快照/块缓存已在 openArticle earlyIO 就绪。
     */
    val fastHeavyContentDelayMs: Long
        get() = ArticleTransitionTiming.DETAIL_FAST_HEAVY_CONTENT_DELAY_MS.toLong()

    /** Transition idle 后的标准尾部错峰。 */
    val standardTailStaggerMs: Long
        get() = ArticleTransitionTiming.DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS.toLong()

    /** Transition idle 后的快路径尾部错峰。 */
    const val fastTailStaggerMs: Long = 8L

    /** 转场 idle 后的尾部错峰；快路径仅缩短 tail，不缩短 idle 等待本身。 */
    fun tailStaggerMsAfterIdle(fastPath: Boolean): Long =
        if (fastPath) fastTailStaggerMs else standardTailStaggerMs

    /** blocks 提交后、LazyColumn 挂载前额外等待的帧数，与首 measure 错开。 */
    const val heavyUiMountDeferFrames: Int = 2

    /** LazyColumn 挂载后、首图/首媒体解码前的延迟（与转场结束错峰）。 */
    const val firstMediaDecodeDeferMs: Long = 75L

    /** 重正文 / blocks merge 提交前的统一 idle 门控总 delay（自 open 起算）。 */
    fun enterIdleCommitDelayMs(fastPath: Boolean): Long =
        heavyContentDelayMs + tailStaggerMsAfterIdle(fastPath)

    enum class Phase {
        Hold,
        Ready,
        Closing,
        Gone,
    }
}

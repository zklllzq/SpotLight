package com.xmankevin.lightspot.core.motion

/**
 * 资讯详情转场时序常量（纯数值，无 Compose）。ui 层 `NavTransitions` 的同名常量只是本处别名；
 * 数值改动须在此处一次改，禁止在 ui 与 data 各写一份。
 */
object ArticleTransitionTiming {
    const val DETAIL_OPEN_DURATION_MS = 500
    const val DETAIL_CLOSE_DURATION_MS = 460
    /** 进场时长。重内容错峰仍跟这一段。 */
    const val DETAIL_TRANSITION_DURATION_MS = DETAIL_OPEN_DURATION_MS
    /** 横向进场动画时长耗尽后，再延后若干毫秒才允许挂载正文 LazyColumn。 */
    const val DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS = 24
    /** 页面收回播完后先卸 VM 大块（preloadedBlocks 等），隔这么久再清会话，两步不挤在同一帧。 */
    const val DETAIL_CLOSE_UNLOAD_LEAD_MS = DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS + 24
    /** 等页面报告收回播完的上限，覆盖系统动画倍速 10 倍（460ms × 10）。宿主没报告时到点照常收尾。 */
    const val DETAIL_CLOSE_ANIMATION_WAIT_MAX_MS = 6000
    /** 关闭卡住时宿主强制收尾的时刻：排在等待上限和两步卸载之后，不抢在正常收尾前面。 */
    const val DETAIL_CLOSE_FALLBACK_MS =
        DETAIL_CLOSE_ANIMATION_WAIT_MAX_MS + DETAIL_CLOSE_UNLOAD_LEAD_MS + DETAIL_HEAVY_CONTENT_TAIL_STAGGER_MS + 120
    /** 磁盘快照/块缓存已就绪时的重正文挂载延迟：约为转场 55% + 8ms。 */
    const val DETAIL_FAST_HEAVY_CONTENT_DELAY_MS = (DETAIL_TRANSITION_DURATION_MS * 0.55f).toInt() + 8
    /** 文章关闭后底层 Home 快照 blit 窗：盖住收回弹簧，不让底层整树提前恢复。 */
    const val HOME_SNAPSHOT_FREEZE_EXIT_MS = 560
    /** 正文块数 ≥ 此值时，合并 preloadedBlocks 前在协程侧额外 delay，与进场动画错峰。 */
    const val HEAVY_ARTICLE_BLOCK_ENTER_THRESHOLD = 18
}

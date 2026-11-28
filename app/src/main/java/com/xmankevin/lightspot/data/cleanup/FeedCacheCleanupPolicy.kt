package com.xmankevin.lightspot.data.cleanup

/** 清理资讯缓存：文案、范围、阶段。逻辑与弹窗调用分离。 */
object FeedCacheCleanupPolicy {
    const val COUNTDOWN_MS = 3000L

    const val CONFIRM_COPY =
        "将清空本机资讯和阅读记录（收藏、已读、分流、习惯），不可恢复。订阅源会保留。"

    const val RESTART_TITLE = "清理资讯缓存"
    const val WORKING_TEXT = "正在清理本机资讯和阅读记录⋯"
    const val ITEM_TITLE = "清理资讯缓存"
    const val ITEM_DESCRIPTION =
        "清空本机资讯和阅读记录（含收藏、已读、分流稍后读、我的习惯）。订阅源不会删，不可恢复。"

    val clearTargets: Set<String> = setOf(
        "feed_list",
        "article_body",
        "favorites",
        "read_links",
        "read_later",
        "inbox_triage",
        "ai_profile",
        "not_interested",
        "insight",
        "vector_store",
        "coil",
        "image_cache_repository",
        "warmup_snapshot",
        "home_feed_filters",
    )

    val retainTargets: Set<String> = setOf("rss_sources")

    fun confirmCopyIsDestructive(): Boolean =
        CONFIRM_COPY.contains("不可恢复") &&
            CONFIRM_COPY.contains("收藏") &&
            CONFIRM_COPY.contains("已读")

    fun includesImageCacheRepository(): Boolean = "image_cache_repository" in clearTargets

    fun retainsRssSources(): Boolean = "rss_sources" in retainTargets && "rss_sources" !in clearTargets

    fun resetsHomeFeedFiltersOnSuccess(): Boolean = "home_feed_filters" in clearTargets

    fun countdownSeconds(): Int = (COUNTDOWN_MS / 1000L).toInt()
}

enum class FeedCacheCleanupPhase {
    Hidden,
    Confirm,
    Working,
    Countdown,
}

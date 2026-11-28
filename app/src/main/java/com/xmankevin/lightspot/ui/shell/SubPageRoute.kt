package com.xmankevin.lightspot.ui.shell

/**
 * 设置 L2 / 壳层子页。id 与现网 [openSubPage] 字符串、命令目录 settingsL2Keys 一致。
 */
sealed class SubPageRoute(val id: String) {
    data object CloudLlm : SubPageRoute("cloud_llm")
    data object Deepseek : SubPageRoute("deepseek")
    data object AiCapabilitySettings : SubPageRoute("ai_capability_settings")
    data object PodcastPersonalization : SubPageRoute("podcast_personalization")
    data object InferenceTasks : SubPageRoute("inference_tasks")
    data object AiSearchResult : SubPageRoute("ai_search_result")
    data object MyAiProfile : SubPageRoute("my_ai_profile")
    data object Rss : SubPageRoute("rss")
    data object TopicClassification : SubPageRoute("topic_classification")
    data object MoreSettings : SubPageRoute("more_settings")
    data object DebugSettings : SubPageRoute("debug_settings")
    data object ReadLater : SubPageRoute("read_later")
    data object Watchlist : SubPageRoute("watchlist")
    data object QuestionBox : SubPageRoute("question_box")
    data object BriefBuilder : SubPageRoute("brief_builder")
    data object ReadingInsights : SubPageRoute("reading_insights")
    data object ConfigImportExport : SubPageRoute("config_import_export")
    data object DataCleanup : SubPageRoute("data_cleanup")
    data object PermissionCheck : SubPageRoute("permission_check")
    data object NotInterested : SubPageRoute("not_interested")
    /** 关文章后回到播客 Tab 的壳层标记，不是设置 L2。 */
    data object PodcastTab : SubPageRoute("podcast")
    data class Unknown(val raw: String) : SubPageRoute(raw)

    companion object {
        val known: List<SubPageRoute> = listOf(
            CloudLlm,
            Deepseek,
            AiCapabilitySettings,
            PodcastPersonalization,
            InferenceTasks,
            AiSearchResult,
            MyAiProfile,
            Rss,
            TopicClassification,
            MoreSettings,
            DebugSettings,
            ReadLater,
            Watchlist,
            QuestionBox,
            BriefBuilder,
            ReadingInsights,
            ConfigImportExport,
            DataCleanup,
            PermissionCheck,
            NotInterested,
            PodcastTab,
        )

        fun fromId(id: String?): SubPageRoute? {
            if (id.isNullOrBlank()) return null
            return known.firstOrNull { it.id == id } ?: Unknown(id)
        }
    }
}

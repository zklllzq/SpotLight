package com.xmankevin.lightspot.ui.shell

import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute

/** 壳层滚动键：与 [com.xmankevin.lightspot.ui.adaptive.AdaptivePaneScrollStates] 对齐，禁止再发明一份。 */
object AppShellScrollKeys {
    const val HOME_ARTICLE = "home:article_pane"
    const val PODCAST_TAB = "tab:podcast_list"
    const val AI_SEARCH = "settings:ai_search_result"
    const val HDR_VERIFICATION = "debug:hdr_verification"
    const val LIVE_VERIFICATION = "debug:live_verification"
    const val SETTINGS_CHILD_NS = "settings_child"
    const val PODCAST_CHILD_NS = "podcast"

    fun inferenceDetail(namespace: String, taskId: String): String = "$namespace:inference:$taskId"

    fun profileReadingMore(namespace: String): String = "$namespace:profile_reading_more"

    fun forSubPage(route: SubPageRoute): List<String> = when (route) {
        SubPageRoute.CloudLlm -> listOf("settings:cloud_llm")
        SubPageRoute.Deepseek -> listOf("settings:deepseek")
        SubPageRoute.AiCapabilitySettings -> listOf("settings:ai_capability")
        SubPageRoute.ConfigImportExport -> listOf("settings:config_import_export")
        SubPageRoute.PodcastPersonalization -> listOf("settings:podcast_personalization")
        SubPageRoute.DataCleanup -> listOf("settings:data_cleanup")
        SubPageRoute.PermissionCheck -> listOf("settings:permission_check")
        SubPageRoute.Rss -> listOf("settings:rss")
        SubPageRoute.MoreSettings -> listOf("settings:more_settings")
        SubPageRoute.DebugSettings -> listOf("settings:debug_settings")
        SubPageRoute.ReadLater -> listOf("settings:read_later", "settings:read_later_category_row")
        SubPageRoute.Watchlist -> listOf("settings:watchlist")
        SubPageRoute.QuestionBox -> listOf("settings:question_box")
        SubPageRoute.NotInterested -> listOf("settings:not_interested")
        SubPageRoute.BriefBuilder -> listOf("settings:brief_builder")
        SubPageRoute.MyAiProfile -> listOf("settings:my_ai_profile")
        SubPageRoute.TopicClassification -> listOf(
            "settings:topic_classification",
            "settings:topic_classification_topic_row",
        )
        SubPageRoute.InferenceTasks -> listOf("settings:inference_tasks")
        SubPageRoute.AiSearchResult -> listOf(AI_SEARCH)
        SubPageRoute.PodcastTab -> emptyList()
        is SubPageRoute.Unknown -> listOf("settings:${route.id}")
    }

    fun forChildRoute(namespace: String, route: ChildPaneRoute): List<String> = when (route) {
        ChildPaneRoute.None -> emptyList()
        is ChildPaneRoute.ArticleFromSettings -> listOf("$namespace:article_pane")
        is ChildPaneRoute.InferenceTaskDetail -> listOf(inferenceDetail(namespace, route.taskId))
        is ChildPaneRoute.Podcast -> emptyList()
        ChildPaneRoute.HdrVerification -> listOf(HDR_VERIFICATION)
        ChildPaneRoute.LiveVerification -> listOf(LIVE_VERIFICATION)
        ChildPaneRoute.ProfileReadingMore -> listOf(profileReadingMore(namespace))
    }
}

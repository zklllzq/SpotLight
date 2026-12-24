package com.xmankevin.lightspot.cli

/**
 * 列表甩滑族：命令 id → 到达 + [ProvideUnifiedListScroll] 视口名。
 * 一律豁免命中针，适配器里到达后再 [CliListFling.page]。禁止另开 `*.landscape`。
 */
data class CliListScrollRail(
    val id: String,
    val surface: String,
    val arrive: CliArriveKind,
    val settingsPage: String? = null,
    val portrait: String,
    val landscape: String,
    /** 到达设置页之前，先走这条已有命令（搜索结果不在设置列表里）。 */
    val viaCommand: String? = null,
) {
    /** 叠在设置子页上面的 L3：只有自己的视口挂上才算到，没到就整条跑 [viaCommand]。 */
    val settingsL3Command: String? get() = viaCommand.takeIf { arrive == CliArriveKind.SETTINGS }
}

object CliListScrollSurfaces {
    val rails: List<CliListScrollRail> = listOf(
        rail("list.scroll.home", "news", CliArriveKind.TAB_HOME, "竖屏首页列表滑动", "横屏左栏列表滑动"),
        rail("list.scroll.article", "article", CliArriveKind.NONE, "文章页正文滑动", "文章页正文滑动"),
        rail("list.scroll.podcast", "podcast", CliArriveKind.TAB_PODCAST, "竖屏播客列表滑动", "横屏播客栏列表滑动"),
        rail("list.scroll.settings", "settings_main", CliArriveKind.SETTINGS, "竖屏设置列表滑动", "横屏设置侧栏列表滑动"),
        rail("list.scroll.read_later", "read_later", CliArriveKind.SETTINGS, "稍后读列表滑动", "横屏右栏稍后读滑动", settingsPage = "read_later"),
        rail("list.scroll.not_interested", "not_interested", CliArriveKind.SETTINGS, "不感兴趣列表滑动", "横屏右栏不感兴趣滑动", settingsPage = "not_interested"),
        rail("list.scroll.topic_classification", "topic_classification", CliArriveKind.SETTINGS, "关注主题列表滑动", "横屏右栏关注主题滑动", settingsPage = "topic_classification"),
        rail("list.scroll.inference_tasks", "inference_tasks", CliArriveKind.SETTINGS, "推理任务列表滑动", "横屏右栏推理列表滑动", settingsPage = "inference_tasks"),
        rail("list.scroll.question_box", "settings_sub_lazy", CliArriveKind.SETTINGS, "问题盒子列表滑动", "横屏右栏问题盒子滑动", settingsPage = "question_box"),
        rail("list.scroll.watchlist", "settings_sub_lazy", CliArriveKind.SETTINGS, "关注列表滑动", "横屏右栏关注列表滑动", settingsPage = "watchlist"),
        rail("list.scroll.brief_builder", "settings_sub_lazy", CliArriveKind.SETTINGS, "简报列表滑动", "横屏右栏简报滑动", settingsPage = "brief_builder"),
        rail("list.scroll.my_ai_profile", "my_ai_profile", CliArriveKind.SETTINGS, "画像近期阅读滑动", "横屏右栏画像阅读滑动", settingsPage = "my_ai_profile"),
        rail(
            "list.scroll.my_ai_profile_reading",
            "my_ai_profile_reading",
            CliArriveKind.SETTINGS,
            "近期阅读全量滑动",
            "横屏右栏近期阅读全量滑动",
            settingsPage = "my_ai_profile",
            viaCommand = "settings.profile.reading.more",
        ),
        rail("list.scroll.rss", "settings_sub_lazy", CliArriveKind.SETTINGS, "RSS 列表滑动", "横屏右栏 RSS 滑动", settingsPage = "rss"),
        rail(
            "list.scroll.ai_search_result",
            "ai_search_result",
            CliArriveKind.TAB_HOME,
            "搜索结果列表滑动",
            "横屏右栏搜索结果滑动",
            viaCommand = "nav.settings.ai_search_result",
        ),
        rail(
            "list.scroll.topic_heap",
            "topic_heap",
            CliArriveKind.TAB_HOME,
            "专题资讯列表滑动",
            "横屏右栏专题资讯滑动",
            viaCommand = "home.heap.more",
        ),
        rail("list.scroll.more_settings", "settings_sub_lazy", CliArriveKind.SETTINGS, "更多设置滑动", "横屏右栏更多设置滑动", settingsPage = "more_settings"),
        rail("list.scroll.debug_settings", "settings_sub_lazy", CliArriveKind.SETTINGS, "调试页滑动", "横屏右栏调试页滑动", settingsPage = "debug_settings"),
        rail("list.scroll.deepseek", "settings_sub_column", CliArriveKind.SETTINGS, "端侧模型页滑动", "横屏右栏端侧模型滑动", settingsPage = "deepseek"),
        rail("list.scroll.ai_capability_settings", "settings_sub_column", CliArriveKind.SETTINGS, "AI 能力页滑动", "横屏右栏 AI 能力滑动", settingsPage = "ai_capability_settings"),
        rail("list.scroll.cloud_llm", "settings_sub_column", CliArriveKind.SETTINGS, "云端模型页滑动", "横屏右栏云端模型滑动", settingsPage = "cloud_llm"),
        rail("list.scroll.data_cleanup", "settings_sub_column", CliArriveKind.SETTINGS, "清理数据页滑动", "横屏右栏清理数据滑动", settingsPage = "data_cleanup"),
        rail("list.scroll.permission_check", "settings_sub_column", CliArriveKind.SETTINGS, "权限检查页滑动", "横屏右栏权限检查滑动", settingsPage = "permission_check"),
        rail("list.scroll.podcast_personalization", "settings_sub_column", CliArriveKind.SETTINGS, "播客个性化滑动", "横屏右栏播客个性化滑动", settingsPage = "podcast_personalization"),
        rail("list.scroll.config_import_export", "settings_sub_column", CliArriveKind.SETTINGS, "配置导入导出滑动", "横屏右栏配置导入导出滑动", settingsPage = "config_import_export"),
        rail(
            "list.scroll.hdr",
            "hdr",
            CliArriveKind.SETTINGS,
            "HDR 验证页滑动",
            "HDR 验证页滑动",
            settingsPage = "debug_settings",
            viaCommand = "debug.hdr.verification",
        ),
        rail(
            "list.scroll.live",
            "live",
            CliArriveKind.SETTINGS,
            "实况验证页滑动",
            "实况验证页滑动",
            settingsPage = "debug_settings",
            viaCommand = "debug.live.verification",
        ),
    )

    val extraTopRails: List<CliListScrollRail> = emptyList()

    val byId: Map<String, CliListScrollRail> = rails.associateBy { it.id }

    val commandIds: Set<String> = byId.keys

    fun topId(scrollId: String): String = scrollId.replace("list.scroll.", "list.top.")

    val byTopId: Map<String, CliListScrollRail> =
        rails.associateBy { topId(it.id) } + extraTopRails.associateBy { it.id }

    val topCommandIds: Set<String> = byTopId.keys

    fun commands(): List<CliSurfaceCommand> = rails.map { r ->
        CliSurfaceCommand(
            id = r.id,
            portrait = r.portrait,
            landscape = r.landscape,
        )
    }

    fun topCommands(): List<CliSurfaceCommand> = rails.map { r ->
        CliSurfaceCommand(
            id = topId(r.id),
            portrait = r.portrait.replace("滑动", "回顶"),
            landscape = r.landscape.replace("滑动", "回顶"),
        )
    } + extraTopRails.map { r ->
        CliSurfaceCommand(
            id = r.id,
            portrait = r.portrait,
            landscape = r.landscape,
        )
    }

    private fun rail(
        id: String,
        surface: String,
        arrive: CliArriveKind,
        portrait: String,
        landscape: String,
        settingsPage: String? = null,
        viaCommand: String? = null,
    ) = CliListScrollRail(
        id = id,
        surface = surface,
        arrive = arrive,
        settingsPage = settingsPage,
        portrait = portrait,
        landscape = landscape,
        viaCommand = viaCommand,
    )
}

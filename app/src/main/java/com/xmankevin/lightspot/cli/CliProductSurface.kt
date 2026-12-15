package com.xmankevin.lightspot.cli

/**
 * 产品面 ↔ 命令目录对照。漏登记或目录有僵尸都算失败。
 * 目录条目由本表生成，避免两处手写漂移。
 */
data class CliSurfaceCommand(
    val id: String,
    val portrait: String,
    val landscape: String,
    val needsContent: Boolean = false,
    val destructive: Boolean = false,
    val featureGate: String? = null,
    val vmFile: String? = null,
    val vmFunction: String? = null,
    val sourceAnchor: String? = null,
) {
    fun toEntry(): CliCatalogEntry = CliCatalogEntry(
        id = id,
        portraitChain = portrait,
        landscapeChain = landscape,
        needsContent = needsContent,
        destructive = destructive,
        featureGate = featureGate,
        pane = CliPaneModel.inferPane(id).name.lowercase(),
    )
}

object CliProductSurface {
    val settingsL2Keys: Set<String> = setOf(
        "cloud_llm",
        "deepseek",
        "ai_capability_settings",
        "podcast_personalization",
        "inference_tasks",
        "ai_search_result",
        "my_ai_profile",
        "rss",
        "topic_classification",
        "more_settings",
        "debug_settings",
        "read_later",
        "watchlist",
        "question_box",
        "brief_builder",
        "reading_insights",
        "config_import_export",
        "data_cleanup",
        "permission_check",
        "not_interested",
    )

    val tabRoutes: Map<String, String> = mapOf(
        "home" to "nav.tab.home",
        "podcast" to "nav.tab.podcast",
        "settings" to "nav.tab.settings",
    )

    fun tabDisplayName(route: String): String = when (route) {
        "home" -> "聚光"
        "podcast" -> "听见"
        "settings" -> "书房"
        else -> route
    }

    val articleMenuAnchors: Map<String, String> = mapOf(
        "收藏" to "article.menu.favorite",
        "translateArticle" to "article.menu.translate",
        "生成播客" to "article.menu.podcast",
        "加入稍后阅读" to "article.menu.read_later",
        "加入问题盒子" to "article.menu.question_box",
        "不感兴趣" to "article.menu.not_interested",
        "重新加载" to "article.menu.reload",
        "分享" to "article.menu.share",
    )

    val panelTypeCommands: Map<String, String> = mapOf(
        "HiddenTags" to "panel.show.hidden_tags",
        "TagSelection" to "panel.show.tag_selection",
        "InfoSelection" to "panel.show.info_selection",
        "AiInsightScope" to "panel.show.ai_insight_scope",
        "HeapIndex" to "panel.show.heap_index",
    )

    val commands: List<CliSurfaceCommand> = buildList {
        add(cmd("ping", "本机握手", "本机握手"))
        tabRoutes.forEach { (route, id) ->
            add(
                cmd(
                    id,
                    "竖屏底栏完整选中链→${tabDisplayName(route)}",
                    "横屏侧栏→${tabDisplayName(route)}",
                    sourceAnchor = route,
                ),
            )
        }
        settingsL2Keys.forEach { key ->
            val gate = if (key in setOf("watchlist", "question_box", "brief_builder", "reading_insights")) {
                "research_tools"
            } else {
                null
            }
            if (key == "ai_search_result") {
                add(
                    cmd(
                        "nav.settings.ai_search_result",
                        "首页查看更多→搜索结果",
                        "横屏左栏查看更多→右栏搜索结果",
                        featureGate = gate,
                        sourceAnchor = key,
                    ),
                )
                return@forEach
            }
            add(
                cmd(
                    "nav.settings.$key",
                    "设置→$key",
                    "设置侧栏→$key",
                    featureGate = gate,
                    sourceAnchor = key,
                ),
            )
        }
        add(cmd("article.open", "竖屏列表点开文章，缓存直显，网页渲染与 PDF 首屏等待用统一空页，就绪淡入，重进重试失败图", "横屏左栏点卡→右栏缓存直显，网页渲染与 PDF 首屏等待用统一空页，就绪淡入，重进重试失败图", needsContent = true, vmFile = "ArticleSessionViewModel.kt", vmFunction = "openArticle"))
        add(cmd("article.close", "竖屏产品关闭文章", "横屏关右栏文章", vmFile = "ArticleSessionViewModel.kt", vmFunction = "closeArticle"))
        add(cmd("article.open.by_link", "按链接全屏开已缓存文章；保留可读摘要，PDF 首屏绘制后撤加载页", "按链接在右栏开已缓存文章；保留可读摘要，PDF 首屏绘制后撤加载页", needsContent = true, vmFile = "ArticleSessionViewModel.kt", vmFunction = "openArticleByLink"))
        add(cmd("article.menu", "文章菜单打开", "右栏文章菜单打开", needsContent = true))
        add(cmd("article.menu.favorite", "文章菜单收藏，PDF 按文字与 OCR 生成浮卡", "右栏文章菜单收藏，PDF 按文字与 OCR 生成浮卡", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "toggleFavorite", sourceAnchor = "收藏"))
        add(cmd("article.menu.translate", "文章菜单翻译、取消或淡切原译文，PDF 文本与 OCR 段落原位重排", "右栏文章菜单翻译、取消或淡切原译文，PDF 文本与 OCR 段落原位重排", needsContent = true, vmFile = "ArticleSessionViewModel.kt", vmFunction = "translateArticle", sourceAnchor = "translateArticle"))
        add(cmd("article.menu.podcast", "文章菜单生成播客", "右栏文章菜单生成播客", needsContent = true, sourceAnchor = "生成播客"))
        add(cmd("article.menu.read_later", "文章菜单稍后读", "右栏文章菜单稍后读", needsContent = true, sourceAnchor = "加入稍后阅读"))
        add(cmd("article.menu.question_box", "文章菜单问题盒子", "右栏文章菜单问题盒子", needsContent = true, featureGate = "research_tools", sourceAnchor = "加入问题盒子"))
        add(cmd("article.menu.not_interested", "文章菜单不感兴趣", "右栏文章菜单不感兴趣", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "toggleNotInterested", sourceAnchor = "不感兴趣"))
        add(cmd("article.menu.reload", "文章菜单重新加载", "右栏文章菜单重新加载", needsContent = true, vmFile = "ArticleSessionViewModel.kt", vmFunction = "reloadCurrentArticle", sourceAnchor = "重新加载"))
        add(cmd("article.menu.share", "文章菜单分享", "右栏文章菜单分享", needsContent = true, sourceAnchor = "分享"))
        add(cmd("panel.dismiss", "宿主请求关闭面板", "宿主请求关闭面板"))
        add(cmd("dialog.dismiss", "统一弹窗取消/关闭", "统一弹窗取消/关闭"))
        add(cmd("dialog.confirm", "统一弹窗确认", "统一弹窗确认"))
        panelTypeCommands.forEach { (type, id) ->
            add(cmd(id, "打开面板 $type", "打开面板 $type", sourceAnchor = type))
        }
        add(cmd("panel.hidden_tags.unhide", "隐藏标签面板长按恢复", "右栏主题页打开隐藏标签后长按恢复", vmFile = "PanelCoordinatorViewModel.kt", vmFunction = "unhideTag"))
        add(cmd("panel.hidden_tags.close", "隐藏标签面板关闭", "右栏隐藏标签面板关闭"))
        add(cmd("panel.tag.confirm", "标签面板保存", "标签面板保存"))
        add(cmd("panel.tag.cancel", "标签面板取消", "标签面板取消"))
        add(cmd("panel.tag.pick", "标签面板点标签", "标签面板点标签"))
        add(cmd("panel.info.confirm", "资讯面板创建", "资讯面板创建"))
        add(cmd("panel.info.cancel", "资讯面板取消", "资讯面板取消"))
        add(cmd("panel.info.pick", "资讯面板点条目", "资讯面板点条目"))
        add(cmd("panel.insight.close", "速览范围面板关闭", "速览范围面板关闭"))
        add(cmd("panel.insight.open", "速览范围面板开文", "速览范围面板开文"))
        add(cmd("panel.heap.close", "关闭议题目录面板", "关闭议题目录面板"))
        add(cmd("panel.heap.unfollow", "目录取消关注该议题", "目录取消关注该议题", vmFile = "HomeViewModel.kt", vmFunction = "followHeapTopic"))
        add(cmd("panel.heap.merge_here", "目录合并到这里", "目录合并到这里", vmFile = "HomeViewModel.kt", vmFunction = "mergeHeap"))
        add(cmd("panel.heap.move_here", "目录更换到这里", "目录更换到这里", vmFile = "HomeViewModel.kt", vmFunction = "moveArticleToHeap"))
        add(cmd("panel.heap.cancel_merge", "目录取消合并", "目录取消合并", vmFile = "HomeViewModel.kt", vmFunction = "cancelHeapMerge"))
        add(cmd("panel.heap.cancel_ignore", "目录取消忽略骤增", "目录取消忽略骤增", vmFile = "HomeViewModel.kt", vmFunction = "cancelIgnoredSurge"))
        addAll(CliListScrollSurfaces.commands())
        addAll(CliListScrollSurfaces.topCommands())
        add(cmd("app.background", "系统回桌面", "系统回桌面"))
        add(cmd("app.foreground", "系统唤回", "系统唤回"))
        add(cmd("ai.home.insight.batch", "首页批量速览（到首页后入队）", "横屏左栏批量速览入队", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "scheduleAiInsightForFeedItems"))
        add(cmd("ai.settings.forced_tier", "设置页能力行改档位", "设置页能力行改档位", vmFile = "LlmSettingsViewModel.kt", vmFunction = "setForcedLevel"))
        add(cmd("ai.settings.model_choice", "设置页能力行改模型选择", "设置页能力行改模型选择", vmFile = "LlmSettingsViewModel.kt", vmFunction = "setModelChoice"))
        add(cmd("ai.settings.capability", "设置页能力行开关", "设置页能力行开关", vmFile = "LlmSettingsViewModel.kt", vmFunction = "setModelChoice"))
        add(cmd("ai.settings.search_variant", "AI 搜索端侧变体", "AI 搜索端侧变体"))
        add(cmd("debug.log.save", "设置页保存近期日志，同一套规则", "设置页保存近期日志，同一套规则"))
        add(cmd("debug.tts", "朗读（原调试广播）", "朗读（原调试广播）"))
        add(cmd("debug.inference.export", "推理日志打包（原调试广播）", "推理日志打包（原调试广播）"))
        add(cmd("debug.heap", "AI 分流分组调试注入（骤增/反转/辟谣，无来源集中报道）", "AI 分流分组调试注入（骤增/反转/辟谣，无来源集中报道）"))
        add(cmd("debug.upgrade_preview", "调试升级页预览", "调试升级页预览"))
        add(cmd("debug.opencl.chunk_warmup", "OpenCL 分块冷编译", "OpenCL 分块冷编译"))
        add(cmd("data.cleanup.confirm", "清理数据确认", "清理数据确认", destructive = true))
        addAll(homeUserActions())
        addAll(podcastUserActions())
        addAll(CliSettingsUserActions.commands())
        add(cmd("ui.tap", "按屏上节点的含义或文案点一下", "按屏上节点的含义或文案点一下"))
        add(cmd("ui.long_press", "按屏上节点长按", "按屏上节点长按"))
        add(cmd("ui.double_tap", "按屏上节点点两下", "按屏上节点点两下"))
        add(cmd("ui.toggle", "按屏上开关拨一下", "按屏上开关拨一下"))
        add(cmd("ui.type", "点中输入框再写入文字", "点中输入框再写入文字"))
        add(cmd("ui.swipe", "在屏上节点上甩一下", "在屏上节点上甩一下"))
        add(cmd("ui.slide", "在屏上节点上拖一下", "在屏上节点上拖一下"))
        add(cmd("observe.logs", "只读日志栏", "只读日志栏"))
        add(cmd("observe.ui", "只读界面栏", "只读界面栏"))
        add(cmd("observe.persist", "只读落盘栏", "只读落盘栏"))
        add(cmd("observe.runtime", "只读运行时栏", "只读运行时栏"))
        add(cmd("observe.queue", "只读排队栏", "只读排队栏"))
        add(cmd("observe.env", "只读环境栏", "只读环境栏"))
        add(cmd("handbook", "agent 说明书", "agent 说明书"))
        add(cmd("catalog", "导出命令目录", "导出命令目录"))
        add(cmd("how", "单条命令怎么发", "单条命令怎么发"))
        add(cmd("serial", "连发套餐说明", "连发套餐说明"))
    }

    val catalog: List<CliCatalogEntry> = commands.map { it.toEntry() }

    /** 动态列表 / 菜单项：命令名 + 实例后缀，针认此前缀。 */
    val instancePrefixes: Set<String> = setOf(
        "home.heap.rename.suggest.",
        "panel.heap.rename.suggest.",
        "article.card.",
        "home.heap.title.",
        "home.heap.follow.",
        "home.heap.merge.",
        "home.heap.rename.",
        "home.heap.ignore.",
        "home.article.move_out.",
        "panel.heap.filter.",
        "panel.heap.letter.",
        "panel.heap.letter_pick.",
        "home.heap.index.",
        "home.heap.more.",
        "panel.heap.unfollow.",
        "panel.heap.merge_here.",
        "panel.heap.move_here.",
        "panel.heap.cancel_merge.",
        "panel.heap.cancel_ignore.",
        "home.search.history.apply.",
        "home.search.history.remove.",
        "home.anomaly.mark_read.",
        "home.anomaly.evidence.fold.",
        "home.anomaly.evidence.",
        "home.evidence.browse.",
        "home.favorite.add.",
        "home.favorite.remove.",
        "home.filter.date.option.",
        "home.filter.source.option.",
        "home.filter.mode.option.",
        "podcast.filter.",
        "podcast.retry.",
        "podcast.delete.",
        "podcast.favorite.toggle.",
        "settings.llm.validate_slot.",
        "settings.llm.delete_slot.",
        "settings.topic.select.",
        "settings.topic.tags.",
        "settings.topic.hidden.add.",
        "settings.topic.custom.remove.",
        "settings.topic.merge.",
        "settings.topic.rename.",
        "settings.topic.reassign.pick.",
        "settings.topic.watchlist.add.",
        "settings.topic.brief.add.",
        "settings.read_later.favorite.",
        "settings.read_later.not_interested.",
        "settings.read_later.category.",
        "settings.topic.reassign.pick.",
        "settings.inference.open.",
        "settings.inference.edit.select_all",
        "settings.cloud.history.delete.",
        "settings.rss.open.",
        "podcast.add.daily.",
        "podcast.open.article.",
        "podcast.select.",
        "settings.podcast.cloud_inference.option.",
        "home.anomaly.evidence.fold.",
        "home.anomaly.evidence.",
        "home.evidence.browse.",
        "article.gallery.open.", "article.video.play.",
        "settings.question.delete.",
        "settings.not_interested.remove.",
        "settings.inference.filter.date.option.",
        "settings.inference.filter.capability.option.",
        "settings.inference.filter.status.option.",
        "settings.inference.retry_background.",
        "settings.inference.remove_interrupted.",
        "settings.inference.cancel.",
        "settings.rss.remove.",
        "settings.rss.update.",
        "panel.hidden_tags.unhide.",
        "panel.hidden_tags.item.",
        "panel.tag.topic.",
        "panel.tag.item.",
        "panel.info.item.",
        "panel.insight.item.",
        "ai.settings.",
        "debug.heap.",
        "debug.upgrade_preview.",
        "home.not_interested.reason.",
        "settings.cloud.history.apply.",
        "home.summary.date.option.",
        "podcast.player.speed.option.",
    )

    private val debugSettingsRows = setOf("settings.more.pull_preview", "settings.more.auto_preview", "settings.more.resume_rehearsal", "settings.more.article_image_failure", "settings.podcast.cloud_inference")

    fun settingsPageFor(command: String): String? = when {
        command == "nav.settings.back" -> null
        command.startsWith("list.scroll.") -> CliListScrollSurfaces.byId[command]?.settingsPage
        command.startsWith("list.top.") -> CliListScrollSurfaces.byTopId[command]?.settingsPage
        command.startsWith("nav.settings.") -> command.removePrefix("nav.settings.")
        command.substringBefore(".option.") in debugSettingsRows ||
            command.startsWith("debug.log.") ||
            command.startsWith("debug.heap") ||
            command.startsWith("debug.anomaly") ||
            command.startsWith("debug.upgrade") ||
            command.startsWith("debug.opencl") ||
            command.startsWith("debug.hdr") ||
            command.startsWith("debug.live") ||
            command == "debug.inference.export" -> "debug_settings"
        command.startsWith("settings.more.") -> "more_settings"
        command.startsWith("settings.rss.") -> "rss"
        command.startsWith("settings.topic.") ||
            command.startsWith("panel.show.hidden") ||
            command.startsWith("panel.hidden_tags") -> "topic_classification"
        command.startsWith("settings.read_later.") -> "read_later"
        command.startsWith("settings.question.") -> "question_box"
        command.startsWith("settings.profile.") -> "my_ai_profile"
        command.startsWith("settings.not_interested.") -> "not_interested"
        command.startsWith("settings.inference.") ||
            command == "panel.show.ai_insight_scope" ||
            command == "home.inbox.triage" -> "inference_tasks"
        command == "settings.llm.api_key.save" ||
            command == "settings.llm.balance" ||
            command.startsWith("settings.cloud.") -> "cloud_llm"
        command.startsWith("settings.config.") -> "config_import_export"
        command.startsWith("settings.podcast.") -> "podcast_personalization"
        command.startsWith("settings.permission.") -> "permission_check"
        command.startsWith("data.cleanup.") ||
            command == "settings.llm.clear_mmap" -> "data_cleanup"
        command.startsWith("ai.settings.") ||
            command == "settings.llm.cloud_model" -> "ai_capability_settings"
        command.startsWith("settings.llm.") -> "deepseek"
        else -> null
    }

    val tabCommands: Set<String> = tabRoutes.values.toSet()
    val articleCommands: Set<String> = commands.filter { it.id.startsWith("article.") }.map { it.id }.toSet()

    val panelCommands: Set<String> = commands.filter { it.id.startsWith("panel.") }.map { it.id }.toSet()

    fun requiredIds(): Set<String> = commands.map { it.id }.toSet()

    fun missingCatalogIds(): List<String> = (requiredIds() - CliCatalog.byId.keys).sorted()

    fun zombieCatalogIds(): List<String> = (CliCatalog.byId.keys - requiredIds()).sorted()

    fun viewModelAnchors(): List<CliSurfaceCommand> = commands.filter { it.vmFile != null && it.vmFunction != null }

    private fun homeUserActions(): List<CliSurfaceCommand> = listOf(
        cmd("home.refresh", "首页先回顶（回顶钮或慢拖）再下拉刷新，核对刷新已发起", "首页左栏先回顶（回顶钮或慢拖）再下拉刷新，核对刷新已发起", vmFile = "HomeViewModel.kt", vmFunction = "refresh"),
        cmd("home.refresh.cancel", "点状态条取消首页刷新；等分流或分流中时取消这次 AI 分流", "点状态条取消首页刷新；等分流或分流中时取消这次 AI 分流", vmFile = "HomeViewModel.kt", vmFunction = "cancelRefresh"),
        cmd("home.search", "首页搜索", "首页搜索", vmFile = "HomeSearchViewModel.kt", vmFunction = "search"),
        cmd("home.search.tags", "首页搜索选标签", "首页搜索选标签"),
        cmd("home.search.clear", "清空搜索", "清空搜索", vmFile = "HomeSearchViewModel.kt", vmFunction = "clearSearch"),
        cmd("home.search.semantic", "语义搜索", "语义搜索", vmFile = "HomeSearchViewModel.kt", vmFunction = "runSemanticSearch"),
        cmd("home.search.semantic.refresh", "刷新语义搜索", "刷新语义搜索", vmFile = "HomeSearchViewModel.kt", vmFunction = "refreshSemanticSearch"),
        cmd("home.search.history.apply", "点搜索历史", "点搜索历史", vmFile = "HomeSearchViewModel.kt", vmFunction = "applySearchHistoryKeyword"),
        cmd("home.search.history.remove", "删搜索历史", "删搜索历史", vmFile = "HomeSearchViewModel.kt", vmFunction = "removeSearchHistory"),
        cmd("home.search.more_results", "查看更多搜索结果", "横屏左栏查看更多→右栏结果"),
        cmd("home.summary.daily", "生成今日摘要，排队时显示等待前序任务，新正文就绪才显示已完成", "左栏生成今日摘要，排队时显示等待前序任务，新正文就绪才显示已完成", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "generateSummary"),
        cmd("home.summary.weekly", "生成本周摘要，排队时显示等待前序任务，新正文就绪才显示已完成", "左栏生成本周摘要，排队时显示等待前序任务，新正文就绪才显示已完成", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "generateWeeklySummary"),
        cmd("home.summary.favorite", "生成收藏摘要，排队时显示等待前序任务，新正文就绪才显示已完成", "左栏生成收藏摘要，排队时显示等待前序任务，新正文就绪才显示已完成", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "generateFavoriteSummary"),
        cmd("home.summary.daily.cancel", "取消今日摘要", "取消今日摘要", vmFile = "HomeViewModel.kt", vmFunction = "cancelSummaryGeneration"),
        cmd("home.summary.weekly.cancel", "取消本周摘要", "取消本周摘要", vmFile = "HomeViewModel.kt", vmFunction = "cancelWeeklySummaryGeneration"),
        cmd("home.summary.favorite.cancel", "取消收藏摘要", "取消收藏摘要", vmFile = "HomeViewModel.kt", vmFunction = "cancelFavoriteSummaryGeneration"),
        cmd("home.inbox.triage", "推理历史卡重新分流", "横屏右栏推理历史卡重新分流", vmFile = "InferenceTaskListViewModel.kt", vmFunction = "forceInboxTriageFromUser"),
        cmd("home.feed.mode", "切到 AI 分流列表", "横屏左栏切到 AI 分流列表", vmFile = "HomeViewModel.kt", vmFunction = "setHomeFeedListMode"),
        cmd("home.heap.title", "点组标题开议题目录", "横屏左栏点组标题开议题目录"),
        cmd("home.heap.jump", "目录点一项定位到该组", "横屏左栏目录点一项定位到该组"),
        cmd("home.heap.follow", "关注或取消关注该议题", "横屏左栏关注或取消关注该议题", vmFile = "HomeViewModel.kt", vmFunction = "followHeapTopic"),
        cmd("home.heap.merge", "合并该议题到另一组", "横屏左栏合并该议题", vmFile = "HomeViewModel.kt", vmFunction = "mergeHeap"),
        cmd("home.heap.rename", "更名该议题分组", "横屏左栏更名该议题分组", vmFile = "HomeViewModel.kt", vmFunction = "renameHeap"),
        cmd("home.heap.rename.suggest", "点推荐词更名该组", "横屏左栏点推荐词更名该组", vmFile = "HomeViewModel.kt", vmFunction = "renameHeap"),
        cmd("panel.heap.rename", "议题目录标题栏更名", "横屏议题目录标题栏更名", vmFile = "HomeViewModel.kt", vmFunction = "renameHeap"),
        cmd("panel.heap.rename.suggest", "议题目录点推荐词更名", "横屏议题目录点推荐词更名", vmFile = "HomeViewModel.kt", vmFunction = "renameHeap"),
        cmd("home.article.move_out", "右滑更换分组", "横屏左栏右滑更换分组", vmFile = "HomeViewModel.kt", vmFunction = "moveArticleToHeap"),
        cmd("panel.heap.filter", "议题目录筛选分组", "横屏议题目录顶部点分组标签"),
        cmd("panel.heap.letter_index", "其他议题字母组标签", "横屏议题目录点其他议题字母组标签"),
        cmd("panel.heap.letter_pick", "字母宫格定位", "横屏字母宫格点一格，目录滚到该组"),
        cmd("home.heap.ignore", "忽略该骤增话题", "横屏左栏忽略该骤增话题", vmFile = "HomeViewModel.kt", vmFunction = "ignoreSurgeHeap"),
        cmd("home.heap.more", "查看该专题更多资讯", "横屏左栏查看更多→右栏专题列表", vmFile = "AppShellNavigationViewModel.kt", vmFunction = "openHomeNewsL2"),
        cmd("home.news_l2.back", "关闭专题查看更多", "横屏关闭右栏专题查看更多"),
        cmd("home.heap.more.move_out", "查看更多里右滑更换分组", "横屏右栏专题列表右滑更换分组", vmFile = "HomeViewModel.kt", vmFunction = "moveArticleToHeap"),
        cmd("home.anomaly.mark_read", "异常块已读", "横屏左栏异常块已读", vmFile = "HomeViewModel.kt", vmFunction = "markAnomalyRead"),
        cmd("home.anomaly.evidence", "打开异常证据", "横屏左栏打开异常证据"),
        cmd("home.anomaly.evidence.fold", "展开或收起其余证据", "横屏左栏展开或收起其余证据", vmFile = "HomeViewModel.kt", vmFunction = "toggleAnomalyEvidenceFold"),
        cmd("home.evidence.browse", "外网证据卡显示已知发布时间，点按用浏览器打开", "横屏左栏外网证据卡显示已知发布时间，点按用浏览器打开"),
        cmd("home.summary.tags.pick", "摘要选标签后点一项", "摘要选标签后点一项"),
        cmd("home.search.tags.pick", "搜索选标签后点一项", "搜索选标签后点一项"),
        cmd("article.gallery.open", "点开正文图进画廊", "点开正文图进画廊", needsContent = true),
        cmd("article.gallery.close", "关闭画廊", "关闭画廊", needsContent = true),
        cmd("home.favorite.add", "竖屏列表左滑收藏", "横屏左栏左滑收藏", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "addFavorite"),
        cmd("home.favorite.remove", "竖屏列表取消收藏", "横屏左栏取消收藏", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "removeFavorite"),
        cmd("home.not_interested.confirm", "确认不感兴趣", "确认不感兴趣", needsContent = true, vmFile = "HomeViewModel.kt", vmFunction = "confirmNotInterested"),
        cmd("home.not_interested.reason", "不感兴趣原因", "不感兴趣原因", needsContent = true),
        cmd("home.not_interested.note", "不感兴趣说明", "不感兴趣说明", needsContent = true),
        cmd("home.summary.date", "摘要日期", "摘要日期"),
        cmd("home.summary.tags", "摘要选标签", "摘要选标签"),
        cmd("article.gallery.live", "实况播放", "实况播放", needsContent = true),
        cmd("article.gallery.save", "保存画廊图片", "保存画廊图片", needsContent = true),
        cmd("article.video.play", "正文里图片取不到、地址是视频时点播放进全屏视频", "右栏正文里图片取不到、地址是视频时点播放进全屏视频", needsContent = true),
        cmd("article.video.close", "关闭视频", "关闭视频", needsContent = true),
        cmd("article.file.browse", "文件类文章用浏览器打开", "文件类文章用浏览器打开", needsContent = true),
        cmd("article.pdf.scrub", "PDF 按当前版实际页高拖滑块到 --percent 处（含补译和续页）", "右栏 PDF 按当前版实际页高拖滑块到 --percent 处（含补译和续页）", needsContent = true),
        cmd("article.pdf.favorite.toggle", "PDF 顶部 AI 收藏浮卡点箭头开合，星标用主题主色，文字和箭头跟随页码", "右栏 PDF 顶部 AI 收藏浮卡点箭头开合，星标用主题主色，文字和箭头跟随页码", needsContent = true),
        cmd("home.filter.date", "日期筛选", "日期筛选", vmFile = "HomeViewModel.kt", vmFunction = "toggleDateLabels"),
        cmd("home.filter.source", "来源筛选", "来源筛选", vmFile = "HomeViewModel.kt", vmFunction = "toggleSources"),
        cmd("home.filter.mode", "筛选模式", "筛选模式", vmFile = "HomeViewModel.kt", vmFunction = "toggleFilterModes"),
    )

    private fun podcastUserActions(): List<CliSurfaceCommand> = listOf(
        cmd("podcast.filter", "播客筛选", "播客筛选", vmFile = "PodcastViewModel.kt", vmFunction = "setFilter"),
        cmd("podcast.generate", "添加→选资讯→确认生成播客", "播客栏添加→选资讯→确认生成", needsContent = true, vmFile = "PodcastViewModel.kt", vmFunction = "generatePodcast"),
        cmd("podcast.add.article", "文章生成播客", "文章生成播客", needsContent = true, vmFile = "PodcastViewModel.kt", vmFunction = "addArticlePodcast"),
        cmd("podcast.add.daily", "每日播客", "每日播客", vmFile = "PodcastViewModel.kt", vmFunction = "addDailyPodcast"),
        cmd("podcast.add.topic", "主题播客", "主题播客", vmFile = "PodcastViewModel.kt", vmFunction = "addTopicPodcast"),
        cmd("podcast.retry", "重试播客", "重试播客", needsContent = true, vmFile = "PodcastViewModel.kt", vmFunction = "retryPodcast"),
        cmd("podcast.delete", "删除播客", "删除播客", destructive = true, vmFile = "PodcastViewModel.kt", vmFunction = "deletePodcast"),
        cmd("podcast.favorite.toggle", "播客收藏", "播客收藏", needsContent = true, vmFile = "PodcastViewModel.kt", vmFunction = "toggleFavorite"),
        cmd("podcast.transport.prev", "播客上一首", "播客上一首"),
        cmd("podcast.transport.back10", "播客后退 10 秒", "播客后退 10 秒"),
        cmd("podcast.transport.play", "播客播放暂停", "播客播放暂停"),
        cmd("podcast.transport.forward10", "播客前进 10 秒", "播客前进 10 秒"),
        cmd("podcast.transport.next", "播客下一首", "播客下一首"),
        cmd("podcast.transport.expand", "播客全屏", "播客全屏"),
        cmd("podcast.mini.open", "长按底岛迷你播放器打开全页", "长按光轨迷你播放器打开全页"),
        cmd("podcast.mini.toggle", "点底岛迷你播放器播放或暂停", "点光轨迷你播放器播放或暂停"),
        cmd("podcast.mini.stop", "双击底岛迷你播放器停止并倒计时", "双击光轨迷你播放器停止并倒计时"),
        cmd("podcast.seek", "播客进度", "播客进度"),
        cmd("podcast.player.more", "播客全页打开分享", "播客全页打开分享"),
        cmd("podcast.player.collapse", "播客全页收起", "播客全页收起"),
        cmd("podcast.player.favorite", "播客全页收藏", "播客全页收藏"),
        cmd("podcast.player.share_text", "播客全页分享文本", "播客全页分享文本"),
        cmd("podcast.player.share_audio", "播客全页分享音频", "播客全页分享音频"),
        cmd("podcast.open.article", "播客卡阅读文章", "播客卡阅读文章", needsContent = true),
        cmd("podcast.select", "选中播客卡", "选中播客卡", needsContent = true),
        cmd("podcast.player.speed", "播客全页语速", "播客全页语速"),
        cmd("podcast.add.topic.query", "主题播客输入", "主题播客输入"),
        cmd("podcast.add.topic.pick_tags", "主题播客选标签", "主题播客选标签"),
        cmd("home.summary.expand", "摘要卡展开收起", "摘要卡展开收起"),
    )

    private fun cmd(
        id: String,
        portrait: String,
        landscape: String,
        needsContent: Boolean = false,
        destructive: Boolean = false,
        featureGate: String? = null,
        vmFile: String? = null,
        vmFunction: String? = null,
        sourceAnchor: String? = null,
    ) = CliSurfaceCommand(
        id = id,
        portrait = portrait,
        landscape = landscape,
        needsContent = needsContent,
        destructive = destructive,
        featureGate = featureGate,
        vmFile = vmFile,
        vmFunction = vmFunction,
        sourceAnchor = sourceAnchor,
    )
}

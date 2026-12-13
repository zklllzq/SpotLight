package com.xmankevin.lightspot.cli

/**
 * Agent 读目录、发令、连发、采集的同一份说明。
 * 不另开 `journey.*`，不另起编排层：命令仍走 [CliCatalog]，连发是目录上的串行步骤。
 */
data class CliSerialStep(
    val id: String,
    val args: Map<String, String> = emptyMap(),
    val note: String = "",
)

data class CliSerialRecipe(
    val id: String,
    val title: String,
    val why: String,
    val steps: List<CliSerialStep>,
)

object CliAgentGuide {
    const val Invoke = "./scripts/lsctl"
    const val PackageDebug = "com.xmankevin.lightspot.debug"
    const val SessionHtml = "cli-sessions/最新.html"
    const val SessionRoot = "cli-sessions/"

    val handshakeIds: Set<String> = setOf(
        "ping",
        "handbook",
        "catalog",
        "how",
        "serial",
        "observe.logs",
        "observe.ui",
        "observe.persist",
        "observe.runtime",
        "observe.queue",
        "observe.env",
    )

    val outcomes: Map<String, String> = mapOf(
        "SUCCESS" to "手势已走完。再看 observe 与 host；观察没采全不是点失败。",
        "FAILURE" to "没走完或参数不对。读 command.reason，不要重发同一条碰运气。",
        "UNAVAILABLE" to "这台没有这项（功能门/大屏无直板机开关）。不是点失败。",
        "MISSING_CONTENT" to "缺真实列表卡或面板条目。不要为找卡连甩十几页，也不要注入夹具。",
        "INTERRUPTED" to "人手或来电打断。停，等用户。",
        "WARM_TIMEOUT" to "首页未可点或页面逻辑未接上。先 ping，再看应用是否在前台。",
    )

    val observeKeys: Map<String, String> = mapOf(
        "observe.ui.route" to "tab / sub。横屏 hitLayer=rail 时底栏点的是侧栏，子页在右栏。",
        "observe.ui.left" to "左栏/主列表面：news / podcast / settings_main / ai_search_result / topic_heap。",
        "observe.ui.right" to "右栏：article 或设置子页。可和 tab 不一致（残留）。",
        "observe.ui.leftover" to "true=TAB 在首页，右栏还停着设置子页。首页令看左栏，不要当整窗已回首页。",
        "observe.ui.hits" to "当前屏命中 id，最多 80 个。没有某 id 就不要点。",
        "observe.ui.hitLayer" to "rail=横屏侧栏层；竖屏通常是 bar。",
        "observe.queue.timeline" to "run=…;wait=… 加任务行。入队后先看这里，再对 host.inference / host-logcat 的 taskId。",
        "host.inference" to "本条命令抽出的端侧推理行（入队/backend/e2e）。完整 log 仍在 host.logcat。",
        "observe.env.candybarPhone" to "false=平板/折叠大屏，settings.more.candybar 会 UNAVAILABLE。",
        "observe.env.uiInteractive" to "是否可点。",
        "observe.logs" to "设备泵是否在写。完整设备 log 在 host.logcat，不要用 --uid/--pid。",
        "observe.persist" to "这条是否改了落盘。",
        "observe.runtime.glass" to "玻璃采样状态。禁止为做绿关毛玻璃。",
        "host.session" to "本机会话目录。log、回包、截图都在这。",
        "host.html" to "单文件报告：每次都必须分段大白话 + 表头大白话（见 skill「总结 HTML」）。侧栏按换页/打开文章等跳转；每段有意图说明；表头用停在哪一页、毛玻璃还在不在等。手机跑模型只出现在排队含「端侧」的段落。",
    )

    val collectRules: List<String> = listOf(
        "每条 lsctl 已采同窗观察，不必先 observe 再发令。",
        "本机完整 log：会话里的 host-logcat.log（adb logcat -v threadtime -b all）。",
        "禁止 --uid、--pid、首轮 -T、先瘦后补。",
        "设备 debug_session_logs：会话级缓存，只拉最近若干 .log；握手（handbook/catalog/how/serial）不拉。禁止每步全量 cat。",
        "截图在 commandDir/screen-thumb.jpg 或 screen.png。说明书命令不截屏。",
        "连发未 session end 前写同一会话目录，不要另开一份。",
        "serial --run 期间推迟写 HTML，套餐结束再 lsctl session render。单条 lsctl 仍逐步出 HTML。",
        "连发结束看 cli-sessions/最新.html，或 lsctl session render。",
        "总结 HTML 每次都必须（跟 skill）：分段用人话（换页、打开或关掉文章等）且每段有意图说明；禁止到达与面、握手与说明书。表头用停在哪一页、屏幕上能点到什么、毛玻璃还在不在、推理排队、前台还是后台；禁止路由/层/可见命中/玻璃/排队/环境。",
        "只读再看一眼用 observe.*；看排队用 observe.queue；看端侧推理用 host.inference。",
    )

    val lookHere: List<String> = listOf(
        "本机不连设备：lsctl help（去哪查、常见指令、场景、读回包）、lsctl collect（本会话文件路径）。",
        "设备上的说明书（和目录同一份 Kotlin：CliAgentGuide）：lsctl handbook / catalog / how --id <命令> / serial。",
        "一条命令怎么调：lsctl how --id <命令>，看 invoke、portrait/landscape、pane、notes。不要猜参数。",
        "常见指令看 handbook.common 或本机 help.common。不要从零编命令名。",
        "场景不要现编：lsctl serial 看套餐，lsctl serial --id <场景> --run 按套餐逐步真手指。",
        "长任务不要自己拼步骤，不要跳动画/settle/甩滑。中途 FAILURE / INTERRUPTED / MISSING_CONTENT 停。",
    )

    val commonCommands: List<Map<String, String>> = listOf(
        mapOf("id" to "ping", "invoke" to "$Invoke ping", "when" to "先确认通道"),
        mapOf("id" to "observe.ui", "invoke" to "$Invoke observe.ui", "when" to "先读 observe.ui.screen：每个可见组件的文字、位置、状态和含义。state.visible=full 整块露出，partial 被顶栏/底栏压住一截，covered 完全压住。再看 left/right/leftover/hits"),
        mapOf("id" to "observe.queue", "invoke" to "$Invoke observe.queue", "when" to "入队后看 run/wait"),
        mapOf("id" to "nav.tab.home", "invoke" to "$Invoke nav.tab.home", "when" to "到资讯 TAB（已在则不再点）"),
        mapOf("id" to "nav.tab.settings", "invoke" to "$Invoke nav.tab.settings", "when" to "到设置 TAB"),
        mapOf("id" to "nav.tab.podcast", "invoke" to "$Invoke nav.tab.podcast", "when" to "到播客 TAB"),
        mapOf("id" to "nav.settings.back", "invoke" to "$Invoke nav.settings.back", "when" to "同 TAB 子页回设置主列表"),
        mapOf("id" to "nav.settings.data_cleanup", "invoke" to "$Invoke nav.settings.data_cleanup", "when" to "到清理数据（验 leftover 常用）"),
        mapOf("id" to "nav.settings.ai_capability_settings", "invoke" to "$Invoke nav.settings.ai_capability_settings", "when" to "到能力页"),
        mapOf("id" to "nav.settings.inference_tasks", "invoke" to "$Invoke nav.settings.inference_tasks", "when" to "到推理任务列表"),
        mapOf("id" to "article.open", "invoke" to "$Invoke article.open --link <hits 里的链接>", "when" to "钉这一篇；不要 example.com"),
        mapOf("id" to "article.close", "invoke" to "$Invoke article.close", "when" to "关文，走产品关闭链"),
        mapOf("id" to "article.menu", "invoke" to "$Invoke article.menu --link <链接>", "when" to "开文章菜单"),
        mapOf("id" to "home.favorite.add", "invoke" to "$Invoke home.favorite.add --link <链接>", "when" to "列表左滑收藏；再发同卡是取消"),
        mapOf("id" to "home.feed.mode", "invoke" to "$Invoke home.feed.mode --enabled 1", "when" to "能力开启时切到 AI 分流列表；已在则不再拨；能力关闭没有这枚钮"),
        mapOf("id" to "home.inbox.triage", "invoke" to "$Invoke home.inbox.triage", "when" to "能力开启且有历史卡才重新分流；能力关闭没有这枚钮"),
        mapOf("id" to "home.heap.title", "invoke" to "$Invoke home.heap.title --id <堆id>", "when" to "点组标题开目录，不是开文"),
        mapOf("id" to "home.heap.more", "invoke" to "$Invoke home.heap.more --id <堆id>", "when" to "组内查看更多进专题列表 L2"),
        mapOf("id" to "home.anomaly.mark_read", "invoke" to "$Invoke home.anomaly.mark_read --signature <签名>", "when" to "异常块点已读"),
        mapOf("id" to "list.scroll.home", "invoke" to "$Invoke list.scroll.home", "when" to "资讯列表甩一页，不跳动画"),
        mapOf("id" to "list.scroll.article", "invoke" to "$Invoke list.scroll.article", "when" to "已开文才甩正文"),
        mapOf("id" to "list.top.home", "invoke" to "$Invoke list.top.home", "when" to "回顶钮出现后再点；dir=up 不是回顶"),
        mapOf("id" to "dialog.dismiss", "invoke" to "$Invoke dialog.dismiss", "when" to "关当前统一弹窗"),
        mapOf("id" to "dialog.confirm", "invoke" to "$Invoke dialog.confirm", "when" to "点弹窗确认"),
        mapOf("id" to "panel.dismiss", "invoke" to "$Invoke panel.dismiss", "when" to "关当前面板"),
        mapOf("id" to "how", "invoke" to "$Invoke how --id <命令>", "when" to "查这一条怎么调"),
        mapOf("id" to "serial", "invoke" to "$Invoke serial --id <场景> --run", "when" to "按套餐连发，不要现编"),
    )

    val linkTokens: Map<String, String> = mapOf(
        "\$HIT_ARTICLE" to "从 observe.ui.hits 的 article.card. 取真实链接，优先 observe.ui.screen 里 state.visible=full 的卡。收藏套餐会跳过再发会取消的卡。不要写成 example.com。",
        "\$HIT_GALLERY" to "从 hits 的 article.gallery.open. 取图地址。没有就省略 --url，走前缀。",
    )

    val invokeRules: List<String> = listOf(
        "只走仓库 scripts/lsctl，默认包 com.xmankevin.lightspot.debug。正式包没有通道。",
        "目录没有 journey.*。跨页套餐用 serial --id <场景> --run，不要现编步骤，中间不要读屏再想。",
        "横竖同一命令 id。不要另发明令。不确定先 how --id，不要猜。",
        "已经在目标面不要再点当前 TAB/侧栏项。同 TAB 子页回主列表走 nav.settings.back。",
        "横屏看 observe.ui.left / right / leftover。tab=0 且 leftover=true 时右栏不是首页。",
        "指定 --link 只开这一篇。找不到就 MISSING_CONTENT，不要换卡、不要去稍后读/不感兴趣里找。",
        "套餐里的 \$HIT_ARTICLE / \$HIT_GALLERY 由 --run 从 hits 填。不要改成 example.com。",
        "缺卡回缺少真实内容，不要注入数据、不要截断正文、不要 animateScrollBy。",
        "弹窗关取消走 dialog.dismiss，确认走 dialog.confirm。面板走 panel.dismiss。",
        "破坏性命令必须 --confirm。",
        "档位只许 --forced 0/1/2。",
        "--run 逐步真手指：settle、按压、甩滑、玻璃都在。不要为了快关掉毛玻璃或跳步骤。",
        "中途 FAILURE / INTERRUPTED / MISSING_CONTENT / WARM_TIMEOUT 停，不要换卡连甩。",
        "先看 command.outcome，再看 observe，再看 host 文件。",
    )

    val recipes: List<CliSerialRecipe> = listOf(
        recipe(
            "favorite-swipe",
            "列表左滑收藏",
            "换未收藏的文章。--link 须来自 hits 的真实卡，不要 example.com。收藏过的再发一次是取消。",
            step("ai.settings.model_choice", "id" to "favorite", "choice" to "ALWAYS_ON_DEVICE"),
            step("ai.settings.model_choice", "id" to "topic_classify", "choice" to "ALWAYS_ON_DEVICE"),
            step("home.favorite.add", "link" to "\$HIT_ARTICLE"),
            step("observe.queue"),
            step("nav.settings.inference_tasks"),
            step("settings.inference.filter.capability", "capability" to "FAVORITE_SUMMARY"),
        ),
        recipe(
            "article-menu-favorite",
            "文章菜单收藏",
            "会先开一篇再开菜单。--link 须来自 hits。同一篇再发一次会取消。",
            step("article.menu.favorite", "link" to "\$HIT_ARTICLE"),
            step("observe.queue"),
        ),
        recipe(
            "article-menu-translate",
            "文章菜单翻译",
            "先开文再译。看排队。",
            step("article.menu.translate", "link" to "\$HIT_ARTICLE"),
            step("observe.queue"),
        ),
        recipe(
            "podcast-generate",
            "生成播客",
            "打开选择资讯、点一条、创建。只要打开面板自己再点：podcast.add → panel.show.info_selection → panel.info.pick → panel.info.confirm。",
            step("podcast.generate"),
            step("observe.queue"),
        ),
        recipe(
            "capability-favorite-on-device",
            "能力页改收藏走端侧",
            "先到能力页再改档。",
            step("nav.settings.ai_capability_settings"),
            step("ai.settings.model_choice", "id" to "favorite", "choice" to "ALWAYS_ON_DEVICE"),
        ),
        recipe(
            "inference-filter-favorite",
            "推理列表筛收藏摘要",
            "先到推理列表再筛。",
            step("nav.settings.inference_tasks"),
            step("settings.inference.filter.capability", "capability" to "FAVORITE_SUMMARY"),
        ),
        recipe(
            "hidden-tags",
            "隐藏标签关闭或恢复",
            "关注主题页点标签仍用 settings.topic.tags，不要用 panel.tag.*。",
            step("panel.hidden_tags.close"),
            step("panel.hidden_tags.unhide", "tag" to "科技"),
        ),
        recipe(
            "home-insight-batch",
            "首页批量速览",
            "首页没有单独按钮。到首页后走已接线入队钩子，不是点刷新。",
            step("ai.home.insight.batch"),
            step("observe.queue"),
        ),
        recipe(
            "search-results-scroll",
            "搜索结果甩滑",
            "搜索结果不在设置列表。先首页搜索，再点 tip 右侧 home.search.semantic，等 home.search.more_results 再甩。",
            step("nav.tab.home"),
            step("home.search.semantic"),
            step("nav.settings.ai_search_result"),
            step("list.scroll.ai_search_result"),
        ),
        recipe(
            "gallery",
            "正文画廊",
            "关闭走系统返回同一条宿主链，没有单独关闭钮。",
            step("article.gallery.open", "url" to "\$HIT_GALLERY"),
            step("article.gallery.close"),
        ),
        recipe(
            "pane-leftover",
            "验面 leftover",
            "设置子页再回首页 TAB。看 leftover：tab=0 时右栏仍可能是清理数据。不要整窗当首页。",
            step("nav.tab.settings"),
            step("nav.settings.data_cleanup"),
            step("nav.tab.home", note = "tab=0 且 leftover=true 时右栏仍是设置子页，左栏才是资讯"),
            step("observe.ui"),
        ),
        recipe(
            "pane-then-open",
            "验面后再钉开文",
            "先 leftover 再从左栏钉一篇。--link 由 --run 填 \$HIT_ARTICLE。",
            step("nav.tab.settings"),
            step("nav.settings.data_cleanup"),
            step("nav.tab.home"),
            step("article.open", "link" to "\$HIT_ARTICLE"),
            step("article.close"),
        ),
        recipe(
            "article-open-pin",
            "钉链接开文再关",
            "只开 hits 里这一篇。没有卡就缺内容，不要换卡、不要 example.com。",
            step("article.open", "link" to "\$HIT_ARTICLE"),
            step("article.close"),
        ),
        recipe(
            "scroll-home",
            "首页连甩三页",
            "真手指甩滑，不跳动画、不用 animateScrollBy。看掉帧用报告里的滑动意图图。",
            step("nav.tab.home"),
            step("list.scroll.home"),
            step("list.scroll.home"),
            step("list.scroll.home"),
        ),
        recipe(
            "scroll-article",
            "开文后甩正文再关",
            "须先开文。正文甩滑走 list.scroll.article，关文走产品关闭链。",
            step("article.open", "link" to "\$HIT_ARTICLE"),
            step("list.scroll.article"),
            step("list.scroll.article"),
            step("list.scroll.article"),
            step("article.close"),
        ),
        recipe(
            "home-ai-heaps",
            "AI 分流列表开文",
            "先切到 AI 分流。开文只用 hits 里的 article.card，不要点组标题。已在 AI 则不再拨。",
            step("home.feed.mode", "enabled" to "1"),
            step("article.open", "link" to "\$HIT_ARTICLE"),
            step("article.close"),
        ),
    )

    fun isGuideCommand(name: String): Boolean =
        name == "handbook" || name == "catalog" || name == "how" || name == "serial"

    fun payload(name: String, args: Map<String, String>): Map<String, Any?>? = when (name) {
        "handbook" -> handbook()
        "catalog" -> mapOf("commands" to catalogBrief())
        "how" -> how(args["id"].orEmpty().ifBlank { args["cmd"].orEmpty() })
        "serial" -> {
            val id = args["id"].orEmpty()
            if (id.isBlank()) mapOf("recipes" to recipes.map { recipeBrief(it) })
            else recipeDump(id)
        }
        else -> null
    }

    fun handbook(): Map<String, Any?> = mapOf(
        "invoke" to Invoke,
        "package" to PackageDebug,
        "architecture" to listOf(
            "lsctl → CliRuntime.dispatch → CliDispatchRules → CliGestureAdapters → CliUserPath / CliUserGesture",
            "到达 CliStepArrive / CliSettingsArrive → 真手指 CliFinger / CliListFling",
            "面 CliPaneModel：left/right/leftover；命令按前缀继承 pane，目录可扩展",
            "目录 CliProductSurface → CliCatalog；观察 command 与 observe 分栏",
            "本机会话 lsctl-session.py → cli-sessions/；连发是 serial 不是 journey.*",
        ),
        "look" to lookHere,
        "common" to commonCommands,
        "rules" to invokeRules,
        "outcomes" to outcomes,
        "observe" to observeKeys,
        "collect" to collectRules,
        "tokens" to linkTokens,
        "sessionHtml" to SessionHtml,
        "sessionRoot" to SessionRoot,
        "how" to "lsctl how --id <命令>",
        "serial" to "lsctl serial  看套餐；lsctl serial --id <场景> --run 按套餐逐步真手指，不要现编",
        "recipes" to recipes.map { recipeBrief(it) },
        "catalogSize" to CliCatalog.entries.size,
    )

    fun how(id: String): Map<String, Any?> {
        if (id.isBlank()) {
            return mapOf("ok" to false, "reason" to "how 须带 --id 命令名")
        }
        val entry = CliCatalog.get(id)
            ?: return mapOf("ok" to false, "reason" to "未登记命令: $id")
        val args = CliUserPath.sampleArgs(id)
        return mapOf(
            "ok" to true,
            "id" to id,
            "portrait" to entry.portraitChain,
            "landscape" to entry.landscapeChain,
            "pane" to entry.pane,
            "needsContent" to entry.needsContent,
            "destructive" to entry.destructive,
            "featureGate" to entry.featureGate,
            "sampleArgs" to args,
            "invoke" to invokeLine(id, args, confirm = entry.destructive),
            "next" to suggestedNext(id),
            "notes" to notes(id, entry),
        )
    }

    fun catalogBrief(): List<Map<String, Any?>> = CliCatalog.entries.map { e ->
        mapOf(
            "id" to e.id,
            "portrait" to e.portraitChain,
            "landscape" to e.landscapeChain,
            "needsContent" to e.needsContent,
            "destructive" to e.destructive,
            "featureGate" to e.featureGate,
            "pane" to e.pane,
            "handshake" to (e.id in handshakeIds || e.id.startsWith("observe.")),
        )
    }

    fun recipeDump(id: String): Map<String, Any?> {
        val recipe = recipes.firstOrNull { it.id == id }
            ?: return mapOf("ok" to false, "reason" to "没有这套连发: $id")
        return mapOf(
            "ok" to true,
            "id" to recipe.id,
            "title" to recipe.title,
            "why" to recipe.why,
            "run" to "$Invoke serial --id ${recipe.id} --run",
            "tokens" to recipe.steps.flatMap { it.args.values }.filter { it.startsWith("\$") }.distinct(),
            "steps" to recipe.steps.map { s ->
                mapOf(
                    "id" to s.id,
                    "args" to s.args,
                    "note" to s.note,
                    "invoke" to invokeLine(s.id, s.args),
                )
            },
        )
    }

    fun suggestedNext(id: String): List<String> = when {
        id.contains("favorite") ||
            id.contains("translate") ||
            id == "podcast.generate" ||
            id == "ai.home.insight.batch" -> listOf("observe.queue")
        id.startsWith("list.scroll.") || id.startsWith("nav.tab.") -> listOf("observe.ui")
        id == "home.search.semantic" -> listOf("observe.ui", "nav.settings.ai_search_result")
        id == "home.heap.more" -> listOf("list.scroll.topic_heap")
        id == "nav.settings.ai_search_result" -> listOf("list.scroll.ai_search_result")
        id.startsWith("nav.settings.") && id != "nav.settings.back" -> listOf("observe.ui")
        id == "settings.more.candybar" -> listOf("observe.env")
        else -> emptyList()
    }

    fun notes(id: String, entry: CliCatalogEntry = CliCatalog.requireRegistered(id)): List<String> = buildList {
        if (entry.needsContent) add("缺真实内容会 MISSING_CONTENT，不要注入夹具。")
        if (entry.destructive) add("必须 --confirm。")
        if (entry.featureGate == "candybar_phone") {
            add("只在直板机有开关。平板/折叠大屏看 observe.env.candybarPhone=false，发令会 UNAVAILABLE。")
        }
        if (entry.featureGate == "research_tools") add("研究工具关了会 UNAVAILABLE。")
        if (id == "dialog.dismiss") add("只关当前统一弹窗。没有弹窗会 MISSING_CONTENT。")
        if (id == "dialog.confirm") add("点当前弹窗确认。破坏性清理仍须命令自带 --confirm。")
        if (id.startsWith("article.open") || id.startsWith("article.menu")) {
            add("须 --link 来自 observe.ui.hits 的 article.card。找不到就缺内容，不会去稍后读/不感兴趣里换卡。")
        }
        if (id.startsWith("article.open")) {
            add("有统一弹窗时开文会失败（有弹窗挡着，先 dialog.dismiss），不会报成功。开完须有 article.close 或 article.menu。")
            add("卡被顶栏或底栏压住时，先量位置再慢拖（松手不带惯性），拖完再量，过头就拖回，最多 6 次；整张进了空档才点。列表已在顶部不会往回拖。拖不进来报缺内容。")
        }
        if (id == "home.refresh") {
            add("列表不在顶部时先回顶（有回顶钮点回顶钮，没有就慢拖到顶）；正在刷新时先等这一轮结束（最多 30 秒），再从空档往下拉。松手后 1.5 秒内没发起刷新报 FAILURE「下拉没有发起刷新」，不会报成功。")
        }
        if (id == "panel.show.tag_selection" || id == "home.search.tags") {
            add("先 home.search 让标签钮出现。横屏 leftover 时标签在左栏顶栏，不在右栏主题页。")
        }
        if (id == "panel.show.ai_insight_scope") add("推理列表上有该钮再点。没有就缺内容。")
        if (id == "list.scroll.article") add("须已经开着文章，只甩正文，没有视口就报缺。")
        if (id == "article.pdf.scrub") {
            add("须已开着 PDF 文章。--arg percent=0..100；滑块只在滚动时出现，没露出来会先在正文上短滑一下再拖。")
        }
        if (id == "article.pdf.favorite.toggle") {
            add("须已开着已收藏的 PDF，且收藏摘要是读过 PDF 正文生成的；摘要还没生成或只读过 RSS 速览时没有浮卡，打令算缺内容。上滑正文浮卡会自己收起。")
        }
        if (id.startsWith("list.scroll.")) {
            add("到达后甩一页。dir=up 不是回顶。速度 --speed slow|fast，方向 --arg dir=up|down。")
        }
        if (id.startsWith("list.top.")) add("回顶钮要先滑过半屏才有。先 observe.ui 确认有 list.top.* 再点。")
        if (id == "home.search.semantic") add("点的是 tip 右侧搜索钮，不是整条 tip。")
        if (id == "nav.settings.ai_search_result") add("搜索结果不在设置列表，用首页查看更多。")
        if (id == "ai.settings.forced_tier") add("档位只许 0 自动 / 1 OpenCL / 2 CPU / 3 Hexagon。3 只在支持 Hexagon 的手机上点得到。")
        if (id == "settings.topic.tags") add("关注主题页点标签用这条，不要用 panel.tag.*。")
        if (id == "home.feed.mode") {
            add("只朝 --enabled 拨一次。1=AI 分流列表，0=普通列表。已在目标态不得先拨反。横屏看左栏。设置里「AI 分流」关掉后没有这枚钮，打令算缺内容。")
        }
        if (id == "home.inbox.triage") {
            add("打的是推理任务列表里「AI 分流」历史卡上的重新分流，不是顶栏。能力关掉或没有历史卡就缺内容。")
        }
        if (id == "home.heap.title" || id == "panel.show.heap_index") {
            add("点组标题开目录。组标题不是 article.card，不要当开文。")
        }
        if (id == "home.heap.jump") {
            add("先开目录再点一项。关面板后走现有首页列表滑动会话，适配器不得 scrollToItem。")
        }
        if (id == "home.anomaly.mark_read") {
            add("打异常组标题右侧「已读」。点完这一组从列表消失，其它异常组不动。组标题本身只开目录。")
        }
        if (id == "home.anomaly.evidence") {
            add("只开本地已经缓存的证据资讯。没有缓存的证据卡点了不开文。")
        }
        if (id == "home.anomaly.evidence.fold") {
            add("证据超过 3 条时才有这张卡。点一次展开其余，再点收起。--id 是组 id。")
        }
        if (id == "home.evidence.browse") {
            add("证据卡没对上本地资讯、但有 http 或 https 原网页时，点这张卡用浏览器打开。对上本地的仍在应用里打开。--url 是这条证据的链接。不在前三张里时先展开其余证据。")
        }
        if (id == "home.heap.follow") add("同一条令是开关：未关注则关注，已关注再打一次取消。名就是堆议题名，不要写成粗分类。")
        if (id == "home.heap.merge") add("点普通组标题行「关注」左边的「合并」，再在目录点目标组「合并到这里」。这条目录不显示合并规则和已忽略的骤增话题。标题栏「更名」改的是这一组自己的名字，组还留在原位。不能并进未分类或异常组，也不能并自己。")
        if (id == "home.heap.rename") add("点普通组标题行最左边的「更名」，在弹窗里改名并保存。输入框下有至多 10 个推荐词，来自这一组里分流命中的词；带文件夹图标的是已有分组，点一下会把输入换成这个词。保存仍走原来的更名。组还在原来的位置，下次刷新分流才按分流规则重排。新名字已经有一组时，这一组并进那一组，弹窗关掉，并提示已并入。--text 是新组名。")
        if (id == "home.heap.rename.suggest") add("先点该组「更名」打开弹窗。弹窗先出来，推荐词还在算时是省略号；等标签上的字出现再点，然后保存。--id 是组，--text 是推荐词原文，要和标签上的字一致。带文件夹图标的词保存后并进那一组。")
        if (id == "home.article.move_out") add("在 AI 分流列表把普通组或未分类的资讯卡向右滑，点「更换分组」，然后在议题目录目标组右侧点「更换到这里」。这条目录不显示合并规则和已忽略的骤增话题。标题栏「更名」把这篇挪进新组，新组排在原组下一个。弹窗输入框下的推荐词来自这一篇分流命中的词和标题里的词。异常组和原来的组没有这个按钮。关掉目录则留在原组。")
        if (id == "panel.heap.rename") add("更换分组目录里，标题栏「更名」把当前这篇挪进新组，新组排在原组下一个。输入框下有至多 10 个推荐词；单篇来自这篇分流命中的词和标题里的词，合并目录来自这一组里分流命中的词。带文件夹图标的是已有分组，点一下会把输入换成这个词。新名字已经有一组时，并进那一组，弹窗关掉，并提示已并入。合并目录里，标题栏「更名」改的是被合并的那一组自己的名字，组还留在原位。--text 是新组名。先打开对应目录再打这条。")
        if (id == "panel.heap.rename.suggest") add("先打开更换分组或合并目录，点标题栏「更名」。弹窗先出来，推荐词还在算时是省略号；等标签上的字出现再点，然后保存。--text 是推荐词原文。单篇目录把这篇挪进这个名字；合并目录改的是这一组自己的名字。")
        if (id == "panel.heap.filter") add("先打开议题目录，点顶部组标签。从组标题打开时，第一颗是全部，后面是已关注、其他议题、合并规则、已忽略的骤增话题里实际有的那些。从更换分组或合并打开时，没有合并规则和已忽略的骤增话题。其他议题里的卡片按 A 到 Z、数字、符号分组，筛选仍收在「其他议题」这一颗里。")
        if (id == "panel.heap.letter_index") add("先打开议题目录，点其他议题里某一字母组标签（文字右侧有箭头）。弹出字母宫格，面板留在下面。")
        if (id == "panel.heap.letter_pick") add("先点其他议题字母组标签打开宫格，再点 A 到 Z、数字或符号里实际有的一格。弹窗收起，目录内容滚到该组标签贴在内容区顶部。")
        if (id == "home.heap.ignore") add("点骤增组标题行「已读」左边的「忽略」。按抽出的话题名记住，杀进程后仍隐藏。")
        if (id == "panel.heap.merge_here") add("先 home.heap.merge 打开目录，再点目标组「合并到这里」。源组从列表消失，卡片进目标组，走现有列表位移。")
        if (id == "panel.heap.move_here") add("先右滑资讯点「更换分组」打开目录，再点目标组右侧「更换到这里」。这篇离开原组，出现在目标组。")
        if (id == "panel.heap.cancel_merge") add("先开目录，滚到最底「合并规则」，点该行取消合并。")
        if (id == "panel.heap.cancel_ignore") add("先开目录，滚到「已忽略的骤增话题」，点该行取消忽略。")
        if (id == "debug.heap") add("设置 → 更多 → AI 分流分组调试。scenario：SURGE 话题骤增（可已读、可忽略，目录里可取消忽略）、REVERSAL 结论反转（可已读）、DEBUNK 辟谣（可已读）、CLEAR 清空。注入走正式异常组，不是另挂一份点不了的列表。只在本次进程有效，杀进程后消失。旧名 debug.anomaly 仍能打到这条。")
        if (id == "home.heap.more") add("点组内查看更多开专题 L2。横屏在资讯 TAB 右栏子级，竖屏走同一套 overlay，不是设置子页。")
        if (id == "panel.heap.unfollow") add("先开目录，再点已关注行右侧取消关注胶囊。点卡片本身仍是跳转到该组。")
        if (id.startsWith("article.open")) {
            add("AI 分流列表开文仍只用 hits 里的 article.card（与普通资讯卡同一套）。")
        }
    }

    fun invokeLine(id: String, args: Map<String, String>, confirm: Boolean = false): String {
        val parts = mutableListOf(Invoke, id)
        if (confirm) parts += "--confirm"
        args.forEach { (key, value) ->
            if (value.isBlank()) return@forEach
            parts += "--$key"
            parts += value
        }
        return parts.joinToString(" ")
    }

    private fun recipeBrief(recipe: CliSerialRecipe): Map<String, Any?> = mapOf(
        "id" to recipe.id,
        "title" to recipe.title,
        "why" to recipe.why,
        "steps" to recipe.steps.map { it.id },
        "invoke" to "$Invoke serial --id ${recipe.id} --run",
    )

    private fun recipe(
        id: String,
        title: String,
        why: String,
        vararg steps: CliSerialStep,
    ) = CliSerialRecipe(id, title, why, steps.toList())

    private fun step(id: String, vararg args: Pair<String, String>, note: String = "") =
        CliSerialStep(id, args.toMap(), note)
}

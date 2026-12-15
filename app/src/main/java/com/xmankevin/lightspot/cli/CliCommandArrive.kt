package com.xmankevin.lightspot.cli

/**
 * 约定：命令名就是命中 id，到达按前缀推断。
 * 只在多步 / 别名命中时走 [CliUserPath] 特例，禁止每条命令再写一遍 when。
 */
object CliCommandArrive {
    val hitAliases: Map<String, String> = mapOf(
        "home.refresh.cancel" to "home.refresh",
        "home.search.semantic.refresh" to "home.search.semantic",
        "home.summary.daily.cancel" to "home.summary.daily",
        "home.summary.weekly.cancel" to "home.summary.weekly",
        "home.summary.favorite.cancel" to "home.summary.favorite",
        "panel.show.tag_selection" to "home.search.tags",
        "debug.inference.export" to "debug.log.save",
        "debug.anomaly" to "debug.heap",
    )

    fun infer(name: String): Pair<CliArriveKind, String?>? {
        val hit = hitAliases[name] ?: name
        when {
            hit.startsWith("nav.tab.") -> return CliArriveKind.NONE to null
            hit.startsWith("dialog.") -> return CliArriveKind.NONE to null
            hit == "article.close" -> return CliArriveKind.NONE to null
            hit == "nav.settings.back" -> return CliArriveKind.NONE to null
            // 专题页盖住底栏，先去点首页 TAB 会点空。返回钮自己就在这页上。
            hit == "home.news_l2.back" -> return CliArriveKind.NONE to null
            hit == "list.top.article" -> return CliArriveKind.NONE to null
            hit.startsWith("list.top.") -> {
                val rail = CliListScrollSurfaces.byTopId[hit] ?: return null
                return rail.arrive to rail.settingsPage
            }
            hit.startsWith("nav.settings.") ->
                return CliArriveKind.SETTINGS to hit.removePrefix("nav.settings.")
            hit.startsWith("article.menu.") -> return CliArriveKind.ARTICLE_MENU to null
            hit.startsWith("home.") || hit.startsWith("article.") ->
                return CliArriveKind.TAB_HOME to null
            hit.startsWith("podcast.") -> return CliArriveKind.TAB_PODCAST to null
            hit == "panel.show.tag_selection" -> return CliArriveKind.TAB_HOME to null
        }
        val page = CliProductSurface.settingsPageFor(name)
            ?: CliProductSurface.settingsPageFor(hit)
            ?: return null
        return CliArriveKind.SETTINGS to page
    }

    fun defaultStep(name: String, args: Map<String, String>): CliUserStep? {
        if (name.startsWith("nav.settings.") && name != "nav.settings.back") return null
        val hit = hitAliases[name] ?: name
        if (hit == "home.search") {
            val q = args["q"] ?: args["keyword"] ?: return null
            return CliUserStep(hit, CliHitKind.TYPE, text = q)
        }
        val typed = typedText(hit, args)
        if (typed != null) {
            return CliUserStep(hit, CliHitKind.TYPE, text = typed, coverageNeedle = familyNeedle(hit))
        }
        val enabled = CliUserPath.parseEnabled(args)
        if (enabled != null) {
            return CliUserStep(hit, CliHitKind.SWITCH, toOn = enabled, coverageNeedle = familyNeedle(hit))
        }
        val instance = instanceArg(name, args)
        if (instance != null) {
            return CliUserStep(
                "$hit.$instance",
                CliHitKind.TAP,
                coverageNeedle = familyNeedle(hit),
            )
        }
        return CliUserStep(hit, CliHitKind.TAP, coverageNeedle = familyNeedle(hit))
    }

    fun convention(name: String, args: Map<String, String>): CliUserJourney? {
        val (arrive, page) = infer(name) ?: return null
        val step = defaultStep(name, args)
        return CliUserJourney(arrive, page, listOfNotNull(step))
    }

    fun familyNeedle(hit: String): String {
        CliProductSurface.instancePrefixes.firstOrNull { prefix ->
            hit == prefix.trimEnd('.') || hit.startsWith(prefix)
        }?.let { return it }
        return hit
    }

    fun instanceArg(name: String, args: Map<String, String>): String? {
        if (name == "home.search") return null
        return when {
            name == "podcast.filter" -> args["type"]
            name == "debug.heap" -> args["scenario"]
            name == "debug.upgrade_preview" -> args["state"]
            name == "home.not_interested.reason" -> args["type"]
            name == "settings.cloud.history.apply" -> args["index"]
            name.startsWith("home.search.history") -> args["q"] ?: args["keyword"]
            name == "home.anomaly.mark_read" -> args["signature"]
            name == "settings.llm.validate_slot" -> args["slot"]
            name == "settings.topic.select" ||
                name == "settings.topic.custom.remove" ||
                name == "settings.topic.watchlist.add" ||
                name == "settings.topic.brief.add" -> args["topic"]
            name == "settings.topic.tags" ->
                args["tag"] ?: args["tags"]?.split(',', '，')?.firstOrNull()
            name == "settings.topic.hidden.add" ||
                name == "settings.topic.merge" ||
                name == "panel.hidden_tags.unhide" -> args["tag"]
            name == "settings.read_later.favorite" ||
                name == "settings.read_later.not_interested" ||
                name == "settings.not_interested.remove" -> args["link"]
            name == "settings.read_later.category" -> args["category"] ?: args["label"]
            name == "settings.topic.reassign.pick" -> args["topic"]
            name == "settings.topic.rename" -> args["tag"]
            name == "settings.inference.open" -> args["id"]
            name == "settings.cloud.history.delete" ||
                name == "settings.rss.open" -> args["index"]
            name == "podcast.add.daily" -> args["date"] ?: args["ymd"]
            name == "podcast.open.article" -> args["id"] ?: args["link"]
            name == "home.anomaly.evidence" -> args["signature"] ?: args["url"]
            name == "home.evidence.browse" -> args["url"]
            name == "home.summary.tags.pick" ||
                name == "home.search.tags.pick" -> args["tag"]
            name == "article.gallery.open" ||
                name == "article.video.play" -> args["url"]
            name == "debug.hdr.verification" ||
                name == "debug.live.verification" -> null
            name == "settings.inference.retry_background" -> args["lane"]
            name == "settings.inference.remove_interrupted" ||
                name == "settings.inference.cancel" ||
                name == "podcast.retry" ||
                name == "podcast.favorite.toggle" -> args["id"]
            else -> args["link"] ?: args["id"] ?: args["index"]
        }?.takeIf { it.isNotBlank() }
    }

    private fun typedText(hit: String, args: Map<String, String>): String? {
        if (
            !hit.endsWith(".name") &&
            !hit.endsWith(".note") &&
            !hit.endsWith(".field") &&
            !hit.endsWith(".url") &&
            !hit.endsWith(".query")
        ) {
            return null
        }
        return (args["text"] ?: args["name"] ?: args["note"] ?: args["query"] ?: args["url"] ?: args["q"])
            ?.takeIf { it.isNotBlank() }
    }
}

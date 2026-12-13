package com.xmankevin.lightspot.cli

/**
 * 命令 → 到达 + 仿真手指步骤。目录里非豁免命令必须能解析出步骤，
 * 且步骤的 [CliUserStep.coverageNeedle] 须出现在 main 源码的 cliHit / cliId 里。
 */
object CliUserPath {
    fun coverageNeedles(id: String): Set<String> {
        if (id in CliHitCoverage.exemptIds) return emptySet()
        return resolve(id, sampleArgs(id))?.steps?.map { it.coverageNeedle }?.toSet().orEmpty()
    }

    fun sampleArgs(id: String): Map<String, String> = CliSampleArgs.forCommand(id)

    fun resolve(name: String, args: Map<String, String>): CliUserJourney? {
        if (name in CliHitCoverage.exemptIds) return null
        return special(name, args) ?: CliCommandArrive.convention(name, args)
    }

    /** 多步、确认、菜单、滑块、别名命中。单步点/拨/打字走约定。 */
    private fun special(name: String, args: Map<String, String>): CliUserJourney? {
        when (name) {
            "article.open", "article.open.by_link" -> {
                val link = args["link"].orEmpty()
                val id = if (link.isBlank()) "article.card." else "article.card.$link"
                return home(tap(id, needle = "article.card."))
            }
            "home.favorite.add" -> {
                val link = args["link"].orEmpty()
                val card = if (link.isBlank()) "article.card." else "article.card.$link"
                val fav = if (link.isBlank()) "home.favorite.add." else "home.favorite.add.$link"
                return home(
                    swipe(card, -0.45f, needle = "article.card."),
                    tap(fav, needle = "home.favorite.add.", wait = true),
                )
            }
            "home.favorite.remove" -> {
                val link = args["link"].orEmpty()
                val card = if (link.isBlank()) "article.card." else "article.card.$link"
                val fav = if (link.isBlank()) "home.favorite.remove." else "home.favorite.remove.$link"
                return home(
                    swipe(card, -0.45f, needle = "article.card."),
                    tap(fav, needle = "home.favorite.remove.", wait = true),
                )
            }
            "home.not_interested.confirm" -> return home(tap("dialog.confirm"))
            "home.filter.date" -> {
                val label = args["label"]
                val item = if (label.isNullOrBlank()) "home.filter.date.option.all" else "home.filter.date.option.$label"
                return home(tap("home.filter.date"), tap(item, needle = "home.filter.date.option.", wait = true))
            }
            "home.filter.source" -> {
                val source = args["source"]
                val item = if (source.isNullOrBlank()) "home.filter.source.option.all" else "home.filter.source.option.$source"
                return home(tap("home.filter.source"), tap(item, needle = "home.filter.source.option.", wait = true))
            }
            "home.filter.mode" -> {
                val mode = args["mode"] ?: return missingJourney()
                return home(
                    tap("home.filter.mode"),
                    tap("home.filter.mode.option.$mode", needle = "home.filter.mode.option.", wait = true),
                )
            }
            "home.feed.mode" -> return home(sw("home.feed.mode", args))
            "home.refresh" -> return home(swipeDown("home.refresh", CliHomeRefreshRunner.PullFraction))
            "home.refresh.cancel" -> return home(tap("home.refresh.cancel"))
            "home.inbox.triage" -> return settings(
                "inference_tasks",
                tap("home.inbox.triage", wait = true),
            )
            "panel.show.heap_index" -> return home(
                tap("home.heap.title.", needle = "home.heap.title.", wait = true),
            )
            "panel.heap.close" -> return none(tap("panel.heap.close"))
            "home.heap.title" -> return home(tapKeyed("home.heap.title.", args["id"]))
            "home.heap.follow" -> return home(tapKeyed("home.heap.follow.", args["id"]))
            "home.heap.merge" -> return home(tapKeyed("home.heap.merge.", args["id"]))
            "home.heap.rename" -> return home(
                tapKeyed("home.heap.rename.", args["id"]),
                type("home.heap.rename.field", heapNameArg(args)),
                tap("dialog.confirm", wait = true),
            )
            "home.heap.rename.suggest" -> return home(
                tapKeyed("home.heap.rename.", args["id"]),
                tapKeyed("home.heap.rename.suggest.", args["text"], wait = true),
                tap("dialog.confirm", wait = true),
            )
            "panel.heap.rename" -> return none(
                tap("panel.heap.rename"),
                type("panel.heap.rename.field", heapNameArg(args)),
                tap("dialog.confirm", wait = true),
            )
            "panel.heap.rename.suggest" -> return none(
                tap("panel.heap.rename"),
                tapKeyed("panel.heap.rename.suggest.", args["text"], wait = true),
                tap("dialog.confirm", wait = true),
            )
            "home.article.move_out" -> return home(tapKeyed("home.article.move_out.", args["link"]))
            "panel.heap.filter" -> {
                val id = args["id"].orEmpty().ifBlank { "ALL" }
                return none(tap("panel.heap.filter.$id", needle = "panel.heap.filter.", wait = true))
            }
            "panel.heap.letter_index" -> {
                val id = args["id"].orEmpty().ifBlank { "A" }
                return none(tap("panel.heap.letter.$id", needle = "panel.heap.letter.", wait = true))
            }
            "panel.heap.letter_pick" -> {
                val id = args["id"].orEmpty().ifBlank { "A" }
                return none(
                    tap("panel.heap.letter.", needle = "panel.heap.letter."),
                    tap("panel.heap.letter_pick.$id", needle = "panel.heap.letter_pick.", wait = true),
                )
            }
            "home.heap.ignore" -> return home(tapKeyed("home.heap.ignore.", args["id"]))
            "panel.heap.merge_here" -> return none(tapKeyed("panel.heap.merge_here.", args["id"], wait = true))
            "panel.heap.move_here" -> return none(tapKeyed("panel.heap.move_here.", args["id"], wait = true))
            "panel.heap.cancel_merge" -> {
                val heapId = args["id"].orEmpty()
                val title = if (heapId.isBlank()) "home.heap.title." else "home.heap.title.$heapId"
                val cancel = if (heapId.isBlank()) "panel.heap.cancel_merge." else "panel.heap.cancel_merge.$heapId"
                return home(
                    tap(title, needle = "home.heap.title."),
                    tap(cancel, needle = "panel.heap.cancel_merge.", wait = true),
                )
            }
            "panel.heap.cancel_ignore" -> {
                val topic = args["topic"].orEmpty()
                val title = "home.heap.title."
                val cancel = if (topic.isBlank()) "panel.heap.cancel_ignore." else "panel.heap.cancel_ignore.$topic"
                return home(
                    tap(title, needle = "home.heap.title."),
                    tap(cancel, needle = "panel.heap.cancel_ignore.", wait = true),
                )
            }
            "home.heap.more" -> return home(tapKeyed("home.heap.more.", args["id"]))
            "home.heap.more.move_out" -> {
                val link = args["link"].orEmpty()
                val card = if (link.isBlank()) "article.card." else "article.card.$link"
                val hit = if (link.isBlank()) "home.article.move_out." else "home.article.move_out.$link"
                return home(
                    tap("home.heap.more.", needle = "home.heap.more."),
                    swipe(card, -0.45f, needle = "article.card."),
                    tap(hit, needle = "home.article.move_out.", wait = true),
                )
            }
            "panel.heap.unfollow" -> {
                val heapId = args["id"].orEmpty()
                val title = if (heapId.isBlank()) "home.heap.title." else "home.heap.title.$heapId"
                val unfollow = if (heapId.isBlank()) "panel.heap.unfollow." else "panel.heap.unfollow.$heapId"
                return home(
                    tap(title, needle = "home.heap.title."),
                    tap(unfollow, needle = "panel.heap.unfollow.", wait = true),
                )
            }
            "home.heap.jump" -> {
                val heapId = args["id"].orEmpty()
                val title = if (heapId.isBlank()) "home.heap.title." else "home.heap.title.$heapId"
                val row = if (heapId.isBlank()) "home.heap.index." else "home.heap.index.$heapId"
                return home(
                    tap(title, needle = "home.heap.title."),
                    tap(row, needle = "home.heap.index.", wait = true),
                )
            }
            "home.anomaly.mark_read" -> return home(tapPrefixed("home.anomaly.mark_read.", args["signature"]))
            "home.anomaly.evidence" -> return home(tapPrefixed("home.anomaly.evidence.", args["signature"]))
            "home.anomaly.evidence.fold" -> return home(tapPrefixed("home.anomaly.evidence.fold.", args["id"]))
            "home.evidence.browse" -> return home(tapPrefixed("home.evidence.browse.", args["url"]))
            "panel.show.hidden_tags" -> return settings(
                "topic_classification",
                tap("settings.topic.more"),
                tap("panel.show.hidden_tags", wait = true),
            )
            "panel.show.info_selection" -> return podcast(
                tap("podcast.add"),
                tap("panel.show.info_selection", wait = true),
            )
            "panel.hidden_tags.close" -> return settings(
                "topic_classification",
                tap("settings.topic.more"),
                tap("panel.show.hidden_tags", wait = true),
                tap("panel.hidden_tags.close", wait = true),
            )
            "panel.hidden_tags.unhide" -> {
                val tag = args["tag"] ?: return missingJourney()
                return settings(
                    "topic_classification",
                    tap("settings.topic.more"),
                    tap("panel.show.hidden_tags", wait = true),
                    longPress("panel.hidden_tags.item.$tag", needle = "panel.hidden_tags.item.", wait = true),
                    tap("panel.hidden_tags.unhide.$tag", needle = "panel.hidden_tags.unhide.", wait = true),
                )
            }
            "podcast.add.article" -> {
                val link = args["link"].orEmpty()
                val item = if (link.isBlank()) "panel.info.item." else "panel.info.item.$link"
                return podcast(
                    tap("podcast.add"),
                    tap("panel.show.info_selection", wait = true),
                    tap(item, needle = "panel.info.item.", wait = true),
                    tap("panel.info.confirm", wait = true),
                )
            }
            "podcast.add.daily" -> {
                val date = args["date"] ?: args["ymd"]
                val dateStep = if (date.isNullOrBlank()) {
                    tap("podcast.add.daily.", needle = "podcast.add.daily.", wait = true)
                } else {
                    tap("podcast.add.daily.$date", needle = "podcast.add.daily.", wait = true)
                }
                return podcast(
                    tap("podcast.add"),
                    tap("podcast.add.daily", wait = true),
                    dateStep,
                )
            }
            "podcast.add.topic" -> return podcast(
                tap("podcast.add"),
                tap("podcast.add.topic", wait = true),
            )
            "podcast.generate" -> return podcast(
                tap("podcast.add"),
                tap("panel.show.info_selection", wait = true),
                tap("panel.info.item.", needle = "panel.info.item.", wait = true),
                tap("panel.info.confirm", wait = true),
            )
            "panel.tag.confirm" -> return none(tap("panel.tag.confirm"))
            "panel.tag.cancel" -> return none(tap("panel.tag.cancel"))
            "panel.info.confirm" -> return none(tap("panel.info.confirm"))
            "panel.info.cancel" -> return none(tap("panel.info.cancel"))
            "panel.insight.close" -> return none(tap("panel.insight.close"))
            "panel.tag.pick" -> return none(tapPrefixed("panel.tag.item.", args["tag"]))
            "panel.info.pick" -> return none(tapPrefixed("panel.info.item.", args["link"]))
            "panel.insight.open" -> return none(tapPrefixed("panel.insight.item.", args["link"]))
            "podcast.delete" -> {
                val id = args["id"] ?: return missingJourney()
                return podcast(
                    tap("podcast.delete.$id", needle = "podcast.delete."),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.llm.api_key.save" -> {
                val key = args["key"] ?: return missingJourney()
                return settings("cloud_llm", type("settings.cloud.deepseek.field", key), tap("settings.cloud.deepseek.key"))
            }
            "settings.llm.delete_slot" -> {
                val slot = args["slot"] ?: return missingJourney()
                return settings(
                    "deepseek",
                    tap("settings.llm.delete_slot.$slot", needle = "settings.llm.delete_slot."),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.llm.embedding_backend" -> {
                val mode = args["mode"] ?: return missingJourney()
                return settings(
                    "deepseek",
                    tap("settings.llm.embedding_backend"),
                    tap("settings.llm.embedding_backend.option.$mode", needle = "settings.llm.embedding_backend.option.", wait = true),
                )
            }
            "settings.llm.clear_mmap" -> return cleanup("data.cleanup.mmap")
            "settings.llm.cloud_model" -> {
                val id = args["id"] ?: args["capability"] ?: return missingJourney()
                val model = args["model"] ?: args["modelId"] ?: return missingJourney()
                return settings(
                    "ai_capability_settings",
                    tap("ai.settings.$id.cloud", needle = "ai.settings."),
                    tap("ai.settings.$id.cloud.$model", needle = "ai.settings.", wait = true),
                )
            }
            "settings.more.pull_preview", "settings.more.auto_preview", "settings.podcast.cloud_inference" -> {
                val mode = args["mode"] ?: return missingJourney()
                return settings("debug_settings", tap(name), tap("$name.option.$mode", needle = "$name.option.", wait = true))
            }
            "debug.heap" -> return settings(
                "debug_settings",
                tap("debug.heap.${args["scenario"].orEmpty().ifBlank { "SURGE" }}", needle = "debug.heap.", wait = true),
            )
            "settings.more.auto_cache" -> {
                val mode = args["mode"] ?: return missingJourney()
                return settings(
                    "more_settings",
                    tap("settings.more.auto_cache"),
                    tap("settings.more.auto_cache.option.$mode", needle = "settings.more.auto_cache.option.", wait = true),
                )
            }
            "settings.rss.add" -> {
                val url = args["url"] ?: return missingJourney()
                return settings(
                    "rss",
                    tap("settings.rss.add"),
                    type("settings.rss.add.url", url),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.rss.remove" -> {
                val index = args["index"] ?: return missingJourney()
                return settings(
                    "rss",
                    tap("settings.rss.remove.$index", needle = "settings.rss.remove."),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.rss.update" -> {
                val index = args["index"] ?: return missingJourney()
                val url = args["url"] ?: return missingJourney()
                return settings(
                    "rss",
                    tap("settings.rss.update.$index", needle = "settings.rss.update."),
                    type("settings.rss.update.url", url),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.topic.custom.add" -> return settings(
                "topic_classification",
                tap("settings.topic.more"),
                tap("settings.topic.custom.add", wait = true),
            )
            "settings.question.delete" -> {
                val id = args["id"] ?: return missingJourney()
                return settings("question_box", tap("settings.question.delete.$id", needle = "settings.question.delete."), tap("dialog.confirm", wait = true))
            }
            "settings.profile.debounce" -> {
                val tier = args["tier"] ?: return missingJourney()
                return settings(
                    "my_ai_profile",
                    tap("settings.profile.debounce"),
                    tap("settings.profile.debounce.option.$tier", needle = "settings.profile.debounce.option.", wait = true),
                )
            }
            "settings.profile.daily_cap" -> {
                val tier = args["tier"] ?: return missingJourney()
                return settings(
                    "my_ai_profile",
                    tap("settings.profile.daily_cap"),
                    tap("settings.profile.daily_cap.option.$tier", needle = "settings.profile.daily_cap.option.", wait = true),
                )
            }
            "settings.inference.filter.date" -> {
                val label = args["label"]
                val item = if (label.isNullOrBlank()) "settings.inference.filter.date.option.all" else "settings.inference.filter.date.option.$label"
                return settings(
                    "inference_tasks",
                    tap("settings.inference.filter.date"),
                    tap(item, needle = "settings.inference.filter.date.option.", wait = true),
                )
            }
            "settings.inference.filter.capability" -> {
                val cap = args["capability"] ?: args["id"] ?: "all"
                return settings(
                    "inference_tasks",
                    tap("settings.inference.filter.capability"),
                    tap("settings.inference.filter.capability.option.$cap", needle = "settings.inference.filter.capability.option.", wait = true),
                )
            }
            "settings.inference.filter.status" -> {
                val status = args["status"] ?: return missingJourney()
                return settings(
                    "inference_tasks",
                    tap("settings.inference.filter.status"),
                    tap("settings.inference.filter.status.option.$status", needle = "settings.inference.filter.status.option.", wait = true),
                )
            }
            "settings.cloud.deepseek.key" -> {
                val key = args["key"] ?: return missingJourney()
                return settings("cloud_llm", type("settings.cloud.deepseek.field", key), tap("settings.cloud.deepseek.key"))
            }
            "settings.cloud.volc.key" -> {
                val key = args["key"] ?: return missingJourney()
                val optionalFields = listOf("app_id", "access_key", "instance_id").mapNotNull { field ->
                    args[field]?.let { type("settings.cloud.volc.$field", it) }
                }
                return settings(
                    "cloud_llm",
                    type("settings.cloud.volc.field", key),
                    *optionalFields.toTypedArray(),
                    tap("settings.cloud.volc.key"),
                )
            }
            "settings.podcast.script.article" -> return scriptMenu("settings.podcast.script.article", args)
            "settings.podcast.script.daily" -> return scriptMenu("settings.podcast.script.daily", args)
            "settings.podcast.script.topic" -> return scriptMenu("settings.podcast.script.topic", args)
            "settings.podcast.speed" -> {
                val speed = args["speed"] ?: return missingJourney()
                return settings(
                    "podcast_personalization",
                    tap("settings.podcast.speed"),
                    tap("settings.podcast.speed.option.$speed", needle = "settings.podcast.speed.option.", wait = true),
                )
            }
            "settings.podcast.crossfade" -> {
                val seconds = args["seconds"]?.toFloatOrNull() ?: return missingJourney()
                val frac = ((seconds - 1f) / 11f).coerceIn(0f, 1f)
                return settings("podcast_personalization", slider("settings.podcast.crossfade", frac))
            }
            "settings.podcast.bgm" -> {
                val percent = args["percent"]?.toFloatOrNull() ?: return missingJourney()
                val frac = (percent / 30f).coerceIn(0f, 1f)
                return settings("podcast_personalization", slider("settings.podcast.bgm", frac))
            }
            "settings.podcast.dual_voice" -> {
                val host = args["host"] ?: args["voice"] ?: return missingJourney()
                return settings(
                    "podcast_personalization",
                    tap("settings.podcast.dual_voice"),
                    tap("settings.podcast.dual_voice.option.$host", needle = "settings.podcast.dual_voice.option.", wait = true),
                )
            }
            "data.cleanup.mmap" -> return cleanup("data.cleanup.mmap")
            "data.cleanup.vector" -> return cleanup("data.cleanup.vector")
            "data.cleanup.not_interested_vector" -> return cleanup("data.cleanup.not_interested_vector")
            "data.cleanup.deploy" -> return cleanup("data.cleanup.deploy")
            "data.cleanup.inference_history" -> return cleanup("data.cleanup.inference_history")
            "data.cleanup.translation" -> return cleanup("data.cleanup.translation")
            "data.cleanup.insight" -> return cleanup("data.cleanup.insight")
            "data.cleanup.ai_profile" -> return cleanup("data.cleanup.ai_profile")
            "data.cleanup.podcast" -> return cleanup("data.cleanup.podcast")
            "data.cleanup.feed" -> return cleanup("data.cleanup.feed")
            "data.cleanup.confirm" -> return settings("data_cleanup", tap("dialog.confirm"))
            "ai.settings.forced_tier" -> {
                val id = args["id"] ?: args["capability"] ?: return missingJourney()
                val forcedRaw = args["forced"] ?: return missingJourney()
                val tier = forcedRaw.toIntOrNull()?.let { CliForcedTier.parse(it) } ?: return missingJourney()
                return settings(
                    "ai_capability_settings",
                    tap("ai.settings.$id.level", needle = "ai.settings."),
                    tap("ai.settings.$id.level.$tier", needle = "ai.settings.", wait = true),
                )
            }
            "ai.settings.model_choice" -> {
                val id = args["id"] ?: return missingJourney()
                val choice = args["choice"] ?: return missingJourney()
                if (choice.equals("DISABLED", ignoreCase = true)) {
                    return settings("ai_capability_settings", sw("ai.settings.$id", mapOf("enabled" to "0"), needle = "ai.settings."))
                }
                return settings(
                    "ai_capability_settings",
                    tap("ai.settings.$id.choice", needle = "ai.settings."),
                    tap("ai.settings.$id.choice.$choice", needle = "ai.settings.", wait = true),
                )
            }
            "ai.settings.capability" -> {
                val id = args["id"] ?: args["capability"] ?: return missingJourney()
                return settings("ai_capability_settings", sw("ai.settings.$id", args, needle = "ai.settings."))
            }
            "ai.settings.search_variant" -> {
                val id = args["id"] ?: args["capability"] ?: "semantic_search"
                val variant = args["variant"] ?: return missingJourney()
                return settings(
                    "ai_capability_settings",
                    tap("ai.settings.$id.variant", needle = "ai.settings."),
                    tap("ai.settings.$id.variant.$variant", needle = "ai.settings.", wait = true),
                )
            }
            "podcast.seek" -> {
                val fraction = fractionArg(args) ?: return missingJourney()
                return podcast(slider("podcast.seek", fraction))
            }
            "podcast.player.speed" -> {
                val speed = args["speed"] ?: return podcast(tap("podcast.player.speed"))
                return podcast(
                    tap("podcast.player.speed"),
                    tap("podcast.player.speed.option.$speed", needle = "podcast.player.speed.option.", wait = true),
                )
            }
            "home.summary.date" -> {
                val label = args["label"] ?: args["ymd"] ?: return home(tap("home.summary.date"))
                return home(
                    tap("home.summary.date"),
                    tap("home.summary.date.option.$label", needle = "home.summary.date.option.", wait = true),
                )
            }
            "settings.read_later.favorite" -> {
                val link = args["link"].orEmpty()
                val card = if (link.isBlank()) "article.card." else "article.card.$link"
                return settings(
                    "read_later",
                    tap(card, needle = "article.card."),
                    tap("article.menu", wait = true),
                    tap("article.menu.favorite", wait = true),
                )
            }
            "settings.read_later.not_interested" -> {
                val link = args["link"].orEmpty()
                val card = if (link.isBlank()) "article.card." else "article.card.$link"
                val hit = if (link.isBlank()) "settings.read_later.not_interested." else "settings.read_later.not_interested.$link"
                return settings(
                    "read_later",
                    swipe(card, -0.45f, needle = "article.card."),
                    tap(hit, needle = "settings.read_later.not_interested.", wait = true),
                )
            }
            "settings.topic.reclassify" -> return settings(
                "topic_classification",
                tap("settings.topic.more"),
                tap("settings.topic.reclassify", wait = true),
            )
            "settings.topic.reassign.pick" -> {
                val tag = args["tag"] ?: return missingJourney()
                val topic = args["topic"] ?: return missingJourney()
                return settings(
                    "topic_classification",
                    longPress("settings.topic.tags.$tag", needle = "settings.topic.tags.", wait = true),
                    tap("settings.topic.merge.$tag", needle = "settings.topic.merge.", wait = true),
                    tap("settings.topic.reassign.pick.$topic", needle = "settings.topic.reassign.pick.", wait = true),
                    tap("dialog.confirm", wait = true),
                )
            }
            "settings.topic.rename" -> {
                val tag = args["tag"] ?: return missingJourney()
                return settings(
                    "topic_classification",
                    longPress("settings.topic.tags.$tag", needle = "settings.topic.tags.", wait = true),
                    tap("settings.topic.rename.$tag", needle = "settings.topic.rename.", wait = true),
                )
            }
            "home.summary.tags.pick" -> {
                val tag = args["tag"].orEmpty()
                val item = if (tag.isBlank()) "panel.tag.item." else "panel.tag.item.$tag"
                return home(
                    tap("home.summary.tags"),
                    tap(item, needle = "panel.tag.item.", wait = true),
                )
            }
            "home.search.tags.pick" -> {
                val tag = args["tag"].orEmpty()
                val item = if (tag.isBlank()) "panel.tag.item." else "panel.tag.item.$tag"
                return home(
                    tap("home.search.tags"),
                    tap(item, needle = "panel.tag.item.", wait = true),
                )
            }
            "settings.inference.edit.select_all" -> return settings(
                "inference_tasks",
                tap("settings.inference.edit"),
                tap("settings.inference.edit.select_all", wait = true),
            )
            "settings.inference.edit.delete_selected" -> return settings(
                "inference_tasks",
                tap("settings.inference.edit"),
                tap("settings.inference.edit.delete_selected", wait = true),
                tap("dialog.confirm", wait = true),
            )
            "settings.cloud.history.delete" -> {
                val index = args["index"] ?: return missingJourney()
                return settings(
                    "cloud_llm",
                    tap("settings.cloud.history.delete.$index", needle = "settings.cloud.history.delete."),
                    tap("dialog.confirm", wait = true),
                )
            }
            "podcast.player.favorite" -> return podcast(
                tap("podcast.transport.expand"),
                tap("podcast.player.favorite", wait = true),
            )
            "podcast.player.share_text" -> return podcast(
                tap("podcast.transport.expand"),
                tap("podcast.player.more", wait = true),
                tap("podcast.player.share_text", wait = true),
            )
            "podcast.player.share_audio" -> return podcast(
                tap("podcast.transport.expand"),
                tap("podcast.player.more", wait = true),
                tap("podcast.player.share_audio", wait = true),
            )
            "podcast.mini.open" -> return podcast(longPress("podcast.mini.toggle"))
            "podcast.mini.stop" -> return podcast(
                CliUserStep(
                    "podcast.mini.toggle",
                    CliHitKind.DOUBLE_TAP,
                    coverageNeedle = "podcast.mini.toggle",
                ),
            )
            "podcast.player.collapse" -> return podcast(
                tap("podcast.transport.expand"),
                tap("podcast.player.collapse", wait = true),
            )
            "article.gallery.open" -> {
                val url = args["url"].orEmpty()
                val image = if (url.isBlank()) "article.gallery.open." else "article.gallery.open.$url"
                return home(
                    tap("article.card.", needle = "article.card."),
                    tap(image, needle = "article.gallery.open.", wait = true),
                )
            }
            "article.gallery.close", "article.pdf.favorite.toggle" -> return none(tap(name))
            "article.pdf.scrub" -> {
                val fraction = fractionArg(args) ?: return missingJourney()
                return none(trackSlider("article.pdf.scrub", fraction, "article.pdf.scrub.track", "article.pdf.body"))
            }
        }
        if (name.startsWith("data.cleanup.") && name != "data.cleanup.auto_mmap" && name != "data.cleanup.confirm") {
            return cleanup(name)
        }
        return null
    }

    private fun none(vararg steps: CliUserStep) =
        CliUserJourney(CliArriveKind.NONE, null, steps.toList())

    private fun home(vararg steps: CliUserStep) =
        CliUserJourney(CliArriveKind.TAB_HOME, null, steps.toList())

    private fun podcast(vararg steps: CliUserStep) =
        CliUserJourney(CliArriveKind.TAB_PODCAST, null, steps.toList())

    private fun settings(page: String, vararg steps: CliUserStep) =
        CliUserJourney(CliArriveKind.SETTINGS, page, steps.toList())

    private fun cleanup(id: String) =
        settings("data_cleanup", tap(id), tap("dialog.confirm", wait = true))

    private fun scriptMenu(id: String, args: Map<String, String>): CliUserJourney? {
        val tier = args["tier"] ?: return missingJourney()
        return settings(
            "podcast_personalization",
            tap(id),
            tap("$id.option.$tier", needle = "$id.option.", wait = true),
        )
    }

    private fun tap(id: String, needle: String = id, wait: Boolean = false) =
        CliUserStep(id, CliHitKind.TAP, coverageNeedle = needle, waitForHit = wait)

    /** 按「前缀 + 可选键」点；没给键时点该前缀下第一个命中，覆盖锚点固定为前缀。 */
    private fun tapKeyed(prefix: String, key: String?, wait: Boolean = false) =
        tap(if (key.isNullOrBlank()) prefix else prefix + key, needle = prefix, wait = wait)

    private fun heapNameArg(args: Map<String, String>): String =
        args["text"].orEmpty().ifBlank { args["name"].orEmpty() }.ifBlank { "新分组" }

    private fun longPress(id: String, needle: String = id, wait: Boolean = false) =
        CliUserStep(id, CliHitKind.LONG_PRESS, coverageNeedle = needle, waitForHit = wait)

    private fun type(id: String, text: String) =
        CliUserStep(id, CliHitKind.TYPE, text = text)

    private fun slider(id: String, fraction: Float) =
        CliUserStep(id, CliHitKind.SLIDER, fraction = fraction)

    /** 竖向滑块：沿 [trackId] 按比例拖；滑块只在滚动时出现，先在 [revealId] 上短滑。 */
    private fun trackSlider(id: String, fraction: Float, trackId: String, revealId: String) =
        CliUserStep(id, CliHitKind.SLIDER, fraction = fraction, vertical = true, trackId = trackId, revealId = revealId)

    private fun fractionArg(args: Map<String, String>): Float? =
        (args["percent"]?.toFloatOrNull()?.div(100f) ?: args["fraction"]?.toFloatOrNull())?.coerceIn(0f, 1f)

    private fun swipe(id: String, dxFraction: Float, needle: String = id) =
        CliUserStep(id, CliHitKind.SWIPE, fraction = dxFraction, coverageNeedle = needle)

    /** 点前缀下 [value] 那一项；没给值时点第一个命中前缀的。 */
    private fun tapPrefixed(prefix: String, value: String?) =
        tap(if (value.isNullOrBlank()) prefix else "$prefix$value", needle = prefix)

    private fun swipeDown(id: String, fraction: Float, needle: String = id) =
        CliUserStep(id, CliHitKind.SWIPE, fraction = fraction, vertical = true, coverageNeedle = needle)

    private fun sw(id: String, args: Map<String, String>, needle: String = id): CliUserStep {
        val enabled = parseEnabled(args) == true
        return CliUserStep(id, CliHitKind.SWITCH, toOn = enabled, coverageNeedle = needle)
    }

    private fun missingJourney(): CliUserJourney? = null

    fun parseEnabled(args: Map<String, String>, key: String = "enabled"): Boolean? {
        val raw = args[key] ?: args["on"] ?: return null
        return when (raw.trim().lowercase()) {
            "1", "true", "on", "yes" -> true
            "0", "false", "off", "no" -> false
            else -> null
        }
    }
}

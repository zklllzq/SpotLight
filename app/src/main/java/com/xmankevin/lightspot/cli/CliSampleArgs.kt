package com.xmankevin.lightspot.cli

/**
 * 每条命令的示例参数：供 [CliUserPath.coverageNeedles] 解析出仿真步骤做覆盖率校验，
 * 以及 handbook / how 输出示例命令行。与真实参数名保持一致。
 */
internal object CliSampleArgs {
    fun forCommand(id: String): Map<String, String> = when {
        id == "home.search" || id.startsWith("home.search.history") -> mapOf("q" to "x")
        id.startsWith("article.open") -> mapOf("link" to "x")
        id == "podcast.favorite.toggle" -> mapOf("id" to "x")
        id.contains("favorite") || id.contains("not_interested") -> mapOf("link" to "x")
        id == "podcast.filter" -> mapOf("type" to "ARTICLE")
        id == "podcast.add.topic" -> mapOf("query" to "x")
        id == "podcast.add.article" -> mapOf("link" to "x")
        id.startsWith("podcast.") &&
            id !in setOf(
                "podcast.add.daily",
                "podcast.add.article",
                "podcast.add.topic",
                "podcast.filter",
                "podcast.generate",
            ) ->
            mapOf("id" to "x")
        id.endsWith(".web_search") ||
            id.endsWith(".residency") ||
            id.endsWith(".prevec_foreground") ||
            id.endsWith(".hdr") ||
            id.endsWith(".candybar") ||
            id.endsWith(".resume_rehearsal") ||
            id.endsWith(".article_image_failure") ||
            id.endsWith(".progress_memory") ||
            id.endsWith(".auto_continue") ||
            id.endsWith(".aac") ||
            id.endsWith(".auto_mmap") ||
            id == "ai.settings.capability" -> mapOf("enabled" to "1", "id" to "summary")
        id.contains("api_key") || id.endsWith(".key") -> mapOf("key" to "sk-test")
        id == "settings.llm.validate_slot" || id == "settings.llm.delete_slot" -> mapOf("slot" to "SUMMARY")
        id == "settings.llm.embedding_backend" -> mapOf("mode" to "auto")
        id == "settings.llm.cloud_model" -> mapOf("id" to "summary", "model" to "deepseek-v4-pro")
        id == "ai.settings.forced_tier" -> mapOf("id" to "summary", "forced" to "1")
        id == "ai.settings.model_choice" -> mapOf("id" to "summary", "choice" to "CLOUD_ONLY")
        id == "settings.more.auto_cache" -> mapOf("mode" to "ALWAYS")
        id == "settings.more.pull_preview" || id == "settings.more.auto_preview" ->
            mapOf("mode" to "REFRESH_SUCCESS")
        id == "settings.rss.add" -> mapOf("url" to "https://example.com/rss")
        id == "settings.rss.remove" || id == "settings.rss.update" ->
            mapOf("index" to "0", "url" to "https://example.com/rss")
        id == "settings.topic.select" -> mapOf("topic" to "x")
        id == "settings.topic.tags" -> mapOf("tag" to "x")
        id.startsWith("settings.topic.") -> mapOf("tag" to "x", "topic" to "x")
        id == "settings.read_later.favorite" || id == "settings.read_later.not_interested" -> mapOf("link" to "x")
        id == "settings.read_later.category" -> mapOf("category" to "全部")
        id == "settings.topic.reassign.pick" -> mapOf("tag" to "x", "topic" to "x")
        id == "settings.topic.rename" -> mapOf("tag" to "x")
        id == "settings.inference.open" -> mapOf("id" to "x")
        id == "settings.inference.edit.delete_selected" -> mapOf("confirm" to "1")
        id == "settings.cloud.history.delete" || id == "settings.rss.open" -> mapOf("index" to "0")
        id == "podcast.add.daily" -> mapOf("date" to "2026-01-01")
        id == "podcast.open.article" -> mapOf("id" to "x")
        id == "home.anomaly.evidence" ->
            mapOf("signature" to "x")
        id == "home.anomaly.evidence.fold" ->
            mapOf("id" to "x")
        id == "home.evidence.browse" ->
            mapOf("url" to "https://x")
        id == "home.summary.tags.pick" || id == "home.search.tags.pick" -> mapOf("tag" to "x")
        id == "article.gallery.open" || id == "article.video.play" -> mapOf("url" to "https://x")
        id == "settings.question.delete" -> mapOf("id" to "x")
        id == "settings.profile.debounce" -> mapOf("tier" to "STANDARD")
        id == "settings.profile.daily_cap" -> mapOf("tier" to "STANDARD")
        id == "settings.not_interested.remove" -> mapOf("link" to "x")
        id == "settings.inference.filter.date" -> mapOf("label" to "x")
        id == "settings.inference.filter.capability" -> mapOf("capability" to "SUMMARY")
        id == "settings.inference.filter.status" -> mapOf("status" to "ALL")
        id == "settings.inference.retry_background" -> mapOf("lane" to "x")
        id == "settings.inference.remove_interrupted" || id == "settings.inference.cancel" ->
            mapOf("id" to "x")
        id == "settings.config.import" -> mapOf("uri" to "content://x")
        id.startsWith("settings.podcast.script") -> mapOf("tier" to "standard")
        id == "settings.podcast.speed" -> mapOf("speed" to "1.0")
        id == "settings.podcast.crossfade" -> mapOf("seconds" to "6")
        id == "settings.podcast.bgm" -> mapOf("percent" to "15")
        id == "settings.podcast.dual_voice" -> mapOf("host" to "female")
        id == "settings.podcast.cloud_inference" -> mapOf("mode" to "DOUBAO_ONLY")
        id == "ai.settings.search_variant" -> mapOf("id" to "semantic_search", "variant" to "embedding")
        id == "home.filter.date" -> mapOf("label" to "x")
        id == "home.filter.source" -> mapOf("source" to "x")
        id == "home.filter.mode" -> mapOf("mode" to "ALL")
        id == "home.feed.mode" -> mapOf("enabled" to "1")
        id == "home.heap.rename" -> mapOf("id" to "x", "text" to "新分组")
        id == "home.heap.rename.suggest" -> mapOf("id" to "x", "text" to "新分组")
        id == "panel.heap.rename" -> mapOf("text" to "新分组")
        id == "panel.heap.rename.suggest" -> mapOf("text" to "新分组")
        id == "home.heap.title" || id == "home.heap.jump" || id == "home.heap.follow" ||
            id == "home.heap.merge" || id == "home.heap.ignore" ||
            id == "home.heap.more" || id == "panel.heap.unfollow" ||
            id == "panel.heap.merge_here" || id == "panel.heap.move_here" || id == "panel.heap.cancel_merge" ||
            id == "panel.heap.filter" || id == "panel.heap.letter_index" || id == "panel.heap.letter_pick" ->
            mapOf("id" to "x")
        id == "home.article.move_out" || id == "home.heap.more.move_out" -> mapOf("link" to "x")
        id == "panel.heap.cancel_ignore" -> mapOf("topic" to "x")
        id == "home.anomaly.mark_read" ->
            mapOf("signature" to "x")
        id == "panel.hidden_tags.unhide" || id == "panel.tag.pick" -> mapOf("tag" to "x")
        id == "panel.info.pick" || id == "panel.insight.open" -> mapOf("link" to "x")
        id == "podcast.generate" -> emptyMap()
        id == "debug.heap" -> mapOf("scenario" to "SURGE")
        id == "debug.upgrade_preview" -> mapOf("state" to "inProgress")
        id == "home.not_interested.reason" -> mapOf("type" to "x")
        id == "settings.cloud.history.apply" || id == "settings.cloud.history.delete" ->
            mapOf("index" to "0")
        id == "podcast.seek" || id == "article.pdf.scrub" -> mapOf("percent" to "50")
        id == "podcast.player.speed" -> mapOf("speed" to "1.0")
        id == "home.summary.date" -> mapOf("label" to "x")
        id == "settings.rss.add.name" || id == "settings.rss.update.name" -> mapOf("name" to "x")
        id == "home.not_interested.note" -> mapOf("note" to "x")
        id == "podcast.add.topic.query" -> mapOf("query" to "x")
        else -> emptyMap()
    }
}

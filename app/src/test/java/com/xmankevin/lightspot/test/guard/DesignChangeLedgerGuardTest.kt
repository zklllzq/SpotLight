package com.xmankevin.lightspot.test.guard

import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设计变更登记与命令基线（constraints.md §16.1）。
 * 命令只许增；登记表状态合法；已授权开工 / 已落地必须有授权出处。
 * 基线是开始改外观之前的当前工作区。
 */
class DesignChangeLedgerGuardTest {

    @Test
    fun commandIds_onlyGrow() {
        val live = commandIds()
        val missing = BaselineCommandIds - live
        assertTrue("命令基线被删掉了：$missing", missing.isEmpty())
    }

    @Test
    fun ledgerRows_haveLegalStatusAndAuthority() {
        val rows = ledgerRows()
        assertTrue("登记表没有数据行", rows.isNotEmpty())
        val bad = rows.filter { it.status !in legalStatus(it.category) }
        assertTrue(
            "状态不合法：" + bad.joinToString { "${it.id}/${it.category}/${it.status}" },
            bad.isEmpty(),
        )
        val naked = rows.filter {
            it.status == "已授权开工" || it.status == "已落地"
        }.filter { it.authority.isBlank() || it.authority == "—" }
        assertTrue("已授权或已落地却没有授权出处：" + naked.joinToString { it.id }, naked.isEmpty())
    }

    @Test
    fun landedReorg_commandsStillExist() {
        val live = commandIds()
        val broken = ledgerRows()
            .filter { it.category == "入口与信息架构重组" && it.status == "已落地" }
            .flatMap { row ->
                CommandToken.findAll(row.raw).map { it.value }.filter { it !in live }.map { row.id to it }
            }
        assertTrue("已落地的入口重组引用了不存在的命令：$broken", broken.isEmpty())
    }

    private fun legalStatus(category: String): Set<String> = when (category) {
        "入口与信息架构重组", "视觉与动效变更" -> setOf("已点名", "已授权开工", "已落地")
        "保留项" -> setOf("保留")
        "不做项" -> setOf("不做")
        else -> emptySet()
    }

    private fun commandIds(): Set<String> {
        val file = KotlinAst.parse(SourceGuard.repoFile("$CliDir/CliProductSurface.kt"))
        val aggregated = aggregatedCatalogObjects(file).flatMap { name ->
            literalCommandIds(KotlinAst.parse(SourceGuard.repoFile("$CliDir/$name.kt")), "CliSurfaceCommand")
        }
        return literalCommandIds(file, "cmd") + aggregated + expandedRouteIds(file) + listRailIds()
    }

    /** 列表滑动目录：每条 `rail("list.scroll.x")` 同时产出滑动与回顶 `list.top.x` 两条命令。 */
    private fun listRailIds(): Set<String> {
        val scrollIds = literalCommandIds(
            KotlinAst.parse(SourceGuard.repoFile("$CliDir/CliListScrollSurfaces.kt")),
            "rail",
        ).filter { it.startsWith("list.scroll.") }
        return (scrollIds + scrollIds.map { it.replace("list.scroll.", "list.top.") }).toSet()
    }

    /** 产品面 `addAll(CliXxx.commands())` 拼进来的同包目录对象。 */
    private fun aggregatedCatalogObjects(file: org.jetbrains.kotlin.psi.KtFile): Set<String> =
        KotlinAst.collect<KtCallExpression>(file)
            .filter { it.calleeExpression?.text == "addAll" }
            .mapNotNull { call ->
                val receiver = call.valueArguments.firstOrNull()?.getArgumentExpression()?.text
                    ?.substringBefore('.', missingDelimiterValue = "")
                receiver?.takeIf { it.startsWith("Cli") }
            }
            .toSet()

    private fun literalCommandIds(file: org.jetbrains.kotlin.psi.KtFile, callee: String): Set<String> =
        KotlinAst.collect<KtCallExpression>(file)
            .mapNotNull { call ->
                if (call.calleeExpression?.text != callee) return@mapNotNull null
                val expr = call.valueArguments.firstOrNull()?.getArgumentExpression()
                val literal = expr as? KtStringTemplateExpression ?: return@mapNotNull null
                if (literal.entries.size != 1) return@mapNotNull null
                literal.entries.single().text.trim('"')
            }
            .toSet()

    private fun expandedRouteIds(file: org.jetbrains.kotlin.psi.KtFile): Set<String> {
        fun literals(property: String): List<String> {
            val owner = KotlinAst.collect<KtProperty>(file).first { it.name == property }
            return KotlinAst.collect<KtStringTemplateExpression>(owner)
                .filter { it.entries.size == 1 }
                .map { it.entries.single().text.trim('"') }
        }
        val settings = literals("settingsL2Keys").map { "nav.settings.$it" }
        val routed = (literals("tabRoutes") + literals("panelTypeCommands")).filter { '.' in it }
        return (settings + routed).toSet()
    }

    private fun ledgerRows(): List<LedgerRow> {
        val text = SourceGuard.repoFile("docs/architecture/design-change-ledger.md").readCode()
        var category = ""
        var headers = listOf<String>()
        val rows = mutableListOf<LedgerRow>()
        for (line in text.lineSequence()) {
            when {
                line.startsWith("## 1.") -> category = "入口与信息架构重组"
                line.startsWith("## 2.") -> category = "视觉与动效变更"
                line.startsWith("## 3.") -> category = "保留项"
                line.startsWith("## 4.") -> category = "不做项"
            }
            if (!line.startsWith("|")) continue
            val cells = line.trim().trim('|').split('|').map { it.trim() }
            if (cells.all { it.matches(Regex("-+:?")) }) continue
            if (cells.firstOrNull() == "编号") {
                headers = cells
                continue
            }
            if (category.isEmpty() || headers.isEmpty() || cells.size < headers.size) continue
            val map = headers.zip(cells).toMap()
            rows += LedgerRow(
                id = map.getValue("编号"),
                category = category,
                status = map.getValue("状态"),
                authority = map["授权出处"].orEmpty(),
                raw = line,
            )
        }
        return rows
    }

    private data class LedgerRow(
        val id: String,
        val category: String,
        val status: String,
        val authority: String,
        val raw: String,
    )

    private companion object {
        const val CliDir = "app/src/main/java/com/xmankevin/lightspot/cli"
        val CommandToken = Regex("""[a-z][a-z0-9]*(?:\.[a-z0-9_]+)+""")
        val BaselineCommandIds = setOf(
        "ping",
        "nav.settings.ai_search_result",
        "nav.settings.cloud_llm",
        "nav.settings.deepseek",
        "nav.settings.ai_capability_settings",
        "nav.settings.podcast_personalization",
        "nav.settings.inference_tasks",
        "nav.settings.my_ai_profile",
        "nav.settings.rss",
        "nav.settings.topic_classification",
        "nav.settings.more_settings",
        "nav.settings.read_later",
        "nav.settings.watchlist",
        "nav.settings.question_box",
        "nav.settings.brief_builder",
        "nav.settings.reading_insights",
        "nav.settings.config_import_export",
        "nav.settings.data_cleanup",
        "nav.settings.permission_check",
        "nav.settings.not_interested",
        "nav.tab.home",
        "nav.tab.podcast",
        "nav.tab.settings",
        "panel.show.hidden_tags",
        "panel.show.tag_selection",
        "panel.show.info_selection",
        "panel.show.ai_insight_scope",
        "panel.show.heap_index",
        "article.open",
        "article.close",
        "article.open.by_link",
        "article.menu",
        "article.menu.favorite",
        "article.menu.translate",
        "article.menu.podcast",
        "article.menu.read_later",
        "article.menu.question_box",
        "article.menu.not_interested",
        "article.menu.reload",
        "article.menu.share",
        "panel.dismiss",
        "dialog.dismiss",
        "dialog.confirm",
        "panel.hidden_tags.unhide",
        "panel.hidden_tags.close",
        "panel.tag.confirm",
        "panel.tag.cancel",
        "panel.tag.pick",
        "panel.info.confirm",
        "panel.info.cancel",
        "panel.info.pick",
        "panel.insight.close",
        "panel.insight.open",
        "panel.heap.close",
        "panel.heap.unfollow",
        "panel.heap.merge_here",
        "panel.heap.move_here",
        "panel.heap.cancel_merge",
        "panel.heap.cancel_ignore",
        "app.background",
        "app.foreground",
        "ai.home.insight.batch",
        "ai.settings.forced_tier",
        "ai.settings.model_choice",
        "ai.settings.capability",
        "ai.settings.search_variant",
        "debug.log.save",
        "debug.tts",
        "debug.inference.export",
        "debug.heap",
        "debug.upgrade_preview",
        "debug.opencl.chunk_warmup",
        "data.cleanup.confirm",
        "observe.logs",
        "observe.ui",
        "observe.persist",
        "observe.runtime",
        "observe.queue",
        "observe.env",
        "handbook",
        "catalog",
        "how",
        "serial",
        "home.refresh",
        "home.refresh.cancel",
        "home.search",
        "home.search.tags",
        "home.search.clear",
        "home.search.semantic",
        "home.search.semantic.refresh",
        "home.search.history.apply",
        "home.search.history.remove",
        "home.search.more_results",
        "home.summary.daily",
        "home.summary.weekly",
        "home.summary.favorite",
        "home.summary.daily.cancel",
        "home.summary.weekly.cancel",
        "home.summary.favorite.cancel",
        "home.inbox.triage",
        "home.feed.mode",
        "home.heap.title",
        "home.heap.jump",
        "home.heap.follow",
        "home.heap.merge",
        "home.heap.rename",
        "home.heap.rename.suggest",
        "panel.heap.rename",
        "panel.heap.rename.suggest",
        "home.article.move_out",
        "panel.heap.filter",
        "panel.heap.letter_index",
        "panel.heap.letter_pick",
        "home.heap.ignore",
        "home.heap.more",
        "home.heap.more.move_out",
        "home.anomaly.mark_read",
        "home.anomaly.evidence",
        "home.summary.tags.pick",
        "home.search.tags.pick",
        "article.gallery.open",
        "article.gallery.close",
        "home.favorite.add",
        "home.favorite.remove",
        "home.not_interested.confirm",
        "home.not_interested.reason",
        "home.not_interested.note",
        "home.summary.date",
        "home.summary.tags",
        "article.gallery.live",
        "article.gallery.save",
        "article.video.close",
        "home.filter.date",
        "home.filter.source",
        "home.filter.mode",
        "podcast.filter",
        "podcast.generate",
        "podcast.add.article",
        "podcast.add.daily",
        "podcast.add.topic",
        "podcast.retry",
        "podcast.delete",
        "podcast.favorite.toggle",
        "podcast.transport.prev",
        "podcast.transport.back10",
        "podcast.transport.play",
        "podcast.transport.forward10",
        "podcast.transport.next",
        "podcast.transport.expand",
        "podcast.seek",
        "podcast.player.more",
        "podcast.player.collapse",
        "podcast.player.favorite",
        "podcast.player.share_text",
        "podcast.player.share_audio",
        "podcast.open.article",
        "podcast.select",
        "podcast.player.speed",
        "podcast.add.topic.query",
        "podcast.add.topic.pick_tags",
        "home.summary.expand"
        )
    }
}

package com.xmankevin.lightspot.data.podcast.generation

import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.insight.article.ArticleBodySourceKind
import com.xmankevin.lightspot.data.insight.favorite.buildFavoriteInsightContextForPrompt
import com.xmankevin.lightspot.data.insight.article.resolveArticleBodyPlainText
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextCharCount
import com.xmankevin.lightspot.data.insight.article.MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT
import com.xmankevin.lightspot.data.source.FeedRepository

private const val TAG = "ArticlePodcastSource"

data class ArticlePodcastSourceResult(
    val text: String,
    val sourceKind: ArticleBodySourceKind,
    val syncedFromNetwork: Boolean,
)

/**
 * 文章播客输入：block 全文 → 同步联网全文 → html → RSS；并追加译文 / 收藏 / AI 速览参考段。
 */
class ArticlePodcastSourceBuilder(
    private val feedRepository: FeedRepository,
    private val articleContentEngine: ArticleContentEngine,
    private val favoriteAutoSummaryDataStore: com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore,
    private val articleInsightDataStore: com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore,
) {

    suspend fun build(
        item: FeedItem,
        link: String,
        onPhase: ((String) -> Unit)? = null,
    ): ArticlePodcastSourceResult {
        var syncedFromNetwork = false
        var resolved = resolveArticleBodyPlainText(item, feedRepository, unlimited = true)
        if (resolved.sourceKind == ArticleBodySourceKind.RSS ||
            resolved.sourceKind == ArticleBodySourceKind.HTML
        ) {
            onPhase?.invoke("拉取文章全文⋯")
            val network = articleContentEngine.fetchFullTextFromNetwork(link)
            if (network != null && network.blocks.isNotEmpty()) {
                val currentBlocks = feedRepository.getArticleBlockCache(link)
                    ?.blockJson?.let { ArticleBlockJson.fromJson(it) }
                    .orEmpty()
                val merged = articleContentEngine.mergeAndPersistFullTextIfBetter(
                    link = link,
                    title = item.title,
                    currentBlocks = currentBlocks,
                )
                val blocks = merged.outcome?.blocks ?: network.blocks
                if (articleBlocksPlainTextCharCount(blocks) >= MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT) {
                    syncedFromNetwork = true
                    resolved = resolveArticleBodyPlainText(item, feedRepository, unlimited = true)
                    Log.i(TAG, "build: sync full text ok link=$link sourceKind=${resolved.sourceKind}")
                }
            } else {
                Log.w(TAG, "build: sync full text failed, sourceKind=rss_fallback link=$link")
            }
        }

        val referenceSection = buildReferenceSection(link, item)
        val title = item.title.ifBlank { link }
        val body = resolved.bodyPlainText
        val baseText = "$title\n\n$body"
        val fullText = if (referenceSection.isNotBlank()) {
            "$referenceSection\n\n$baseText"
        } else {
            baseText
        }
        Log.d(
            TAG,
            "build done: link=$link, sourceKind=${resolved.sourceKind}, synced=$syncedFromNetwork, " +
                "bodyLen=${body.length}, refLen=${referenceSection.length}, totalLen=${fullText.length}",
        )
        return ArticlePodcastSourceResult(
            text = fullText,
            sourceKind = resolved.sourceKind,
            syncedFromNetwork = syncedFromNetwork,
        )
    }

    private suspend fun buildReferenceSection(link: String, item: FeedItem): String {
        val parts = mutableListOf<String>()
        val translation = feedRepository.getTranslationCache(link)
        val translatedBody = translation?.translatedBody?.trim().orEmpty()
        if (translatedBody.isNotBlank()) {
            parts.add("[译文摘要]\n$translatedBody")
        }
        val favEntry = favoriteAutoSummaryDataStore.get(link)
        if (favEntry != null) {
            if (favEntry.tags.isNotEmpty()) {
                parts.add("[收藏标签: ${favEntry.tags.joinToString(", ")}]")
            }
            if (favEntry.oneLineSummary.isNotBlank()) {
                parts.add("[一句话摘要: ${favEntry.oneLineSummary}]")
            }
        }
        val insight = articleInsightDataStore.get(link)
        if (insight != null) {
            val ctx = buildFavoriteInsightContextForPrompt(insight)
            if (ctx.isNotBlank()) parts.add(ctx)
        }
        return parts.joinToString("\n\n")
    }
}

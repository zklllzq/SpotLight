package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.widget.Toast
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** 文章菜单「加入问题盒子」：取速览首个追问，落 [QuestionBoxEntry]。 */
internal fun articleAddQuestionToBox(
    scope: CoroutineScope,
    article: FeedItem?,
    articleInsight: ArticleInsight?,
    articleSession: ArticleSessionViewModel,
) {
    val current = article ?: return
    scope.launch(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val question = articleInsight?.questionHints?.firstOrNull()
            ?: "这篇文章中最需要继续跟进的问题是什么？"
        articleSession.upsertQuestionBoxEntry(
            QuestionBoxEntry(
                id = id,
                question = question,
                topic = current.source,
                relatedLinks = listOf(current.link),
                latestUpdate = "来自文章《${current.title.take(24)}》"
            )
        )
    }
}

/** 文章菜单「稍后阅读」：撤已读、写稍后读条目、toast 后关闭文章。 */
internal fun articleAddToReadLater(
    scope: CoroutineScope,
    article: FeedItem?,
    articleSession: ArticleSessionViewModel,
    context: Context,
) {
    val current = article ?: return
    scope.launch(Dispatchers.IO) {
        articleSession.removeReadLink(current.link)
        val summary = current.description.trim().take(500)
        articleSession.addOrUpdateReadLaterEntry(
            ReadLaterEntry(
                link = current.link,
                title = current.title,
                source = current.source,
                summary = summary,
                bucket = InboxTriageBucketsResult.BUCKET_LATER,
                tags = emptyList(),
                archived = false,
                pubDate = current.pubDate,
                imageUrl = current.imageUrl,
                origin = "manual",
            )
        )
        withContext(Dispatchers.Main) {
            showDisplayToast(context, "已加入稍后阅读", Toast.LENGTH_SHORT)
            articleSession.closeArticle()
        }
    }
}

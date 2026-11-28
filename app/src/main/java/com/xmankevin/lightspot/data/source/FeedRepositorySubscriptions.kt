package com.xmankevin.lightspot.data.source

import android.util.Log
import kotlinx.coroutines.withContext
import okhttp3.Request

data class ResolvedSubscription(val url: String, val title: String?)

/**
 * 添加订阅前：feed 协议先收成 http(s)。已经是订阅源则只取标题。
 * 普通网页只在页面本身、头部备用链接和正文订阅链接里正好有一条时采用。
 */
suspend fun FeedRepository.resolveNewSubscription(rawUrl: String): ResolvedSubscription? = withContext(ioDispatcher) {
    val url = RssFeedDiscoveryPolicy.normalizeInput(rawUrl)
    if (!url.startsWith("http://") && !url.startsWith("https://")) return@withContext null
    val body = runCatching {
        val request = Request.Builder().url(url)
            .addHeader("User-Agent", "LightSpot/1.0 (Android; Tech News Aggregator)")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            response.body.string()
        }
    }.getOrNull() ?: return@withContext null
    if (RssFeedDiscoveryPolicy.looksLikeFeedDocument(body)) {
        return@withContext ResolvedSubscription(url, RssFeedTitleFetch.titleFromDocument(body))
    }
    val candidates = RssFeedDiscoveryPolicy.candidates(body, url)
    if (candidates.size != 1) return@withContext null
    val feedUrl = candidates.single()
    ResolvedSubscription(feedUrl, RssFeedTitleFetch.fetchFeedTitle(client, feedUrl))
}

/**
 * 订阅源改名或改地址后，立刻改写缓存里已有资讯的源名称。
 * 不重新拉 RSS。保存后由缓存修订通知首页，同 link 也要换上新名称。
 */
suspend fun FeedRepository.renameSubscribedSourceOnCachedItems(
    previous: FeedSource,
    updated: FeedSource,
) = withContext(ioDispatcher) {
    if (previous.name == updated.name && previous.url == updated.url) return@withContext
    withFeedListMutation {
        val cached = feedCache.getCachedItems()
        var changed = false
        val renamed = cached.map { item ->
            val next = item.withSubscriptionRename(previous, updated)
            if (next != item) changed = true
            next
        }
        if (!changed) return@withFeedListMutation
        val favorites = favoritesDataStore.getFavoriteLinks()
        feedCache.saveItems(renamed, favorites)
        Log.i(FeedRepository.TAG, "renameSubscribedSourceOnCachedItems: ${previous.name} -> ${updated.name}")
    }
}

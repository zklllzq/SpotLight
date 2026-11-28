package com.xmankevin.lightspot.data.source

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner

/** 已从资讯列表移除（非收藏）的条目：清图片、正文块、展示副本、译文、洞察、推理历史、文章播客。 */
internal suspend fun FeedRepository.purgeRemovedFeedItemCaches(removed: Set<String>, context: Context) {
    // 图片缓存按正文块里的地址清，必须在删正文块之前。
    runCatching { CoilCacheCleaner.evictAllCachesForArticleLinks(context = context, links = removed, feedRepository = this) }
    runCatching { deleteFeedDisplayCopySidecars(removed) }
    removed.forEach { link -> runCatching { clearArticleAssociatedCaches(link) } }
    Log.i(FeedRepository.TAG, "purgeRemovedFeedItemCaches: removed=${removed.size}")
}

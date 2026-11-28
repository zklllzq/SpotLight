package com.xmankevin.lightspot.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import android.net.Uri
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.withContext

internal fun openEvidenceInBrowser(context: android.content.Context, url: String) {
    val uri = Uri.parse(url.trim())
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "evidence_browse_no_activity:${e.message}")
    }
}

internal suspend fun HomeViewModel.cachedEvidenceItem(articleLink: String): FeedItem? {
    val link = articleLink.trim()
    if (link.isEmpty()) return null
    completeFeedItems.find { it.link == link }?.let { return it }
    _state.value.feed.items.find { it.link == link }?.let { return it }
    return withContext(ioDispatcher) { feedRepo.getCachedItemByLink(link) }
}

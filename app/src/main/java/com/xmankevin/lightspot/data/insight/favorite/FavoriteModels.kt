package com.xmankevin.lightspot.data.insight.favorite
import com.xmankevin.lightspot.data.model.FeedItem

enum class NotInterestedEntrySource {
    ARTICLE,
    READ_LATER,
}

data class PendingNotInterestedRequest(
    val link: String,
    val source: NotInterestedEntrySource,
    val feedItem: FeedItem?,
)

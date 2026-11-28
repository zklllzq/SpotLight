package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.model.FeedItem

/** 阶段 0 起共享资讯夹具。搬家后开文章 / 搜索 / 分流快照继续用同一条样例。 */
object FakeFeedItem {
    fun sample(
        link: String = "https://lightspot.test/article",
        title: String = "样例资讯",
        source: String = "样例源",
    ): FeedItem = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = "Wed, 01 Apr 2026 10:00:00 +0800",
        source = source,
    )
}

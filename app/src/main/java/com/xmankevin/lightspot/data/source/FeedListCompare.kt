package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 同 link 时用缓存里的可见字段盖住当前列表，顺序仍按当前列表。
 * 源名称这类字段变了也要进界面；不能因为 link 集合没变就整表不换。
 */
internal fun overlayVisibleFeedFields(
    current: List<FeedItem>,
    cached: List<FeedItem>,
): List<FeedItem> {
    if (current.isEmpty() || cached.isEmpty()) return current
    val byLink = HashMap<String, FeedItem>(cached.size * 2)
    for (item in cached) {
        if (item.link.isNotBlank()) byLink.putIfAbsent(item.link, item)
    }
    return current.map { item -> byLink[item.link] ?: item }
}

/** 这条资讯属于被改名/改地址的那个订阅。有源地址时只认地址，避免同名源串改。 */
internal fun FeedItem.withSubscriptionRename(
    previous: FeedSource,
    updated: FeedSource,
): FeedItem {
    val itemUrl = sourceUrl?.trim().orEmpty()
    val previousUrl = previous.url.trim()
    val matched = if (itemUrl.isNotEmpty() && previousUrl.isNotEmpty()) {
        normalizeArticleLinkForMatch(itemUrl) == normalizeArticleLinkForMatch(previousUrl)
    } else {
        source.trim().isNotEmpty() && source.trim() == previous.name.trim()
    }
    if (!matched) return this
    val nextName = updated.name.trim().ifBlank { source }
    val nextUrl = updated.url.trim().ifBlank { sourceUrl }
    if (source == nextName && sourceUrl == nextUrl) return this
    return copy(source = nextName, sourceUrl = nextUrl)
}

/** link 集合与条数一致（忽略排序差异）。 */
internal fun feedLinkSetsEqual(
    left: List<FeedItem>,
    right: List<FeedItem>,
): Boolean = left.size == right.size && left.map { it.link }.toSet() == right.map { it.link }.toSet()

/**
 * 列表可见字段签名：同 link 标题/摘要/时间/图变了也必须驱动 UI 刷新。
 * HTML 只在没摘要时进卡片（卡片摘要从 HTML 取），也只在那时计入；列表条目有摘要时不带 HTML。
 */
internal fun FeedItem.visibleRefreshSignature(): String = listOf(
    link,
    title,
    description,
    if (description.isBlank()) descriptionHtml.orEmpty() else "",
    pubDate,
    source,
    imageUrl.orEmpty(),
).joinToString(separator = "\u001F")

/** 整表有序可见签名（含排序）；用于 sections seed 复用判定。 */
internal fun buildFeedVisibleRefreshSignature(items: List<FeedItem>): String =
    if (items.isEmpty()) {
        "0"
    } else {
        items.joinToString(separator = "\u0001") { it.visibleRefreshSignature() }
    }

/** 与 [visibleRefreshSignature] 相等同义，逐字段比；冷启动多处对整表调用，不能每条拼一份签名字符串。 */
internal fun FeedItem.visibleRefreshFieldsEqual(other: FeedItem): Boolean =
    link == other.link &&
        title == other.title &&
        description == other.description &&
        (description.isNotBlank() || descriptionHtml.orEmpty() == other.descriptionHtml.orEmpty()) &&
        pubDate == other.pubDate &&
        source == other.source &&
        imageUrl.orEmpty() == other.imageUrl.orEmpty()

/** 手动刷新后可见列表完全一致；同 link 但标题/摘要/时间/排序变化也必须刷新 UI。 */
internal fun isFeedUnchangedForRefresh(
    current: List<FeedItem>,
    incoming: List<FeedItem>,
): Boolean {
    if (current.size != incoming.size) return false
    for (i in current.indices) {
        if (!current[i].visibleRefreshFieldsEqual(incoming[i])) return false
    }
    return true
}

/**
 * 源内是否有更新：新 link、同 link 可见字段变化，或 RSS 正文 HTML 变化（按 [existingHtmlFingerprint] 比）。
 */
internal fun feedSourceHasVisibleUpdates(
    cachedForSource: List<FeedItem>,
    fetched: List<FeedItem>,
    existingHtmlFingerprint: (FeedItem) -> Long?,
): Boolean {
    if (fetched.isEmpty()) return false
    val cachedByLink = cachedForSource.associateBy { it.link }
    return fetched.any { new ->
        val old = cachedByLink[new.link]
        old == null ||
            old.visibleRefreshSignature() != new.visibleRefreshSignature() ||
            FeedPubDateRetentionPolicy.htmlRefreshed(new, existingHtmlFingerprint(old))
    }
}

/** 刷新进行中或 UI 保护窗内且列表非空时，缓存 warmup / 网络刷新结果不得替换内存 items。 */
internal fun shouldDeferFeedCacheReplaceDuringRefresh(
    isRefreshing: Boolean,
    currentItems: List<FeedItem>,
    uiPerformanceProtected: Boolean = false,
): Boolean = (isRefreshing || uiPerformanceProtected) && currentItems.isNotEmpty()

/**
 * 内存列表已有快照里没有的 link（刚刷新出来的新卡）时，禁止用旧 warmup/磁盘快照整表盖回去。
 */
internal fun uiIsAheadOfFeedSnapshot(
    currentItems: List<FeedItem>,
    incoming: List<FeedItem>,
): Boolean {
    if (currentItems.isEmpty()) return false
    val incomingLinks = incoming.map { it.link }.toSet()
    return currentItems.any { it.link !in incomingLinks }
}

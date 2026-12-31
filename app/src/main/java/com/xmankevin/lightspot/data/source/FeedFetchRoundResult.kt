package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem

/** 单源拉取结果。未修改算成功；HTTP 失败、解析失败、超时和异常算失败。 */
internal sealed class FeedSourceFetchOutcome {
    data class Ok(val items: List<FeedItem>) : FeedSourceFetchOutcome()
    data object Failed : FeedSourceFetchOutcome()
}

/** 一轮资讯刷新：合并后的列表，以及成功 / 失败的源数量。 */
data class FeedFetchRoundResult(
    val items: List<FeedItem>,
    val succeededSourceCount: Int,
    val failedSourceCount: Int,
) {
    val allSourcesFailed: Boolean
        get() = succeededSourceCount == 0 && failedSourceCount > 0

    val partialSourcesFailed: Boolean
        get() = succeededSourceCount > 0 && failedSourceCount > 0
}

internal const val FEED_REFRESH_ROUND_TIMEOUT_MS = 45_000L

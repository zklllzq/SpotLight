package com.xmankevin.lightspot.data.source

import kotlinx.serialization.Serializable

import com.xmankevin.lightspot.data.model.FeedItem
import okhttp3.Request

/** 单个 RSS 源上次成功响应里的条件校验字段。 */
@Serializable
data class RssConditionalValidators(
    val etag: String? = null,
    val lastModified: String? = null,
) {
    fun hasAny(): Boolean = !etag.isNullOrBlank() || !lastModified.isNullOrBlank()
}

/** RSS 条件 GET：源站 304 时不再下载/解析正文。 */
object RssConditionalGetPolicy {
    const val HTTP_NOT_MODIFIED: Int = 304

    fun applyTo(builder: Request.Builder, validators: RssConditionalValidators?): Request.Builder {
        val etag = validators?.etag?.takeIf { it.isNotBlank() }
        val lastModified = validators?.lastModified?.takeIf { it.isNotBlank() }
        if (etag != null) builder.header("If-None-Match", etag)
        if (lastModified != null) builder.header("If-Modified-Since", lastModified)
        return builder
    }

    fun isNotModified(httpCode: Int): Boolean = httpCode == HTTP_NOT_MODIFIED

    fun validatorsFromResponse(etag: String?, lastModified: String?): RssConditionalValidators? {
        val next = RssConditionalValidators(
            etag = etag?.takeIf { it.isNotBlank() },
            lastModified = lastModified?.takeIf { it.isNotBlank() },
        )
        return next.takeIf { it.hasAny() }
    }
}

/**
 * 刷新后展示文案：没变的源整段不进 persist 流水线；
 * 有更新的源里，也只处理可见字段相对缓存真变了的条目。
 */
object FeedSidecarRefreshPolicy {
    fun itemsNeedingPersist(
        mergedResult: List<FeedItem>,
        cachedByLink: Map<String, FeedItem>,
        updatedSourceNames: Set<String>,
    ): List<FeedItem> {
        if (updatedSourceNames.isEmpty() || mergedResult.isEmpty()) return emptyList()
        return mergedResult.filter { item ->
            item.source in updatedSourceNames &&
                cachedByLink[item.link]?.visibleRefreshSignature() != item.visibleRefreshSignature()
        }
    }
}

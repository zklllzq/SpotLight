package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.model.FeedItem
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * RSS 正文 HTML（[FeedItem.descriptionHtml]）在资讯列表之外单独存放（见 [FeedItemsSqlStore]）。
 * 指纹用于不取回 HTML 就判断「这次 RSS 的正文变没变」；搜索文字是写入时存下的去标签正文，只给关键词搜索用。
 */
object FeedDescriptionHtmlPolicy {

    private val tagRegex = Regex("<[^>]+>")
    private val whitespaceRegex = Regex("\\s+")

    fun of(item: FeedItem): String? = item.descriptionHtml?.takeIf { it.isNotBlank() }

    fun fingerprint(html: String): Long {
        val digest = MessageDigest.getInstance("SHA-256").digest(html.toByteArray(Charsets.UTF_8))
        return ByteBuffer.wrap(digest, 0, Long.SIZE_BYTES).long
    }

    fun fingerprintOf(item: FeedItem): Long? = of(item)?.let(::fingerprint)

    /** 去掉标签的正文；关键词搜索归一化时会去掉全部空白与标点，这里顺手压缩空白不改变命中结果。 */
    fun searchText(html: String): String = html.replace(tagRegex, " ").replace(whitespaceRegex, " ")

    /**
     * 列表行里是否去掉 HTML：有摘要的条目去掉；没摘要的条目卡片摘要要从 HTML 取，HTML 留在行里。
     */
    fun FeedItem.forListRow(): FeedItem =
        if (descriptionHtml != null && description.isNotBlank()) copy(descriptionHtml = null) else this
}

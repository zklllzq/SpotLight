package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 列表「仅摘要」动态标记策略。
 *
 * 只有文章全文请求命中 WAF、且浏览器 challenge 也最终失败时才记录；
 * 后续成功取得全文会立即清除。未实际失败的同源文章不得静态标记。
 */
object SummaryOnlyArticlePolicy {
    private val failedArticleLinks = MutableStateFlow<Set<String>>(emptySet())

    val failedLinks: StateFlow<Set<String>> = failedArticleLinks.asStateFlow()

    fun markBrowserResolutionFailed(link: String) {
        normalizedLink(link)?.let { key ->
            failedArticleLinks.update { current -> current + key }
        }
    }

    fun markFullTextResolved(link: String) {
        normalizedLink(link)?.let { key ->
            failedArticleLinks.update { current -> current - key }
        }
    }

    fun shouldLabelSummaryOnly(
        item: FeedItem,
        failedLinks: Set<String> = this.failedLinks.value,
    ): Boolean = normalizedLink(item.link)?.let(failedLinks::contains) == true

    internal fun clearForTests() {
        failedArticleLinks.value = emptySet()
    }

    private fun normalizedLink(link: String?): String? =
        link?.trim()?.takeIf { it.isNotEmpty() }
}

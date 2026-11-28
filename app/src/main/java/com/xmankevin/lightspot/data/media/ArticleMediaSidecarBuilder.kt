package com.xmankevin.lightspot.data.media

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.image.ArticleImageUrls

/**
 * 合并 parser  hints 与 normalized blocks，生成 sidecar 条目。
 */
object ArticleMediaSidecarBuilder {

    fun merge(
        articleLink: String,
        blocks: List<ArticleBlock>,
        parseHints: Map<String, ArticleMediaSidecarStore.Entry> = emptyMap(),
    ): Map<String, ArticleMediaSidecarStore.Entry> {
        val host = ArticleMediaUrlPolicy.hostFromArticleLink(articleLink)
        val out = LinkedHashMap<String, ArticleMediaSidecarStore.Entry>()
        collectImageUrls(blocks).forEach { displayUrl ->
            val hint = parseHints[displayUrl]
            val fetchFromHint = hint?.fetchUrl?.takeIf { it.isNotBlank() }
            val policyFetch = ArticleMediaUrlPolicy.rewrite(displayUrl, host)
            val fetchUrl = when {
                !fetchFromHint.isNullOrBlank() && fetchFromHint != displayUrl -> fetchFromHint
                policyFetch != displayUrl -> policyFetch
                else -> null
            }
            val pairedVideoUrl = hint?.pairedVideoUrl?.takeIf { it.isNotBlank() }
            val heicHint = hint?.heicHint == true ||
                ArticleImageUrls.isLikelyHeicUrl(fetchUrl ?: displayUrl)
            if (fetchUrl != null || pairedVideoUrl != null || heicHint) {
                out[displayUrl] = ArticleMediaSidecarStore.Entry(
                    imageUrl = displayUrl,
                    fetchUrl = fetchUrl,
                    pairedVideoUrl = pairedVideoUrl,
                    heicHint = heicHint,
                )
            }
        }
        return out
    }

    private fun collectImageUrls(blocks: List<ArticleBlock>): LinkedHashSet<String> {
        val urls = LinkedHashSet<String>()
        fun walk(block: ArticleBlock) {
            when (block) {
                is ArticleBlock.ImageBlock -> urls.add(block.url)
                is ArticleBlock.ParagraphBlock -> block.spans.forEach { collectSpan(it, urls) }
                is ArticleBlock.HeadingBlock -> block.spans.forEach { collectSpan(it, urls) }
                is ArticleBlock.QuoteBlock -> {
                    block.spans.forEach { collectSpan(it, urls) }
                    block.children.forEach(::walk)
                }
                is ArticleBlock.ListBlock -> block.items.forEach { item ->
                    item.spans.forEach { collectSpan(it, urls) }
                    item.children?.forEach { child ->
                        child.spans.forEach { collectSpan(it, urls) }
                    }
                }
                is ArticleBlock.DefinitionListBlock -> block.items.forEach { item ->
                    item.term.forEach { collectSpan(it, urls) }
                    item.definitions.forEach { def -> def.forEach { collectSpan(it, urls) } }
                }
                is ArticleBlock.TableBlock -> block.rows.forEach { row ->
                    row.cells.forEach { cell -> cell.spans.forEach { collectSpan(it, urls) } }
                }
                is ArticleBlock.CollapsibleBlock -> block.children.forEach(::walk)
                else -> Unit
            }
        }
        blocks.forEach(::walk)
        return urls
    }

    private fun collectSpan(span: SpanSegment, urls: MutableSet<String>) {
        if (span is SpanSegment.InlineImageSpan && span.url.isNotBlank()) {
            urls.add(span.url)
        }
    }
}

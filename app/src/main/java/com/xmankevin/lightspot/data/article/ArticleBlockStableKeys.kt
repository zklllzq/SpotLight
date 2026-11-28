package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock

internal fun articleBlockStableKey(block: ArticleBlock, occurrenceIndex: Int): String =
    "block_${block::class.simpleName}_${block.hashCode()}_$occurrenceIndex"

internal fun buildArticleBlockStableKeys(blocks: List<ArticleBlock>): List<String> {
    val occurrenceBySignature = mutableMapOf<String, Int>()
    return blocks.map { block ->
        val signature = "${block::class.simpleName}_${block.hashCode()}"
        val occurrence = occurrenceBySignature.getOrDefault(signature, 0)
        occurrenceBySignature[signature] = occurrence + 1
        articleBlockStableKey(block, occurrence)
    }
}

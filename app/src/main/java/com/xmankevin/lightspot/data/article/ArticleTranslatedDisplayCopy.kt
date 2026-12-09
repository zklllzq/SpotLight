package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.llm.translate.reflowTranslatedBodyForDisplay
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.hash.sha256Hex
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource
import com.xmankevin.lightspot.data.llm.translate.TranslatedSegmentAlignmentPolicy
import com.xmankevin.lightspot.util.display.articleBlocksForDisplay

/** 译文正文展示块：算一次落进文章 sidecar，进页/切换只读。 */
object ArticleTranslatedDisplayCopy {

    /** 含段对齐算法版本：对齐改了，已落盘的译文展示块按篇懒重算。 */
    fun rawFingerprint(translatedBody: String): String =
        sha256Hex("align${TranslatedSegmentAlignmentPolicy.VERSION}\n$translatedBody")

    fun computeBlocks(
        translatedBody: String,
        originalBlocks: List<ArticleBlock>?,
        link: String,
    ): List<ArticleBlock> {
        val alignHtml = originalBlocks?.takeIf { it.isNotEmpty() }?.let { ArticleBlocksTranslationSource.toHtml(it) }
        val translatedRaw = ArticleContentNormalizer.normalizeFromHtml(
            reflowTranslatedBodyForDisplay(translatedBody, sourceBlocksHtmlForAlignment = alignHtml),
            link,
        ).blocks
        val displayText = DisplayCopyGateway.articleBlocksForDisplay(translatedRaw)
        return if (originalBlocks.isNullOrEmpty()) {
            displayText
        } else {
            ArticleTranslatedBlocksMerge.merge(originalBlocks, displayText)
        }
    }

    suspend fun resolveForUi(
        link: String,
        translatedBody: String,
        originalBlocks: List<ArticleBlock>?,
        sidecarEntry: ArticleDisplayCopySidecarStore.StoredEntry?,
        persist: suspend (translatedBlockJson: String, rawTranslatedBodyFingerprint: String) -> Unit,
    ): List<ArticleBlock> {
        if (translatedBody.isBlank()) return emptyList()
        val fp = rawFingerprint(translatedBody)
        val hitJson = sidecarEntry?.translatedBlockJson
        if (!hitJson.isNullOrBlank() && sidecarEntry.rawTranslatedBodyFingerprint == fp) {
            val parsed = ArticleBlockJson.fromJson(hitJson)
            if (parsed.isNotEmpty()) return parsed
        }
        val computed = computeBlocks(translatedBody, originalBlocks, link)
        if (computed.isNotEmpty()) {
            persist(ArticleBlockJson.toJson(computed), fp)
        }
        return computed
    }
}

package com.xmankevin.lightspot.data.llm.summary
/**
 * 7 天档案 / 收藏摘要结尾：统一补「未来展望」；联网可用时注入检索，否则本地生成。
 */
object MultiSummaryOutlookAppender {

    suspend fun appendOutlookClosing(
        bodyText: String,
        keywords: List<String>,
        corpusTexts: List<String> = emptyList(),
        resolveSearchPrefix: suspend (String) -> String,
        generateWebAugmentedOutlook: suspend (String, String) -> Result<String>,
        generateLocalOutlook: suspend (String) -> Result<String>,
    ): String {
        if (bodyText.contains("未来展望")) return bodyText
        val query = MultiSummaryClosingPolicy.buildClosingSearchQuery(
            keywords = keywords,
            existingSummary = bodyText,
            corpusTexts = corpusTexts,
        )
        val searchPrefix = resolveSearchPrefix(query)
        val closingParagraph = if (searchPrefix.isNotBlank()) {
            generateWebAugmentedOutlook(bodyText, searchPrefix).getOrNull()?.takeIf { it.isNotBlank() }
        } else {
            null
        } ?: generateLocalOutlook(bodyText).getOrNull()
        return MultiSummaryClosingPolicy.appendClosingIfMissing(
            bodyText,
            closingParagraph.orEmpty(),
            MultiSummaryClosingPolicy.ClosingMode.OUTLOOK,
        )
    }
}

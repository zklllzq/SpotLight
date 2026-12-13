package com.xmankevin.lightspot.data.insight.favorite

import com.xmankevin.lightspot.data.article.pdf.PdfFavoriteContent
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import org.jsoup.Jsoup

/** 收藏摘要从 PDF 取的正文上限（端侧、云端、批量共用）。 */
internal const val FAVORITE_PDF_PROMPT_MAX_CHARS = 12_000
private const val FAVORITE_PDF_MIN_SLICE_CHARS = 400

/**
 * 超出上限时按页、段均匀抽取，每段取开头，长文档前后都有覆盖；不只留封面和作者信息。
 * 段之间沿用空行分隔，结果不超过 [max]。
 */
internal fun budgetPdfText(text: String, max: Int = FAVORITE_PDF_PROMPT_MAX_CHARS): String {
    if (text.length <= max) return text
    val parts = text.split("\n\n").map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size <= 1) return text.take(max)
    val step = ((parts.size.toLong() * FAVORITE_PDF_MIN_SLICE_CHARS + max - 1) / max).toInt().coerceAtLeast(1)
    val picked = parts.filterIndexed { index, _ -> index % step == 0 }
    val each = ((max - (picked.size - 1) * 2) / picked.size).coerceAtLeast(1)
    return picked.joinToString("\n\n") { it.take(each) }.take(max)
}

/** 单篇、补跑和批量共用同一份输入与落库依据，不在写回时重新查速览。 */
@ConsistentCopyVisibility
internal data class FavoriteSummaryInput private constructor(
    val link: String,
    val articleTitle: String,
    val prompt: FavoriteOneLineBatchInput,
    private val skippedPageCount: Int?,
) {
    val fromPdf get() = skippedPageCount != null

    /** 批量解码失败时 Runner 可能返回标题占位。必须先校验，再加范围说明，避免说明本身被当成摘要。 */
    fun summaryForStore(modelSummary: String): String? {
        if (skippedPageCount == null) return prompt.prefilledSummary ?: modelSummary
        val summary = modelSummary.trim()
        if (summary.isEmpty() || summary == articleTitle.trim()) return null
        return if (skippedPageCount == 0) summary else "仅依据可识别内容（有 $skippedPageCount 页未识别）：$summary"
    }

    companion object {
        suspend fun resolve(
            link: String,
            item: FeedItem?,
            pdf: PdfFavoriteContent?,
            plainBody: suspend (FeedItem) -> String,
            insight: suspend () -> ArticleInsight?,
            insightContext: suspend (ArticleInsight) -> String,
        ): FavoriteSummaryInput? {
            if (pdf != null) {
                // RSS 标题只供任务列表展示；空正文也保留 PDF 身份，不回落到文章分支。
                return FavoriteSummaryInput(
                    link, item?.title.orEmpty(),
                    FavoriteOneLineBatchInput(title = "", content = budgetPdfText(pdf.text)),
                    pdf.skippedPages.size,
                )
            }
            if (item == null) return null
            val body = plainBody(item).trim().ifBlank {
                item.description.ifBlank { item.descriptionHtml?.let { Jsoup.parse(it).text() }.orEmpty() }.trim()
            }
            val content = "${item.title} $body".trim()
            val existing = if (content.isBlank()) null else insight()
            return FavoriteSummaryInput(
                link, item.title,
                FavoriteOneLineBatchInput(
                    title = item.title,
                    content = content,
                    insightContext = existing?.let { insightContext(it) },
                    prefilledSummary = existing?.reusableOneLineSummaryForFavorite()?.trim()?.takeIf { it.isNotEmpty() },
                ),
                null,
            )
        }
    }
}

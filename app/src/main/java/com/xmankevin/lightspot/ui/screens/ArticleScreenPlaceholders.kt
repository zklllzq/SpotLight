package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.ui.article.articleFullTextUnlockTipText
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyIllustration
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyPage

/** 返回 null 表示不需要空页；进场错峰等待不是正文加载。文件 URI 就绪不等于阅读器已画出首页。 */
internal fun articleEmptyPage(
    contentKey: String,
    fileBody: ArticleFileBody?,
    firstPdfContentDrawn: Boolean,
    pdfOpenFailed: Boolean,
    browserRemainingSeconds: Int = 0,
    clientRender: Boolean = false,
): UnifiedEmptyPage? = when {
    contentKey.startsWith("overlay_enter_hold_") -> null
    contentKey.startsWith("blocks_") || contentKey.startsWith("file_unsupported_") -> null
    contentKey.startsWith("file_failed_") ->
        UnifiedEmptyPage(UnifiedEmptyIllustration.Failed, "无法加载 PDF 文件")
    contentKey.startsWith("file_pdf_") -> when {
        pdfOpenFailed -> UnifiedEmptyPage(UnifiedEmptyIllustration.Failed, "无法打开这份 PDF")
        fileBody is ArticleFileBody.PdfReady && firstPdfContentDrawn -> null
        else -> UnifiedEmptyPage(
            UnifiedEmptyIllustration.Loading,
            if (fileBody is ArticleFileBody.PdfLoading && fileBody.cached == false) "正在下载并加载 PDF 文件"
            else "正在加载 PDF",
        )
    }
    contentKey.startsWith("browser_loading_") -> UnifiedEmptyPage(
        UnifiedEmptyIllustration.Loading,
        articleFullTextUnlockTipText(browserRemainingSeconds, clientRender),
    )
    contentKey.startsWith("failed_") -> UnifiedEmptyPage(UnifiedEmptyIllustration.Failed, "正文加载失败")
    contentKey.startsWith("empty_") -> UnifiedEmptyPage(UnifiedEmptyIllustration.Empty, "暂无正文内容")
    contentKey.startsWith("translation_pending") -> UnifiedEmptyPage(UnifiedEmptyIllustration.Loading, "正在加载译文")
    else -> UnifiedEmptyPage(UnifiedEmptyIllustration.Loading, "正在加载正文")
}

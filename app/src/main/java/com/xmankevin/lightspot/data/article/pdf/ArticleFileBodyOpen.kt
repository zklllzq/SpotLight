package com.xmankevin.lightspot.data.article.pdf

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleFileKind
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ArticleContentEngine"

/**
 * 文章链接是文件：写文件正文面并结束 WAF/渲染进度态；禁止入队 ClientRender WebView。
 * PDF 下载到本地后写 Uri；其它文件直接标「应用内不支持」，由页面给浏览器入口。
 * 只经 [com.xmankevin.lightspot.data.article.ArticleSessionCoordinator.openArticleFileBody] 调用。
 */
internal fun launchArticleFileBody(
    scope: CoroutineScope,
    ioDispatcher: CoroutineDispatcher,
    appContext: Context,
    session: ArticleSessionStateWriter,
    articleUrl: String,
    kind: ArticleFileKind,
    pdfRepository: PdfArticleRepository,
    activeTranslation: (String) -> Job? = { null },
    preferOriginal: suspend () -> Boolean = { true },
): Job? {
    val initial = when (kind) {
        ArticleFileKind.PDF -> ArticleFileBody.PdfLoading()
        ArticleFileKind.UNSUPPORTED -> ArticleFileBody.Unsupported
    }
    writeFileBody(session, articleUrl, initial)
    if (kind != ArticleFileKind.PDF) {
        Log.i(TAG, "fileBody unsupported link=$articleUrl")
        return null
    }
    return scope.launch {
        val uri = ArticlePdfDocumentStore.ensureContentUri(appContext, articleUrl, ioDispatcher) { cached ->
            ensureActive()
            writeFileBody(session, articleUrl, ArticleFileBody.PdfLoading(cached))
        }
        Log.i(TAG, "fileBody pdf ${if (uri == null) "failed" else "ready"} link=$articleUrl")
        if (uri == null) {
            writeFileBody(session, articleUrl, ArticleFileBody.PdfFailed)
            return@launch
        }
        // 同篇重开时立即显示原件并接回取消入口。任务可能在下载/打开期间已完成，
        // 此时再从已发布译本恢复，不能因回调早于 PdfReady 而丢结果。
        val task = activeTranslation(articleUrl)
        if (task != null) {
            writeFileBody(session, articleUrl, ArticleFileBody.PdfReady(uri.toString(), translating = true))
            task.join()
            val current = session.value.article
            if (current.selectedArticle?.link != articleUrl ||
                (current.fileBody as? ArticleFileBody.PdfReady)?.translating != true ||
                activeTranslation(articleUrl) != null
            ) return@launch
        }
        val body = withContext(ioDispatcher) {
            val translation = pdfRepository.cachedTranslation(articleUrl)
            val original = translation == null || runCatchingCancellable { preferOriginal() }
                .onFailure { Log.w(TAG, "pdf preference read failed", it) }.getOrDefault(true)
            ArticleFileBody.PdfReady(uri.toString(), translation, !original)
        }
        writeFileBody(session, articleUrl, body)
    }
}

private fun writeFileBody(session: ArticleSessionStateWriter, articleUrl: String, body: ArticleFileBody) {
    session.update { st ->
        if (st.article.selectedArticle?.link != articleUrl) return@update st
        st.copy(
            article = st.article.copy(
                fileBody = body,
                preloadedBlocksSettled = body !is ArticleFileBody.PdfLoading || st.article.preloadedBlocksSettled,
                wafUnlockInProgress = false,
                wafUnlockDeadlineUptimeMs = null,
                wafUnlockClientRender = false,
            ),
        )
    }
}

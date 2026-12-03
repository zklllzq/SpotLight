package com.xmankevin.lightspot.data.article.pdf

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.data.article.ArticleFileBody
import com.xmankevin.lightspot.data.article.ArticleFileKind
import com.xmankevin.lightspot.data.article.ArticleSessionStateWriter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
        val cached = ArticlePdfDocumentStore.isCached(appContext, articleUrl, ioDispatcher)
        writeFileBody(session, articleUrl, ArticleFileBody.PdfLoading(cached))
        val uri = ArticlePdfDocumentStore.ensureContentUri(appContext, articleUrl, ioDispatcher)
        Log.i(TAG, "fileBody pdf ${if (uri == null) "failed" else "ready"} link=$articleUrl")
        writeFileBody(
            session,
            articleUrl,
            if (uri == null) ArticleFileBody.PdfFailed else ArticleFileBody.PdfReady(uri.toString()),
        )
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

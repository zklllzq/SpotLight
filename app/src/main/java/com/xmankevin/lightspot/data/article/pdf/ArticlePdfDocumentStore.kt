package com.xmankevin.lightspot.data.article.pdf

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.core.content.FileProvider
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.SandboxedPdfLoader
import com.xmankevin.lightspot.data.article.ARTICLE_BROWSER_USER_AGENT
import com.xmankevin.lightspot.data.article.withDefaultWebHeaders
import com.xmankevin.lightspot.data.article.withWafTokenCookie
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * 将文章 PDF 下载到应用缓存目录（系统可回收），经 FileProvider 交给 [androidx.pdf.SandboxedPdfLoader]。
 * 不经浏览器通道，避免 tip「渲染原网页」后秒失败。文件头不是 `%PDF` 的响应（登录页、错误页）不落盘。
 */
object ArticlePdfDocumentStore {
    private const val TAG = "ArticleContentEngine"
    private const val DIR = "article_pdf"
    private val PDF_MAGIC = "%PDF".toByteArray(Charsets.US_ASCII)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(withWafTokenCookie(withDefaultWebHeaders(chain.request())))
        }
        .build()

    suspend fun ensureContentUri(
        context: Context,
        articleUrl: String,
        ioDispatcher: CoroutineDispatcher,
    ): Uri? = withContext(ioDispatcher) {
        runCatchingCancellable {
            val file = fileFor(context, articleUrl)
            if (!hasPdfMagic(file)) downloadTo(file, articleUrl)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.onFailure { e ->
            Log.w(TAG, "pdf ensureContentUri failed url=$articleUrl: ${e.message}")
        }.getOrNull()
    }

    /** 本地已有完整 PDF（文件头校验过）。只给加载画面挑文案，不改下载流程。 */
    suspend fun isCached(context: Context, articleUrl: String, ioDispatcher: CoroutineDispatcher): Boolean =
        withContext(ioDispatcher) { hasPdfMagic(fileFor(context, articleUrl)) }

    private fun fileFor(context: Context, articleUrl: String): File {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        return File(dir, "${sha16(articleUrl)}.pdf")
    }

    /**
     * 经沙箱服务打开已缓存的 PDF。库内绑定服务后无超时地等连接，这里限时并把开始、成功、失败、取消与
     * 久等未返回都写进会话日志；超时按打开失败交给文章页的失败提示。
     */
    @OptIn(ExperimentalPdfApi::class)
    suspend fun openDocument(context: Context, uri: Uri): PdfDocument? = coroutineScope {
        val startMs = SystemClock.elapsedRealtime()
        val serviceDeclared = runCatching {
            context.packageManager.getServiceInfo(ComponentName(context, PDF_SERVICE_CLASS), 0)
        }.isSuccess
        Log.i(TAG, "pdf open start serviceDeclared=$serviceDeclared uri=$uri")
        val slowLog = launch {
            delay(OPEN_SLOW_LOG_MS)
            Log.w(TAG, "pdf open still waiting ms=$OPEN_SLOW_LOG_MS uri=$uri")
        }
        try {
            runCatchingCancellable {
                withTimeoutOrNull(OPEN_TIMEOUT_MS) { SandboxedPdfLoader(context).openDocument(uri) }
                    ?: error("sandbox service not connected within ${OPEN_TIMEOUT_MS}ms")
            }
                .onSuccess {
                    Log.i(TAG, "pdf open ok pages=${it.pageCount} ms=${SystemClock.elapsedRealtime() - startMs}")
                }
                .onFailure { e ->
                    Log.w(TAG, "pdf open failed ms=${SystemClock.elapsedRealtime() - startMs}: $e")
                }
                .getOrNull()
        } catch (e: CancellationException) {
            Log.i(TAG, "pdf open cancelled ms=${SystemClock.elapsedRealtime() - startMs}")
            throw e
        } finally {
            slowLog.cancel()
        }
    }

    fun logFirstContentDrawn(uri: Uri) {
        Log.i(TAG, "pdf first content drawn uri=$uri")
    }

    private fun downloadTo(target: File, articleUrl: String) {
        val downloadUrl = articleFileDownloadUrl(articleUrl)
        val origin = UrlOriginUtil.urlOrigin(downloadUrl)
        val request = Request.Builder().url(downloadUrl).apply {
            header("Accept", "application/pdf,*/*")
            if (origin != null) {
                addHeader("Referer", origin)
                header("User-Agent", ARTICLE_BROWSER_USER_AGENT)
            }
        }.build()
        val tmp = File(target.parentFile, "${target.name}.tmp.${System.nanoTime()}")
        try {
            client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "http ${response.code}" }
                response.body.byteStream().use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            check(hasPdfMagic(tmp)) { "not a pdf bytes=${tmp.length()}" }
            check(tmp.renameTo(target)) { "rename failed" }
            Log.i(TAG, "pdf downloaded bytes=${target.length()} url=$downloadUrl")
        } finally {
            tmp.delete()
        }
    }

    private fun hasPdfMagic(file: File): Boolean {
        if (!file.isFile || file.length() < PDF_MAGIC.size) return false
        val head = ByteArray(PDF_MAGIC.size)
        val read = file.inputStream().use { it.read(head) }
        return read == PDF_MAGIC.size && head.contentEquals(PDF_MAGIC)
    }

    private fun sha16(s: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}

private const val PDF_SERVICE_CLASS = "androidx.pdf.service.PdfDocumentServiceImpl"
private const val OPEN_SLOW_LOG_MS = 10_000L
private const val OPEN_TIMEOUT_MS = 30_000L

private val GITHUB_BLOB = Regex("""^(https?://github\.com/[^/]+/[^/]+)/blob/(.+)$""", RegexOption.IGNORE_CASE)
private val GITLAB_BLOB = Regex("""^(https?://[^/]*gitlab[^/]*/.+?)/-/blob/(.+)$""", RegexOption.IGNORE_CASE)

/** 代码托管站的文件预览页是网页，原始文件在 raw 路径下；其它链接原样返回。 */
internal fun articleFileDownloadUrl(articleUrl: String): String {
    GITHUB_BLOB.matchEntire(articleUrl)?.let { return "${it.groupValues[1]}/raw/${it.groupValues[2]}" }
    GITLAB_BLOB.matchEntire(articleUrl)?.let { return "${it.groupValues[1]}/-/raw/${it.groupValues[2]}" }
    return articleUrl
}
